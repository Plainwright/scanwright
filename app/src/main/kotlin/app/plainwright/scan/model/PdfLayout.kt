package app.plainwright.scan.model

import kotlin.math.min
import kotlin.math.roundToInt

/** Where one scanned page sits on one PDF page. All numbers are PDF points (1/72 inch). */
data class PdfPlacement(
    val pageWidth: Int,
    val pageHeight: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/** PDF pages are A4, turned sideways for a landscape scan, with the scan as large as fits and centred. */
object PdfLayout {
    const val A4_WIDTH = 595
    const val A4_HEIGHT = 842

    /** Pixels per inch kept in the PDF: sharp enough to print, small enough to send. */
    const val DPI = 200

    fun place(imageWidth: Int, imageHeight: Int): PdfPlacement {
        require(imageWidth > 0 && imageHeight > 0)
        val landscape = imageWidth > imageHeight
        val pageW = if (landscape) A4_HEIGHT else A4_WIDTH
        val pageH = if (landscape) A4_WIDTH else A4_HEIGHT
        val scale = min(pageW.toFloat() / imageWidth, pageH.toFloat() / imageHeight)
        val w = imageWidth * scale
        val h = imageHeight * scale
        return PdfPlacement(pageW, pageH, (pageW - w) / 2f, (pageH - h) / 2f, w, h)
    }

    /** How many pixels the image needs to fill [placement] at [DPI]; never more than it already has. */
    fun imagePixels(placement: PdfPlacement, imageWidth: Int, imageHeight: Int): Size {
        val w = (placement.width / 72f * DPI).roundToInt()
        val h = (placement.height / 72f * DPI).roundToInt()
        return if (w >= imageWidth || h >= imageHeight) Size(imageWidth, imageHeight) else Size(w.coerceAtLeast(1), h.coerceAtLeast(1))
    }
}
