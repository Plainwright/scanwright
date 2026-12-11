package app.plainwright.scan.model

/**
 * A first guess at where the page is in a camera photo, so the corners start on the page instead of at a
 * fixed inset. It works when the page is clearly lighter than what it lies on, like white paper on a desk:
 *
 * 1. The photo is split into light and dark at the level that separates the two best (Otsu's method).
 * 2. Dark areas that reach the photo's edge are the table; dark areas enclosed by light ones (the writing on
 *    the page) count as page.
 * 3. The largest remaining patch is the page, and its four outermost points become the corners.
 *
 * When nothing clearly page-shaped stands out, it gives up and returns null, and the corners start where
 * they always did. It is a guess, not full edge detection: people can still drag every corner.
 *
 * Works on brightness values (0 to 255, one per pixel, row by row), so it can be tested without a phone.
 */
object PageFinder {
    /** The search works on a small grey copy of the photo, this to twice this on its longest side: plenty for corners. */
    const val WORK_SIDE = 256

    /** How much brighter, on average, the light part must be than the dark part (out of 255). */
    private const val MIN_CONTRAST = 40

    /** The page must cover at least this much of the photo... */
    private const val MIN_AREA = 0.12

    /** ...and less than this, or it is more likely the whole photo is page (or table). */
    private const val MAX_AREA = 0.97

    /**
     * A page fills the four-cornered shape between its outermost points almost exactly. A ragged patch fills
     * less of it, and a round one (a lamp's glare) spills well past it.
     */
    private const val MIN_FILL = 0.85
    private const val MAX_FILL = 1.12

    fun find(luma: IntArray, width: Int, height: Int): Quad? {
        if (width < 8 || height < 8) return null
        val n = width * height
        require(luma.size >= n) { "Need one brightness value per pixel" }
        val smooth = blur(luma, width, height)
        val level = splitLevel(smooth, n) ?: return null

        // Dark pixels joined to the photo's edge are background; everything else may be page.
        val background = BooleanArray(n)
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        fun pushIfDark(i: Int) {
            if (!background[i] && smooth[i] <= level) {
                background[i] = true
                queue[tail++] = i
            }
        }
        for (x in 0 until width) {
            pushIfDark(x)
            pushIfDark((height - 1) * width + x)
        }
        for (y in 0 until height) {
            pushIfDark(y * width)
            pushIfDark(y * width + width - 1)
        }
        while (head < tail) {
            val i = queue[head++]
            val x = i % width
            if (x > 0) pushIfDark(i - 1)
            if (x < width - 1) pushIfDark(i + 1)
            if (i >= width) pushIfDark(i - width)
            if (i < n - width) pushIfDark(i + width)
        }

        // The largest patch of the rest, and its outermost points.
        val seen = background.copyOf()
        var best: Patch? = null
        for (start in 0 until n) {
            if (seen[start]) continue
            val patch = Patch()
            head = 0
            tail = 0
            seen[start] = true
            queue[tail++] = start
            while (head < tail) {
                val i = queue[head++]
                val x = i % width
                patch.add(x, i / width)
                fun visit(j: Int) {
                    if (!seen[j]) {
                        seen[j] = true
                        queue[tail++] = j
                    }
                }
                if (x > 0) visit(i - 1)
                if (x < width - 1) visit(i + 1)
                if (i >= width) visit(i - width)
                if (i < n - width) visit(i + width)
            }
            if (best == null || patch.size > best.size) best = patch
        }
        val page = best ?: return null
        val share = page.size.toDouble() / n
        if (share < MIN_AREA || share >= MAX_AREA) return null

        val w = width.toFloat()
        val h = height.toFloat()
        // Each corner on the outer edge of its pixel, so a page reaching the photo's edge reaches it here too.
        val quad = Quad(
            Pt(page.tlX / w, page.tlY / h),
            Pt((page.trX + 1) / w, page.trY / h),
            Pt((page.brX + 1) / w, (page.brY + 1) / h),
            Pt(page.blX / w, (page.blY + 1) / h),
        ).clamped()
        if (!quad.isConvex()) return null
        val quadArea = area(quad) * n
        if (quadArea <= 0) return null
        val fill = page.size / quadArea
        return if (fill in MIN_FILL..MAX_FILL) quad else null
    }

    /** The brightness that best splits the photo into light and dark, or null if the two aren't far enough apart. */
    internal fun splitLevel(luma: IntArray, count: Int): Int? {
        val histogram = IntArray(256)
        var sum = 0L
        for (i in 0 until count) {
            histogram[luma[i]]++
            sum += luma[i]
        }
        var darkCount = 0L
        var darkSum = 0L
        var bestLevel = -1
        var bestScore = -1.0
        for (t in 0 until 255) {
            darkCount += histogram[t]
            darkSum += t.toLong() * histogram[t]
            val lightCount = count - darkCount
            if (darkCount == 0L || lightCount == 0L) continue
            val darkMean = darkSum.toDouble() / darkCount
            val lightMean = (sum - darkSum).toDouble() / lightCount
            val diff = lightMean - darkMean
            val score = darkCount.toDouble() * lightCount * diff * diff
            if (score > bestScore) {
                bestScore = score
                bestLevel = t
            }
        }
        if (bestLevel < 0) return null
        var dc = 0L
        var ds = 0L
        for (t in 0..bestLevel) {
            dc += histogram[t]
            ds += t.toLong() * histogram[t]
        }
        val contrast = (sum - ds).toDouble() / (count - dc) - ds.toDouble() / dc
        return if (contrast >= MIN_CONTRAST) bestLevel else null
    }

    /** Each pixel averaged with its eight neighbours, so specks and fine print don't break the page into bits. */
    private fun blur(luma: IntArray, width: Int, height: Int): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var total = 0
                var count = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= height) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= width) continue
                        total += luma[yy * width + xx].coerceIn(0, 255)
                        count++
                    }
                }
                out[y * width + x] = total / count
            }
        }
        return out
    }

    /** The area of [quad] as a share of the whole photo (shoelace formula). */
    private fun area(quad: Quad): Double {
        val c = quad.corners
        var twice = 0.0
        for (i in 0 until 4) {
            val a = c[i]
            val b = c[(i + 1) % 4]
            twice += a.x.toDouble() * b.y - b.x.toDouble() * a.y
        }
        return kotlin.math.abs(twice) / 2
    }

    /** One connected patch: how many pixels, and the pixels furthest towards each corner of the photo. */
    private class Patch {
        var size = 0
        var tlX = 0; var tlY = 0; private var tl = Int.MAX_VALUE // smallest x + y
        var brX = 0; var brY = 0; private var br = Int.MIN_VALUE // largest x + y
        var trX = 0; var trY = 0; private var tr = Int.MIN_VALUE // largest x - y
        var blX = 0; var blY = 0; private var bl = Int.MIN_VALUE // largest y - x

        fun add(x: Int, y: Int) {
            size++
            if (x + y < tl) { tl = x + y; tlX = x; tlY = y }
            if (x + y > br) { br = x + y; brX = x; brY = y }
            if (x - y > tr) { tr = x - y; trX = x; trY = y }
            if (y - x > bl) { bl = y - x; blX = x; blY = y }
        }
    }
}
