package app.plainwright.scan.text

import android.content.Context
import android.graphics.Bitmap
import app.plainwright.scan.model.PageWords
import app.plainwright.scan.model.Word
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.Closeable
import java.io.File

/**
 * Reads the words on a page picture with Tesseract, entirely on the phone, in one or more [languages]. The models that ship
 * inside the app (assets/tessdata) are copied to the app's own storage the first time they are used, because Tesseract reads
 * them from a file; [TextLanguages] puts added ones there too. Nothing is ever downloaded. Not thread-safe: use one reader on one thread, and [close] it when done.
 */
class TextReader(context: Context, private val languages: List<String>) : Closeable {
    private val assets = context.assets
    private val dataDir = context.filesDir
    private var api: TessBaseAPI? = null

    /** Starts Tesseract. Throws if it can't, for example if the model can't be copied for lack of space. */
    private fun api(): TessBaseAPI = api ?: run {
        languages.forEach(::prepareModel)
        val tess = TessBaseAPI()
        if (!tess.init(dataDir.absolutePath, languages.joinToString("+"), TessBaseAPI.OEM_LSTM_ONLY)) {
            tess.recycle()
            error("Tesseract couldn't start")
        }
        tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        tess.also { api = it }
    }

    /** Copies a bundled model to `files/tessdata/` unless this version of it is already there. An added one is there. */
    private fun prepareModel(language: String) {
        if ("$language.traineddata" !in assets.list("tessdata").orEmpty()) return
        val folder = File(dataDir, "tessdata")
        val model = File(folder, "$language.traineddata")
        val stamp = File(folder, "$language.version")
        if (model.isFile && stamp.isFile && stamp.readText() == "$MODEL_VERSION $language") return
        folder.mkdirs()
        val partial = File(folder, "$language.traineddata.part")
        assets.open("tessdata/$language.traineddata").use { input -> partial.outputStream().use { input.copyTo(it) } }
        if (!partial.renameTo(model)) {
            model.delete()
            check(partial.renameTo(model)) { "Couldn't keep the text model" }
        }
        stamp.writeText("$MODEL_VERSION $language")
    }

    /** Starts Tesseract now rather than on the first [read]. Throws if it can't, so nothing is marked as read. */
    fun start() {
        api()
    }

    /** Every word Tesseract is fairly sure of on [page], in reading order. Takes a few seconds for a full page. */
    fun read(page: Bitmap): PageWords {
        val tess = api()
        // Tesseract sizes letters by the page's resolution. Pages are photos, so guess it from an A4 sheet's long side.
        val dpi = (maxOf(page.width, page.height) / A4_LONG_SIDE_INCHES).toInt().coerceIn(70, 400)
        tess.setVariable("user_defined_dpi", dpi.toString())
        tess.setImage(page)
        try {
            tess.getUTF8Text() ?: return PageWords(page.width, page.height, emptyList())
            val words = mutableListOf<Word>()
            val it = tess.getResultIterator() ?: return PageWords(page.width, page.height, emptyList())
            try {
                it.begin()
                var line = -1
                var paragraph = -1
                do {
                    if (it.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_PARA)) paragraph++
                    if (it.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)) line++
                    val text = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.let(PageWords::clean)
                    val confidence = it.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    val box = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    if (!text.isNullOrEmpty() && confidence >= MIN_CONFIDENCE && box != null && !box.isEmpty) {
                        words += Word(text, box.left, box.top, box.right, box.bottom, line.coerceAtLeast(0), paragraph.coerceAtLeast(0))
                    }
                } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            } finally {
                it.delete()
            }
            return PageWords(page.width, page.height, words)
        } finally {
            tess.clear()
        }
    }

    override fun close() {
        api?.recycle()
        api = null
    }

    companion object {
        /** Which models are bundled. Change it whenever a file in assets/tessdata changes, so phones copy the new one. */
        const val MODEL_VERSION = "tessdata_fast 4.1.0"

        /** Words Tesseract is less sure of than this (out of 100) are mostly specks, lines and pictures. */
        private const val MIN_CONFIDENCE = 25f

        private const val A4_LONG_SIDE_INCHES = 11.69f
    }
}
