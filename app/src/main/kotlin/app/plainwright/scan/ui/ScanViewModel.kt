package app.plainwright.scan.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import app.plainwright.scan.ScanWrightApp
import app.plainwright.scan.data.ScanDocument
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.BookFold
import app.plainwright.scan.model.CameraMode
import app.plainwright.scan.model.CardSheet
import app.plainwright.scan.model.Naming
import app.plainwright.scan.model.PageFilter
import app.plainwright.scan.model.PageOrder
import app.plainwright.scan.model.Quad
import app.plainwright.scan.model.pageNumbers
import app.plainwright.scan.model.straightenedSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val FILTER_PREVIEW_SIDE = 240

/** Longest side of an imported PDF page: about 200 dots an inch on A4. */
private const val PDF_SIDE = 2340
private const val MAX_PDF_PAGES = 200

/** One page of the scan in progress: the upright photo, where its corners are, and its filter. */
data class DraftPage(
    val id: String,
    val file: File,
    val quad: Quad,
    val filter: PageFilter = PageFilter.ORIGINAL,
    /** Goes up when the photo file itself changes (rotated), so cached pictures are made again. */
    val version: Int = 0,
    /** Where the corners started, for Reset corners: on the page if it was found, else the whole photo. */
    val start: Quad = quad,
) {
    /** True when ScanWright found the page in the photo; false when the corners started at the whole photo. */
    val found: Boolean get() = start != Quad.Full
}

/**
 * The scan in progress: pages taken or imported, until it is saved as a document or thrown away.
 * Importing and saving run here rather than on the screen, so turning the phone or leaving the app for a
 * moment doesn't stop them halfway.
 */
class ScanViewModel(app: Application) : AndroidViewModel(app) {
    private val sw = app as ScanWrightApp
    private val dao = sw.database.documents()
    private val store = sw.store
    private val settings = sw.settings

    /** Batch keeps the camera open for page after page; Single goes to the corners after each photo. */
    private val _mode = MutableStateFlow(if (settings.batch) CameraMode.BATCH else CameraMode.SINGLE)

    /** What the camera is for. Single or Batch is remembered; cards and codes are for the moment. */
    val mode: StateFlow<CameraMode> = _mode.asStateFlow()

    private val _auto = MutableStateFlow(settings.auto)
    val auto: StateFlow<Boolean> = _auto.asStateFlow()

    private val _grid = MutableStateFlow(settings.grid)
    val grid: StateFlow<Boolean> = _grid.asStateFlow()

    fun setMode(value: CameraMode) {
        _mode.value = value
        dropCard()
        if (value == CameraMode.SINGLE || value == CameraMode.BATCH) settings.batch = value == CameraMode.BATCH
    }

    fun setAuto(value: Boolean) {
        _auto.value = value
        settings.auto = value
    }

    fun setGrid(value: Boolean) {
        _grid.value = value
        settings.grid = value
    }

    private val _sound = MutableStateFlow(settings.sound)
    val sound: StateFlow<Boolean> = _sound.asStateFlow()

    fun setSound(value: Boolean) {
        _sound.value = value
        settings.sound = value
    }

    private val _pages = MutableStateFlow<List<DraftPage>>(emptyList())
    val pages: StateFlow<List<DraftPage>> = _pages.asStateFlow()

    /** The page the review shows. Kept here, so coming back from the camera opens the page just taken. */
    private val _current = MutableStateFlow(0)
    val current: StateFlow<Int> = _current.asStateFlow()

    /** True until the next new page arrives, which then becomes [current]. Set on the main thread, read by the photo worker. */
    @Volatile
    private var showNextNewPage = true

    /** Photos taken but not yet ready, so the page counter goes up the moment the shutter is pressed. */
    private val _pending = MutableStateFlow(0)
    val pending: StateFlow<Int> = _pending.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    /** How many photos of the last import couldn't be opened, until the screen has said so. */
    private val _importSkipped = MutableStateFlow(0)
    val importSkipped: StateFlow<Int> = _importSkipped.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /** The id of the document just saved, for the screen to open; null until then. */
    private val _saved = MutableStateFlow<String?>(null)
    val saved: StateFlow<String?> = _saved.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    /** The page the camera will replace instead of adding a new one, or null. */
    private val _retakeIndex = MutableStateFlow<Int?>(null)
    val retakeIndex: StateFlow<Int?> = _retakeIndex.asStateFlow()

    /** Photos are handled one at a time, so a fast run of shutter presses can't run the phone out of memory. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val oneAtATime = Dispatchers.Default.limitedParallelism(1)

    private val cache = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    init {
        // Photos left over from a scan that was never saved (the app was closed) are of no use now.
        viewModelScope.launch(Dispatchers.IO) { store.clearSession() }
    }

    /** The saved scan the pages are added to, or null for a new scan. */
    private val _target = MutableStateFlow<String?>(null)
    val target: StateFlow<String?> = _target.asStateFlow()

