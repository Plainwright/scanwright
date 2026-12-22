package app.plainwright.scan.model

import app.plainwright.scan.data.ScanDocument

/**
 * A scan's pages are files that never change and keep their number; their order is a list of those numbers.
 * So moving a page only writes the list, in one go, and an interruption can't mix pages up or lose one. A new page gets
 * a number no other page of its scan has.
 */
object PageOrder {
    /** The stored list, or 1 to [count] when nothing was ever moved, or when the list doesn't add up. */
    fun numbers(stored: String?, count: Int): List<Int> {
        val asMade = (1..count).toList()
        val list = stored?.split(',')?.map { it.trim().toIntOrNull() ?: return asMade } ?: return asMade
        return if (list.size == count && list.all { it > 0 } && list.distinct().size == count) list else asMade
    }

    /** What to store for [numbers]: nothing when they are simply 1, 2, 3 and on. */
    fun encode(numbers: List<Int>): String? =
        if (numbers.withIndex().all { (i, n) -> n == i + 1 }) null else numbers.joinToString(",")

    /**
     * The order after the arranging screen, which started from [before] and ended with [after]: pages left out there are
     * gone; a page added to the scan in the meantime, which it never saw, stays, at the end.
     */
    fun merged(now: List<Int>, before: List<Int>, after: List<Int>): List<Int> =
        after.filter { it in now } + now.filter { it !in before }
}

/** The numbers of this scan's page files, in the order the pages show. */
val ScanDocument.pageNumbers: List<Int> get() = PageOrder.numbers(pageOrder, pageCount)
