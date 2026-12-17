package app.plainwright.scan.model

import app.plainwright.scan.data.ScanDocument
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentListTest {
    private fun doc(id: String, name: String, created: Long, updated: Long) =
        ScanDocument(id, name, pageCount = 1, createdAt = created, updatedAt = updated)

    private val receipt = doc("r", "receipt", created = 1, updated = 50)
    private val contract = doc("c", "Contract", created = 3, updated = 10)
    private val bill = doc("b", "Bill", created = 2, updated = 30)
    private val all = listOf(receipt, contract, bill)

    private fun ids(sort: SortOrder, query: String = "") = arrange(all, sort, query).map { it.id }

    @Test
    fun sortsTheSixWays() {
        assertEquals(listOf("r", "b", "c"), ids(SortOrder.EDITED_NEWEST))
        assertEquals(listOf("c", "b", "r"), ids(SortOrder.EDITED_OLDEST))
        assertEquals(listOf("c", "b", "r"), ids(SortOrder.CREATED_NEWEST))
        assertEquals(listOf("r", "b", "c"), ids(SortOrder.CREATED_OLDEST))
        // Names sort the way people read them, ignoring capital letters.
        assertEquals(listOf("b", "c", "r"), ids(SortOrder.NAME_A_TO_Z))
        assertEquals(listOf("r", "c", "b"), ids(SortOrder.NAME_Z_TO_A))
    }

    @Test
    fun theSortSheetListsChangedFirst() {
        assertEquals(SortOrder.EDITED_NEWEST, SortOrder.entries.first())
        assertEquals(6, SortOrder.entries.size)
    }

    @Test
    fun searchMatchesPartOfTheNameInAnyCase() {
        assertEquals(listOf("c"), ids(SortOrder.EDITED_NEWEST, "CONTR"))
        assertEquals(listOf("b", "r"), ids(SortOrder.NAME_A_TO_Z, "i"))
        assertEquals(listOf("r", "b", "c"), ids(SortOrder.EDITED_NEWEST, "   "))
        assertEquals(emptyList<String>(), ids(SortOrder.EDITED_NEWEST, "passport"))
    }

    @Test
    fun searchAlsoFindsScansByTheTextOnTheirPages() {
        // "bill" names one scan; the text of another holds it too.
        assertEquals(listOf("b", "c"), arrange(all, SortOrder.NAME_A_TO_Z, "bill", textMatches = setOf("c")).map { it.id })
        // Found by text alone, whatever the name.
        assertEquals(listOf("r"), arrange(all, SortOrder.NAME_A_TO_Z, "passport", textMatches = setOf("r")).map { it.id })
        // With no search, text matches don't matter.
        assertEquals(3, arrange(all, SortOrder.NAME_A_TO_Z, "", textMatches = setOf("r")).size)
    }

    @Test
    fun equalDatesKeepASteadyOrder() {
        val a = doc("a", "Same", created = 5, updated = 5)
        val b = doc("b", "Same", created = 5, updated = 5)
        assertEquals(listOf("a", "b"), arrange(listOf(b, a), SortOrder.EDITED_NEWEST).map { it.id })
        assertEquals(listOf("a", "b"), arrange(listOf(b, a), SortOrder.NAME_Z_TO_A).map { it.id })
    }
}
