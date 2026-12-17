package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageWordsTest {
    private val page = PageWords(
        width = 1000,
        height = 2000,
        words = listOf(
            Word("Invoice", 100, 100, 300, 140, line = 0, paragraph = 0),
            Word("2024-117", 320, 100, 480, 140, line = 0, paragraph = 0),
            Word("Total", 100, 160, 200, 200, line = 1, paragraph = 0),
            Word("Thanks!", 100, 400, 260, 440, line = 2, paragraph = 1),
        ),
    )

    @Test
    fun textKeepsLinesAndParagraphs() {
        assertEquals("Invoice 2024-117\nTotal\n\nThanks!", page.text())
        assertEquals("", PageWords(10, 10, emptyList()).text())
    }

    @Test
    fun encodedWordsReadBackTheSame() {
        assertEquals(page, PageWords.decode(page.encode()))
        val tricky = PageWords(5, 5, listOf(Word("a\tb\nc", 0, 0, 1, 1, 0, 0)))
        assertEquals("a b c", PageWords.decode(tricky.encode())!!.words.single().text)
        assertEquals("Ünïcödé “quoted”", PageWords.decode(PageWords(5, 5, listOf(Word("Ünïcödé “quoted”", 0, 0, 1, 1, 0, 0))).encode())!!.words.single().text)
    }

    @Test
    fun somethingElseIsNotReadAsWords() {
        assertNull(PageWords.decode(""))
        assertNull(PageWords.decode("hello world"))
        assertNull(PageWords.decode("scanwright-words-1 0 10\n"))
        // A broken line is left out; the rest is kept.
        val decoded = PageWords.decode("scanwright-words-1 10 10\n0\t0\tx\t0\t1\t1\tbad\n0\t0\t0\t0\t1\t1\tgood\n")!!
        assertEquals(listOf("good"), decoded.words.map { it.text })
    }

    @Test
    fun textLayerSitsOverTheWordsOnThePdfPage() {
        // A 1000 by 2000 picture fills an A4 page's height: 421 by 842 points, centred.
        val placement = PdfLayout.place(page.width, page.height)
        val placed = TextLayer.place(page, placement)
        assertEquals(4, placed.size)
        val scale = placement.height / page.height
        val invoice = placed[0]
        assertEquals("Invoice ", invoice.text)
        assertEquals(placement.left + 100 * scale, invoice.x, 0.01f)
        // Wide enough to reach the next word, so the space falls in the gap.
        assertEquals((320 - 100) * scale, invoice.width, 0.01f)
        // The last word on a line has no space and ends where it ends.
        assertEquals("2024-117", placed[1].text)
        assertEquals((480 - 320) * scale, placed[1].width, 0.01f)
        // Words on a line share a size and baseline, inside the line's box.
        assertEquals(invoice.size, placed[1].size, 0.001f)
        assertEquals(invoice.baseline, placed[1].baseline, 0.001f)
        assertEquals(40 * scale, invoice.size, 0.01f)
        assertTrue(invoice.baseline > placement.top + 100 * scale && invoice.baseline < placement.top + 140 * scale)
        // Lines further down the page have lower baselines.
        assertTrue(placed[2].baseline > invoice.baseline)
        assertTrue(placed[3].baseline > placed[2].baseline)
    }
}
