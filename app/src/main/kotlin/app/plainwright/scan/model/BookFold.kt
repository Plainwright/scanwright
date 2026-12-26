package app.plainwright.scan.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Where the fold of an open book crosses its top and bottom edge, as a fraction of the way from left to right. */
data class Fold(val top: Float, val bottom: Float)

/** Finds the fold between the two pages of an open book, and splits its corners there. */
object BookFold {
    /** The middle, used when no fold stands out: the corners can still be moved. */
    val MIDDLE = Fold(0.5f, 0.5f)

    /** The fold is looked for this far either side of the middle; a book is rarely photographed further off. */
    private const val REACH = 0.15f

    /** And may lean this much from top to bottom, as a fraction of the width. */
    private const val LEAN = 0.05f

    /** How much darker than the paper beside it the fold must be, out of 255. */
    private const val MIN_DARKER = 5f

    /**
     * The fold in a straightened photo of both pages, given as brightness (0 to 255) row by row. Pages curve down into the
     * fold, so it is darker than the paper on both sides of it, all the way down.
     */
    fun find(luma: IntArray, width: Int, height: Int): Fold {
        if (width < 40 || height < 20) return MIDDLE
        // Every row on its own would follow the letters; bands of rows, by their middle value, follow the paper.
        val near = (width * 0.03f).roundToInt().coerceAtLeast(2)
        val rows = (0 until ROWS).map { ((it + 0.5f) / ROWS * height).toInt() }
        fun at(x: Float, y: Int): Int = luma[y * width + x.roundToInt().coerceIn(0, width - 1)]
        val from = ((0.5f - REACH) * width).toInt()
        val to = ((0.5f + REACH) * width).toInt()
        val lean = (LEAN * width).roundToInt()
        val step = maxOf(1, width / 300)
        var best = MIN_DARKER
        var fold = MIDDLE
        for (top in from..to step step) {
            for (bottom in maxOf(from, top - lean)..minOf(to, top + lean) step step) {
                val darker = FloatArray(ROWS) { i ->
                    val x = top + (bottom - top) * (i + 0.5f) / ROWS
                    val here = (at(x - 1, rows[i]) + at(x, rows[i]) + at(x + 1, rows[i])) / 3f
                    // Darker than the brighter spots to the left and to the right: one side alone is an edge, not a fold.
                    val left = maxOf(at(x - near, rows[i]), at(x - near * 2, rows[i]))
                    val right = maxOf(at(x + near, rows[i]), at(x + near * 2, rows[i]))
                    minOf(left, right) - here
                }
                darker.sort()
                // Most rows must agree, so a picture or a letter in a few of them can't make a fold.
                val score = darker[ROWS * 3 / 10] - abs(bottom - top) * 0.5f / width
                if (score > best) {
                    best = score
                    fold = Fold(top.toFloat() / width, bottom.toFloat() / width)
                }
            }
        }
        return fold
    }

    private const val ROWS = 40

    /** The corners of the left and the right page of a book with the corners [book]. */
    fun split(book: Quad, fold: Fold): Pair<Quad, Quad> {
        val top = book.at(fold.top, 0f)
        val bottom = book.at(fold.bottom, 1f)
        return Quad(book.topLeft, top, bottom, book.bottomLeft) to Quad(top, book.topRight, book.bottomRight, bottom)
    }
}

/**
 * The place in the photo that is [u] of the way across and [v] of the way down the page these corners hold, once it is
 * straightened: halfway across a page seen at an angle isn't halfway between its corners in the photo.
 */
fun Quad.at(u: Float, v: Float): Pt {
    val (a, b, c, d) = listOf(topLeft, topRight, bottomRight, bottomLeft)
    val dx = a.x - b.x + c.x - d.x
    val dy = a.y - b.y + c.y - d.y
    val x1 = b.x - c.x
    val x2 = d.x - c.x
    val y1 = b.y - c.y
    val y2 = d.y - c.y
    val det = x1 * y2 - x2 * y1
    val g = if (det == 0f) 0f else (dx * y2 - x2 * dy) / det
    val h = if (det == 0f) 0f else (x1 * dy - dx * y1) / det
    val z = g * u + h * v + 1
    return Pt(
        ((b.x - a.x + g * b.x) * u + (d.x - a.x + h * d.x) * v + a.x) / z,
        ((b.y - a.y + g * b.y) * u + (d.y - a.y + h * d.y) * v + a.y) / z,
    )
}
