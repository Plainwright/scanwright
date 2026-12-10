package app.plainwright.scan.model

/** How a page looks after scanning, in the order the filter row shows them. */
enum class PageFilter { ORIGINAL, ENHANCED, GRAYSCALE, BLACK_AND_WHITE }

/**
 * The filters, working on plain ARGB pixel arrays (as from `Bitmap.getPixels`), so they can be tested without a phone.
 * Every function changes [pixels] in place.
 */
object Filters {
    fun apply(filter: PageFilter, pixels: IntArray, width: Int, height: Int) {
        require(pixels.size >= width * height)
        when (filter) {
            PageFilter.ORIGINAL -> Unit
            PageFilter.ENHANCED -> enhance(pixels, width * height)
            PageFilter.GRAYSCALE -> grayscale(pixels, width * height)
            PageFilter.BLACK_AND_WHITE -> blackAndWhite(pixels, width, height)
        }
    }

    /** Brightness of one pixel, 0 to 255, weighted the way eyes see red, green and blue. */
    fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114 + 500) / 1000
    }

    fun gray(value: Int): Int {
        val v = value.coerceIn(0, 255)
        return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    fun grayscale(pixels: IntArray, count: Int = pixels.size) {
        for (i in 0 until count) pixels[i] = gray(luma(pixels[i]))
    }

    /**
     * Brighter paper and darker ink, colours kept: the darkest [clip] percent of pixels become black, the
     * brightest become white, and everything between is stretched to fill the range. A page photographed
     * under dim or yellow light comes out closer to white paper.
     */
    fun enhance(pixels: IntArray, count: Int = pixels.size, clip: Int = 2) {
        if (count == 0) return
        val histogram = IntArray(256)
        for (i in 0 until count) histogram[luma(pixels[i])]++
        val cut = count.toLong() * clip / 100
        var low = 0
        var seen = 0L
        while (low < 255 && seen + histogram[low] <= cut) seen += histogram[low++]
        var high = 255
        seen = 0L
        while (high > 0 && seen + histogram[high] <= cut) seen += histogram[high--]
        if (high - low < 16) return // a flat picture: stretching would only add noise
        for (i in 0 until count) {
            val p = pixels[i]
            val r = stretch((p shr 16) and 0xFF, low, high)
            val g = stretch((p shr 8) and 0xFF, low, high)
            val b = stretch(p and 0xFF, low, high)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun stretch(v: Int, low: Int, high: Int): Int = ((v - low) * 255 / (high - low)).coerceIn(0, 255)

    const val WHITE = 0xFFFFFFFF.toInt()
    const val BLACK = 0xFF000000.toInt()

    /**
     * Ink turns black and paper turns white. Each pixel is compared with the average brightness around it
     * rather than one fixed level, so a shadow across the page doesn't turn into a black smudge.
     * A pixel is ink when it is more than [darkerBy] percent darker than its neighbourhood.
     */
    fun blackAndWhite(pixels: IntArray, width: Int, height: Int, darkerBy: Int = 12) {
        if (width <= 0 || height <= 0) return
        val radius = maxOf(4, minOf(width, height) / 16)
        // Summed brightness of every rectangle from the top-left corner, one row and column larger than the image.
        val w1 = width + 1
        val sums = LongArray(w1 * (height + 1))
        for (y in 0 until height) {
            var row = 0L
            for (x in 0 until width) {
                row += luma(pixels[y * width + x])
                sums[(y + 1) * w1 + x + 1] = sums[y * w1 + x + 1] + row
            }
        }
        for (y in 0 until height) {
            val y0 = maxOf(0, y - radius)
            val y1 = minOf(height, y + radius + 1)
            for (x in 0 until width) {
                val x0 = maxOf(0, x - radius)
                val x1 = minOf(width, x + radius + 1)
                val area = (x1 - x0).toLong() * (y1 - y0)
                val total = sums[y1 * w1 + x1] - sums[y0 * w1 + x1] - sums[y1 * w1 + x0] + sums[y0 * w1 + x0]
                val i = y * width + x
                // luma < mean * (100 - darkerBy) / 100, without dividing.
                val ink = luma(pixels[i]).toLong() * area * 100 < total * (100 - darkerBy)
                pixels[i] = if (ink) BLACK else WHITE
            }
        }
    }
}
