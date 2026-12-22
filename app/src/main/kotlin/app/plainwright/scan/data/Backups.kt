package app.plainwright.scan.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import app.plainwright.scan.BuildConfig
import app.plainwright.scan.R
import app.plainwright.scan.image.Images
import app.plainwright.scan.model.Addition
import app.plainwright.scan.model.Backup
import app.plainwright.scan.model.BackupContents
import app.plainwright.scan.model.BackupScan
import app.plainwright.scan.model.BackupText
import app.plainwright.scan.model.ReadResult
import app.plainwright.scan.model.SearchText
import app.plainwright.scan.model.pageNumbers
import app.plainwright.scan.model.planRestore
import app.plainwright.scan.model.toDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileNotFoundException
import java.io.OutputStream

/** What a backup or restore is doing now, for the box on screen. [total] is 0 while that isn't known. */
data class BackupWork(val saving: Boolean, val done: Int = 0, val total: Int = 0)

/** A backup that has been read and waits for the person to confirm or cancel. */
data class PendingRestore(val uri: Uri, val contents: BackupContents)

/**
 * Saves every scan to one file and brings it back. Belongs to the app, not a screen, so turning the phone or leaving
 * the list doesn't stop it halfway. One thing at a time: a second start while busy does nothing.
 */
class Backups(
    private val context: Context,
    private val database: ScanDatabase,
    private val store: PageStore,
    private val onRestored: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resources get() = context.resources
    private val resolver get() = context.contentResolver

    private val _work = MutableStateFlow<BackupWork?>(null)
    val work: StateFlow<BackupWork?> = _work.asStateFlow()

    private val _pending = MutableStateFlow<PendingRestore?>(null)
    val pending: StateFlow<PendingRestore?> = _pending.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)

    /** One line to show after a backup or restore, ready to read. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** Writes every scan, trashed ones too, into the file the person just created. */
    fun save(uri: Uri) = run(BackupWork(saving = true)) {
        try {
            val all = database.documents().all()
            // A scan whose pictures have gone missing can't be backed up, but mustn't stop the others.
            val whole = all.filter { doc -> store.pages(doc).all { it.isFile } }
            val scans = whole.map { it.toBackup() }
            val numbers = whole.associate { it.id to it.pageNumbers }
            _work.value = BackupWork(saving = true, total = scans.size)
            val list = Backup.write(scans, BuildConfig.VERSION_NAME, System.currentTimeMillis(), database.documents().folders())
            openForWriting(uri).use { output ->
                BackupArchive.write(output, list, scans, store::folder, { numbers.getValue(it.id) }) { done ->
                    _work.value = BackupWork(saving = true, done = done, total = scans.size)
                }
            }
            val missing = all.size - scans.size
            val saved = resources.getQuantityString(R.plurals.backup_saved, scans.size, scans.size)
            if (missing == 0) saved else saved + " " + resources.getQuantityString(R.plurals.backup_missing, missing, missing)
        } catch (_: Throwable) {
            // Half a backup looks like a whole one in a file list, so it doesn't stay.
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            context.getString(R.string.backup_failed)
        }
    }

    private suspend fun ScanDocument.toBackup() = BackupScan(
        id = id,
        name = name,
        pageCount = pageCount,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        folderId = folderId,
        pagesUpdatedAt = pagesUpdatedAt,
        // Numbered as the pages are in the backup: in the order they show.
        texts = pageNumbers.let { order ->
            database.texts().forDocument(id).filter { it.page in order }.map { BackupText(order.indexOf(it.page) + 1, it.text) }
        },
    )

    /** Reads the list in a backup the person picked. Nothing changes until [restore]. */
    fun open(uri: Uri) = run(BackupWork(saving = false)) {
        val read = try {
            BackupArchive.readList(resolver.openInputStream(uri) ?: error("Can't open the file"))
        } catch (_: Throwable) {
            null
        }
        when (read) {
            null -> context.getString(R.string.restore_cant_open)
            ReadResult.NotABackup -> context.getString(R.string.restore_not_backup)
            ReadResult.OtherApp -> context.getString(R.string.restore_other_app)
            ReadResult.NewerFormat -> context.getString(R.string.restore_newer)
            ReadResult.Damaged -> context.getString(R.string.restore_damaged)
            is ReadResult.Ok -> if (read.contents.scans.isEmpty()) {
                context.getString(R.string.restore_empty)
            } else {
                _pending.value = PendingRestore(uri, read.contents)
                null
            }
        }
    }

    fun cancelRestore() {
        _pending.value = null
    }

    /** Adds the waiting backup's scans to the ones on the phone. Never deletes any. */
    fun restore() {
        val pending = _pending.value ?: return
        _pending.value = null
        run(BackupWork(saving = false)) {
            var installed = 0
            var renamed = 0
            var wanted = 0
            var same = 0
            try {
                val plan = planRestore(database.documents().all(), pending.contents, database.documents().folders())
                if (plan.folders.isNotEmpty()) database.documents().upsertFolders(plan.folders)
                wanted = plan.add.size
                same = plan.unchanged
                plan.rename.forEach {
                    database.documents().rename(it.id, it.name, it.updatedAt)
                    renamed++
                }
                _work.value = BackupWork(saving = false, total = wanted)
                if (wanted > 0) {
                    val input = resolver.openInputStream(pending.uri) ?: error("Can't open the file")
                    BackupArchive.extract(input, plan.add, store.restoring, ::isPicture) { scan, folder ->
                        install(scan, folder).also {
                            if (it) installed++
                            _work.value = BackupWork(saving = false, done = installed, total = wanted)
                        }
                    }
                }
            } catch (_: Throwable) {
                // What was added before the trouble is complete and stays; the message says how much that is.
            }
            // Pages whose text wasn't in the backup are read now.
            if (installed > 0) onRestored()
            when {
                installed < wanted && installed == 0 -> context.getString(R.string.restore_failed)
                installed < wanted -> context.getString(R.string.restore_partly, installed, wanted)
                installed + renamed == 0 -> context.getString(R.string.restore_nothing_new)
                else -> resources.getQuantityString(R.plurals.restore_done, installed, installed, renamed + same)
            }
        }
    }

    /** Moves one unpacked scan into place, then lists it. The order matters: a scan is never listed without its pages. */
    private suspend fun install(addition: Addition, unpacked: File): Boolean = try {
        val scan = addition.scan
        val id = addition.id
        thumbnail(File(unpacked, "1.jpg"), File(unpacked, "thumb.jpg"))
        val folder = store.folder(id)
        // Only a leftover: the phone's list doesn't have this scan.
        folder.deleteRecursively()
        folder.parentFile?.mkdirs()
        if (!unpacked.renameTo(folder)) {
            false
        } else {
            try {
                // A page with text but no word positions is read again, or its PDFs would never carry the text.
                val texts = scan.texts.filter {
                    it.page in 1..scan.pageCount && (it.text.isBlank() || store.words(id, it.page).isFile)
                }
                database.withTransaction {
                    database.documents().upsert(addition.toDocument(System.currentTimeMillis()))
                    texts.forEach { database.texts().upsert(PageText(id, it.page, it.text, SearchText.fold(it.text))) }
                }
                true
            } catch (e: Exception) {
                store.delete(id)
                false
            }
        }
    } catch (_: Exception) {
        false
    }

    private fun thumbnail(page: File, target: File) {
        val picture = Images.decodeFile(page, Images.THUMB_SIDE) ?: error("Can't open page 1")
        Images.saveJpeg(picture, target, quality = 80)
        picture.recycle()
    }

    private fun isPicture(file: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth > 0 && bounds.outHeight > 0
    }

    private fun run(start: BackupWork, block: suspend () -> String?) {
        if (!_work.compareAndSet(null, start)) return
        scope.launch {
            val message = try {
                block()
            } finally {
                _work.value = null
            }
            if (message != null) _messages.send(message)
        }
    }

    /**
     * Opens the chosen file for writing from the start. "wt" empties it first: some file apps ignore that a plain
     * "w" should, and a shorter backup over a longer file would end in leftover bytes. A few file apps don't know
     * "wt", so those get "w".
     */
    private fun openForWriting(uri: Uri): OutputStream {
        val stream = try {
            resolver.openOutputStream(uri, "wt")
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: FileNotFoundException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
        return stream ?: resolver.openOutputStream(uri, "w") ?: error("No file to write to")
    }
}
