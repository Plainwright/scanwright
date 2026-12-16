package app.plainwright.scan.model

import java.util.Random
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Made-up photos of pages for the page-finding tests: a table (plain, wood grain or speckled), a page seen at an
 * angle with lines of "writing" on it, light that is brighter on one side, shadows and camera noise. Page edges
 * are smoothed the way a camera blurs them, so the corners can be checked to within a pixel or two.
 *
 * Colours are 0xRRGGBB. Points are in pixels, (0, 0) the top-left corner of the photo.
 */
class SyntheticPhoto(val width: Int, val height: Int) {
    private val r = FloatArray(width * height)
    private val g = FloatArray(width * height)
    private val b = FloatArray(width * height)

    /** The whole photo one colour. */
    fun fill(colour: Int): SyntheticPhoto = apply {
        for (i in r.indices) set(i, colour, 1f)
    }

    /** Wood grain: wavy stripes of [light] and [dark] running across the photo. */
    fun wood(light: Int, dark: Int, seed: Long = 1): SyntheticPhoto = apply {
        val random = Random(seed)
        val phase = random.nextFloat() * 6f
        for (y in 0 until height) for (x in 0 until width) {
            val wave = sin(y * 0.35f + sin(x * 0.03f + phase) * 2.5f + sin(x * 0.011f) * 4f)
            val t = (wave * 0.5f + 0.5f)
            set(y * width + x, mix(dark, light, t), 1f)
        }
    }

    /** Fine speckles of [other] over what is there, like a stone worktop or carpet. */
    fun speckle(other: Int, share: Float, seed: Long = 2): SyntheticPhoto = apply {
        val random = Random(seed)
        for (i in r.indices) if (random.nextFloat() < share) set(i, other, 0.7f)
    }

    /**
     * A page with corners [corners] (top-left, top-right, bottom-right, bottom-left; any may lie outside the photo)
     * in [colour], with [lines] rows of [ink] "writing" inside its margins.
     */
    fun page(corners: List<Pair<Float, Float>>, colour: Int = 0xF2F0EA, lines: Int = 0, ink: Int = 0x202020, seed: Long = 3): SyntheticPhoto = apply {
        val toPage = Homography.squareTo(corners).inverse()
        val random = Random(seed)
        // Words: for each row, a few runs of ink between 0.1 and 0.9 across the page.
        val words = List(lines) {
            val row = ArrayList<Pair<Float, Float>>()
            var u = 0.1f
            while (u < 0.85f) {
                val len = 0.04f + random.nextFloat() * 0.12f
                row += u to minOf(u + len, 0.9f)
                u += len + 0.02f + random.nextFloat() * 0.02f
            }
            row
        }
        paint { x, y ->
            val inside = coverage(x, y, corners)
            if (inside <= 0f) return@paint null
            val (u, v) = toPage.map(x, y)
            var c = colour
            if (lines > 0 && v in 0.1f..0.9f) {
                val pitch = 0.8f / lines
                val row = ((v - 0.1f) / pitch).toInt().coerceIn(0, lines - 1)
                val within = (v - 0.1f) / pitch - row
                if (within in 0.25f..0.6f && words[row].any { u in it.first..it.second }) c = ink
            }
            c to inside
        }
    }

    /** A filled shape with [corners] (a printed photo, a sticky note, a finger) in [colour]. */
    fun patch(corners: List<Pair<Float, Float>>, colour: Int): SyntheticPhoto = apply {
        paint { x, y -> coverage(x, y, corners).takeIf { it > 0f }?.let { colour to it } }
    }

