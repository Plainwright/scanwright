package app.plainwright.scan.model

import app.plainwright.scan.data.Folder
import app.plainwright.scan.data.ScanDocument
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * The list inside a ScanWright backup: every scan, trashed ones too, with its name, dates and the text read on its
 * pages, and the folders. The backup itself is a zip file with this list as [LIST_NAME] and each scan's pages as ordinary JPG
 * pictures next to it (see [app.plainwright.scan.data.BackupArchive]), so the pages can be got at without ScanWright.
 *
 * The layout is shared by all Plainwright apps: `format` is always "plainwright-backup", `app` says which app
 * wrote it, and `formatVersion` goes up only when an older app could no longer read the file correctly.
 * Adding a field doesn't need a new version, because readers skip fields they don't know.
 */
object Backup {
    const val FORMAT = "plainwright-backup"
    const val FORMAT_VERSION = 1
    const val APP = "scanwright"
    const val MIME_TYPE = "application/zip"
    const val LIST_NAME = "backup.json"

    /** More pages than any scan has; a number above it means the file is damaged. */
    private const val MAX_PAGES = 100_000

    /** Ids become folder names, so nothing but what ScanWright's own ids are made of is let through. */
    private val safeId = Regex("[A-Za-z0-9-]{1,64}")

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** The name the system file picker suggests, like "ScanWright backup 2026-12-22.zip". */
    fun fileName(now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "ScanWright backup ${Instant.ofEpochMilli(now).atZone(zone).toLocalDate()}.zip"

    fun write(scans: List<BackupScan>, appVersion: String, now: Long, folders: List<Folder> = emptyList()): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(FORMAT, FORMAT_VERSION, APP, appVersion, Instant.ofEpochMilli(now).toString(), folders.map { BackupFolder(it.id, it.name, it.createdAt, it.updatedAt) }, scans),
    )

