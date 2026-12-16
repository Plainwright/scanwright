package app.plainwright.scan.model

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Small made-up photos, 320 by 240 (the app works on 640 by 480: these keep the tests quick). */
class EdgeFinderTest {
    private val w = 320
    private val h = 240

    private fun photo() = SyntheticPhoto(w, h)

    private fun find(photo: SyntheticPhoto): Quad? = EdgeFinder.find(photo.pixels(), w, h)

    /** Each found corner within [tolerance] pixels of where the page's corner really is. */
    private fun assertCorners(expected: List<Pair<Float, Float>>, quad: Quad?, tolerance: Float = 2.5f) {
        assertNotNull("no page found", quad)
        val found = quad!!.corners
        expected.forEachIndexed { i, (x, y) ->
            val dx = abs(found[i].x * w - x)
            val dy = abs(found[i].y * h - y)
            assertTrue("corner $i: expected ($x, $y), got (${found[i].x * w}, ${found[i].y * h})", dx <= tolerance && dy <= tolerance)
        }
    }

    @Test
    fun findsAWhitePageOnADarkDesk() {
        val page = listOf(70f to 40f, 250f to 40f, 250f to 210f, 70f to 210f)
        assertCorners(page, find(photo().fill(0x3A3530).page(page, lines = 12).soften().noise(2f)))
    }

    @Test
    fun findsAPageSeenAtAnAngle() {
        // Shot from below the page: its top edge is shorter than its bottom one, and it is turned a little.
        val page = listOf(105f to 35f, 222f to 48f, 280f to 220f, 42f to 200f)
        assertCorners(page, find(photo().fill(0x50463C).page(page, lines = 14).soften().noise(2f)))
    }

    @Test
    fun findsAPageTurnedFarRound() {
        val page = listOf(120f to 10f, 300f to 95f, 200f to 230f, 22f to 140f)
        assertCorners(page, find(photo().fill(0x2E3440).page(page, lines = 10).soften().noise(2f)))
    }

    @Test
    fun findsAPageOnItsPoint() {
        // Turned 45 degrees: named by where the corners sit, the top one first.
        val quad = find(photo().fill(0x30302A).page(listOf(160f to 10f, 270f to 120f, 160f to 230f, 50f to 120f)).soften().noise(2f))
        assertNotNull(quad)
        assertTrue(quad!!.isConvex())
        val xs = quad.corners.map { it.x * w }.sorted()
        val ys = quad.corners.map { it.y * h }.sorted()
        assertTrue("left $xs", abs(xs.first() - 50f) < 3f && abs(xs.last() - 270f) < 3f)
        assertTrue("top $ys", abs(ys.first() - 10f) < 3f && abs(ys.last() - 230f) < 3f)
    }

    @Test
    fun findsAPageOnWoodGrain() {
        val page = listOf(60f to 30f, 255f to 45f, 245f to 225f, 75f to 215f)
        val picture = photo().wood(0xB98A5A, 0x7A5230).page(page, lines = 14).soften().noise(3f)
        assertCorners(page, find(picture))
    }

    @Test
    fun findsAPageOnALightTable() {
        // Off-white paper on a pale grey table: the old finder needed a dark table.
        val page = listOf(65f to 35f, 255f to 30f, 260f to 215f, 60f to 210f)
        val picture = photo().fill(0xC8C8C4).speckle(0xB4B4AE, 0.3f).page(page, colour = 0xF4F2EC, lines = 12).soften().noise(2.5f)
        assertCorners(page, find(picture))
    }

    @Test
    fun findsADarkCoverOnAWhiteTable() {
        // Darker than the table, which the old finder couldn't see at all.
        val page = listOf(80f to 30f, 240f to 40f, 235f to 215f, 85f to 205f)
        val picture = photo().fill(0xEDEDED).page(page, colour = 0x24406A, lines = 0).soften().noise(2f)
        assertCorners(page, find(picture))
        val pixels = picture.pixels()
        assertNull(LightPageFinder.find(IntArray(w * h) { Filters.luma(pixels[it]) }, w, h))
    }

