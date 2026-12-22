package app.plainwright.scan.data

import android.content.Context
import java.io.File

/**
 * Where the pictures live, all inside the app's own storage:
 * saved pages and where their words sit in `files/documents/<id>/`, photos of a scan in progress in `cache/session/`,
 * PDFs and pictures made for sharing in `cache/share/`, and scans being restored in `files/restoring/`. The text recognition model is copied to `files/tessdata/`.
 */
class PageStore(context: Context) {
    private val documents = File(context.filesDir, "documents")
    val session = File(context.cacheDir, "session")
    val shared = File(context.cacheDir, "share")

    /** Scans being unpacked from a backup. Next to [documents], so a finished one is moved there, not copied. */
    val restoring = File(context.filesDir, "restoring")

    fun folder(id: String) = File(documents, id)

    /** Page [number], counted from 1. */
    fun page(id: String, number: Int) = File(folder(id), "$number.jpg")

    fun pages(document: ScanDocument): List<File> = (1..document.pageCount).map { page(document.id, it) }

    fun thumbnail(id: String) = File(folder(id), "thumb.jpg")

    /** Where each word read on page [number] sits, for the hidden text in PDFs. See [app.plainwright.scan.model.PageWords]. */
    fun words(id: String, number: Int) = File(folder(id), "$number.words")

    fun delete(id: String) {
        folder(id).deleteRecursively()
    }

    fun newSessionFile(name: String): File {
        session.mkdirs()
        return File(session, name)
    }

    fun clearSession() {
        session.deleteRecursively()
    }
}
