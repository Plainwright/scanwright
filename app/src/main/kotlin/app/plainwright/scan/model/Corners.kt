package app.plainwright.scan.model

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** A point on a page photo, measured as a fraction of its width ([x]) and height ([y]), so 0..1 covers the photo. */
data class Pt(val x: Float, val y: Float) {
    fun clamped(): Pt = Pt(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

/**
 * The four corners of the page inside a photo, in the order top-left, top-right, bottom-right, bottom-left.
 * The crop screen lets people drag each one; saving straightens the page to a rectangle.
 */
data class Quad(val topLeft: Pt, val topRight: Pt, val bottomRight: Pt, val bottomLeft: Pt) {
    val corners: List<Pt> get() = listOf(topLeft, topRight, bottomRight, bottomLeft)

    /** The same quad with corner [index] (0 top-left, clockwise) moved to [to], kept inside the photo. */
    fun moved(index: Int, to: Pt): Quad {
        val list = corners.toMutableList()
        list[index] = to.clamped()
        return Quad(list[0], list[1], list[2], list[3])
    }

    /** Corners put back in top-left, top-right, bottom-right, bottom-left order, e.g. after one was dragged past another. */
    fun ordered(): Quad = fromPoints(corners)

    fun clamped(): Quad = Quad(topLeft.clamped(), topRight.clamped(), bottomRight.clamped(), bottomLeft.clamped())

    /** Where these corners land after the photo itself is turned a quarter turn clockwise. */
    fun rotatedClockwise(): Quad = fromPoints(corners.map { Pt(1f - it.y, it.x) })

    /** True when the corners make a proper four-sided shape that doesn't cross itself. */
    fun isConvex(): Boolean {
        val c = corners
        var sign = 0
        for (i in 0 until 4) {
            val a = c[i]
            val b = c[(i + 1) % 4]
            val d = c[(i + 2) % 4]
            val cross = (b.x - a.x) * (d.y - b.y) - (b.y - a.y) * (d.x - b.x)
            if (cross == 0f) return false
            val s = if (cross > 0) 1 else -1
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    /** The corners in pixels of a [width] by [height] photo, as x0, y0, x1, y1, ... for `Matrix.setPolyToPoly`. */
    fun toPixels(width: Int, height: Int): FloatArray =
        corners.flatMap { listOf(it.x * width, it.y * height) }.toFloatArray()

    companion object {
        /** The whole photo. */
        val Full = Quad(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))

        /** Where the corners start on a new camera photo: a little inside each edge, since a page rarely fills the frame. */
        const val START_INSET = 0.08f

        fun inset(fraction: Float = START_INSET): Quad {
            val f = fraction.coerceIn(0f, 0.45f)
            return Quad(Pt(f, f), Pt(1 - f, f), Pt(1 - f, 1 - f), Pt(f, 1 - f))
        }

        /**
         * Sorts four points into top-left, top-right, bottom-right, bottom-left: clockwise around their centre
         * (y grows downwards), starting from the one nearest the photo's top-left corner.
         */
        fun fromPoints(points: List<Pt>): Quad {
            require(points.size == 4) { "A page has four corners" }
            val cx = points.map { it.x }.average()
            val cy = points.map { it.y }.average()
            val clockwise = points.sortedBy { atan2(it.y - cy, it.x - cx) }
            val start = clockwise.indices.minBy { clockwise[it].x + clockwise[it].y }
            val p = List(4) { clockwise[(start + it) % 4] }
            return Quad(p[0], p[1], p[2], p[3])
        }
    }
}

/** Width and height in pixels. */
data class Size(val width: Int, val height: Int)

/**
 * How big the straightened page should be: as wide as its longer top or bottom edge and as tall as its longer
 * side edge, measured in the [photoWidth] by [photoHeight] photo, then shrunk to fit [maxSide] if needed.
 */
fun straightenedSize(quad: Quad, photoWidth: Int, photoHeight: Int, maxSide: Int = Int.MAX_VALUE): Size {
    fun dist(a: Pt, b: Pt) = hypot(((a.x - b.x) * photoWidth).toDouble(), ((a.y - b.y) * photoHeight).toDouble())
    val w = max(dist(quad.topLeft, quad.topRight), dist(quad.bottomLeft, quad.bottomRight))
    val h = max(dist(quad.topLeft, quad.bottomLeft), dist(quad.topRight, quad.bottomRight))
    val scale = minOf(1.0, maxSide / max(w, h).coerceAtLeast(1.0))
    return Size((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
}

/** The size that fits a [width] by [height] image inside [maxSide] on its longer side, keeping its shape. */
fun fitInside(width: Int, height: Int, maxSide: Int): Size {
    val longest = max(width, height)
    if (longest <= maxSide) return Size(width, height)
    val scale = maxSide.toDouble() / longest
    return Size((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
}
