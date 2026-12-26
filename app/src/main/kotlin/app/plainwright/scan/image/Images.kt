package app.plainwright.scan.image

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import app.plainwright.scan.model.BookFold
import app.plainwright.scan.model.CardSheet
import app.plainwright.scan.model.Filters
import app.plainwright.scan.model.Fold
import app.plainwright.scan.model.PageFilter
import app.plainwright.scan.model.PageFinder
import app.plainwright.scan.model.Quad
import app.plainwright.scan.model.fitInside
import app.plainwright.scan.model.straightenedSize
import java.io.File
import java.io.FileOutputStream

/** Loading, straightening, filtering and saving page pictures. Call these off the main thread. */
object Images {
    /** Longest side of a page photo we keep. Plenty for A4 at 200 dpi, small enough to stay quick. */
    const val MAX_SIDE = 2560

    /** Longest side of the pictures shown while reviewing a scan. */
    const val PREVIEW_SIDE = 1280

    const val THUMB_SIDE = 360

    private const val JPEG_QUALITY = 88

    fun decodeFile(file: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return scaleDown(bitmap, maxSide)
    }

    /** A photo picked from the gallery, turned upright the way it was taken. */
    fun decodeUri(resolver: ContentResolver, uri: Uri, maxSide: Int): Bitmap {
        val source = ImageDecoder.createSource(resolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = fitInside(info.size.width, info.size.height, maxSide)
            decoder.setTargetSize(size.width, size.height)
        }
    }

    fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val size = fitInside(bitmap.width, bitmap.height, maxSide)
        if (size.width == bitmap.width && size.height == bitmap.height) return bitmap
        val scaled = bitmap.scale(size.width, size.height)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /** The part of [source] inside [quad], straightened into a rectangle (perspective correction). */
    fun straighten(source: Bitmap, quad: Quad, maxSide: Int = MAX_SIDE): Bitmap {
        val q = quad.ordered()
        if (q == Quad.Full) return source.copy(Bitmap.Config.ARGB_8888, true)
        val size = straightenedSize(q, source.width, source.height, maxSide)
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val matrix = Matrix()
        matrix.setPolyToPoly(q.toPixels(source.width, source.height), 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4)
        val out = createBitmap(size.width, size.height)
        Canvas(out).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        return out
    }

    /** Applies [filter] to [bitmap] in place; it must be mutable. */
    fun filter(bitmap: Bitmap, filter: PageFilter) {
        if (filter == PageFilter.ORIGINAL) return
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        Filters.apply(filter, pixels, w, h)
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    /**
     * Where the page probably is in [photo] (see [PageFinder]), or null if it can't tell. The photo is shrunk by
     * halves first, so each small pixel is the average of the big ones under it, not a single sample.
     */
    fun findPage(photo: Bitmap): Quad? {
        var small = photo
        while (maxOf(small.width, small.height) / 2 >= PageFinder.WORK_SIDE) {
            val half = small.scale(small.width / 2, small.height / 2)
            if (small !== photo) small.recycle()
            small = half
        }
        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== photo) small.recycle()
        return PageFinder.find(pixels, w, h)
    }

    /** Where the fold is between the two pages of an open book in [photo], whose corners are [book]. */
    fun findFold(photo: Bitmap, book: Quad): Fold {
        val small = straighten(photo, book, FOLD_SIDE).let { scaleDown(it, FOLD_SIDE) }
        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        small.recycle()
        return BookFold.find(IntArray(w * h) { Filters.luma(pixels[it]) }, w, h)
    }

    private const val FOLD_SIDE = 800

    /** The front and the back of a card on one white page; see [CardSheet]. */
    fun cardSheet(front: Bitmap, back: Bitmap): Bitmap {
        val page = createBitmap(CardSheet.WIDTH, CardSheet.HEIGHT)
        Canvas(page).apply {
            drawColor(android.graphics.Color.WHITE)
            listOf(front, back).forEachIndexed { side, picture ->
                val at = CardSheet.place(side, picture.width, picture.height)
                drawBitmap(
                    picture,
                    null,
                    RectF(at.left, at.top, at.left + at.width, at.top + at.height),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
                )
            }
        }
        return page
    }

    /** Straighten and filter: the page as it will be saved. */
    fun finish(source: Bitmap, quad: Quad, filter: PageFilter, maxSide: Int = MAX_SIDE): Bitmap =
        straighten(source, quad, maxSide).also { filter(it, filter) }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int = JPEG_QUALITY) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}
