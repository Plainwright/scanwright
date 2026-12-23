package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeContentTest {
    @Test
    fun webPagesShowTheSiteTheyReallyGoTo() {
        assertEquals("example.org", (CodeContent.of("https://Example.org/menu?x=1") as CodeContent.Web).host)
        // Made to look like another site.
        assertEquals("evil.test", (CodeContent.of("https://bank.example@evil.test/login") as CodeContent.Web).host)
    }

    @Test
    fun wordsAndOddAddressesStayWords() {
        for (text in listOf("Table 12", "see https://example.org", "https://", "http:// x", "javascript:alert(1)", "intent://x#Intent;end", "file:///etc", "tel:", "5901234123457")) {
            assertTrue(text, CodeContent.of(text) is CodeContent.Plain)
        }
    }

    @Test
    fun otherAppsCanOpenNumbersAndMail() {
        assertTrue(CodeContent.of("tel:+15550100") is CodeContent.Other)
        assertTrue(CodeContent.of("mailto:a@example.org") is CodeContent.Other)
    }

    @Test
    fun wifiCodes() {
        assertEquals(CodeContent.Wifi("WIFI:S:Home;T:WPA;P:pass;;", "Home", "pass"), CodeContent.of("WIFI:S:Home;T:WPA;P:pass;;"))
        val odd = CodeContent.of("""WIFI:T:WPA;P:a\;b\:c\\d;S:Caf\, two;;""") as CodeContent.Wifi
        assertEquals("a;b:c\\d", odd.password)
        assertEquals("Caf, two", odd.name)
        assertEquals("", (CodeContent.of("WIFI:S:Open;T:nopass;;") as CodeContent.Wifi).password)
        assertTrue(CodeContent.of("WIFI:T:WPA;;") is CodeContent.Plain)
    }
}
