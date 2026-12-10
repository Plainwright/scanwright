package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CornersTest {
    private val tl = Pt(0.1f, 0.2f)
    private val tr = Pt(0.9f, 0.15f)
    private val br = Pt(0.85f, 0.9f)
    private val bl = Pt(0.12f, 0.95f)
    private val page = Quad(tl, tr, br, bl)

    @Test
    fun cornersAreSortedWhateverOrderTheyComeIn() {
        assertEquals(page, Quad.fromPoints(listOf(br, tl, bl, tr)))
        assertEquals(page, Quad.fromPoints(listOf(bl, br, tr, tl)))
        assertEquals(page, Quad(tr, tl, bl, br).ordered())
    }

    @Test
    fun aCornerDraggedPastItsNeighbourIsPutBackInOrder() {
        // Drag the top-left corner to the right of the top-right one.
        val dragged = page.moved(0, Pt(0.97f, 0.12f))
        assertFalse(dragged.isConvex())
        val fixed = dragged.ordered()
        assertEquals(Pt(0.9f, 0.15f), fixed.topLeft)
        assertEquals(Pt(0.97f, 0.12f), fixed.topRight)
        assertTrue(fixed.isConvex())
    }

    @Test
    fun cornersStayInsideThePhoto() {
        val moved = page.moved(2, Pt(1.4f, -0.3f))
        assertEquals(Pt(1f, 0f), moved.bottomRight)
        assertEquals(Pt(0f, 1f), Pt(-2f, 3f).clamped())
        assertEquals(Quad.Full, Quad(Pt(-1f, -1f), Pt(2f, 0f), Pt(1f, 5f), Pt(0f, 1f)).clamped())
    }

    @Test
    fun newPhotosStartWithAnInset() {
        val q = Quad.inset()
        assertEquals(Pt(Quad.START_INSET, Quad.START_INSET), q.topLeft)
        assertEquals(Pt(1 - Quad.START_INSET, 1 - Quad.START_INSET), q.bottomRight)
        assertTrue(q.isConvex())
        assertEquals(Quad.Full, Quad.inset(0f))
    }

    @Test
    fun turningThePhotoTurnsTheCorners() {
        assertEquals(roundTo(Quad.inset(0.1f)), roundTo(Quad.inset(0.1f).rotatedClockwise()))
        // A mark near the top-left ends up near the top-right after a clockwise quarter turn.
        val q = roundTo(Quad(Pt(0.1f, 0.1f), Pt(0.5f, 0.1f), Pt(0.5f, 0.3f), Pt(0.1f, 0.3f)).rotatedClockwise())
        assertEquals(Quad(Pt(0.7f, 0.1f), Pt(0.9f, 0.1f), Pt(0.9f, 0.5f), Pt(0.7f, 0.5f)), q)
        // Four turns bring it back.
        assertEquals(roundTo(page), roundTo(page.rotatedClockwise().rotatedClockwise().rotatedClockwise().rotatedClockwise()))
    }

    @Test
    fun cornersTurnIntoPixels() {
        val px = Quad.Full.toPixels(200, 100)
        assertTrue(px.contentEquals(floatArrayOf(0f, 0f, 200f, 0f, 200f, 100f, 0f, 100f)))
    }

    @Test
    fun straightenedPageKeepsTheLongerEdges() {
        // A trapezoid: top edge 600 px, bottom edge 800 px, sides 1000 px tall.
        val q = Quad(Pt(0.2f, 0f), Pt(0.8f, 0f), Pt(0.9f, 1f), Pt(0.1f, 1f))
        val size = straightenedSize(q, 1000, 1000)
        assertEquals(800, size.width)
        assertEquals(1005, size.height) // the slanted sides are a little longer than 1000
        val small = straightenedSize(Quad.Full, 4000, 3000, maxSide = 2000)
        assertEquals(Size(2000, 1500), small)
    }

    @Test
    fun fitInsideOnlyShrinks() {
        assertEquals(Size(100, 50), fitInside(100, 50, 2560))
        assertEquals(Size(2560, 1920), fitInside(4000, 3000, 2560))
        assertEquals(Size(1920, 2560), fitInside(3000, 4000, 2560))
    }

    private fun roundTo(q: Quad) = Quad.fromPoints(q.corners.map { Pt(Math.round(it.x * 1000) / 1000f, Math.round(it.y * 1000) / 1000f) })
}
