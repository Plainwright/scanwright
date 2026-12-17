package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextTest {
    @Test
    fun foldingIgnoresCaseAndLineBreaks() {
        assertEquals("invoice no. 42 total due", SearchText.fold("  INVOICE No. 42\nTotal\t\tdue \n"))
        assertEquals("straße ÉTÉ".lowercase(), SearchText.fold("Straße ÉTÉ"))
    }

    @Test
    fun aSearchAcrossALineBreakStillMatches() {
        val stored = SearchText.fold("Total\ndue")
        val pattern = SearchText.likePattern("total   DUE")!!
        assertEquals("%total due%", pattern)
        assertTrue(stored.contains(pattern.trim('%')))
    }

    @Test
    fun likeWildcardsInTheSearchAreTakenLiterally() {
        assertEquals("""%50\% off\_now\\%""", SearchText.likePattern("""50% off_now\"""))
        assertNull(SearchText.likePattern("   "))
    }

    @Test
    fun snippetShowsTheWordsAroundTheMatch() {
        val text = "Dear customer,\nthank you for your order. Your invoice number is 2024-117 and the total due is 48 euros. " +
            "Please pay within thirty days of receiving this letter."
        val snippet = SearchText.snippet(text, "INVOICE NUMBER", width = 50)!!
        assertTrue(snippet, snippet.contains("invoice number"))
        assertTrue(snippet, snippet.startsWith("…"))
        assertTrue(snippet, snippet.endsWith("…"))
        assertTrue(snippet, snippet.length <= 52)
        // Starts at the beginning of a word.
        assertTrue(snippet, snippet[1] != ' ' && text.contains(snippet.removePrefix("…").removeSuffix("…")))
    }

    @Test
    fun snippetOfShortTextIsAllOfIt() {
        assertEquals("Receipt total 12.50", SearchText.snippet("Receipt\ntotal 12.50", "total"))
        assertNull(SearchText.snippet("Receipt", "invoice"))
        assertNull(SearchText.snippet("Receipt", " "))
    }
}
