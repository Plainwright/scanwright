package app.plainwright.scan.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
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

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeDocuments(): Flow<List<ScanDocument>>

    @Query("SELECT * FROM documents WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<ScanDocument>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observe(id: String): Flow<ScanDocument?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: String): ScanDocument?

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

    @Query("DELETE FROM documents WHERE id IN (:ids) AND deletedAt IS NOT NULL")
    suspend fun deleteForever(ids: List<String>)
}

/** The list of scans, stored only on this phone. */
@Database(entities = [ScanDocument::class], version = 1, exportSchema = true)
abstract class ScanDatabase : RoomDatabase() {
    abstract fun documents(): DocumentDao

    companion object {
        fun create(context: Context): ScanDatabase =
            Room.databaseBuilder(context, ScanDatabase::class.java, "scans.db").build()
    }
}