    @Test
    fun findsAColouredPageAsBrightAsTheTable() {
        // A pink form on a grey table of about the same brightness: only the colour changes at the edge.
        val page = listOf(70f to 35f, 250f to 35f, 250f to 205f, 70f to 205f)
        val picture = photo().fill(0xA8A8A8).page(page, colour = 0xD2949A, lines = 10, ink = 0x5A3A3A).soften().noise(2f)
        assertTrue(abs(Filters.luma(0xFFA8A8A8.toInt()) - Filters.luma(0xFFD2949A.toInt())) < 12)
        assertCorners(page, find(picture))
    }

    @Test
    fun findsAPageInUnevenLight() {
        val page = listOf(55f to 30f, 260f to 40f, 265f to 215f, 50f to 205f)
        val picture = photo().fill(0x6A6258).page(page, lines = 14)
            .shadow(160f to 0f, 320f to 240f, reach = 80f, depth = 0.45f) // a hand's shadow over the right half
            .light(brightest = 1.15f, darkest = 0.55f)
            .soften()
            .noise(3f)
        assertCorners(page, find(picture), tolerance = 3f)
    }

    @Test
    fun findsAPageRunningOffTheBottom() {
        // Only the top of the page is in the photo: the bottom corners go to the photo's bottom edge.
        val page = listOf(60f to 50f, 260f to 45f, 270f to 300f, 50f to 300f)
        val quad = find(photo().fill(0x3C3A36).page(page, lines = 18).soften().noise(2f))
        val bottomLeftX = 60f + (50f - 60f) * (240f - 50f) / (300f - 50f)
        val bottomRightX = 260f + (270f - 260f) * (240f - 45f) / (300f - 45f)
        assertCorners(listOf(60f to 50f, 260f to 45f, bottomRightX to 240f, bottomLeftX to 240f), quad)
    }

    @Test
    fun findsAPageRunningOffTwoSides() {
        // The photo's top-left part is the page's bottom-right corner area.
        val page = listOf(-80f to -60f, 230f to -60f, 230f to 170f, -80f to 170f)
        val quad = find(photo().fill(0x403830).page(page, lines = 8).soften().noise(2f))
        assertCorners(listOf(0f to 0f, 230f to 0f, 230f to 170f, 0f to 170f), quad)
    }

    @Test
    fun aPrintedPictureOnThePageLosesToThePage() {
        val page = listOf(50f to 25f, 270f to 25f, 270f to 220f, 50f to 220f)
        val picture = photo().fill(0x35302A).page(page)
            .patch(listOf(90f to 60f, 200f to 60f, 200f to 130f, 90f to 130f), 0x406080) // a photo printed on the page
            .soften()
            .noise(2f)
        assertCorners(page, find(picture))
    }

    @Test
    fun fingersOverTheEdgeDoNotStopIt() {
        val page = listOf(60f to 35f, 260f to 35f, 260f to 215f, 60f to 215f)
        val picture = photo().fill(0x383430).page(page, lines = 12)
            .patch(listOf(120f to 200f, 145f to 200f, 145f to 240f, 120f to 240f), 0xC89070) // a thumb
            .patch(listOf(40f to 120f, 75f to 115f, 78f to 135f, 40f to 140f), 0xC89070) // a finger on the left
            .soften()
            .noise(2f)
        assertCorners(page, find(picture), tolerance = 3f)
    }

    @Test
    fun givesUpOnAPlainOrNoisyPhoto() {
        assertNull(find(photo().fill(0x808080)))
        assertNull(find(photo().fill(0x808080).noise(8f)))
        assertNull(find(photo().fill(0x707070).light().noise(3f)))
    }

