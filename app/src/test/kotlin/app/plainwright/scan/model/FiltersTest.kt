package app.plainwright.scan.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltersTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun lumaWeighsGreenMost() {
        assertEquals(0, Filters.luma(rgb(0, 0, 0)))
        assertEquals(255, Filters.luma(rgb(255, 255, 255)))
        assertEquals(76, Filters.luma(rgb(255, 0, 0)))
        assertEquals(150, Filters.luma(rgb(0, 255, 0)))
        assertEquals(29, Filters.luma(rgb(0, 0, 255)))
    }

    @Test
    fun grayscaleKeepsBrightnessAndDropsColour() {
        val pixels = intArrayOf(rgb(255, 0, 0), rgb(10, 20, 30), rgb(200, 200, 200))
        Filters.apply(PageFilter.GRAYSCALE, pixels, 3, 1)
        assertArrayEquals(intArrayOf(rgb(76, 76, 76), rgb(18, 18, 18), rgb(200, 200, 200)), pixels)
    }

    @Test
    fun originalChangesNothing() {
        val pixels = intArrayOf(rgb(1, 2, 3), rgb(4, 5, 6))
        Filters.apply(PageFilter.ORIGINAL, pixels, 2, 1)
        assertArrayEquals(intArrayOf(rgb(1, 2, 3), rgb(4, 5, 6)), pixels)
    }

    @Test
    fun blankPaperTurnsWhite() {
        val pixels = IntArray(16 * 16) { rgb(180, 175, 170) }
        Filters.apply(PageFilter.BLACK_AND_WHITE, pixels, 16, 16)
        assertTrue(pixels.all { it == Filters.WHITE })
    }

    @Test
    fun inkTurnsBlackAndPaperWhite() {
        val w = 20
        val h = 20
        // Light grey paper with a dark 2 by 2 dot in the middle.
        val pixels = IntArray(w * h) { rgb(200, 200, 200) }
        for (y in 9..10) for (x in 9..10) pixels[y * w + x] = rgb(40, 40, 40)
        Filters.apply(PageFilter.BLACK_AND_WHITE, pixels, w, h)
        for (y in 0 until h) for (x in 0 until w) {
            val expected = if (x in 9..10 && y in 9..10) Filters.BLACK else Filters.WHITE
            assertEquals("pixel $x,$y", expected, pixels[y * w + x])
        }
    }

    @Test
    fun aShadowDoesNotTurnBlack() {
        // The right half of the page is in shadow but still blank paper.
        val w = 32
        val h = 8
        val pixels = IntArray(w * h) { i -> if (i % w < 16) rgb(220, 220, 220) else rgb(120, 120, 120) }
        for (y in 0 until h) pixels[y * w + 24] = rgb(30, 30, 30) // a line of ink inside the shadow
        Filters.apply(PageFilter.BLACK_AND_WHITE, pixels, w, h)
        for (y in 0 until h) {
            assertEquals(Filters.BLACK, pixels[y * w + 24])
            assertEquals(Filters.WHITE, pixels[y * w + 28])
            assertEquals(Filters.WHITE, pixels[y * w + 4])
        }
    }

    @Test
    fun filtersAreListedInTheOrderTheRowShowsThem() {
        assertEquals(
            listOf(PageFilter.ORIGINAL, PageFilter.ENHANCED, PageFilter.GRAYSCALE, PageFilter.BLACK_AND_WHITE),
            PageFilter.entries,
        )
    }

    @Test
    fun enhanceStretchesDimPaperToWhiteAndKeepsColour() {
        // A dim page: paper at 160, ink at 40, and one bluish pixel in between.
        val pixels = IntArray(100) { rgb(160, 160, 160) }
        for (i in 0 until 10) pixels[i] = rgb(40, 40, 40)
        pixels[50] = rgb(60, 80, 140)
        Filters.apply(PageFilter.ENHANCED, pixels, 10, 10)
        assertEquals(rgb(255, 255, 255), pixels[99])
        assertEquals(rgb(0, 0, 0), pixels[0])
        val r = (pixels[50] shr 16) and 0xFF
        val b = pixels[50] and 0xFF
        assertTrue("still more blue than red", b > r)
        assertEquals((140 - 40) * 255 / 120, b)
    }

    @Test
    fun enhanceLeavesAFlatPictureAlone() {
        val pixels = IntArray(64) { rgb(120, 130, 125) }
        val before = pixels.copyOf()
        Filters.apply(PageFilter.ENHANCED, pixels, 8, 8)
        assertArrayEquals(before, pixels)
    }
}