    /** Reads the list. Never throws: one it can't use comes back as one of the [ReadResult] failures. */
    fun read(text: String): ReadResult {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: return if (text.contains("\"$FORMAT\"")) ReadResult.Damaged else ReadResult.NotABackup
        if (root.string("format") != FORMAT) return ReadResult.NotABackup
        if (root.string("app") != APP) return ReadResult.OtherApp
        val version = runCatching { root["formatVersion"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: return ReadResult.Damaged
        if (version > FORMAT_VERSION) return ReadResult.NewerFormat
        if (version < 1) return ReadResult.Damaged
        val file = runCatching { json.decodeFromJsonElement(BackupFile.serializer(), root) }.getOrNull() ?: return ReadResult.Damaged
        val scans = file.scans
            .filter { safeId.matches(it.id) && it.pageCount in 1..MAX_PAGES }
            .groupBy { it.id }
            .map { (_, copies) -> copies.maxBy { it.updatedAt } }
        if (scans.isEmpty() && file.scans.isNotEmpty()) return ReadResult.Damaged
        val folders = file.folders
            .filter { safeId.matches(it.id) && it.name.isNotBlank() }
            .distinctBy { it.id }
            .map { Folder(it.id, it.name.trim(), it.createdAt, it.updatedAt) }
        return ReadResult.Ok(BackupContents(scans, runCatching { Instant.parse(file.exportedAt).toEpochMilli() }.getOrNull(), folders))
    }

    private fun JsonObject.string(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
}

/** What a backup holds. [exportedAt] is when it was made, if the file says so. */
data class BackupContents(val scans: List<BackupScan>, val exportedAt: Long?, val folders: List<Folder> = emptyList())

sealed interface ReadResult {
    data class Ok(val contents: BackupContents) : ReadResult
    /** Not a zip, or one without a Plainwright backup in it. */
    data object NotABackup : ReadResult
    /** A backup from another Plainwright app. */
    data object OtherApp : ReadResult
    /** Written by a newer ScanWright in a layout this one doesn't know. */
    data object NewerFormat : ReadResult
    /** Looks like a ScanWright backup but parts are missing or broken. */
    data object Damaged : ReadResult
}

/** A scan to take from a backup, and the id and folder it gets on the phone. */
data class Addition(val scan: BackupScan, val id: String = scan.id, val folderId: String? = null)

/**
 * What restoring a backup will do: [add] scans the phone doesn't have, change the name of ones it has ([rename]),
 * leave [unchanged] others as they are, and add or rename [folders].
 */
data class RestorePlan(
    val add: List<Addition>,
    val rename: List<ScanDocument>,
    val unchanged: Int,
    val folders: List<Folder> = emptyList(),
)

/**
 * Works out a restore, apart from Android so every case can be tested. Restoring never deletes anything.
 *
 * A scan on both the phone and in the backup keeps the phone's pages, takes the backup's name only if that was given
 * later, and stays where it is, in its folder, the list or the Trash. But when its pages have been changed on one side
 * since, the backup's version is added next to it, called "… (backup)": neither has everything, and only you can tell
 * which you want. That happens once; restoring the same backup again finds it there.
 *
 * Folders: one the phone doesn't have is added, unless the phone has a folder of the same name; then the backup's scans
 * go into that one. A folder on both keeps the name given last.
 */
fun planRestore(phone: List<ScanDocument>, backup: BackupContents, phoneFolders: List<Folder> = emptyList()): RestorePlan {
    val myFolders = phoneFolders.associateBy { it.id }
    val myNames = phoneFolders.associateBy { it.name.trim().lowercase() }
    val folders = mutableListOf<Folder>()
    val folderIds = HashMap<String, String>()
    for (folder in backup.folders) {
        val here = myFolders[folder.id]
        val sameName = myNames[folder.name.trim().lowercase()]
        folderIds[folder.id] = when {
            here != null -> {
                if (folder.updatedAt > here.updatedAt && sameName == null) folders += folder.copy(createdAt = here.createdAt)
                here.id
            }
            sameName != null -> sameName.id
            else -> { folders += folder; folder.id }
        }
    }
    fun BackupScan.folderHere(): String? = folderId?.let { folderIds[it] ?: it.takeIf(myFolders::containsKey) }

    val mine = phone.associateBy { it.id }
    val (known, new) = backup.scans.partition { it.id in mine }
    val (samePages, otherPages) = known.partition { it.pagesUpdatedAt == mine.getValue(it.id).pagesUpdatedAt }
    val (copied, toCopy) = otherPages.partition { it.copyId() in mine }
    val rename = samePages.mapNotNull { scan ->
        val here = mine.getValue(scan.id)
        if (scan.updatedAt > here.updatedAt && scan.name.isNotBlank() && scan.name != here.name) {
            here.copy(name = scan.name, updatedAt = scan.updatedAt)
        } else {
            null
        }
    }
    return RestorePlan(
        add = new.map { Addition(it, folderId = it.folderHere()) } +
            toCopy.map { Addition(it.copy(name = "${it.name} (backup)"), it.copyId(), it.folderHere()) },
        rename = rename,
        unchanged = samePages.size - rename.size + copied.size,
        folders = folders,
    )
}

/** The id for this version of the scan's pages when it is added next to the phone's: always the same for the same pages. */
private fun BackupScan.copyId(): String = UUID.nameUUIDFromBytes("$id:$pagesUpdatedAt".toByteArray()).toString()

/**
 * The scan as the phone will keep it. One whose time in the Trash has run out since the backup was made gets its
 * 30 days again, or it would be deleted for good the next time ScanWright opens.
 */
fun Addition.toDocument(now: Long): ScanDocument = scan.toDocument(now).copy(id = id, folderId = folderId)

private fun BackupScan.toDocument(now: Long) = ScanDocument(
    id = id,
    name = name.ifBlank { "Scan ${Naming.day(createdAt)}" },
    pageCount = pageCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt?.let { if (it < Trash.cutoff(now)) now else it },
    // The backup numbers the pages 1, 2, 3 in the order they show, so there is no order to keep.
    pagesUpdatedAt = pagesUpdatedAt,
)

@Serializable
private data class BackupFile(
    val format: String,
    val formatVersion: Int,
    val app: String,
    val appVersion: String = "",
    val exportedAt: String = "",
    /** Added in ScanWright 0.3.0; older backups simply don't have it. */
    val folders: List<BackupFolder> = emptyList(),
    val scans: List<BackupScan> = emptyList(),
)

/** One folder. Scans point at it by its id. */
@Serializable
private data class BackupFolder(val id: String, val name: String = "", val createdAt: Long = 0, val updatedAt: Long = 0)

/** One scan. Times are milliseconds since 1970 (UTC), exactly as the phone stores them. */
@Serializable
data class BackupScan(
    val id: String,
    val name: String = "",
    val pageCount: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** When it went to the Trash, or null. */
    val deletedAt: Long? = null,
    /** The folder it is in, or null. Added in ScanWright 0.3.0. */
    val folderId: String? = null,
    /** When its pages were last added, moved or deleted, or null if they are as first saved. Added in ScanWright 0.3.0. */
    val pagesUpdatedAt: Long? = null,
    /** The text read on the pages so far. */
    val texts: List<BackupText> = emptyList(),
)

/** The text read on [page], counted from 1. Empty when the page has no text on it. */
@Serializable
data class BackupText(val page: Int, val text: String = "")
