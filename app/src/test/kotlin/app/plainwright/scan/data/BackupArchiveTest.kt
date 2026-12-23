package app.plainwright.scan.data

import app.plainwright.scan.model.Addition
import app.plainwright.scan.model.Backup
import app.plainwright.scan.model.BackupScan
import app.plainwright.scan.model.BackupText
import app.plainwright.scan.model.ReadResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class BackupArchiveTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val scans = listOf(
        BackupScan("one", "First", 2, 1, 2, texts = listOf(BackupText(1, "hi"))),
        BackupScan("two", "Second", 1, 1, 2, deletedAt = 3),
        BackupScan("three", "Third", 11, 1, 2),
    )
    private val source by lazy {
        temp.newFolder("source").also { root ->
            for (scan in scans) for (page in 1..scan.pageCount) {
                val folder = File(root, scan.id).also { it.mkdirs() }
                File(folder, "$page.jpg").writeBytes(Random(scan.id.hashCode() + page).nextBytes(20_000 + page))
                if (page == 1) File(folder, "$page.words").writeText("words of ${scan.id}")
            }
        }
    }
    private val target by lazy { temp.newFolder("target") }
    private val staging by lazy { File(temp.root, "staging") }

    private fun backup(): ByteArray = ByteArrayOutputStream().also { out ->
        BackupArchive.write(out, Backup.write(scans, "0.2.1", 0), scans, { File(source, it) })
    }.toByteArray()

    private fun extract(zip: ByteArray, wanted: List<BackupScan> = scans, isPicture: (File) -> Boolean = { true }) =
        extractAs(zip, wanted.map { Addition(it) }, isPicture)

    private fun extractAs(zip: ByteArray, wanted: List<Addition>, isPicture: (File) -> Boolean = { true }) = runBlocking {
        BackupArchive.extract(zip.inputStream(), wanted, staging, isPicture) { scan, folder -> folder.renameTo(File(target, scan.id)) }
    }

    private fun assertWhole(id: String) {
        val from = File(source, id).listFiles()!!.sortedBy { it.name }
        assertEquals(from.map { it.name }, File(target, id).listFiles()!!.map { it.name }.sorted())
        from.forEach { assertArrayEquals(it.readBytes(), File(File(target, id), it.name).readBytes()) }
    }

    @Test
    fun `every page comes back byte for byte`() {
        val zip = backup()
        assertEquals(scans, (BackupArchive.readList(zip.inputStream()) as ReadResult.Ok).contents.scans)
        assertEquals(3, extract(zip))
        scans.forEach { assertWhole(it.id) }
        assertFalse(staging.exists())
    }

    @Test
    fun `moved pages come back in the order they showed`() {
        // Scan "one" shows its second page first; in the backup they are simply page 1 and page 2.
        val zip = ByteArrayOutputStream().also { out ->
            BackupArchive.write(out, Backup.write(scans, "0.3.0", 0), scans, { File(source, it) }, { if (it.id == "one") listOf(2, 1) else (1..it.pageCount).toList() })
        }.toByteArray()
        assertEquals(3, extract(zip))
        val from = File(source, "one")
        val to = File(target, "one")
        assertArrayEquals(File(from, "2.jpg").readBytes(), File(to, "1.jpg").readBytes())
        assertArrayEquals(File(from, "1.jpg").readBytes(), File(to, "2.jpg").readBytes())
        // The words belong to page 1's file, so they move with it.
        assertEquals("words of one", File(to, "2.words").readText())
        assertFalse(File(to, "1.words").exists())
    }

    @Test
    fun `a scan can come back under another id`() {
        assertEquals(1, extractAs(backup(), listOf(Addition(scans[1], "copy"))))
        assertEquals(listOf("copy"), target.list()!!.toList())
    }

    @Test
    fun `only the scans asked for are unpacked`() {
        assertEquals(1, extract(backup(), wanted = listOf(scans[1])))
        assertEquals(listOf("two"), target.list()!!.toList())
    }

    @Test
    fun `a backup cut short gives back the scans before the cut`() {
        val zip = backup()
        assertEquals(2, extract(zip.copyOf(zip.size / 2)))
        assertWhole("one")
        assertWhole("two")
        assertFalse(File(target, "three").exists())
        assertFalse(staging.exists())
    }

    @Test
    fun `a page changed by damage is never restored`() {
        val zip = backup()
        // A byte inside page 1 of the second scan.
        val page = File(File(source, "two"), "1.jpg").readBytes().copyOfRange(5_000, 5_040)
        val at = (0..zip.size - page.size).first { i -> page.indices.all { zip[i + it] == page[it] } }
        zip[at] = (zip[at] + 1).toByte()
        assertEquals(1, extract(zip))
        assertEquals(listOf("one"), target.list()!!.toList())
    }

    @Test
    fun `a page that isn't a picture leaves only its own scan out`() {
        assertEquals(2, extract(backup(), isPicture = { it.parentFile!!.name != "two" }))
        assertEquals(setOf("one", "three"), target.list()!!.toSet())
    }

    @Test
    fun `names that reach outside the folder are ignored`() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use {
                for (name in listOf("scans/two/../../evil.jpg", "scans/two/..", "../evil.jpg", "scans/two/evil.sh", "scans/two/1.jpg")) {
                    it.putNextEntry(ZipEntry(name))
                    it.write(1)
                    it.closeEntry()
                }
            }
        }.toByteArray()
        assertEquals(1, extract(zip))
        assertEquals(listOf("1.jpg"), File(target, "two").list()!!.toList())
        assertTrue(temp.root.walk().none { "evil" in it.name })
    }

    @Test
    fun `other files aren't taken for a backup`() {
        assertEquals(ReadResult.NotABackup, BackupArchive.readList("hello, not a zip".byteInputStream()))
        assertEquals(ReadResult.NotABackup, BackupArchive.readList(ByteArray(0).inputStream()))
        val other = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry("photo.jpg")); it.write(1); it.closeEntry() }
        }.toByteArray()
        assertEquals(ReadResult.NotABackup, BackupArchive.readList(other.inputStream()))
        assertEquals(ReadResult.Damaged, BackupArchive.readList(backup().copyOf(120).inputStream()))
    }

    @Test(expected = java.io.IOException::class)
    fun `saving fails out loud when a page is missing`() {
        File(File(source, "one"), "2.jpg").delete()
        backup()
    }
}
