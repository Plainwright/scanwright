package app.plainwright.scan.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Names for new scans and their PDF files. */
object Naming {
    private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
    private val timeFormat = DateTimeFormatter.ofPattern("HH.mm", Locale.US)

    /** The date the way a scan's name shows it: "10 Dec 2026". */
    fun day(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dayFormat.format(Instant.ofEpochMilli(millis).atZone(zone))

    /**
     * "Scan 10 Dec 2026 18.34": the day and time, so scans made the same day still have different names.
     * A dot, not a colon, between hour and minute, because the name also becomes the PDF's file name.
     * Gets " (2)" and up if the name is somehow taken already.
     */
    fun newScanName(millis: Long, existing: Collection<String>, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(millis).atZone(zone)
        val base = "Scan ${dayFormat.format(at)} ${timeFormat.format(at)}"
        if (base !in existing) return base
        var n = 2
        while ("$base ($n)" in existing) n++
        return "$base ($n)"
    }

    /** A file name for the PDF: the scan's name without characters file systems refuse, ending in .pdf. */
    fun pdfFileName(name: String): String = safe(name) + ".pdf"

    /** A file name for one page shared as a picture: "Name.jpg" for one page, "Name 2.jpg" for page 2 of several. */
    fun pictureFileName(name: String, page: Int, pageCount: Int): String =
        safe(name) + (if (pageCount > 1) " $page" else "") + ".jpg"

    /**
     * The file names again, with " (2)", " (3)" and so on before the extension of any that repeat, so files shared
     * together don't overwrite each other. Upper and lower case count as the same, as many phones and computers do.
     */
    fun distinctFileNames(names: List<String>): List<String> {
        val used = HashSet<String>()
        return names.map { name ->
            val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
            val stem = name.substring(0, dot)
            val ext = name.substring(dot)
            var candidate = name
            var n = 2
            while (!used.add(candidate.lowercase(Locale.ROOT))) candidate = "$stem (${n++})$ext"
            candidate
        }
    }

    private fun safe(name: String): String {
        val clean = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().trim('.').take(100).trim()
        return clean.ifEmpty { "Scan" }
    }
}

/** Scans stay in the Trash for [KEEP_DAYS] days, then they are deleted for good. */
object Trash {
    const val KEEP_DAYS = 30
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Scans that went to the Trash before this moment are due to be deleted. */
    fun cutoff(now: Long): Long = now - KEEP_DAYS * DAY_MS

    /** Days until a scan that went to the Trash at [deletedAt] is deleted, rounded up. */
    fun daysLeft(deletedAt: Long, now: Long): Int {
        val ms = deletedAt + KEEP_DAYS * DAY_MS - now
        return if (ms <= 0) 0 else ((ms + DAY_MS - 1) / DAY_MS).toInt().coerceAtMost(KEEP_DAYS)
    }
}
