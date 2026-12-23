package app.plainwright.scan.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A folder for scans. A scan is in one folder at most ([ScanDocument.folderId]). Added in database version 3. */
@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    /** Last time it was renamed. */
    val updatedAt: Long,
)
