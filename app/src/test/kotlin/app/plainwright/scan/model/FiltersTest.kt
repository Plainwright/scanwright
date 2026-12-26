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
            listOf(PageFilter.ORIGINAL, PageFilter.ENHANCED, PageFilter.GRAYSCALE, PageFilter.BLACK_AND_WHITE, PageFilter.WHITEBOARD),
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

    @Test
    fun aWhiteboardTurnsWhiteAndItsPensKeepTheirColour() {
        val w = 480
        val h = 320
        // Yellowish light from the left that falls off to less than half, with a red line, a blue one and a black block.
        fun shade(x: Int) = 1f - 0.55f * x / w
        fun lit(r: Int, g: Int, b: Int, x: Int): Int {
            val s = shade(x)
            return (0xFF shl 24) or ((r * s).toInt() shl 16) or ((g * s * 0.97f).toInt() shl 8) or (b * s * 0.88f).toInt()
        }
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            when {
                y in 60..64 -> lit(200, 60, 60, x)
                y in 120..124 -> lit(50, 80, 190, x)
                y in 200..240 && x in 200..260 -> lit(40, 40, 40, x)
                else -> lit(230, 230, 230, x)
            }
        }
        Filters.whiteboard(pixels, w, h)
        fun rgb(x: Int, y: Int) = pixels[y * w + x].let { listOf(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }
        for (x in listOf(5, 150, 300, 474)) {
            assertTrue("empty at $x: ${rgb(x, 30)}", rgb(x, 30).all { it >= 250 })
            val (r, g, b) = rgb(x, 62)
            assertTrue("red at $x: ${rgb(x, 62)}", r > 180 && g < 60 && b < 60)
            val (r2, _, b2) = rgb(x, 122)
            assertTrue("blue at $x: ${rgb(x, 122)}", b2 > 150 && r2 < 40)
        }
        assertTrue("block: ${rgb(230, 220)}", rgb(230, 220).all { it < 40 })
    }
}
