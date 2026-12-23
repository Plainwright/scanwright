package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyPageTest {
    private val page = Quad(Pt(0.15f, 0.1f), Pt(0.85f, 0.1f), Pt(0.85f, 0.9f), Pt(0.15f, 0.9f))

    private fun Quad.by(d: Float) = Quad.fromPoints(corners.map { Pt(it.x + d, it.y + d) })

    /** Shows [quad] every 150 ms from [from] for [ms], and returns when a picture was taken. */
    private fun SteadyPage.watch(quad: Quad?, from: Long, ms: Long): List<Long> = (from..from + ms step 150).filter { see(quad, it) }

    @Test
    fun aStillPageIsTakenOnceAndNotAgain() {
        val steady = SteadyPage()
        val taken = steady.watch(page, 0, 10_000)
        assertEquals(1, taken.size)
        assertTrue(taken.single() in 900L..1_200L)
    }

    @Test
    fun aMovingPageWaitsUntilItIsStill() {
        val steady = SteadyPage()
        for (i in 0..20) assertFalse(steady.see(page.by(if (i % 2 == 0) 0f else 0.05f), i * 150L))
        assertEquals(1, steady.watch(page, 3_200, 2_000).size)
    }

    @Test
    fun aHandShakingALittleDoesntMatter() {
        val steady = SteadyPage()
        assertEquals(1, (0..20).count { steady.see(page.by(if (it % 2 == 0) 0f else 0.01f), it * 150L) })
    }

    @Test
    fun theNextPageIsTakenAfterTheFirstIsTakenAway() {
        val steady = SteadyPage()
        assertEquals(1, steady.watch(page, 0, 2_000).size)
        // Covered by a hand for a moment while the page is turned.
        steady.watch(null, 2_100, 600)
        assertEquals(1, steady.watch(page, 2_900, 2_000).size)
        // Or pushed along.
        assertEquals(1, steady.watch(page.by(0.1f), 5_000, 2_000).size)
    }

    @Test
    fun oneGlanceWithoutAPageIsNotANewPage() {
        val steady = SteadyPage()
        steady.watch(page, 0, 2_000)
        steady.see(null, 2_100)
        assertEquals(0, steady.watch(page, 2_200, 3_000).size)
    }

    @Test
    fun somethingSmallIsNotAPage() {
        val small = Quad(Pt(0.4f, 0.4f), Pt(0.6f, 0.4f), Pt(0.6f, 0.6f), Pt(0.4f, 0.6f))
        assertEquals(0, SteadyPage().watch(small, 0, 3_000).size)
        assertEquals(0.04f, SteadyPage.area(small), 0.0001f)
    }

    @Test
    fun aPageTakenByHandIsNotTakenAgain() {
        val steady = SteadyPage()
        steady.see(page, 0)
        steady.tookByHand(page)
        assertEquals(0, steady.watch(page, 150, 3_000).size)
    }
}
