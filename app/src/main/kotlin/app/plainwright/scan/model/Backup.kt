package app.plainwright.scan.model

import app.plainwright.scan.data.ScanDocument
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.ZoneId

/**
 * The list inside a ScanWright backup: every scan, trashed ones too, with its name, dates and the text read on its
 * pages. The backup itself is a zip file with this list as [LIST_NAME] and each scan's pages as ordinary JPG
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

    fun write(scans: List<BackupScan>, appVersion: String, now: Long): String = json.encodeToString(
        BackupFile.serializer(),
        BackupFile(FORMAT, FORMAT_VERSION, APP, appVersion, Instant.ofEpochMilli(now).toString(), scans),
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
        return ReadResult.Ok(BackupContents(scans, runCatching { Instant.parse(file.exportedAt).toEpochMilli() }.getOrNull()))
    }

    private fun JsonObject.string(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
}

/** What a backup holds. [exportedAt] is when it was made, if the file says so. */
data class BackupContents(val scans: List<BackupScan>, val exportedAt: Long?)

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

/**
 * What restoring a backup will do: [add] scans the phone doesn't have, change the name of ones it has ([rename]),
 * and leave [unchanged] others as they are.
 */
data class RestorePlan(val add: List<BackupScan>, val rename: List<ScanDocument>, val unchanged: Int)

/**
 * Works out a restore, apart from Android so every case can be tested. Restoring never deletes anything.
 *
 * A saved scan's pages never change, only its name does. So a scan on both the phone and in the backup keeps the
 * phone's pages, takes the backup's name only if that was given later, and stays where it is, in the list or the Trash.
 */
fun planRestore(phone: List<ScanDocument>, backup: BackupContents): RestorePlan {
    val mine = phone.associateBy { it.id }
    val (known, new) = backup.scans.partition { it.id in mine }
    val rename = known.mapNotNull { scan ->
        val here = mine.getValue(scan.id)
        if (scan.updatedAt > here.updatedAt && scan.name.isNotBlank() && scan.name != here.name) {
            here.copy(name = scan.name, updatedAt = scan.updatedAt)
        } else {
            null
        }
    }
    return RestorePlan(new, rename, known.size - rename.size)
}

/**
 * The scan as the phone will keep it. One whose time in the Trash has run out since the backup was made gets its
 * 30 days again, or it would be deleted for good the next time ScanWright opens.
 */
fun BackupScan.toDocument(now: Long) = ScanDocument(
    id = id,
    name = name.ifBlank { "Scan ${Naming.day(createdAt)}" },
    pageCount = pageCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt?.let { if (it < Trash.cutoff(now)) now else it },
)

@Serializable
private data class BackupFile(
    val format: String,
    val formatVersion: Int,
    val app: String,
    val appVersion: String = "",
    val exportedAt: String = "",
    val scans: List<BackupScan> = emptyList(),
)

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
    /** The text read on the pages so far. */
    val texts: List<BackupText> = emptyList(),
)

/** The text read on [page], counted from 1. Empty when the page has no text on it. */
@Serializable
data class BackupText(val page: Int, val text: String = "")
