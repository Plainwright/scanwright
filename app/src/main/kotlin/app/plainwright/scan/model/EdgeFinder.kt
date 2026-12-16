package app.plainwright.scan.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Finds the page in a photo by its edges, so the corners start on the page whatever it lies on: white paper on a
 * dark desk, a form on a pale table, a dark cover on a white one. ScanWright's own code, no library:
 *
 * 1. The photo is smoothed, and the places where its colour changes sharply are marked as edges, one pixel thin.
 * 2. Every edge pixel votes for the straight lines that could run through it in its own direction (a Hough
 *    transform). The lines with the most votes are then fitted exactly to the pixels along them.
 * 3. Two roughly level lines and two roughly upright ones make a possible page. The photo's own borders count as
 *    lines too, for a page that runs off the photo, as long as at least two sides are real edges.
 * 4. Each possible page is scored by how much of each side follows an edge running the same way, and by its size;
 *    a side borrowed from the photo's border counts for less.
 * 5. The best ones are then looked at closely, best first, and the first that passes wins. Along each real side,
 *    the colour outside must differ from the colour inside, a little way off and further off (compared as medians,
 *    so writing next to the side doesn't count): that rules out boxes and lines printed on the page, which have
 *    paper on both sides. And the strip just inside each side must be clear, like a page's margin, rather than
 *    full of more edges (the rows of a block of writing, the checks of a tablecloth, the grain of a wooden table).
 *
 * When no possible page is convincing it returns null, and the corners start at the whole photo.
 * Works on ARGB pixels row by row (as `Bitmap.getPixels` gives them), so it can be tested without a phone.
 */
object EdgeFinder {
    /** The weakest change that counts as an edge, in brightness levels (0 to 255) per pixel after smoothing. */
    private const val MIN_EDGE = 1.5f

    /**
     * Edges weaker than this share of the strongest are left out. Kept low, so the faint edge of white paper on a
     * white table still counts next to a bold picture printed on the page.
     */
    private const val RELATIVE_EDGE = 0.03f

    /** Each edge pixel votes for lines this many degrees either side of its own direction. */
    private const val VOTE_SPREAD = 3

    /** How many of the most-voted lines are looked at, and how many of each direction make it into possible pages. */
    private const val MAX_PEAKS = 60
    private const val LINES_PER_DIRECTION = 16

    /** A line needs at least this share of the photo's shorter side in votes. */
    private const val MIN_VOTES = 0.06f

    /** Edge pixels this far from a line (in pixels) and pointing within [SUPPORT_ANGLE] degrees of it count for it. */
    private const val SUPPORT_REACH = 1.5f
    private const val SUPPORT_ANGLE = 15.0

    /** Edge pixels within this many degrees of a line's direction are used to fit it exactly. */
    private const val FIT_ANGLE = 10

    /**
     * How far either side of a line the colours are compared, in pixels: far enough that a thin printed line,
     * blurred, is behind both points.
     */
    private const val STEP_OFFSET = 7f

    /** The close look compares the usual colours at [STEP_OFFSET] and again this far out: a sheet's edge shows at both. */
    private const val FAR_OFFSET = 11f

    /** Every real side must follow an edge along at least this much of its length... */
    private const val MIN_SIDE_COVERAGE = 0.5f

    /** ...and all of them together along this much. */
    private const val MIN_COVERAGE = 0.7f

    /** The average colour difference across a real side, out of 255, before it is looked at more closely... */
    private const val MIN_STEP = 6f

    /** ...and the difference between the usual colour just outside it and the usual colour just inside. */
    private const val MIN_MEDIAN_STEP = 7f

    /**
     * The strip inside each side, from [INNER_FROM] pixels in to this share of the page's size across that side
     * (at most [INNER_MAX] pixels), is where a page has its margin...
     */
    private const val INNER_FROM = 4
    private const val INNER_SHARE = 0.04f
    private const val INNER_MAX = 24

    /** ...and along at most this share of the side may it hold a clear edge... */
    private const val MAX_INNER_CLUTTER = 0.3f

    /** ...one at least this strong, and this share of the strongest, so camera noise on a margin doesn't count. */
    private const val CLUTTER_EDGE = 4f
    private const val RELATIVE_CLUTTER = 0.08f

    /** The page covers at least this share of the photo. */
    private const val MIN_AREA = 0.08f

    /** Corners may lie this share of the photo outside it (they are moved back onto the border). */
    private const val CORNER_SLACK = 0.02f

    /** No corner is sharper than this, in degrees, nor blunter than 180 minus it. */
    private const val MIN_CORNER_ANGLE = 35.0

    /** Ends of each side left out of the checks, in pixels, where the other side's edge gets in the way. */
    private const val CORNER_SHAVE = 3f

    /**
     * A side borrowed from the photo's border counts for less than a real edge, so a page seen whole beats a bigger
     * shape made up with the border.
     */
    private const val BORDER_PENALTY = 0.75f

    /** How many of the best-scoring possible pages are looked at closely before giving up. */
    private const val MAX_CHECKED = 120

    private val COS = FloatArray(180) { cos(it * PI / 180).toFloat() }
    private val SIN = FloatArray(180) { sin(it * PI / 180).toFloat() }
    private val SUPPORT_COS = cos(SUPPORT_ANGLE * PI / 180).toFloat()
    private val FIT_COS = cos(FIT_ANGLE * PI / 180).toFloat()
    private val CORNER_COS = cos(MIN_CORNER_ANGLE * PI / 180).toFloat()

    fun find(argb: IntArray, width: Int, height: Int): Quad? {
        if (width < 16 || height < 16) return null
        require(argb.size >= width * height) { "Need one colour per pixel" }
        val image = Edges(argb, width, height)
        val lines = findLines(image)
        val candidates = candidates(image, lines)
        for (candidate in candidates.take(MAX_CHECKED)) {
            if (holdsUp(image, candidate)) return candidate.quad
        }
        return null
    }

    /** The smoothed photo, the direction and strength of its colour changes, and the thinned edge pixels. */
    private class Edges(argb: IntArray, val w: Int, val h: Int) {
        val channels: Array<FloatArray>
        val gx = FloatArray(w * h)
        val gy = FloatArray(w * h)
        val mag = FloatArray(w * h)
        val edge = BooleanArray(w * h)

        /** Edge pixels strong enough to count as something on a page's margin (writing, a pattern). */
        val clear = BooleanArray(w * h)

        /** The edge pixels, grouped by their direction in whole degrees: those of degree d are byAngle[start[d] until start[d + 1]]. */
        val byAngle: IntArray
        val start = IntArray(181)
        val edgeCount: Int

        init {
            val n = w * h
            val r = FloatArray(n)
            val g = FloatArray(n)
            val b = FloatArray(n)
            for (i in 0 until n) {
                val c = argb[i]
                r[i] = (c shr 16 and 0xFF).toFloat()
                g[i] = (c shr 8 and 0xFF).toFloat()
                b[i] = (c and 0xFF).toFloat()
            }
            channels = arrayOf(blur(r), blur(g), blur(b))

            // Sobel per colour; the colour that changes most decides the edge (so red on grey counts, not just light on dark).
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val i = y * w + x
                    var best = 0f
                    var bx = 0f
                    var by = 0f
                    for (c in channels) {
                        val sx = (c[i - w + 1] + 2 * c[i + 1] + c[i + w + 1] - c[i - w - 1] - 2 * c[i - 1] - c[i + w - 1]) / 8f
                        val sy = (c[i + w - 1] + 2 * c[i + w] + c[i + w + 1] - c[i - w - 1] - 2 * c[i - w] - c[i - w + 1]) / 8f
                        val m = sx * sx + sy * sy
                        if (m > best) {
                            best = m
                            bx = sx
                            by = sy
                        }
                    }
                    gx[i] = bx
                    gy[i] = by
                    mag[i] = sqrt(best)
                }
            }

            // Keep only the strongest point across each edge, so every edge is one pixel thin.
            val strongest = strongest(mag)
            val threshold = max(MIN_EDGE, RELATIVE_EDGE * strongest)
            val clearThreshold = max(CLUTTER_EDGE, RELATIVE_CLUTTER * strongest)
            val angle = ShortArray(n)
            var count = 0
            val list = IntArray(n)
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val i = y * w + x
                    val m = mag[i]
                    if (m < threshold) continue
                    val ax = abs(gx[i])
                    val ay = abs(gy[i])
                    val step = when {
                        ay <= ax * 0.4142f -> 1
                        ax <= ay * 0.4142f -> w
                        gx[i] * gy[i] > 0 -> w + 1
                        else -> w - 1
                    }
                    if (m > mag[i - step] && m >= mag[i + step]) {
                        edge[i] = true
                        clear[i] = m >= clearThreshold
                        list[count++] = i
                        var phi = atan2(gy[i], gx[i]) * (180 / PI.toFloat())
                        if (phi < 0) phi += 180f
                        angle[i] = (phi.roundToInt() % 180).toShort()
                    }
                }
            }
            edgeCount = count
            for (k in 0 until count) start[angle[list[k]] + 1]++
            for (d in 0 until 180) start[d + 1] += start[d]
            val fill = start.copyOf()
            byAngle = IntArray(count)
            for (k in 0 until count) {
                val i = list[k]
                byAngle[fill[angle[i].toInt()]++] = i
            }
        }

        /** Gaussian-like smoothing (1 4 6 4 1) across, then down; the photo's edges are repeated outwards. */
        private fun blur(src: FloatArray): FloatArray {
            val tmp = FloatArray(w * h)
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    if (x in 2 until w - 2) {
                        val i = row + x
                        tmp[i] = (src[i - 2] + 4 * src[i - 1] + 6 * src[i] + 4 * src[i + 1] + src[i + 2]) * (1f / 16)
                    } else {
                        tmp[row + x] = (src[row + max(x - 2, 0)] + 4 * src[row + max(x - 1, 0)] + 6 * src[row + x] +
                            4 * src[row + min(x + 1, w - 1)] + src[row + min(x + 2, w - 1)]) * (1f / 16)
                    }
                }
            }
            val out = FloatArray(w * h)
            for (y in 0 until h) {
                val a = max(y - 2, 0) * w
                val b = max(y - 1, 0) * w
                val c = y * w
                val d = min(y + 1, h - 1) * w
                val e = min(y + 2, h - 1) * w
                for (x in 0 until w) out[c + x] = (tmp[a + x] + 4 * tmp[b + x] + 6 * tmp[c + x] + 4 * tmp[d + x] + tmp[e + x]) * (1f / 16)
            }
            return out
        }

        /** The edge strength only one pixel in a hundred beats. */
        private fun strongest(values: FloatArray): Float {
            val bins = IntArray(256)
            var counted = 0
            for (v in values) {
                if (v <= 0f) continue
                bins[min((v * 2).toInt(), 255)]++
                counted++
            }
            var above = 0
            for (bin in 255 downTo 0) {
                above += bins[bin]
                if (above * 100 >= counted) return bin / 2f
            }
            return 0f
        }

        /** The smoothed colour at (x, y), held inside the photo, as 0xRRGGBB. */
        fun colour(x: Float, y: Float): Int {
            val i = y.toInt().coerceIn(0, h - 1) * w + x.toInt().coerceIn(0, w - 1)
            fun c(ch: Int) = channels[ch][i].roundToInt().coerceIn(0, 255)
            return (c(0) shl 16) or (c(1) shl 8) or c(2)
        }

        /** True when the pixel at (x, y) is a clear edge pixel, whichever way it runs. */
        fun isClearEdge(x: Float, y: Float): Boolean {
            if (x < 0f || y < 0f) return false
            val ix = x.toInt()
            val iy = y.toInt()
            return ix < w && iy < h && clear[iy * w + ix]
        }

        /** True when the pixel at (x, y) is an edge running along a line whose normal is (nx, ny). */
        fun supports(x: Float, y: Float, nx: Float, ny: Float): Boolean {
            if (x < 0f || y < 0f) return false
            val ix = x.toInt()
            val iy = y.toInt()
            if (ix >= w || iy >= h) return false
            val i = iy * w + ix
            return edge[i] && abs(gx[i] * nx + gy[i] * ny) >= SUPPORT_COS * mag[i]
        }
    }

    /**
     * A straight line: the points p with nx * p.x + ny * p.y = c, (nx, ny) of length one. Points along it are
     * (nx * c - ny * t, ny * c + nx * t). [border] marks one of the photo's own four borders.
     */
    private class Line(val nx: Float, val ny: Float, val c: Float, val votes: Int, val border: Boolean = false) {
        /** The normal's direction in degrees, 0 up to 180. */
        val angle: Double = (atan2(ny.toDouble(), nx.toDouble()) * 180 / PI).let { if (it < 0) it + 180 else it }

        // One sample a pixel apart along the part inside the photo, from tMin on.
        var tMin = 0f
        var samples = 0

        /** Running count of samples on an edge, for quick sums over any stretch. */
        var support = IntArray(1)

        /** Running sums of the colour difference across the line, red, green and blue. */
        var step = Array(3) { FloatArray(1) }

        /**
         * The colour [STEP_OFFSET] pixels to the normal's side ([0]) and the other side ([1]) of each sample, and
         * [FAR_OFFSET] pixels out ([2] and [3]).
         */
        var beside = Array(4) { IntArray(0) }

        /** How far in, on each side, the nearest clear edge pixel is from each sample; [NONE] if further than [INNER_MAX]. */
        var nearest = Array(2) { ByteArray(0) }

        fun t(x: Float, y: Float): Float = -ny * x + nx * y

        fun measure(image: Edges) {
            if (border) return
            // The stretch of the line inside the photo: [0, w] by [0, h].
            var lo = -1e9f
            var hi = 1e9f
            fun clip(base: Float, dir: Float, limit: Float) {
                if (abs(dir) < 1e-6f) {
                    if (base < 0f || base > limit) { lo = 1f; hi = 0f }
                    return
                }
                val a = (0f - base) / dir
                val b = (limit - base) / dir
                lo = max(lo, min(a, b))
                hi = min(hi, max(a, b))
            }
            clip(nx * c, -ny, image.w.toFloat())
            clip(ny * c, nx, image.h.toFloat())
            if (hi <= lo) { samples = 0; return }
            tMin = lo
            samples = floor(hi - lo).toInt()
            support = IntArray(samples + 1)
            step = Array(3) { FloatArray(samples + 1) }
            beside = Array(4) { IntArray(samples) }
            nearest = Array(2) { ByteArray(samples) }
            for (s in 0 until samples) {
                val t = tMin + s + 0.5f
                val x = nx * c - ny * t
                val y = ny * c + nx * t
                var hit = false
                var o = -SUPPORT_REACH
                while (o <= SUPPORT_REACH && !hit) {
                    hit = image.supports(x + o * nx, y + o * ny, nx, ny)
                    o += 0.75f
                }
                support[s + 1] = support[s] + if (hit) 1 else 0
                val plus = image.colour(x + STEP_OFFSET * nx, y + STEP_OFFSET * ny)
                val minus = image.colour(x - STEP_OFFSET * nx, y - STEP_OFFSET * ny)
                beside[0][s] = plus
                beside[1][s] = minus
                beside[2][s] = image.colour(x + FAR_OFFSET * nx, y + FAR_OFFSET * ny)
                beside[3][s] = image.colour(x - FAR_OFFSET * nx, y - FAR_OFFSET * ny)
                for (ch in 0 until 3) {
                    val shift = 16 - 8 * ch
                    step[ch][s + 1] = step[ch][s] + ((plus shr shift and 0xFF) - (minus shr shift and 0xFF))
                }
                for (way in 0 until 2) {
                    val sign = if (way == 0) 1f else -1f
                    var found = NONE
                    var d = INNER_FROM
                    while (d <= INNER_MAX) {
                        if (image.isClearEdge(x + sign * d * nx, y + sign * d * ny)) {
                            found = d.toByte()
                            break
                        }
                        d++
                    }
                    nearest[way][s] = found
                }
            }
        }

        /** The samples between [a] and [b], less the ends: first and last, or null if too few. */
        fun stretch(a: Point, b: Point): IntRange? {
            var ta = t(a.x, a.y)
            var tb = t(b.x, b.y)
            if (ta > tb) ta = tb.also { tb = ta }
            val first = max(0, ceil(ta + CORNER_SHAVE - tMin - 0.5f).toInt())
            val last = min(samples - 1, floor(tb - CORNER_SHAVE - tMin - 0.5f).toInt())
            return if (last - first + 1 < 4) null else first..last
        }

        companion object {
            const val NONE: Byte = -1
        }
    }

    private class Point(val x: Float, val y: Float)

    /** A possible page: its four lines (top, right, bottom, left), corners in the same order, and its score. */
    private class Candidate(val lines: Array<Line>, val corners: Array<Point>, val score: Float, val quad: Quad)

    /** The lines most edge pixels agree on, fitted to their pixels, with near-repeats left out. */
    private fun findLines(image: Edges): List<Line> {
        val w = image.w
        val h = image.h
        val diag = ceil(hypot(w.toDouble(), h.toDouble())).toInt() + 2
        val rhos = 2 * diag + 1
        val votes = IntArray(180 * rhos)
        for (d in 0 until 180) {
            for (e in image.start[d] until image.start[d + 1]) {
                val i = image.byAngle[e]
                val x = i % w + 0.5f
                val y = i / w + 0.5f
                for (dk in -VOTE_SPREAD..VOTE_SPREAD) {
                    val k = (d + dk + 180) % 180
                    val r = (x * COS[k] + y * SIN[k]).roundToInt() + diag
                    votes[k * rhos + r]++
                }
            }
        }
        // Votes summed over three neighbouring distances, since a slightly slanted line spreads over a few.
        val score = IntArray(180 * rhos)
        for (k in 0 until 180) {
            val row = k * rhos
            for (r in 1 until rhos - 1) score[row + r] = votes[row + r - 1] + votes[row + r] + votes[row + r + 1]
        }
        val minVotes = max(12, (MIN_VOTES * min(w, h)).roundToInt())
        val peaks = ArrayList<Long>()
        for (k in 0 until 180) {
            for (r in 1 until rhos - 1) {
                val s = score[k * rhos + r]
                if (s < minVotes) continue
                var top = true
                loop@ for (dk in -2..2) {
                    for (dr in -4..4) {
                        if (dk == 0 && dr == 0) continue
                        var kk = k + dk
                        var rr = r + dr
                        // The angle wraps round: 180 degrees is 0 degrees with the distance turned round.
                        if (kk < 0) { kk += 180; rr = 2 * diag - rr } else if (kk >= 180) { kk -= 180; rr = 2 * diag - rr }
                        if (rr < 0 || rr >= rhos) continue
                        val other = score[kk * rhos + rr]
                        if (other > s || (other == s && kk * rhos + rr < k * rhos + r)) {
                            top = false
                            break@loop
                        }
                    }
                }
                if (top) peaks += (s.toLong() shl 32) or (k * rhos + r).toLong()
            }
        }
        peaks.sortDescending()

        val lines = ArrayList<Line>()
        for (peak in peaks.take(MAX_PEAKS)) {
            val cell = (peak and 0xFFFFFFFFL).toInt()
            val k = cell / rhos
            val rho = (cell % rhos - diag).toFloat()
            val line = fit(image, k, rho, minVotes) ?: continue
            if (lines.none { same(it, line, w, h) }) lines += line
        }
        lines.forEach { it.measure(image) }
        return lines
    }

    /** The line through the edge pixels near the line at [degrees] and [rho] that run its way, fitted by least squares. */
    private fun fit(image: Edges, degrees: Int, rho: Float, minVotes: Int): Line? {
        var nx = COS[degrees]
        var ny = SIN[degrees]
        var c = rho
        var count = 0
        for (reach in floatArrayOf(2f, 1.5f)) {
            count = 0
            var sx = 0.0
            var sy = 0.0
            var sxx = 0.0
            var sxy = 0.0
            var syy = 0.0
            for (dk in -FIT_ANGLE..FIT_ANGLE) {
                val d = (degrees + dk + 180) % 180
                for (e in image.start[d] until image.start[d + 1]) {
                    val i = image.byAngle[e]
                    val x = i % image.w + 0.5f
                    val y = i / image.w + 0.5f
                    if (abs(x * nx + y * ny - c) > reach) continue
                    if (abs(image.gx[i] * nx + image.gy[i] * ny) < FIT_COS * image.mag[i]) continue
                    count++
                    sx += x
                    sy += y
                    sxx += x * x
                    sxy += x * y
                    syy += y * y
                }
            }
            if (count < max(8, minVotes / 2)) return null
            val mx = sx / count
            val my = sy / count
            val cxx = sxx / count - mx * mx
            val cxy = sxy / count - mx * my
            val cyy = syy / count - my * my
            // The direction the points spread most along is the line's; the normal is square to it.
            val a = 0.5 * atan2(2 * cxy, cxx - cyy)
            var fx = (-sin(a)).toFloat()
            var fy = cos(a).toFloat()
            if (fx * nx + fy * ny < 0) { fx = -fx; fy = -fy }
            nx = fx
            ny = fy
            c = (nx * mx + ny * my).toFloat()
        }
        // One way of writing each line: normal pointing down, or right when level.
        if (ny < 0 || (ny == 0f && nx < 0)) { nx = -nx; ny = -ny; c = -c }
        return Line(nx, ny, c, count)
    }

    /** True when [a] and [b] are practically the same line in a [w] by [h] photo. */
    private fun same(a: Line, b: Line, w: Int, h: Int): Boolean {
        if (abs(a.nx * b.nx + a.ny * b.ny) < cos(2 * PI / 180)) return false
        // Where b passes closest to the photo's centre, how far is that from a?
        val cx = w / 2f
        val cy = h / 2f
        val d = b.nx * cx + b.ny * cy - b.c
        val px = cx - d * b.nx
        val py = cy - d * b.ny
        return abs(a.nx * px + a.ny * py - a.c) < 3f
    }

    private fun cross(a: Line, b: Line): Point? {
        val det = a.nx * b.ny - a.ny * b.nx
        if (abs(det) < 1e-4f) return null
        return Point((a.c * b.ny - a.ny * b.c) / det, (a.nx * b.c - a.c * b.nx) / det)
    }

    /** Every possible page that passes the quick checks, best first. */
    private fun candidates(image: Edges, found: List<Line>): List<Candidate> {
        val w = image.w.toFloat()
        val h = image.h.toFloat()
        val level = found.filter { it.angle in 35.0..145.0 }.sortedByDescending { it.votes }.take(LINES_PER_DIRECTION) +
            listOf(Line(0f, 1f, 0f, 0, border = true), Line(0f, 1f, h, 0, border = true))
        val upright = found.filter { it.angle <= 55.0 || it.angle >= 125.0 }.sortedByDescending { it.votes }.take(LINES_PER_DIRECTION) +
            listOf(Line(1f, 0f, 0f, 0, border = true), Line(1f, 0f, w, 0, border = true))
        // Where each line crosses the middle of the photo, to tell top from bottom and left from right.
        val levelY = level.map { (it.c - it.nx * w / 2) / it.ny }
        val uprightX = upright.map { (it.c - it.ny * h / 2) / it.nx }

        val out = ArrayList<Candidate>()
        for (i in level.indices) for (j in level.indices) {
            if (levelY[i] >= levelY[j]) continue
            val top = level[i]
            val bottom = level[j]
            for (k in upright.indices) for (l in upright.indices) {
                if (uprightX[k] >= uprightX[l]) continue
                val left = upright[k]
                val right = upright[l]
                if (left === top || left === bottom || right === top || right === bottom) continue
                quick(image, arrayOf(top, right, bottom, left))?.let { out += it }
            }
        }
        out.sortByDescending { it.score }
        return out
    }

    /** The quick checks: shape, size, and how much of each real side follows an edge. Null if it fails any. */
    private fun quick(image: Edges, lines: Array<Line>): Candidate? {
        val (top, right, bottom, left) = lines
        val w = image.w.toFloat()
        val h = image.h.toFloat()
        val tl = cross(top, left) ?: return null
        val tr = cross(top, right) ?: return null
        val br = cross(bottom, right) ?: return null
        val bl = cross(bottom, left) ?: return null
        val corners = arrayOf(tl, tr, br, bl)
        val slackX = CORNER_SLACK * w
        val slackY = CORNER_SLACK * h
        if (corners.any { it.x < -slackX || it.x > w + slackX || it.y < -slackY || it.y > h + slackY }) return null

        // Clockwise on screen (y grows downwards), big enough, and no corner too sharp or too blunt.
        var twice = 0f
        for (n in 0 until 4) {
            val a = corners[n]
            val b = corners[(n + 1) % 4]
            twice += a.x * b.y - b.x * a.y
        }
        val area = twice / 2 / (w * h)
        if (area < MIN_AREA) return null
        for (n in 0 until 4) {
            val p = corners[n]
            val a = corners[(n + 3) % 4]
            val b = corners[(n + 1) % 4]
            val ax = a.x - p.x
            val ay = a.y - p.y
            val bx = b.x - p.x
            val by = b.y - p.y
            val lengths = hypot(ax, ay) * hypot(bx, by)
            if (lengths <= 0f) return null
            if (ax * by - ay * bx >= 0f) return null // turns the wrong way: the shape folds over itself
            if (abs((ax * bx + ay * by) / lengths) > CORNER_COS) return null
        }

        var real = 0
        var borders = 0
        var covered = 0f
        var length = 0
        for (n in 0 until 4) {
            val line = lines[n]
            if (line.border) {
                borders++
                continue
            }
            val stretch = line.stretch(corners[n], corners[(n + 1) % 4]) ?: return null
            val count = stretch.last - stretch.first + 1
            val coverage = (line.support[stretch.last + 1] - line.support[stretch.first]).toFloat() / count
            if (coverage < MIN_SIDE_COVERAGE) return null
            var sum = 0f
            for (ch in 0 until 3) {
                val d = (line.step[ch][stretch.last + 1] - line.step[ch][stretch.first]) / count
                sum += d * d
            }
            if (sqrt(sum) < MIN_STEP) return null
            real++
            covered += coverage * count
            length += count
        }
        if (real < 2) return null
        val coverage = covered / length
        if (coverage < MIN_COVERAGE) return null

        // Named by where they sit, so a page turned on its point still gets its top-left corner top left.
        val quad = Quad.fromPoints(corners.map { Pt(it.x / w, it.y / h).clamped() })
        if (quad == Quad.Full || !quad.isConvex()) return null
        var penalty = 1f
        repeat(borders) { penalty *= BORDER_PENALTY }
        return Candidate(lines, corners, coverage * coverage * sqrt(sqrt(area)) * penalty, quad)
    }

    /** The close look: real colour change across every real side, and a clear strip inside each. */
    private fun holdsUp(image: Edges, candidate: Candidate): Boolean {
        val corners = candidate.corners
        val cx = corners.sumOf { it.x.toDouble() }.toFloat() / 4
        val cy = corners.sumOf { it.y.toDouble() }.toFloat() / 4
        for (n in 0 until 4) {
            val line = candidate.lines[n]
            if (line.border) continue
            val stretch = line.stretch(corners[n], corners[(n + 1) % 4]) ?: return false
            val inside = if (line.nx * cx + line.ny * cy > line.c) 0 else 1
            val outside = 1 - inside

            if (medianStep(line.beside[inside], line.beside[outside], stretch) < MIN_MEDIAN_STEP) return false
            if (medianStep(line.beside[inside + 2], line.beside[outside + 2], stretch) < MIN_MEDIAN_STEP) return false

            // The page's size across this side: how far the furthest corner is from it.
            val across = corners.maxOf { abs(line.nx * it.x + line.ny * it.y - line.c) }
            val reach = (INNER_SHARE * across).roundToInt().coerceIn(INNER_FROM + 2, INNER_MAX)
            var busy = 0
            for (s in stretch) {
                val d = line.nearest[inside][s]
                if (d != Line.NONE && d <= reach) busy++
            }
            if (busy > MAX_INNER_CLUTTER * (stretch.last - stretch.first + 1)) return false
        }
        return true
    }

    /** How far apart the usual (median) colours of [a] and [b] are over [stretch], out of 255 per colour. */
    private fun medianStep(a: IntArray, b: IntArray, stretch: IntRange): Float {
        var sum = 0f
        for (shift in intArrayOf(16, 8, 0)) {
            val d = (median(a, stretch, shift) - median(b, stretch, shift)).toFloat()
            sum += d * d
        }
        return sqrt(sum)
    }

    private fun median(colours: IntArray, stretch: IntRange, shift: Int): Int {
        val counts = IntArray(256)
        for (s in stretch) counts[colours[s] shr shift and 0xFF]++
        val half = (stretch.last - stretch.first + 1) / 2
        var seen = 0
        for (v in 0 until 256) {
            seen += counts[v]
            if (seen > half) return v
        }
        return 255
    }
}
