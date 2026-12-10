package app.plainwright.scan.model

import app.plainwright.scan.data.ScanDocument

/** The six ways to sort the scans list, in the order the sort sheet lists them. */
enum class SortOrder { EDITED_NEWEST, EDITED_OLDEST, CREATED_NEWEST, CREATED_OLDEST, NAME_A_TO_Z, NAME_Z_TO_A }

enum class ViewMode { LIST, GRID }

/** The scans to show: those whose name contains [query] (any case), in [sort] order. */
fun arrange(documents: List<ScanDocument>, sort: SortOrder, query: String = ""): List<ScanDocument> {
    val q = query.trim()
    val found = if (q.isEmpty()) documents else documents.filter { it.name.contains(q, ignoreCase = true) }
    val byName = compareBy<ScanDocument, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    val comparator = when (sort) {
        SortOrder.EDITED_NEWEST -> compareByDescending<ScanDocument> { it.updatedAt }
        SortOrder.EDITED_OLDEST -> compareBy { it.updatedAt }
        SortOrder.CREATED_NEWEST -> compareByDescending { it.createdAt }
        SortOrder.CREATED_OLDEST -> compareBy { it.createdAt }
        SortOrder.NAME_A_TO_Z -> byName
        SortOrder.NAME_Z_TO_A -> byName.reversed()
    }
    // Equal keys keep a steady order: newest first, then by id.
    return found.sortedWith(comparator.thenByDescending { it.createdAt }.thenBy { it.id })
}