    /** A straight line [thickness] pixels wide from [from] to [to], like a printed rule or the edge of a box. */
    fun line(from: Pair<Float, Float>, to: Pair<Float, Float>, thickness: Float, colour: Int): SyntheticPhoto = apply {
        val (ax, ay) = from
        val (bx, by) = to
        val len = sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay))
        paint { x, y ->
            val t = (((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / (len * len)).coerceIn(0f, 1f)
            val px = ax + t * (bx - ax)
            val py = ay + t * (by - ay)
            val d = sqrt((x - px) * (x - px) + (y - py) * (y - py))
            val alpha = (thickness / 2 + 0.5f - d).coerceIn(0f, 1f)
            if (alpha > 0f) colour to alpha else null
        }
    }

    /** Light falling off from [brightest] (a share of full light at the left) to [darkest] at the right, with a darker bottom. */
    fun light(brightest: Float = 1.1f, darkest: Float = 0.7f): SyntheticPhoto = apply {
        for (y in 0 until height) for (x in 0 until width) {
            val f = (brightest + (darkest - brightest) * x / width) * (1f - 0.15f * y / height)
            scale(y * width + x, f)
        }
    }

    /** A soft shadow darkening everything within [reach] pixels of the line from [from] to [to], on its right. */
    fun shadow(from: Pair<Float, Float>, to: Pair<Float, Float>, reach: Float, depth: Float = 0.5f): SyntheticPhoto = apply {
        val (ax, ay) = from
        val (bx, by) = to
        val len = sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay))
        for (y in 0 until height) for (x in 0 until width) {
            // Signed distance to the line; positive on the right-hand side going from `from` to `to`.
            val d = ((x - ax) * (by - ay) - (y - ay) * (bx - ax)) / len
            if (d < 0 || d > reach) continue
            scale(y * width + x, 1f - depth * (1f - d / reach))
        }
    }

    /** Blur as a camera lens does, a little: [passes] times a 3 by 3 average. */
    fun soften(passes: Int = 1): SyntheticPhoto = apply {
        repeat(passes) {
            for (ch in arrayOf(r, g, b)) {
                val copy = ch.copyOf()
                for (y in 0 until height) for (x in 0 until width) {
                    var sum = 0f
                    var n = 0
                    for (dy in -1..1) for (dx in -1..1) {
                        val xx = x + dx
                        val yy = y + dy
                        if (xx in 0 until width && yy in 0 until height) {
                            sum += copy[yy * width + xx]
                            n++
                        }
                    }
                    ch[y * width + x] = sum / n
                }
            }
        }
    }

    /** Camera noise of strength [sigma] (out of 255). */
    fun noise(sigma: Float, seed: Long = 4): SyntheticPhoto = apply {
        val random = Random(seed)
        for (i in r.indices) {
            r[i] += random.nextGaussian().toFloat() * sigma
            g[i] += random.nextGaussian().toFloat() * sigma
            b[i] += random.nextGaussian().toFloat() * sigma
        }
    }

    fun pixels(): IntArray = IntArray(width * height) { i ->
        fun c(v: Float) = v.toInt().coerceIn(0, 255)
        (0xFF shl 24) or (c(r[i]) shl 16) or (c(g[i]) shl 8) or c(b[i])
    }

    private fun paint(colourAt: (Float, Float) -> Pair<Int, Float>?) {
        for (y in 0 until height) for (x in 0 until width) {
            val hit = colourAt(x + 0.5f, y + 0.5f) ?: continue
            set(y * width + x, hit.first, hit.second)
        }
    }

    private fun set(i: Int, colour: Int, alpha: Float) {
        r[i] += (((colour shr 16) and 0xFF) - r[i]) * alpha
        g[i] += (((colour shr 8) and 0xFF) - g[i]) * alpha
        b[i] += ((colour and 0xFF) - b[i]) * alpha
    }

    private fun scale(i: Int, f: Float) {
        r[i] *= f
        g[i] *= f
        b[i] *= f
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = ((a shr shift and 0xFF) * (1 - t) + (b shr shift and 0xFF) * t).toInt()
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    companion object {
        /** How much of the pixel centred on (x, y) lies inside [poly]: 4 by 4 samples, so edges are smooth. */
        fun coverage(x: Float, y: Float, poly: List<Pair<Float, Float>>): Float {
            var hits = 0
            for (sy in 0 until 4) for (sx in 0 until 4) {
                if (inside(x - 0.5f + (sx + 0.5f) / 4, y - 0.5f + (sy + 0.5f) / 4, poly)) hits++
            }
            return hits / 16f
        }

        fun inside(x: Float, y: Float, poly: List<Pair<Float, Float>>): Boolean {
            var hit = false
            var j = poly.lastIndex
            for (i in poly.indices) {
                val (xi, yi) = poly[i]
                val (xj, yj) = poly[j]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) hit = !hit
                j = i
            }
            return hit
        }
    }
}

/** A perspective map between the unit square and a four-sided shape, for drawing writing onto a tilted page. */
class Homography(private val m: DoubleArray) {
    fun map(x: Float, y: Float): Pair<Float, Float> {
        val w = m[6] * x + m[7] * y + m[8]
        return ((m[0] * x + m[1] * y + m[2]) / w).toFloat() to ((m[3] * x + m[4] * y + m[5]) / w).toFloat()
    }

    fun inverse(): Homography {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        check(abs(det) > 1e-12)
        return Homography(
            doubleArrayOf(
                (e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det,
                (f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det,
                (d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det,
            ),
        )
    }

    companion object {
        /** The map taking (0,0), (1,0), (1,1), (0,1) to [corners] in that order. */
        fun squareTo(corners: List<Pair<Float, Float>>): Homography {
            val (x0, y0) = corners[0].let { it.first.toDouble() to it.second.toDouble() }
            val (x1, y1) = corners[1].let { it.first.toDouble() to it.second.toDouble() }
            val (x2, y2) = corners[2].let { it.first.toDouble() to it.second.toDouble() }
            val (x3, y3) = corners[3].let { it.first.toDouble() to it.second.toDouble() }
            val dx1 = x1 - x2
            val dx2 = x3 - x2
            val dy1 = y1 - y2
            val dy2 = y3 - y2
            val sx = x0 - x1 + x2 - x3
            val sy = y0 - y1 + y2 - y3
            val den = dx1 * dy2 - dx2 * dy1
            val g = (sx * dy2 - dx2 * sy) / den
            val h = (dx1 * sy - sx * dy1) / den
            return Homography(
                doubleArrayOf(
                    x1 - x0 + g * x1, x3 - x0 + h * x3, x0,
                    y1 - y0 + g * y1, y3 - y0 + h * y3, y0,
                    g, h, 1.0,
                ),
            )
        }
    }
}
