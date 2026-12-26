package app.plainwright.scan.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class LanguagesTest {
    @Test
    fun aFileSaysWhichLanguageItIs() {
        assertEquals("deu", Languages.codeOf("deu.traineddata"))
        assertEquals("amh", Languages.codeOf("amh (1).traineddata"))
        assertEquals("chi_sim_vert", Languages.codeOf("chi_sim_vert.traineddata"))
        assertNull(Languages.codeOf("deu.traineddata.part"))
        assertNull(Languages.codeOf("eng.version"))
        assertNull(Languages.codeOf("holiday.jpg"))
        // Never a name that could point somewhere else, or at two languages.
        assertNull(Languages.codeOf("..\\x.traineddata"))
        assertNull(Languages.codeOf("eng+deu.traineddata"))
        assertNull(Languages.codeOf(".traineddata"))
    }

    @Test
    fun languagesHaveNamesPeopleKnow() {
        assertEquals("German", Languages.nameOf("deu", Locale.ENGLISH))
        assertEquals("Amharic", Languages.nameOf("amh", Locale.ENGLISH))
        assertEquals("Deutsch", Languages.nameOf("deu", Locale.GERMAN))
        assertEquals("osd_x", Languages.nameOf("osd_x", Locale.ENGLISH))
    }

    @Test
    fun itStartsWithEnglishAndThePhonesOwnLanguages() {
        val available = listOf("eng", "deu", "fra")
        assertEquals(listOf("eng"), Languages.start(listOf(Locale.US), available))
        assertEquals(listOf("eng", "deu"), Languages.start(listOf(Locale.GERMANY, Locale.US), available))
        assertEquals(listOf("eng"), Languages.start(listOf(Locale.JAPAN), available))
    }

    @Test
    fun aLanguageThatIsGoneIsNotUsed() {
        assertEquals(listOf("fra"), Languages.usable(listOf("amh", "fra", "fra"), listOf("eng", "fra")))
        assertEquals(listOf("eng"), Languages.usable(listOf("amh"), listOf("eng", "fra")))
        assertEquals(Languages.MAX, Languages.usable(listOf("a", "b", "c", "d"), listOf("a", "b", "c", "d")).size)
    }
}
