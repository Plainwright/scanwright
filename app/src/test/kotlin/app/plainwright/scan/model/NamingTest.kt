package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class NamingTest {
    private val zone = ZoneOffset.UTC
    private fun at(date: String, hour: Int = 12) = LocalDate.parse(date).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val now = at("2026-12-10", 9)

    @Test
    fun scansAreNamedAfterTheDayAndTime() {
        assertEquals("Scan 10 Dec 2026 09.00", Naming.newScanName(now, emptyList(), zone))
        assertEquals("Scan 1 Sep 2026 18.34", Naming.newScanName(at("2026-09-01", 18) + 34 * 60_000, emptyList(), zone))
        assertEquals("10 Dec 2026", Naming.day(now, zone))
    }

    @Test
    fun aSecondScanInTheSameMinuteGetsANumber() {
        assertEquals("Scan 10 Dec 2026 09.00 (2)", Naming.newScanName(now, listOf("Scan 10 Dec 2026 09.00"), zone))
        assertEquals(
            "Scan 10 Dec 2026 09.00 (3)",
            Naming.newScanName(now, listOf("Scan 10 Dec 2026 09.00", "Scan 10 Dec 2026 09.00 (2)", "Other"), zone),
        )
        // A renamed scan frees its old name.
        assertEquals("Scan 10 Dec 2026 09.00", Naming.newScanName(now, listOf("Tax return"), zone))
    }

    @Test
    fun pdfFileNamesAreSafe() {
        assertEquals("Scan 10 Dec 2026.pdf", Naming.pdfFileName("Scan 10 Dec 2026"))
        assertEquals("Invoice 3_4 _draft_.pdf", Naming.pdfFileName("Invoice 3/4 \"draft\""))
        assertEquals("Scan.pdf", Naming.pdfFileName("  ...  "))
        assertEquals("Scan.pdf", Naming.pdfFileName(""))
    }

    @Test
    fun picturesAreNumberedOnlyWhenThereAreSeveral() {
        assertEquals("Receipt.jpg", Naming.pictureFileName("Receipt", 1, 1))
        assertEquals("Contract 2.jpg", Naming.pictureFileName("Contract", 2, 3))
        assertEquals("a_b 1.jpg", Naming.pictureFileName("a/b", 1, 2))
    }

    @Test
    fun trashKeepsScansThirtyDays() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(30, Trash.daysLeft(now, now))
        assertEquals(30, Trash.daysLeft(now - 1, now))
        assertEquals(1, Trash.daysLeft(now - 29 * day - 1, now))
        assertEquals(0, Trash.daysLeft(now - 30 * day, now))
        assertEquals(0, Trash.daysLeft(now - 45 * day, now))
        assertEquals(now - 30 * day, Trash.cutoff(now))
    }
}
