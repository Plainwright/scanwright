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
import app.plainwright.scan.model.SortOrder
import app.plainwright.scan.model.Trash
import app.plainwright.scan.model.ViewMode
import app.plainwright.scan.model.arrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** How many scans one query deletes at most (SQLite on Android 9 to 11 takes up to 999 values). */
private const val DELETE_BATCH = 500

/** The scans list, one scan's pages, the Trash, and turning a scan into a PDF. */
class DocumentsViewModel(app: Application) : AndroidViewModel(app) {
    private val sw = app as ScanWrightApp
    private val dao = sw.database.documents()
    val store = sw.store

    private val settings = sw.settings

    private val _sort = MutableStateFlow(settings.sort)
    val sort: StateFlow<SortOrder> = _sort.asStateFlow()
    private val _view = MutableStateFlow(settings.view)
    val view: StateFlow<ViewMode> = _view.asStateFlow()
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Every scan not in the Trash, for counting. Null until loaded, so the empty state doesn't flash. */
    val documents: StateFlow<List<ScanDocument>?> =
        dao.observeDocuments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The scans to show: searched and sorted. */
    val shown: StateFlow<List<ScanDocument>?> =
        combine(dao.observeDocuments(), _sort, _query) { all, sort, query -> arrange(all, sort, query) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setSort(value: SortOrder) {
        _sort.value = value
        settings.sort = value
    }

    fun setView(value: ViewMode) {
        _view.value = value
        settings.view = value
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    val trash: StateFlow<List<ScanDocument>?> =
        dao.observeTrash().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun observe(id: String): Flow<ScanDocument?> = dao.observe(id)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            deleteFiles(dao.trashedBefore(Trash.cutoff(System.currentTimeMillis())))
            store.shared.deleteRecursively()
        }
    }

    fun rename(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { dao.rename(id, clean, System.currentTimeMillis()) }
    }

    fun moveToTrash(id: String) = moveToTrash(listOf(id))

    fun moveToTrash(ids: Collection<String>) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        ids.forEach { dao.moveToTrash(it, now) }
    }

    fun restore(id: String) = restore(listOf(id))

    fun restore(ids: Collection<String>) = viewModelScope.launch { ids.forEach { dao.restore(it) } }

    fun deleteForever(id: String) = viewModelScope.launch(Dispatchers.IO) { deleteFiles(listOf(id)) }

    fun emptyTrash() = viewModelScope.launch(Dispatchers.IO) { deleteFiles(dao.trashedIds()) }

    private suspend fun deleteFiles(ids: List<String>) {
        if (ids.isEmpty()) return
        // In batches: Android 9 to 11 allow at most 999 values in one query, and a full Trash can hold more.
        ids.chunked(DELETE_BATCH).forEach { dao.deleteForever(it) }
        ids.forEach(store::delete)
    }

    /** Makes one PDF per scan in the app's cache and returns links other apps may read, for the share sheet. */
    suspend fun pdfsForSharing(documents: List<ScanDocument>): List<Uri> = withContext(Dispatchers.IO) {
        val folder = freshShareFolder()
        val names = Naming.distinctFileNames(documents.map { Naming.pdfFileName(it.name) })
        documents.zip(names).map { (document, name) ->
            val file = File(folder, name)
            file.outputStream().use { PdfWriter.write(store.pages(document), it) }
            linkFor(file)
        }
    }

    /** Copies of every page as JPG pictures, named after their scan, with links for the share sheet. */
    suspend fun picturesForSharing(documents: List<ScanDocument>): List<Uri> = withContext(Dispatchers.IO) {
        val folder = freshShareFolder()
        val pages = documents.flatMap { document ->
            store.pages(document).mapIndexed { i, page -> page to Naming.pictureFileName(document.name, i + 1, document.pageCount) }
        }
        val names = Naming.distinctFileNames(pages.map { it.second })
        pages.zip(names).map { (page, name) ->
            val copy = File(folder, name)
            page.first.copyTo(copy, overwrite = true)
            linkFor(copy)
        }
    }

    private fun freshShareFolder(): File {
        store.shared.deleteRecursively()
        store.shared.mkdirs()
        return store.shared
    }

    private fun linkFor(file: File): Uri {
        val context = getApplication<Application>()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Writes the PDF to a place the person chose with the system file picker. */
    suspend fun savePdf(document: ScanDocument, target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            resolver.openOutputStream(target, "wt")?.use { PdfWriter.write(store.pages(document), it) } ?: error("No stream")
        }.isSuccess
    }
}
