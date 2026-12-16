package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LightPageFinderTest {
    private val w = 200
    private val h = 150

    /** A [w] by [h] picture of [background] with every pixel inside [corners] (in pixels) set to [page]. */
    private fun photo(corners: List<Pair<Float, Float>>, page: Int = 220, background: Int = 70): IntArray =
        IntArray(w * h) { i -> if (inside(i % w + 0.5f, i / w + 0.5f, corners)) page else background }

    private fun inside(x: Float, y: Float, poly: List<Pair<Float, Float>>): Boolean {
        var hit = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val (xi, yi) = poly[i]
            val (xj, yj) = poly[j]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) hit = !hit
            j = i
        }
        return hit
    }

    private fun assertNear(expectedX: Float, expectedY: Float, actual: Pt) {
        val tolerance = 0.025f
        assertTrue("expected ($expectedX, $expectedY), got $actual", kotlin.math.abs(actual.x - expectedX) < tolerance)
        assertTrue("expected ($expectedX, $expectedY), got $actual", kotlin.math.abs(actual.y - expectedY) < tolerance)
    }

    @Test
    fun findsAWhitePageOnADarkDesk() {
        val pixels = photo(listOf(40f to 30f, 160f to 30f, 160f to 120f, 40f to 120f))
        val quad = LightPageFinder.find(pixels, w, h)
        assertNotNull(quad)
        assertNear(0.2f, 0.2f, quad!!.topLeft)
        assertNear(0.8f, 0.2f, quad.topRight)
        assertNear(0.8f, 0.8f, quad.bottomRight)
        assertNear(0.2f, 0.8f, quad.bottomLeft)
    }

    @Test
    fun writingOnThePageDoesNotConfuseIt() {
        val pixels = photo(listOf(40f to 30f, 160f to 30f, 160f to 120f, 40f to 120f))
        // Lines of dark "text" across most of the page, but inside its margins.
        for (y in 40 until 112 step 6) for (x in 50 until 150) {
            pixels[y * w + x] = 30
            pixels[(y + 1) * w + x] = 30
        }
        val quad = LightPageFinder.find(pixels, w, h)
        assertNotNull(quad)
        assertNear(0.2f, 0.2f, quad!!.topLeft)
        assertNear(0.8f, 0.8f, quad.bottomRight)
    }

    @Test
    fun findsATiltedPage() {
        val corners = listOf(60f to 20f, 170f to 40f, 140f to 135f, 30f to 115f)
        val quad = LightPageFinder.find(photo(corners), w, h)
        assertNotNull(quad)
        assertNear(60f / w, 20f / h, quad!!.topLeft)
        assertNear(170f / w, 40f / h, quad.topRight)
        assertNear(140f / w, 135f / h, quad.bottomRight)
        assertNear(30f / w, 115f / h, quad.bottomLeft)
        assertTrue(quad.isConvex())
    }

    @Test
    fun aPageRunningOffThePhotoReachesTheEdge() {
        val quad = LightPageFinder.find(photo(listOf(-10f to 20f, 150f to 20f, 150f to 160f, -10f to 160f)), w, h)
        assertNotNull(quad)
        assertEquals(0f, quad!!.topLeft.x, 0.001f)
        assertEquals(1f, quad.bottomLeft.y, 0.001f)
        assertNear(0.75f, 20f / h, quad.topRight)
    }

    @Test
    fun givesUpOnAPlainPhoto() {
        assertNull(LightPageFinder.find(IntArray(w * h) { 128 }, w, h))
        // Some light and dark, but too little difference to be sure.
        assertNull(LightPageFinder.find(photo(listOf(40f to 30f, 160f to 30f, 160f to 120f, 40f to 120f), page = 120, background = 100), w, h))
    }

    @Test
    fun givesUpOnSomethingTooSmallOrNotPageShaped() {
        // A small light square: a sticky note, a reflection.
        assertNull(LightPageFinder.find(photo(listOf(90f to 65f, 110f to 65f, 110f to 85f, 90f to 85f)), w, h))
        // A round light patch (a lamp's glare on the table) spills well past the shape its outermost points make.
        val glare = IntArray(w * h) { i ->
            val dx = i % w - 100f
            val dy = i / w - 75f
            val r = kotlin.math.sqrt(dx * dx + dy * dy)
            if (r < 70f) 220 else 70
        }
        assertNull(LightPageFinder.find(glare, w, h))
    }

    @Test
    fun givesUpWhenThePageFillsThePhoto() {
        // Light everywhere with dark writing: no table to see, so nothing to go on.
        val pixels = IntArray(w * h) { 220 }
        for (y in 20 until 130 step 6) for (x in 20 until 180) pixels[y * w + x] = 30
        assertNull(LightPageFinder.find(pixels, w, h))
    }

    @Test
    fun tinyPicturesAreLeftAlone() {
        assertNull(LightPageFinder.find(IntArray(16) { 200 }, 4, 4))
    }
}
