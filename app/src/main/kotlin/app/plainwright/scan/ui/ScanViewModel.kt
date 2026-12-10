package app.plainwright.scan.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.plainwright.scan.ScanWrightApp
import app.plainwright.scan.data.ScanDocument
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.Naming
import app.plainwright.scan.model.PageFilter
import app.plainwright.scan.model.Quad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val FILTER_PREVIEW_SIDE = 240

/** One page of the scan in progress: the upright photo, where its corners are, and its filter. */
data class DraftPage(
    val id: String,
    val file: File,
    val quad: Quad,
    val filter: PageFilter = PageFilter.ORIGINAL,
    /** Goes up when the photo file itself changes (rotated), so cached pictures are made again. */
    val version: Int = 0,
)

/** The scan in progress: pages taken or imported, until it is saved as a document or thrown away. */
class ScanViewModel(app: Application) : AndroidViewModel(app) {
    private val sw = app as ScanWrightApp
    private val dao = sw.database.documents()
    private val store = sw.store
    private val settings = sw.settings

    /** Batch keeps the camera open for page after page; Single goes to the corners after each photo. */
    private val _batch = MutableStateFlow(settings.batch)
    val batch: StateFlow<Boolean> = _batch.asStateFlow()

    private val _grid = MutableStateFlow(settings.grid)
    val grid: StateFlow<Boolean> = _grid.asStateFlow()

    fun setBatch(value: Boolean) {
        _batch.value = value
        settings.batch = value
    }

    fun setGrid(value: Boolean) {
        _grid.value = value
        settings.grid = value
    }

    private val _pages = MutableStateFlow<List<DraftPage>>(emptyList())
    val pages: StateFlow<List<DraftPage>> = _pages.asStateFlow()

    /** Photos taken but not yet ready, so the page counter goes up the moment the shutter is pressed. */
    private val _pending = MutableStateFlow(0)
    val pending: StateFlow<Int> = _pending.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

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

    fun startRetake(index: Int?) {
        _retakeIndex.value = index
    }

    /** A photo from the camera: turned upright, shrunk to [Images.MAX_SIDE] and kept until the scan is saved. */
    fun addCapture(image: ImageProxy) {
        val replace = _retakeIndex.value
        _retakeIndex.value = null
        _pending.update { it + 1 }
        viewModelScope.launch(oneAtATime) {
            try {
                val bitmap = image.use { Images.rotate(it.toBitmap(), it.imageInfo.rotationDegrees) }
                addBitmap(Images.scaleDown(bitmap, Images.MAX_SIDE), Quad.inset(), replace)
            } catch (_: Throwable) {
                // A failed photo is simply not added.
            } finally {
                _pending.update { it - 1 }
            }
        }
    }

    /** Photos picked from the gallery. Their corners start at the whole photo, as they are often cropped already. */
    suspend fun import(uris: List<Uri>): Int = withContext(oneAtATime) {
        val resolver = getApplication<Application>().contentResolver
        var added = 0
        for (uri in uris) {
            runCatching {
                addBitmap(Images.decodeUri(resolver, uri, Images.MAX_SIDE), Quad.Full, null)
                added++
            }
        }
        added
    }

    private fun addBitmap(bitmap: Bitmap, quad: Quad, replace: Int?) {
        val id = UUID.randomUUID().toString()
        val file = store.newSessionFile("$id.jpg")
        Images.saveJpeg(bitmap, file, quality = 92)
        bitmap.recycle()
        val page = DraftPage(id, file, quad)
        _pages.update { list ->
            if (replace != null && replace in list.indices) {
                list[replace].file.delete()
                list.toMutableList().also { it[replace] = page }
            } else {
                list + page
            }
        }
    }

    fun setQuad(index: Int, quad: Quad) = updatePage(index) { it.copy(quad = quad) }

    fun setFilter(index: Int, filter: PageFilter) = updatePage(index) { it.copy(filter = filter) }

    fun setFilterForAll(filter: PageFilter) = _pages.update { list -> list.map { it.copy(filter = filter) } }

    fun delete(index: Int) = _pages.update { list ->
        if (index !in list.indices) return@update list
        list[index].file.delete()
        list.toMutableList().also { it.removeAt(index) }
    }

    /** Turns the page a quarter turn clockwise; its corners turn with it. */
    fun rotate(index: Int) {
        val page = _pages.value.getOrNull(index) ?: return
        viewModelScope.launch(oneAtATime) {
            val bitmap = Images.decodeFile(page.file, Images.MAX_SIDE) ?: return@launch
            Images.saveJpeg(Images.rotate(bitmap, 90), page.file, quality = 92)
            _pages.update { list ->
                list.map { if (it.id == page.id) it.copy(quad = it.quad.rotatedClockwise(), version = it.version + 1) else it }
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
     * Saves every page full size as a new document and returns its id, or null if it couldn't be saved.
     * The scan in progress stays until [discard], so the screen can move on first.
     */
    suspend fun save(): String? {
        val pages = _pages.value
        if (pages.isEmpty() || _saving.value) return null
        _saving.value = true
        val id = UUID.randomUUID().toString()
        return try {
            withContext(oneAtATime) {
                pages.forEachIndexed { i, page ->
                    val photo = Images.decodeFile(page.file, Images.MAX_SIDE) ?: error("Missing page")
                    val done = Images.finish(photo, page.quad, page.filter)
                    photo.recycle()
                    Images.saveJpeg(done, store.page(id, i + 1))
                    if (i == 0) Images.saveJpeg(Images.scaleDown(done, Images.THUMB_SIDE), store.thumbnail(id), quality = 80)
                    done.recycle()
                }
                val now = System.currentTimeMillis()
                val name = Naming.newScanName(now, dao.allNames())
                dao.upsert(ScanDocument(id, name, pages.size, createdAt = now, updatedAt = now))
            }
            id
        } catch (_: Throwable) {
            store.delete(id)
            null
        } finally {
            _saving.value = false
        }
    }

    /** Throws the scan in progress away. */
    fun discard() = clear()

    private fun clear() {
        _pages.value.forEach { it.file.delete() }
        _pages.value = emptyList()
        _retakeIndex.value = null
        cache.evictAll()
    }
}
