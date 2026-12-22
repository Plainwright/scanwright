package app.plainwright.scan.data

import app.plainwright.scan.model.Addition
import app.plainwright.scan.model.Backup
import app.plainwright.scan.model.BackupScan
import app.plainwright.scan.model.ReadResult
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup file: a zip with the list of scans as `backup.json`, then each scan's folder just as [PageStore] keeps
 * it: `scans/<id>/1.jpg`, `1.words` and so on. Written and read straight through, one page at a time, so a phone
 * full of scans needs no more memory or space than one page does.
 */
object BackupArchive {
    private const val FOLDER = "scans/"

    /** Far more than any phone's list or any page takes; a bigger one isn't something ScanWright wrote. */
    private const val MAX_LIST_BYTES = 64L * 1024 * 1024
    private const val MAX_FILE_BYTES = 128L * 1024 * 1024

    private val pageName = Regex("([1-9][0-9]{0,5})\\.(jpg|words)")

    /**
     * Writes [list] (made by [Backup.write]) and the pages of [scans], found by [folder]. Fails if a page is missing.
     * [numbers] gives a scan's page files in the order they show; in the backup they are 1, 2, 3 in that order.
     */
    fun write(
        output: OutputStream,
        list: String,
        scans: List<BackupScan>,
        folder: (String) -> File,
        numbers: (BackupScan) -> List<Int> = { (1..it.pageCount).toList() },
        onScan: (done: Int) -> Unit = {},
    ) {
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(Backup.LIST_NAME))
            zip.write(list.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            // JPG pictures don't get smaller by being zipped; trying only takes time.
            zip.setLevel(Deflater.NO_COMPRESSION)
            scans.forEachIndexed { i, scan ->
                val from = folder(scan.id)
                numbers(scan).forEachIndexed { at, number ->
                    zip.put(scan.id, "${at + 1}.jpg", File(from, "$number.jpg"))
                    File(from, "$number.words").takeIf { it.isFile }?.let { zip.put(scan.id, "${at + 1}.words", it) }
                }
                onScan(i + 1)
            }
        }
    }

    private fun ZipOutputStream.put(id: String, name: String, file: File) {
        file.inputStream().use { input ->
            putNextEntry(ZipEntry("$FOLDER$id/$name"))
            input.copyTo(this)
            closeEntry()
        }
    }

    /** Finds and reads the list. Changes nothing. Throws [IOException] only if the file itself can't be read. */
    fun readList(input: InputStream): ReadResult {
        ZipInputStream(input.buffered()).use { zip ->
            var any = false
            while (true) {
                val entry = try {
                    zip.nextEntry
                } catch (e: java.util.zip.ZipException) {
                    return if (any) ReadResult.Damaged else ReadResult.NotABackup
                } catch (e: IllegalArgumentException) {
                    // A name that isn't UTF-8: some other zip.
                    return ReadResult.NotABackup
                } catch (e: java.io.EOFException) {
                    return ReadResult.Damaged
                } ?: return ReadResult.NotABackup
                any = true
                if (entry.name != Backup.LIST_NAME) continue
                val out = java.io.ByteArrayOutputStream()
                return try {
                    if (copy(zip, out, MAX_LIST_BYTES)) Backup.read(out.toString(Charsets.UTF_8.name())) else ReadResult.Damaged
                } catch (e: java.util.zip.ZipException) {
                    ReadResult.Damaged
                } catch (e: java.io.EOFException) {
                    ReadResult.Damaged
                }
            }
        }
    }

    /**
     * Unpacks the scans in [wanted], one at a time, into [staging]. Each one whose pages all arrived whole (the zip's
     * own checksums are checked, and [isPicture] looks at the picture) is given to [install], which moves its folder
     * into place and answers whether that worked. Returns how many were installed.
     *
     * If the backup turns out to be cut short or damaged partway, or the phone fills up, the scans before that point
     * are kept: they are complete, and getting some back is better than none.
     */
    suspend fun extract(
        input: InputStream,
        wanted: List<Addition>,
        staging: File,
        isPicture: (File) -> Boolean,
        install: suspend (Addition, File) -> Boolean,
    ): Int {
        // Under the id each has in the backup; it may get another on the phone.
        val waiting = wanted.associateByTo(HashMap()) { it.scan.id }
        var current: Addition? = null
        var installed = 0
        staging.deleteRecursively()

        suspend fun finish() {
            val addition = current ?: return
            val scan = addition.scan
            current = null
            val folder = File(staging, scan.id)
            val whole = (1..scan.pageCount).all { File(folder, "$it.jpg").let { page -> page.isFile && isPicture(page) } }
            if (whole && install(addition, folder)) installed++
            folder.deleteRecursively()
        }

        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (waiting.isNotEmpty() || current != null) {
                    val entry = zip.nextEntry ?: break
                    val parts = entry.name.removePrefix(FOLDER).split('/')
                    if (!entry.name.startsWith(FOLDER) || parts.size != 2) continue
                    val (id, name) = parts
                    if (id != current?.scan?.id) {
                        finish()
                        current = waiting.remove(id) ?: continue
                    }
                    val scan = current?.scan ?: continue
                    val page = pageName.matchEntire(name)?.groupValues?.get(1)?.toInt() ?: continue
                    if (page > scan.pageCount) continue
                    val folder = File(staging, id)
                    if (!folder.isDirectory && !folder.mkdirs()) throw IOException("No folder")
                    val part = File(folder, "$name.part")
                    // The checksum is compared at the end of the entry, so a file gets its name only once it's right.
                    val ok = part.outputStream().use { copy(zip, it, MAX_FILE_BYTES) }
                    if (!ok || !part.renameTo(File(folder, name))) throw IOException("Can't keep $name")
                }
            }
        } catch (_: IOException) {
            // Cut short, damaged, or no space left: keep what is complete.
        } catch (_: IllegalArgumentException) {
            // A damaged name in the zip.
        }
        finish()
        staging.deleteRecursively()
        return installed
    }

    /** Copies the whole entry and returns true, or gives up and returns false once it is larger than [limit]. */
    private fun copy(from: InputStream, to: OutputStream, limit: Long): Boolean {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = from.read(buffer)
            if (n < 0) return true
            total += n
            if (total > limit) return false
            to.write(buffer, 0, n)
        }
    }
}