    /** The folder a new scan goes into, or null. */
    private var folder: String? = null

    /** Says where the pages go when they are saved: into the saved scan [target], or a new one in [folder]. */
    fun saveInto(target: String?, folder: String? = null) {
        _target.value = target
        this.folder = folder
    }

    fun startRetake(index: Int?) {
        _retakeIndex.value = index
    }

    /** Call when the camera opens: the first page it adds is the one the review will show. */
    fun showNextPage() {
        showNextNewPage = true
    }

    fun select(index: Int) {
        _current.value = index.coerceIn(0, (_pages.value.size - 1).coerceAtLeast(0))
    }

    /**
     * A photo from the camera: turned upright, shrunk to [Images.MAX_SIDE] and kept until the scan is saved.
     * Its corners start on the page's edges if they can be found, otherwise at the whole photo. All of it runs
     * on a background thread, one photo at a time.
     */
    fun addCapture(image: ImageProxy) {
        val replace = _retakeIndex.value
        _retakeIndex.value = null
        // Taking one page again is one ordinary photo, whatever the camera was for.
        val taking = if (replace != null) CameraMode.SINGLE else _mode.value
        _pending.update { it + 1 }
        viewModelScope.launch(oneAtATime) {
            try {
                val bitmap = image.use { Images.rotate(it.toBitmap(), it.imageInfo.rotationDegrees) }
                val photo = Images.scaleDown(bitmap, Images.MAX_SIDE)
                when (taking) {
                    CameraMode.BOOK -> addBook(photo)
                    CameraMode.WHITEBOARD -> addBitmap(photo, startCorners(photo), null, PageFilter.WHITEBOARD)
                    else -> addBitmap(photo, startCorners(photo), replace)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // A failed photo is simply not added.
            } finally {
                _pending.update { it - 1 }
            }
        }
    }

    /**
     * A photo of an open book, as two pages: the left one and the right one. Both keep the whole photo, so the corners of each
     * can still be moved over the fold.
     */
    private fun addBook(taken: Bitmap) {
        var photo = taken
        var book = startCorners(photo)
        var size = straightenedSize(book, photo.width, photo.height)
        // Taller than wide: the phone lay flat and didn't know it was held sideways.
        if (size.height > size.width * 1.1f && book != Quad.Full || book == Quad.Full && photo.height > photo.width) {
            photo = Images.rotate(photo, 90)
            book = book.rotatedClockwise()
            size = straightenedSize(book, photo.width, photo.height)
        }
        // About as wide as high is one page, not two: then look for the fold in the whole photo.
        if (size.width < size.height * 1.1f) book = Quad.Full
        val (left, right) = BookFold.split(book, Images.findFold(photo, book))
        addBitmap(photo.copy(Bitmap.Config.ARGB_8888, false), left, null)
        addBitmap(photo, right, null)
    }

    private var cardFront: Bitmap? = null
    private val _cardSide = MutableStateFlow(0)

    /** Which side of the card the camera waits for: 0 the front, 1 the back. */
    val cardSide: StateFlow<Int> = _cardSide.asStateFlow()

    /** Forgets the front of a card whose back never came. */
    fun dropCard() {
        cardFront = null
        _cardSide.value = 0
    }

    /**
     * One side of a card, held in the frame: cut out along its edges and straightened. The front is kept until the back is
     * there; then both go on one page, which is added like any other. [onDone] is called on the main thread once that is on
     * its way, or with an error when a photo couldn't be used.
     */
    fun addCardSide(image: ImageProxy, onDone: (finished: Boolean) -> Unit) {
        val back = _cardSide.value == 1
        _pending.update { it + 1 }
        viewModelScope.launch {
            var finished = false
            try {
                finished = withContext(oneAtATime) {
                    val photo = image.use { Images.scaleDown(Images.rotate(it.toBitmap(), it.imageInfo.rotationDegrees), Images.MAX_SIDE) }
                    val guide = CardSheet.guide(photo.width, photo.height)
                    val side = Images.straighten(photo, CardSheet.edges(runCatching { Images.findPage(photo) }.getOrNull(), guide))
                    photo.recycle()
                    val front = cardFront
                    if (!back || front == null) {
                        cardFront = side
                        false
                    } else {
                        addBitmap(Images.cardSheet(front, side), Quad.Full, null)
                        true
                    }
                }
                if (finished) dropCard() else if (cardFront != null) _cardSide.value = 1
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // The same side can simply be taken again.
            } finally {
                _pending.update { it - 1 }
                onDone(finished)
            }
        }
    }

    /** Why a PDF couldn't be imported, until the screen has said so. */
    enum class PdfProblem { LOCKED, UNREADABLE }

    private val _pdfProblem = MutableStateFlow<PdfProblem?>(null)
    val pdfProblem: StateFlow<PdfProblem?> = _pdfProblem.asStateFlow()

    fun pdfProblemShown() {
        _pdfProblem.value = null
    }

    /** Every page of the PDF at [uri] as a page of the scan. Android draws them; pages past [MAX_PDF_PAGES] are left out. */
    fun importPdf(uri: Uri) {
        _importing.value = true
        showNextNewPage = true
        viewModelScope.launch {
            try {
                withContext(oneAtATime) {
                    val file = store.newSessionFile("import.pdf")
                    try {
                        file.parentFile?.mkdirs()
                        // A copy of its own, because Android can only draw from a file it can jump around in.
                        val input = getApplication<Application>().contentResolver.openInputStream(uri) ?: error("Can't open the file")
                        input.use { from -> file.outputStream().use { from.copyTo(it) } }
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                            PdfRenderer(descriptor).use { pdf ->
                                for (i in 0 until minOf(pdf.pageCount, MAX_PDF_PAGES)) {
                                    ensureActive()
                                    addBitmap(pdf.openPage(i).use(::drawn), Quad.Full, null)
                                }
                                if (pdf.pageCount == 0) _pdfProblem.value = PdfProblem.UNREADABLE
                            }
                        }
                    } finally {
                        file.delete()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                // What Android says for a PDF that needs a password.
                _pdfProblem.value = PdfProblem.LOCKED
            } catch (_: Throwable) {
                _pdfProblem.value = PdfProblem.UNREADABLE
            } finally {
                _importing.value = false
            }
        }
    }

    private fun drawn(page: PdfRenderer.Page): Bitmap {
        val scale = PDF_SIDE.toFloat() / maxOf(page.width, page.height, 1)
        val bitmap = Bitmap.createBitmap(
            (page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888,
        )
        // Paper is white, but a PDF page without a background is see-through.
        bitmap.eraseColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        return bitmap
    }

    /**
     * Photos picked from the gallery or shared from another app. Their corners start on the page's edges, as for
     * camera photos; a photo with no page in it (or one already cropped to the page) starts at the whole photo.
     * [importing] is true until they are all in.
     */
    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _importing.value = true
        showNextNewPage = true
        viewModelScope.launch {
            try {
                val resolver = getApplication<Application>().contentResolver
                var added = 0
                withContext(oneAtATime) {
                    for (uri in uris) {
                        runCatching {
                            val photo = Images.decodeUri(resolver, uri, Images.MAX_SIDE)
                            addBitmap(photo, startCorners(photo), null)
                            added++
                        }
                    }
                }
                _importSkipped.value = uris.size - added
            } finally {
                _importing.value = false
            }
        }
    }

    fun importNoticeShown() {
        _importSkipped.value = 0
    }

    /** Where the corners start on a new photo: on the page if it can be found, else the whole photo. */
    private fun startCorners(photo: Bitmap): Quad = runCatching { Images.findPage(photo) }.getOrNull() ?: Quad.Full

    private fun addBitmap(bitmap: Bitmap, quad: Quad, replace: Int?, filter: PageFilter = PageFilter.ORIGINAL) {
        val id = UUID.randomUUID().toString()
        val file = store.newSessionFile("$id.jpg")
        Images.saveJpeg(bitmap, file, quality = 92)
        bitmap.recycle()
        val page = DraftPage(id, file, quad, filter)
        var shown: Int? = null
        _pages.update { list ->
            if (replace != null && replace in list.indices) {
                list[replace].file.delete()
                shown = replace
                list.toMutableList().also { it[replace] = page }
            } else {
                if (showNextNewPage) shown = list.size
                list + page
            }
        }
        shown?.let {
            showNextNewPage = false
            _current.value = it
        }
    }

    fun setQuad(index: Int, quad: Quad) = updatePage(index) { it.copy(quad = quad) }

    fun setFilter(index: Int, filter: PageFilter) = updatePage(index) { it.copy(filter = filter) }

    fun setFilterForAll(filter: PageFilter) = _pages.update { list -> list.map { it.copy(filter = filter) } }

    fun delete(index: Int) {
        _pages.update { list ->
            if (index !in list.indices) return@update list
            list[index].file.delete()
            list.toMutableList().also { it.removeAt(index) }
        }
        // The page after the deleted one takes its place; after the last page, the one before it.
        select(_current.value)
    }

    /** Turns the page a quarter turn clockwise; its corners turn with it. */
    fun rotate(index: Int) {
        val page = _pages.value.getOrNull(index) ?: return
        viewModelScope.launch(oneAtATime) {
            val bitmap = Images.decodeFile(page.file, Images.MAX_SIDE) ?: return@launch
            Images.saveJpeg(Images.rotate(bitmap, 90), page.file, quality = 92)
            _pages.update { list ->
                list.map {
                    if (it.id != page.id) it
                    else it.copy(quad = it.quad.rotatedClockwise(), start = it.start.rotatedClockwise(), version = it.version + 1)
                }
            }
        }
    }

    private fun updatePage(index: Int, change: (DraftPage) -> DraftPage) = _pages.update { list ->
        if (index !in list.indices) list else list.toMutableList().also { it[index] = change(it[index]) }
    }

    /** The upright photo, for the crop screen. */
    suspend fun photo(page: DraftPage): Bitmap? = cached("photo:${page.id}:${page.version}") {
        Images.decodeFile(page.file, Images.PREVIEW_SIDE)
    }

    /** The page as it will be saved: straightened and filtered. */
    suspend fun result(page: DraftPage): Bitmap? = cached("result:${page.id}:${page.version}:${page.quad}:${page.filter}") {
        photo(page)?.let { Images.finish(it, page.quad, page.filter, Images.PREVIEW_SIDE) }
    }

    /** A small picture of the page with [filter], for the filter tiles. */
    suspend fun filterPreview(page: DraftPage, filter: PageFilter): Bitmap? =
        cached("filter:${page.id}:${page.version}:${page.quad}:$filter") {
            photo(page)?.let { Images.finish(it, page.quad, filter, FILTER_PREVIEW_SIDE) }
        }

    private suspend fun cached(key: String, make: suspend () -> Bitmap?): Bitmap? {
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.Default) { make() }?.also { cache.put(key, it) }
    }

    /**
     * Saves every page full size as a new document, or adds them to the end of the one in [target]. When it is done,
     * [saved] holds its id, or [saveFailed] turns true. The scan in progress stays until [discard], so the screen can move on first.
     */
    fun save() {
        val pages = _pages.value
        if (pages.isEmpty() || _saving.value) return
        _saving.value = true
        val into = _target.value
        val inFolder = folder
        viewModelScope.launch {
            // Deleted meanwhile, or in the Trash: then the pages become a scan of their own rather than vanish with it.
            val old = into?.let { dao.get(it) }?.takeIf { it.deletedAt == null }
            val id = old?.id ?: UUID.randomUUID().toString()
            val first = if (old == null) 1 else store.nextNumber(old)
            // Once the pages are part of a scan they stay, whatever happens after: closing ScanWright in that very
            // moment also ends up in the catch below.
            var stored = false
            fun undo() {
                if (stored) return
                if (old == null) store.delete(id) else pages.indices.forEach { store.deletePage(id, first + it) }
            }
            try {
                withContext(oneAtATime) {
                    pages.forEachIndexed { i, page ->
                        val photo = Images.decodeFile(page.file, Images.MAX_SIDE) ?: error("Missing page")
                        val done = Images.finish(photo, page.quad, page.filter)
                        photo.recycle()
                        Images.saveJpeg(done, store.page(id, first + i))
                        if (i == 0 && old == null) Images.saveJpeg(Images.scaleDown(done, Images.THUMB_SIDE), store.thumbnail(id), quality = 80)
                        done.recycle()
                    }
                    val now = System.currentTimeMillis()
                    if (old == null) {
                        val name = Naming.newScanName(now, dao.allNames())
                        dao.upsert(ScanDocument(id, name, pages.size, createdAt = now, updatedAt = now, folderId = inFolder))
                    } else {
                        // The files are all there; one write makes them part of the scan.
                        sw.database.withTransaction {
                            val order = (dao.get(id) ?: error("The scan is gone")).pageNumbers + pages.indices.map { first + it }
                            dao.setPages(id, order.size, PageOrder.encode(order), now)
                        }
                    }
                    stored = true
                }
                // Read the new pages' text in the background, so the scan can be found by it.
                sw.textRecognition.catchUp()
                _saved.value = id
            } catch (e: CancellationException) {
                undo()
                throw e
            } catch (_: Throwable) {
                undo()
                _saveFailed.value = true
            } finally {
                _saving.value = false
            }
        }
    }

    fun saveFailedShown() {
        _saveFailed.value = false
    }

    /** Throws the scan in progress away. */
    fun discard() {
        _pages.value.forEach { it.file.delete() }
        _pages.value = emptyList()
        _retakeIndex.value = null
        dropCard()
        _current.value = 0
        _saved.value = null
        showNextNewPage = true
        cache.evictAll()
    }
}
