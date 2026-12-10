package app.plainwright.scan.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Names for new scans and their PDF files. */
object Naming {
    private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

    /** The date the way a scan's name shows it: "10 Dec 2026". */
    fun day(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dayFormat.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** "Scan 10 Dec 2026", or "Scan 10 Dec 2026 (2)" when that name is already taken. */
    fun newScanName(millis: Long, existing: Collection<String>, zone: ZoneId = ZoneId.systemDefault()): String {
        val base = "Scan ${day(millis, zone)}"
        if (base !in existing) return base
        var n = 2
        while ("$base ($n)" in existing) n++
        return "$base ($n)"
    }

    /** A file name for the PDF: the scan's name without characters file systems refuse, ending in .pdf. */
    fun pdfFileName(name: String): String {
        val clean = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().trim('.').take(100).trim()
        return (clean.ifEmpty { "Scan" }) + ".pdf"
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
