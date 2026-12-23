package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardSheetTest {
    @Test
    fun theFrameHasTheShapeOfACard() {
        val (w, h) = 1920 to 2560
        val g = CardSheet.guide(w, h)
        val width = (g.topRight.x - g.topLeft.x) * w
        val height = (g.bottomLeft.y - g.topLeft.y) * h
        assertEquals(85.6f / 54f, width / height, 0.01f)
        assertEquals(1f, g.topLeft.x + g.topRight.x, 0.001f)
        assertEquals(1f, g.topLeft.y + g.bottomLeft.y, 0.001f)
    }

    @Test
    fun onlyEdgesNearTheFrameCount() {
        val g = CardSheet.guide(3, 4)
        val near = Quad.fromPoints(g.corners.map { Pt(it.x + 0.03f, it.y - 0.02f) })
        assertEquals(near, CardSheet.edges(near, g))
        assertEquals(g, CardSheet.edges(Quad.Full, g))
        assertEquals(g, CardSheet.edges(null, g))
    }

    @Test
    fun bothSidesFitOnThePageWithoutTouching() {
        for ((w, h) in listOf(1000 to 631, 631 to 1000, 300 to 100, 4000 to 2500)) {
            val front = CardSheet.place(0, w, h)
            val back = CardSheet.place(1, w, h)
            for (at in listOf(front, back)) {
                assertTrue(at.left > 0 && at.top > 0 && at.left + at.width < CardSheet.WIDTH && at.top + at.height < CardSheet.HEIGHT)
                assertEquals(w.toFloat() / h, at.width / at.height, 0.02f)
            }
            assertTrue(front.top + front.height < back.top)
        }
    }
}
