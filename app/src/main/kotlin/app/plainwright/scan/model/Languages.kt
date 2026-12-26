package app.plainwright.scan.model

import java.util.Locale

/**
 * The languages text is read in. Tesseract has a file for each, named after the language, such as `deu.traineddata` for
 * German; here a language is that name, its code. Kept apart from Android, to be tested.
 */
object Languages {
    const val ENGLISH = "eng"

    /** Each language more makes reading slower and more words look like something they aren't. */
    const val MAX = 3

    private const val FILE = ".traineddata"
    private val code = Regex("[A-Za-z]{3}(_[A-Za-z]{2,8}){0,2}")

    /** Tesseract's codes whose language Java knows only by its two letters, or by another name. */
    private val tags = mapOf(
        "chi_sim" to "zh-Hans", "chi_tra" to "zh-Hant", "chi_sim_vert" to "zh-Hans", "chi_tra_vert" to "zh-Hant",
        "aze_cyrl" to "az-Cyrl", "srp_latn" to "sr-Latn", "uzb_cyrl" to "uz-Cyrl", "kur_ara" to "ckb", "kmr" to "ku",
    )

    /** ISO's three-letter codes for languages that also have two letters. */
    private val short: Map<String, String> by lazy {
        Locale.getISOLanguages().filter { it.length == 2 }.mapNotNull { two ->
            runCatching { Locale.Builder().setLanguage(two).build().isO3Language }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { it to two }
        }.toMap()
    }

    /** The language a file is for: "deu.traineddata", also when the browser called it "deu (1).traineddata". Null for other files. */
    fun codeOf(fileName: String): String? {
        val name = fileName.substringAfterLast('/')
        if (!name.endsWith(FILE, ignoreCase = true)) return null
        return name.dropLast(FILE.length).replace(Regex("\\s*\\(\\d+\\)$"), "").takeIf(code::matches)
    }

    private fun tag(language: String): String = tags[language] ?: language.substringBefore('_').let { short[it] ?: it }

    /** What the language is called in the phone's own language, or its code when Java has no name for it. */
    fun nameOf(language: String, locale: Locale = Locale.getDefault()): String {
        val own = Locale.forLanguageTag(tag(language))
        val name = own.getDisplayName(locale).takeIf { it.isNotBlank() && !it.equals(own.language, ignoreCase = true) } ?: return language
        return name.replaceFirstChar { it.titlecase(locale) } + if (language.endsWith("_vert")) " ($language)" else ""
    }

    /** What to read before anything was chosen: English, and the phone's own languages that are [available]. */
    fun start(phone: List<Locale>, available: List<String>): List<String> {
        val own = phone.mapNotNull { locale -> available.firstOrNull { Locale.forLanguageTag(tag(it)).language == locale.language } }
        return (listOf(ENGLISH) + own).distinct().take(MAX)
    }

    /** [chosen] without what isn't [available] any more; never empty. */
    fun usable(chosen: List<String>, available: List<String>): List<String> =
        chosen.filter { it in available }.distinct().take(MAX).ifEmpty { listOf(ENGLISH) }
}
