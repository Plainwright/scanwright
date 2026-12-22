package app.plainwright.scan.image

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.graphics.scale
import app.plainwright.scan.model.PageWords
import app.plainwright.scan.model.PdfLayout
import app.plainwright.scan.model.TextLayer
import java.io.File
import java.io.OutputStream

/**
 * Turns saved page pictures into one PDF, made on the phone with Android's own PDF support.
 *
 * Where a page's text has been read, its words are written into the page as real text, under the picture where
 * nobody sees them. PDF viewers can then search the PDF and select and copy its text. Android's PDF support can't
 * write the "invisible" text PDFs usually use for this, and it leaves out anything drawn fully transparent, so the
 * words are drawn first and the picture covers them.
 */
object PdfWriter {
    /** One page: its picture, and the words read on it, or null if none have been read. */
    class Page(val picture: File, val words: PageWords?)

    fun write(pages: List<Page>, out: OutputStream) {
        val pdf = PdfDocument()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.SANS_SERIF
        }
        try {
            pages.forEachIndexed { index, source ->
                val bitmap = Images.decodeFile(source.picture, Images.MAX_SIDE) ?: return@forEachIndexed
                val placement = PdfLayout.place(bitmap.width, bitmap.height)
                val pixels = PdfLayout.imagePixels(placement, bitmap.width, bitmap.height)
                val image = if (pixels.width == bitmap.width) bitmap else bitmap.scale(pixels.width, pixels.height)
                val info = PdfDocument.PageInfo.Builder(placement.pageWidth, placement.pageHeight, index + 1).create()
                val page = pdf.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                source.words?.let { words ->
                    for (word in TextLayer.place(words, placement)) {
                        textPaint.textSize = word.size
                        textPaint.textScaleX = 1f
                        val natural = textPaint.measureText(word.text)
                        if (natural <= 0f) continue
                        textPaint.textScaleX = (word.width / natural).coerceIn(0.1f, 10f)
                        canvas.drawText(word.text, word.x, word.baseline, textPaint)
                    }
                }
                canvas.drawBitmap(
                    image,
                    null,
                    RectF(placement.left, placement.top, placement.left + placement.width, placement.top + placement.height),
                    Paint(Paint.FILTER_BITMAP_FLAG),
                )
                pdf.finishPage(page)
                if (image !== bitmap) image.recycle()
                bitmap.recycle()
            }
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }
}
