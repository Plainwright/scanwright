package app.plainwright.scan.ui

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import app.plainwright.scan.ScanWrightApp
import app.plainwright.scan.data.Folder
import app.plainwright.scan.data.PageText
import app.plainwright.scan.data.ScanDocument
import app.plainwright.scan.data.TextMatch
import app.plainwright.scan.image.Images
import app.plainwright.scan.image.PdfWriter
import app.plainwright.scan.model.Folders
import app.plainwright.scan.model.Naming
import app.plainwright.scan.model.PageOrder
import app.plainwright.scan.model.PageWords
import app.plainwright.scan.model.SearchText
import app.plainwright.scan.model.SortOrder
import app.plainwright.scan.model.Trash
import app.plainwright.scan.model.ViewMode
import app.plainwright.scan.model.arrange
import app.plainwright.scan.model.pageNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** How many scans one query deletes at most (SQLite on Android 9 to 11 takes up to 999 values). */
private const val DELETE_BATCH = 500

/** The scans list, one scan's pages and their text, the Trash, and turning a scan into a PDF. */
@OptIn(ExperimentalCoroutinesApi::class)
class DocumentsViewModel(app: Application) : AndroidViewModel(app) {
    private val sw = app as ScanWrightApp
    private val dao = sw.database.documents()
    private val texts = sw.database.texts()
    val store = sw.store
    val backups = sw.backups

    /** The languages text is read in. */
    val textLanguages = sw.textLanguages

    /** Reads every saved page again, in the languages chosen now. */
    fun readAllAgain() = sw.textRecognition.readAllAgain()

    private val settings = sw.settings

    private val _sort = MutableStateFlow(settings.sort)
    val sort: StateFlow<SortOrder> = _sort.asStateFlow()
    private val _view = MutableStateFlow(settings.view)
    val view: StateFlow<ViewMode> = _view.asStateFlow()
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _folder = MutableStateFlow<String?>(null)

    /** The folder that is open, or null for all scans. ScanWright always starts with all of them. */
    val folder: StateFlow<String?> = _folder.asStateFlow()

    /** Every folder, by name. */
    val folders: StateFlow<List<Folder>> =
        dao.observeFolders().map { Folders.ordered(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Every scan not in the Trash, for counting. Null until loaded, so the empty state doesn't flash. */
    val documents: StateFlow<List<ScanDocument>?> =
        dao.observeDocuments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Pages whose read text holds the search, updated as more pages are read. */
    private val textMatches: Flow<List<TextMatch>> = _query.flatMapLatest { query ->
        val pattern = SearchText.likePattern(query)
        if (pattern == null) flowOf(emptyList()) else texts.observeMatches(pattern)
    }

    /** The scans to show: searched by name and by the text on their pages, and sorted. */
    val shown: StateFlow<List<ScanDocument>?> =
        combine(dao.observeDocuments(), _sort, _query, textMatches, _folder) { all, sort, query, matches, folder ->
            arrange(all, sort, query, matches.mapTo(HashSet()) { it.documentId }, folder)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** For each scan found by its text, a short piece of that text around the search, to show under its name. */
    val snippets: StateFlow<Map<String, String>> =
        combine(textMatches, _query) { matches, query ->
            buildMap {
                for (match in matches) {
                    if (containsKey(match.documentId)) continue
                    SearchText.snippet(match.text, query)?.let { put(match.documentId, it) }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The text read on each page of a scan so far. A page not read yet has no entry. */
    fun observeText(id: String): Flow<List<PageText>> = texts.observe(id)

    /** True when text recognition couldn't start on this phone. */
    val textUnavailable: StateFlow<Boolean> = sw.textRecognition.unavailable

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
            // Left behind if ScanWright was closed in the middle of restoring a backup.
            if (backups.work.value == null) store.restoring.deleteRecursively()
        }
    }

    fun rename(id: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { dao.rename(id, clean, System.currentTimeMillis()) }
    }

    fun openFolder(id: String?) {
        _folder.value = id
    }

    /** Makes a folder and returns its id straight away, so scans can be put in it. */
    fun createFolder(name: String): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        viewModelScope.launch { dao.upsertFolders(listOf(Folder(id, name.trim(), createdAt = now, updatedAt = now))) }
        return id
    }

    fun renameFolder(id: String, name: String) =
        viewModelScope.launch { dao.renameFolder(id, name.trim(), System.currentTimeMillis()) }

    /** Deletes a folder. Its scans are kept, in no folder. */
    fun deleteFolder(id: String) {
        if (_folder.value == id) _folder.value = null
        viewModelScope.launch {
            sw.database.withTransaction {
                dao.emptyFolder(id)
                dao.deleteFolder(id)
            }
        }
    }

    fun setFolder(ids: Collection<String>, folderId: String?) =
        viewModelScope.launch { sw.database.withTransaction { ids.forEach { dao.setFolder(it, folderId) } } }

    suspend fun get(id: String): ScanDocument? = dao.get(id)

    /**
     * Saves how the pages were arranged: [after] is the order now, and pages of [before] left out of it are deleted. The
     * order is stored first, in one go; only then do files go, so stopping halfway can't leave a scan missing a page.
     */
    suspend fun savePages(id: String, before: List<Int>, after: List<Int>): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        runCatching {
            var old = emptyList<Int>()
            var new = emptyList<Int>()
            sw.database.withTransaction {
                old = dao.get(id)?.pageNumbers ?: error("The scan is gone")
                new = PageOrder.merged(old, before, after)
                check(new.isNotEmpty())
                dao.setPages(id, new.size, PageOrder.encode(new), System.currentTimeMillis())
                (old - new.toSet()).forEach { texts.delete(id, it) }
            }
            (old - new.toSet()).forEach { store.deletePage(id, it) }
            if (old.first() != new.first()) {
                runCatching {
                    val first = Images.decodeFile(store.page(id, new.first()), Images.THUMB_SIDE) ?: error("No first page")
                    Images.saveJpeg(first, store.thumbnail(id), quality = 80)
                    first.recycle()
                }
            }
        }.isSuccess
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
            file.outputStream().use { PdfWriter.write(pdfPages(document), it) }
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
            resolver.openOutputStream(target, "wt")?.use { PdfWriter.write(pdfPages(document), it) } ?: error("No stream")
        }.isSuccess
    }

    /** Each page's picture, with the words read on it (if any yet) for the PDF's hidden text. */
    private fun pdfPages(document: ScanDocument): List<PdfWriter.Page> =
        document.pageNumbers.map { n ->
            val words = store.words(document.id, n).takeIf { it.isFile }?.let { runCatching { PageWords.decode(it.readText()) }.getOrNull() }
            PdfWriter.Page(store.page(document.id, n), words)
        }
}
