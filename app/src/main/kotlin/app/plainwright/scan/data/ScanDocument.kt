package app.plainwright.scan.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * One scanned document. Its pages are JPEG files kept by [PageStore], numbered 1 to [pageCount];
 * the database only holds what the lists need.
 */
@Entity(tableName = "documents", indices = [Index("deletedAt")])
data class ScanDocument(
    @PrimaryKey val id: String,
    val name: String,
    val pageCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    /** When the scan went to the Trash, or null for a normal scan. */
    val deletedAt: Long? = null,
)

/**
 * The text read on one page, made on the phone after the scan is saved. A page with no text on it still gets a row,
 * with empty [text], so it isn't read again. Where each word sits is kept next to the page by [PageStore], for PDFs.
 */
@Entity(
    tableName = "page_texts",
    primaryKeys = ["documentId", "page"],
    foreignKeys = [ForeignKey(ScanDocument::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)],
)
data class PageText(
    val documentId: String,
    /** Counted from 1, like the page files. */
    val page: Int,
    /** Line by line, as on the page. */
    val text: String,
    /** [text] made easy to search: small letters and single spaces. See [app.plainwright.scan.model.SearchText]. */
    val searchable: String,
)

/** The pages whose text holds a search, with their text for the line shown under the scan's name. */
data class TextMatch(val documentId: String, val page: Int, val text: String)

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE deletedAt IS NULL")
    fun observeDocuments(): Flow<List<ScanDocument>>

    @Query("SELECT * FROM documents WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<ScanDocument>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observe(id: String): Flow<ScanDocument?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: String): ScanDocument?

    /** Every scan, those in the Trash too, for a backup. */
    @Query("SELECT * FROM documents ORDER BY createdAt DESC")
    suspend fun all(): List<ScanDocument>

    @Query("SELECT name FROM documents")
    suspend fun allNames(): List<String>

    @Upsert
    suspend fun upsert(document: ScanDocument)

    @Query("UPDATE documents SET name = :name, updatedAt = :at WHERE id = :id")
    suspend fun rename(id: String, name: String, at: Long)

    @Query("UPDATE documents SET deletedAt = :at WHERE id = :id")
    suspend fun moveToTrash(id: String, at: Long)

    @Query("UPDATE documents SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: String)

    @Query("SELECT id FROM documents WHERE deletedAt IS NOT NULL")
    suspend fun trashedIds(): List<String>

    @Query("SELECT id FROM documents WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun trashedBefore(before: Long): List<String>

    /** Their read text goes with them (the page_texts rows cascade). */
    @Query("DELETE FROM documents WHERE id IN (:ids) AND deletedAt IS NOT NULL")
    suspend fun deleteForever(ids: List<String>)
}

@Dao
interface PageTextDao {
    @Query("SELECT * FROM page_texts WHERE documentId = :id ORDER BY page")
    fun observe(id: String): Flow<List<PageText>>

    @Query("SELECT * FROM page_texts WHERE documentId = :id ORDER BY page")
    suspend fun forDocument(id: String): List<PageText>

    /** Every scan with how many of its pages have been read: newest first, and those in the Trash last. */
    @Query(
        "SELECT d.id AS documentId, d.pageCount AS pageCount, COUNT(t.page) AS readCount FROM documents d " +
            "LEFT JOIN page_texts t ON t.documentId = d.id GROUP BY d.id " +
            "ORDER BY d.deletedAt IS NOT NULL, d.createdAt DESC"
    )
    suspend fun progress(): List<ReadProgress>

    @Query("SELECT page FROM page_texts WHERE documentId = :id")
    suspend fun readPages(id: String): List<Int>

    @Upsert
    suspend fun upsert(text: PageText)

    /**
     * Pages whose text contains [pattern], a LIKE pattern over [PageText.searchable] made by
     * [app.plainwright.scan.model.SearchText.likePattern]. Re-run whenever new text is read.
     */
    @Query("SELECT documentId, page, text FROM page_texts WHERE searchable LIKE :pattern ESCAPE '\\' ORDER BY documentId, page")
    fun observeMatches(pattern: String): Flow<List<TextMatch>>
}

data class ReadProgress(val documentId: String, val pageCount: Int, val readCount: Int)

/** The list of scans and the text read on their pages, stored only on this phone. */
@Database(
    entities = [ScanDocument::class, PageText::class],
    version = 2,
    exportSchema = true,
    // 2: the text read on each page (ScanWright 0.2.0). Scans made before are read the next time the app opens.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class ScanDatabase : RoomDatabase() {
    abstract fun documents(): DocumentDao
    abstract fun texts(): PageTextDao

    companion object {
        fun create(context: Context): ScanDatabase =
            Room.databaseBuilder(context, ScanDatabase::class.java, "scans.db").build()
    }
}
