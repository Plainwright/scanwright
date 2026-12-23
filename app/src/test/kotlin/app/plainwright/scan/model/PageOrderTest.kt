package app.plainwright.scan.model

import app.plainwright.scan.data.ScanDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageOrderTest {
    @Test
    fun `an order reads back, and the plain one isn't stored`() {
        for (order in listOf(listOf(3, 1, 2), listOf(1, 2, 7), listOf(2))) {
            assertEquals(order, PageOrder.numbers(PageOrder.encode(order), order.size))
        }
        assertNull(PageOrder.encode(listOf(1, 2, 3)))
        assertEquals(listOf(1, 2, 3), PageOrder.numbers(null, 3))
    }

    @Test
    fun `an order that doesn't add up falls back to the pages as made`() {
        for (bad in listOf("", "1,x,3", "1,1,2", "1,2", "0,1,2", "1,2,3,4")) {
            assertEquals(bad, listOf(1, 2, 3), PageOrder.numbers(bad, 3))
        }
    }

    @Test
    fun `arranging keeps a page added meanwhile and drops only what was taken out`() {
        assertEquals(listOf(3, 1), PageOrder.merged(listOf(1, 2, 3), listOf(1, 2, 3), listOf(3, 1)))
        assertEquals(listOf(3, 1, 4), PageOrder.merged(listOf(1, 2, 3, 4), listOf(1, 2, 3), listOf(3, 1)))
        assertEquals(listOf(1), PageOrder.merged(listOf(1), listOf(1, 2), listOf(2, 1)))
    }

    @Test
    fun `a folder shows only its scans, and search looks in all`() {
        val scans = listOf(ScanDocument("a", "Bill", 1, 1, 1, folderId = "f"), ScanDocument("b", "Bill too", 1, 2, 2))
        assertEquals(listOf("a"), arrange(scans, SortOrder.NAME_A_TO_Z, folder = "f").map { it.id })
        assertEquals(listOf("a", "b"), arrange(scans, SortOrder.NAME_A_TO_Z, "bill", folder = "f").map { it.id })
    }
}
