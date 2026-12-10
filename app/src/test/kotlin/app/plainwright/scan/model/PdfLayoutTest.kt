package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfLayoutTest {
    @Test
    fun portraitScanFillsTheWidthOfAnA4Page() {
        // An A4-shaped photo fills the page exactly.
        val p = PdfLayout.place(2100, 2970)
        assertEquals(595, p.pageWidth)
        assertEquals(842, p.pageHeight)
        assertEquals(0f, p.left, 1f)
        assertEquals(0f, p.top, 1f)
        assertEquals(595f, p.width, 1f)
        assertEquals(842f, p.height, 1f)
    }

    @Test
    fun narrowScanIsCentredLeftToRight() {
        // A receipt: much taller than wide.
        val p = PdfLayout.place(500, 2000)
        assertEquals(842f, p.height, 0.01f)
        assertEquals(210.5f, p.width, 0.01f)
        assertEquals((595 - 210.5f) / 2, p.left, 0.01f)
        assertEquals(0f, p.top, 0.01f)
    }

    @Test
    fun landscapeScanGetsASidewaysPage() {
        val p = PdfLayout.place(4000, 3000)
        assertEquals(842, p.pageWidth)
        assertEquals(595, p.pageHeight)
        assertEquals(595f, p.height, 0.01f)
        assertEquals(793.33f, p.width, 0.01f)
        assertEquals((842 - 793.33f) / 2, p.left, 0.01f)
    }

    @Test
    fun squareScanIsTreatedAsPortrait() {
        val p = PdfLayout.place(1000, 1000)
        assertEquals(595, p.pageWidth)
        assertEquals(595f, p.width, 0.01f)
        assertEquals((842 - 595) / 2f, p.top, 0.01f)
    }

    @Test
    fun imagesAreShrunkTo200DpiButNeverEnlarged() {
        val p = PdfLayout.place(2480, 3508)
        // A4 at 200 dpi is about 1653 by 2339 pixels.
        val px = PdfLayout.imagePixels(p, 2480, 3508)
        assertEquals(1653, px.width, 2)
        assertEquals(2339, px.height, 2)
        val small = PdfLayout.place(600, 800)
        assertEquals(Size(600, 800), PdfLayout.imagePixels(small, 600, 800))
    }

    private fun assertEquals(expected: Int, actual: Int, delta: Int) = assertEquals(expected.toDouble(), actual.toDouble(), delta.toDouble())
}
