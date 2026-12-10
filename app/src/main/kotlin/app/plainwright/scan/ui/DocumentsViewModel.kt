package app.plainwright.scan.ui

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.plainwright.scan.ScanWrightApp
import app.plainwright.scan.data.ScanDocument
import app.plainwright.scan.image.PdfWriter
import app.plainwright.scan.model.Naming
import app.plainwright.scan.model.Trash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The scans list, one scan's pages, the Trash, and turning a scan into a PDF. */
class DocumentsViewModel(app: Application) : AndroidViewModel(app) {
    private val sw = app as ScanWrightApp
    private val dao = sw.database.documents()
    val store = sw.store

    /** Null until the list has loaded, so the empty state doesn't flash. */
    val documents: StateFlow<List<ScanDocument>?> =
        dao.observeDocuments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val trash: StateFlow<List<ScanDocument>?> =
        dao.observeTrash().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun observe(id: String): Flow<ScanDocument?> = dao.observe(id)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            deleteFiles(dao.trashedBefore(Trash.cutoff(System.currentTimeMillis())))
            store.pdfs.deleteRecursively()
        }
    }

    fun rename(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { dao.rename(id, clean, System.currentTimeMillis()) }
    }

    fun moveToTrash(id: String) = viewModelScope.launch { dao.moveToTrash(id, System.currentTimeMillis()) }

    fun restore(id: String) = viewModelScope.launch { dao.restore(id) }

    fun deleteForever(id: String) = viewModelScope.launch(Dispatchers.IO) { deleteFiles(listOf(id)) }

    fun emptyTrash() = viewModelScope.launch(Dispatchers.IO) { deleteFiles(dao.trashedIds()) }

    private suspend fun deleteFiles(ids: List<String>) {
        if (ids.isEmpty()) return
        dao.deleteForever(ids)
        ids.forEach(store::delete)
    }

    /** Makes the PDF in the app's cache and returns a link other apps may read, for the share sheet. */
    suspend fun pdfForSharing(document: ScanDocument): Uri = withContext(Dispatchers.IO) {
        store.pdfs.deleteRecursively()
        store.pdfs.mkdirs()
        val file = File(store.pdfs, Naming.pdfFileName(document.name))
        file.outputStream().use { PdfWriter.write(store.pages(document), it) }
        val context = getApplication<Application>()
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Writes the PDF to a place the person chose with the system file picker. */
    suspend fun savePdf(document: ScanDocument, target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            resolver.openOutputStream(target, "wt")?.use { PdfWriter.write(store.pages(document), it) } ?: error("No stream")
        }.isSuccess
    }
}
