package app.plainwright.scan.model

import app.plainwright.scan.data.Folder
import app.plainwright.scan.data.ScanDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val day = 24L * 60 * 60 * 1000
    private val scan = BackupScan("a-1", "Bill \"May\" 📄", 2, 10, 20, null, texts = listOf(BackupText(1, "Total\n42"), BackupText(2)))

    private fun ok(text: String) = (Backup.read(text) as ReadResult.Ok).contents

    @Test
    fun `what is written reads back the same`() {
        val contents = ok(Backup.write(listOf(scan, scan.copy(id = "b", deletedAt = 5)), "0.2.1", 1_000))
        assertEquals(listOf(scan, scan.copy(id = "b", deletedAt = 5)), contents.scans)
        assertEquals(1_000L, contents.exportedAt)
    }

    @Test
    fun `files that aren't a usable list say why`() {
        assertEquals(ReadResult.NotABackup, Backup.read("hello"))
        assertEquals(ReadResult.NotABackup, Backup.read("""{"format":"other"}"""))
        val good = Backup.write(listOf(scan), "0.2.1", 0)
        assertEquals(ReadResult.OtherApp, Backup.read(good.replace("\"scanwright\"", "\"taskwright\"")))
        assertEquals(ReadResult.NewerFormat, Backup.read(good.replace("\"formatVersion\": 1", "\"formatVersion\": 2")))
        assertEquals(ReadResult.Damaged, Backup.read(good.dropLast(20)))
        assertEquals(ReadResult.Damaged, Backup.read(good.replace("\"pageCount\": 2", "\"pageCount\": \"x\"")))
    }

    @Test
    fun `an id that could reach outside its folder is refused`() {
        val text = Backup.write(listOf(scan, scan.copy(id = "../../databases"), scan.copy(id = "")), "0.2.1", 0)
        assertEquals(listOf("a-1"), ok(text).scans.map { it.id })
        assertEquals(ReadResult.Damaged, Backup.read(Backup.write(listOf(scan.copy(id = "..")), "0.2.1", 0)))
    }

    @Test
    fun `restore adds, takes a later name, and never trashes or deletes`() {
        fun phone(id: String, name: String, updated: Long, deleted: Long? = null) = ScanDocument(id, name, 2, 0, updated, deleted)
        val here = listOf(phone("a", "Old", 10), phone("b", "Mine", 50), phone("c", "Kept", 10), phone("d", "Old", 10, deleted = 3))
        val plan = planRestore(
            here,
            BackupContents(
                listOf(
                    BackupScan("a", "New", 2, 0, 20, deletedAt = 7),
                    BackupScan("b", "Theirs", 2, 0, 20),
                    BackupScan("d", "New", 2, 0, 20),
                    BackupScan("e", "Added", 2, 0, 20),
                ),
                null,
            ),
        )
        assertEquals(listOf("e"), plan.add.map { it.id })
        assertEquals(listOf(phone("a", "New", 20), phone("d", "New", 20, deleted = 3)), plan.rename)
        assertEquals(1, plan.unchanged)
    }

    @Test
    fun `a scan whose pages changed on one side is added next to the phone's, once`() {
        fun phone(pages: Long?) = ScanDocument("a", "Bill", 3, 0, 50, pagesUpdatedAt = pages)
        val older = BackupContents(listOf(BackupScan("a", "Bill", 2, 0, 20)), null)
        val plan = planRestore(listOf(phone(pages = 40)), older)
        val copy = plan.add.single()
        assertEquals("Bill (backup)", copy.scan.name)
        assertTrue(copy.id != "a")
        assertEquals(emptyList<ScanDocument>(), plan.rename)
        // Again: both are there now, so nothing is added.
        val again = planRestore(listOf(phone(pages = 40), copy.toDocument(0)), older)
        assertEquals(0, again.add.size)
        assertEquals(1, again.unchanged)
        // The same pages on both: nothing to add.
        assertEquals(0, planRestore(listOf(phone(pages = null)), older).add.size)
    }

    @Test
    fun `folders come back and never twice`() {
        fun folder(id: String, name: String, updated: Long = 1) = Folder(id, name, 1, updated)
        val folders = listOf(folder("f1", "bills"), folder("f2", "Trips"))
        val scans = listOf(BackupScan("a", "A", 1, folderId = "f1"), BackupScan("b", "B", 1, folderId = "f2"), BackupScan("c", "C", 1, folderId = "lost"))
        val read = ok(Backup.write(scans, "0.3.0", 0, folders))
        assertEquals(folders, read.folders)
        val plan = planRestore(emptyList(), read, listOf(folder("mine", "Bills")))
        assertEquals(listOf("Trips"), plan.folders.map { it.name })
        assertEquals(listOf("mine", "f2", null), plan.add.map { it.toDocument(0).folderId })
    }

    @Test
    fun `a trashed scan whose 30 days ran out gets them again`() {
        val now = 100 * day
        assertEquals(now, Addition(scan.copy(deletedAt = 10 * day)).toDocument(now).deletedAt)
        assertEquals(95 * day, Addition(scan.copy(deletedAt = 95 * day)).toDocument(now).deletedAt)
        assertEquals(null, Addition(scan).toDocument(now).deletedAt)
        assertTrue(Addition(scan.copy(name = " ")).toDocument(now).name.startsWith("Scan "))
    }
}
