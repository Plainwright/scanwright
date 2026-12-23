package app.plainwright.scan.model

/** One picture of the live camera as grey pixels, the right way up: what [PageFinder] looks at between photos. */
class CameraFrame(val argb: IntArray, val width: Int, val height: Int) {
    companion object {
        /**
         * Makes one of the camera's brightness bytes: [width] by [height], [rowStride] bytes a row, which must be turned
         * [rotation] degrees clockwise to be upright. A big picture is made smaller by whole steps, to about [side] on its
         * longer side.
         */
        fun of(luma: ByteArray, width: Int, height: Int, rowStride: Int, rotation: Int, side: Int): CameraFrame {
            val step = (maxOf(width, height) / side).coerceAtLeast(1)
            val w = width / step
            val h = height / step
            val turned = rotation % 180 != 0
            val outW = if (turned) h else w
            val outH = if (turned) w else h
            val out = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var sum = 0
                    for (dy in 0 until step) {
                        val row = (y * step + dy) * rowStride + x * step
                        for (dx in 0 until step) sum += luma[row + dx].toInt() and 0xFF
                    }
                    val v = sum / (step * step)
                    val at = when (((rotation % 360) + 360) % 360) {
                        90 -> x * outW + (outW - 1 - y)
                        180 -> (outH - 1 - y) * outW + (outW - 1 - x)
                        270 -> (outH - 1 - x) * outW + y
                        else -> y * outW + x
                    }
                    out[at] = (0xFF shl 24) or (v * 0x010101)
                }
            }
            return CameraFrame(out, outW, outH)
        }
    }
}
