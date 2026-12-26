package app.plainwright.scan.text

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.plainwright.scan.data.Settings
import app.plainwright.scan.model.Languages
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Which languages text can be read in and which are used. Some come with the app (assets/tessdata); others can be added from a
 * file you downloaded yourself, since ScanWright has no internet access. Tesseract reads both from `files/tessdata/`.
 */
class TextLanguages(private val context: Context, private val settings: Settings) {
    private val folder = File(context.filesDir, "tessdata")

    /** The languages that come with the app. */
    val bundled: List<String> by lazy {
        context.assets.list("tessdata").orEmpty().mapNotNull(Languages::codeOf).sortedBy { it != Languages.ENGLISH }
    }

    /** The languages added from a file. */
    private fun added(): List<String> = folder.list().orEmpty().mapNotNull(Languages::codeOf).filter { it !in bundled }.sorted()

    private fun all() = bundled + added()

    private val _available = MutableStateFlow(all())
    val available: StateFlow<List<String>> = _available.asStateFlow()

    private val _chosen = MutableStateFlow(read())
    val chosen: StateFlow<List<String>> = _chosen.asStateFlow()

    private fun read(): List<String> {
        val phone = context.resources.configuration.locales.let { list -> List(list.size()) { list[it] } }
        return Languages.usable(settings.languages ?: Languages.start(phone, bundled), all())
    }

    fun choose(languages: List<String>) {
        val usable = Languages.usable(languages, all())
        settings.languages = usable
        _chosen.value = usable
    }

    enum class Added { DONE, ALREADY, NOT_A_LANGUAGE, FAILED }

    /** Adds the language in the file at [uri], if Tesseract can use it, and starts reading in it. */
    suspend fun add(uri: Uri): Added = withContext(Dispatchers.IO) {
        val trial = File(context.cacheDir, "language")
        try {
            val code = Languages.codeOf(fileName(uri)) ?: return@withContext Added.NOT_A_LANGUAGE
            if (code in all()) return@withContext Added.ALREADY
            trial.deleteRecursively()
            val copy = File(trial, "tessdata/$code.traineddata").apply { parentFile?.mkdirs() }
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext Added.FAILED
            val fits = input.use { from ->
                copy.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0L
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        size += n
                        if (size > MAX_BYTES) break
                        to.write(buffer, 0, n)
                    }
                    size <= MAX_BYTES
                }
            }
            if (!fits || !works(trial, code)) return@withContext Added.NOT_A_LANGUAGE
            folder.mkdirs()
            val home = File(folder, copy.name)
            if (!copy.renameTo(home)) copy.copyTo(home, overwrite = true)
            _available.value = all()
            choose((_chosen.value + code).takeLast(Languages.MAX))
            Added.DONE
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Added.FAILED
        } finally {
            trial.deleteRecursively()
        }
    }

    /** Deletes a language that was added. The ones that come with the app stay. */
    fun remove(language: String) {
        if (language in bundled) return
        File(folder, "$language.traineddata").delete()
        _available.value = all()
        choose(_chosen.value - language)
    }

    private fun works(dataDir: File, code: String): Boolean {
        val tess = TessBaseAPI()
        return try {
            tess.init(dataDir.absolutePath, code, TessBaseAPI.OEM_LSTM_ONLY)
        } finally {
            tess.recycle()
        }
    }

    private fun fileName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

    private companion object {
        /** Tesseract's largest files are about 40 MB. */
        const val MAX_BYTES = 64L * 1024 * 1024
    }
}
