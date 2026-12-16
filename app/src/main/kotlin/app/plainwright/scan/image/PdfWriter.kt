package app.plainwright.scan.image

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.core.graphics.scale
import app.plainwright.scan.model.PdfLayout
import java.io.File
import java.io.OutputStream

/** Turns saved page pictures into one PDF, made on the phone with Android's own PDF support. */
object PdfWriter {
    fun write(pages: List<File>, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, file ->
                val bitmap = Images.decodeFile(file, Images.MAX_SIDE) ?: return@forEachIndexed
                val placement = PdfLayout.place(bitmap.width, bitmap.height)
                val pixels = PdfLayout.imagePixels(placement, bitmap.width, bitmap.height)
                val image = if (pixels.width == bitmap.width) bitmap else bitmap.scale(pixels.width, pixels.height)
                val info = PdfDocument.PageInfo.Builder(placement.pageWidth, placement.pageHeight, index + 1).create()
                val page = pdf.startPage(info)
                page.canvas.drawColor(android.graphics.Color.WHITE)
                page.canvas.drawBitmap(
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
