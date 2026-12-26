package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class BookFoldTest {
    private val w = 800
    private val h = 560

    /** Two pages with lines of writing and a fold from [top] to [bottom], [depth] darker than the paper, in light that falls off. */
    private fun book(top: Float, bottom: Float, depth: Int): IntArray {
        val random = Random(4)
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val fold = (top + (bottom - top) * y / h) * w
            val away = abs(x - fold)
            val paper = 225 - x / 20 - (depth * (1 - away / 22f).coerceAtLeast(0f)).toInt()
            val onText = y % 22 in 6..13 && away > 45 && x in 50 until w - 50
            (if (onText && random.nextInt(5) < 2) 60 else paper) + random.nextInt(-4, 5)
        }
    }

    private fun check(top: Float, bottom: Float, depth: Int) {
        val found = BookFold.find(book(top, bottom, depth), w, h)
        assertEquals(top, found.top, 0.015f)
        assertEquals(bottom, found.bottom, 0.015f)
    }

    @Test
    fun theFoldIsFoundWhereItIs() {
        check(0.5f, 0.5f, 90)
        check(0.44f, 0.44f, 60)
        check(0.56f, 0.53f, 60)
        check(0.42f, 0.46f, 40)
    }

    @Test
    fun withNoFoldItIsTheMiddle() {
        assertEquals(BookFold.MIDDLE, BookFold.find(book(0.5f, 0.5f, 0), w, h))
        assertEquals(BookFold.MIDDLE, BookFold.find(IntArray(w * h) { 200 }, w, h))
        // One side darker than the other is an edge, not a fold.
        assertEquals(BookFold.MIDDLE, BookFold.find(IntArray(w * h) { if (it % w < 360) 120 else 220 }, w, h))
        assertEquals(BookFold.MIDDLE, BookFold.find(IntArray(100), 10, 10))
    }

    @Test
    fun aBookSeenAtAnAngleIsSplitWhereTheFoldReallyIs() {
        // The left side is nearer, so in the photo the middle of the book lies right of the middle of its edges... on the far side.
        val book = Quad(Pt(0.1f, 0.1f), Pt(0.9f, 0.3f), Pt(0.9f, 0.7f), Pt(0.1f, 0.9f))
        val middle = book.at(0.5f, 0.5f)
        // The diagonals cross in the middle of the page, whatever the angle.
        assertEquals(0.1f + 0.8f * 2 / 3, middle.x, 0.001f)
        assertEquals(0.5f, middle.y, 0.001f)
        val (left, right) = BookFold.split(book, Fold(0.5f, 0.5f))
        assertEquals(left.topRight, right.topLeft)
        assertEquals(left.bottomRight, right.bottomLeft)
        assertEquals(book.topLeft, left.topLeft)
        assertEquals(book.bottomRight, right.bottomRight)
        assertTrue(left.isConvex() && right.isConvex())
        assertEquals(middle.x, left.topRight.x, 0.001f)
    }

    @Test
    fun theCornersAreWhereTheyWere() {
        val q = Quad(Pt(0.12f, 0.05f), Pt(0.8f, 0.1f), Pt(0.95f, 0.9f), Pt(0.02f, 0.8f))
        listOf(q.at(0f, 0f) to q.topLeft, q.at(1f, 0f) to q.topRight, q.at(1f, 1f) to q.bottomRight, q.at(0f, 1f) to q.bottomLeft).forEach { (a, b) ->
            assertEquals(b.x, a.x, 0.0001f)
            assertEquals(b.y, a.y, 0.0001f)
        }
    }
}
