package app.plainwright.scan.text

import android.content.Context
import android.os.Process
import app.plainwright.scan.data.DocumentDao
import app.plainwright.scan.data.PageStore
import app.plainwright.scan.data.PageText
import app.plainwright.scan.data.PageTextDao
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.SearchText
import app.plainwright.scan.model.pageNumbers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Reads the text on every saved page that hasn't been read yet, one page at a time on a low-priority thread, while
 * the app is open. Call [catchUp] when the app starts and after a scan is saved or restored. Pages left unread when
 * the app closes are read the next time it opens.
 */
class TextRecognition(
    private val context: Context,
    private val documents: DocumentDao,
    private val texts: PageTextDao,
    private val store: PageStore,
    private val languages: TextLanguages,
) {
    private val thread = Executors.newSingleThreadExecutor { work ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            work.run()
        }, "TextRecognition")
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + thread)
    private val wake = Channel<Unit>(Channel.CONFLATED)

    private val _unavailable = MutableStateFlow(false)

    /** True when Tesseract couldn't start on this phone (or the model couldn't be copied): no text will come. */
    val unavailable: StateFlow<Boolean> = _unavailable.asStateFlow()

    init {
        scope.launch {
            for (signal in wake) {
                try {
                    readUnreadPages()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Tried again the next time there is something to read.
                }
            }
        }
    }

    /** Reads whatever hasn't been read yet. Calls while it is busy just make it look again when it is done. */
    fun catchUp() {
        wake.trySend(Unit)
    }

    /** Reads every page again, for example in a language chosen since. */
    fun readAllAgain() {
        scope.launch {
            texts.deleteAll()
            catchUp()
        }
    }

    private suspend fun readUnreadPages() {
        val read = texts.readPages().mapTo(HashSet()) { it.documentId to it.page }
        // Newest first, and those in the Trash last.
        val todo = documents.all().sortedBy { it.deletedAt != null }
            .flatMap { doc -> doc.pageNumbers.filter { (doc.id to it) !in read }.map { doc.id to it } }
        if (todo.isEmpty()) return
        val reader = TextReader(context, languages.chosen.value)
        try {
            reader.start()
            _unavailable.value = false
        } catch (e: Throwable) {
            // Tesseract couldn't start (or the model couldn't be copied, for lack of space): try again next time.
            reader.close()
            _unavailable.value = true
            return
        }
        try {
            for ((id, number) in todo) readPage(reader, id, number)
        } finally {
            reader.close()
        }
    }

    private suspend fun readPage(reader: TextReader, id: String, number: Int) {
        val file = store.page(id, number)
        // Deleted for good since the list was made.
        if (!file.isFile) return
        val words = try {
            val bitmap = Images.decodeFile(file, Images.MAX_SIDE) ?: return
            try {
                reader.read(bitmap)
            } finally {
                bitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // This page can't be read (a broken picture, say): keep it as a page with no text, so it isn't tried again.
            null
        } catch (_: OutOfMemoryError) {
            // Left unread, to be tried the next time the app opens.
            return
        }
        try {
            val folder = store.folder(id)
            if (words != null && words.words.isNotEmpty() && folder.isDirectory) {
                store.words(id, number).writeText(words.encode())
            } else {
                // Read again, and nothing found this time.
                store.words(id, number).delete()
            }
            // Deleted from the scan while it was being read: its text must not turn up in a search.
            if (documents.get(id)?.pageNumbers?.contains(number) != true) return
            val text = words?.text().orEmpty()
            texts.upsert(PageText(id, number, text, SearchText.fold(text)))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // The scan was deleted for good while its page was being read.
        }
    }
}