    @Test
    fun givesUpOnBareWoodGrain() {
        assertNull(find(photo().wood(0xB98A5A, 0x7A5230).soften().noise(3f)))
        assertNull(find(photo().fill(0x9A9A9A).speckle(0x505050, 0.25f).speckle(0xE0E0E0, 0.25f, seed = 9).soften()))
    }

    @Test
    fun givesUpWhenThePageFillsThePhoto() {
        // Nothing but page and writing: no edge of the sheet to find.
        assertNull(find(photo().page(listOf(-20f to -20f, 340f to -20f, 340f to 260f, -20f to 260f), lines = 20).soften().noise(2f)))
    }

    @Test
    fun printedLinesAreNotTheEdgeOfAPage() {
        // A page filling the photo with a box drawn on it, and ruled lines across: thin lines, paper on both sides.
        val picture = photo().fill(0xF2F0EA)
            .line(40f to 30f, 280f to 30f, 2f, 0x303030)
            .line(280f to 30f, 280f to 210f, 2f, 0x303030)
            .line(280f to 210f, 40f to 210f, 2f, 0x303030)
            .line(40f to 210f, 40f to 30f, 2f, 0x303030)
            .line(0f to 120f, 320f to 120f, 1.5f, 0x303030)
            .line(160f to 0f, 160f to 240f, 1.5f, 0x303030)
            .soften()
            .noise(2f)
        assertNull(find(picture))
    }

    @Test
    fun aFormThatIsAlreadyJustThePageStaysWhole() {
        // An imported scan of a form: rows of boxes with a word in each, and no edge of the sheet in view.
        val picture = photo().fill(0xF4F3EE)
        for (row in 0 until 7) {
            val top = 20f + row * 30f
            val bottom = top + 24f
            picture.line(20f to top, 300f to top, 1.5f, 0x282828)
                .line(300f to top, 300f to bottom, 1.5f, 0x282828)
                .line(300f to bottom, 20f to bottom, 1.5f, 0x282828)
                .line(20f to bottom, 20f to top, 1.5f, 0x282828)
                .line(110f to top, 110f to bottom, 1.5f, 0x282828)
                .patch(listOf(26f to top + 9f, 70f to top + 9f, 70f to top + 15f, 26f to top + 15f), 0x404040) // a label
        }
        assertNull(find(picture.soften().noise(2f)))
    }

    @Test
    fun givesUpOnSomethingTooSmall() {
        // A sticky note on the table.
        assertNull(find(photo().fill(0x403830).patch(listOf(150f to 110f, 180f to 110f, 180f to 135f, 150f to 135f), 0xF0E060).soften()))
    }

    @Test
    fun tinyPicturesAreLeftAlone() {
        assertNull(EdgeFinder.find(IntArray(64) { 0xFFFFFFFF.toInt() }, 8, 8))
    }

    @Test
    fun pageFinderFallsBackToTheLightPatchForACurledPage() {
        // A page whose sides bow outwards, like a curled sheet: no straight edges, but clearly lighter than the desk.
        fun bow(i: Int) = 6f * sin(i * PI.toFloat() / 12)
        val outline = ArrayList<Pair<Float, Float>>()
        for (i in 0 until 12) outline += (70f + i * 15f) to (40f - bow(i))
        for (i in 0 until 12) outline += (250f + bow(i)) to (40f + i * 170f / 12)
        for (i in 0 until 12) outline += (250f - i * 15f) to (210f + bow(i))
        for (i in 0 until 12) outline += (70f - bow(i)) to (210f - i * 170f / 12)
        val pixels = photo().fill(0x383430).patch(outline, 0xF0EEE8).soften().noise(2f).pixels()
        assertNull(EdgeFinder.find(pixels, w, h))
        val quad = PageFinder.find(pixels, w, h)
        assertNotNull(quad)
        assertTrue(abs(quad!!.topLeft.x * w - 70f) < 6f && abs(quad.bottomRight.y * h - 210f) < 6f)
    }
}
