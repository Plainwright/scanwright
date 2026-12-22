package app.plainwright.scan.model

import java.util.Locale

/** Searching the text read on pages: any case, and a line break counts as a space. */
object SearchText {
    private val spaces = Regex("""\s+""")

    /** [text] the way it is stored for searching: small letters, and every run of spaces or lines as one space. */
    fun fold(text: String): String = text.lowercase(Locale.ROOT).replace(spaces, " ").trim()

    /**
     * A SQL LIKE pattern finding [query] anywhere in folded text, or null for an empty search.
     * `%`, `_` and `\` in the search are taken literally, with `\` as the escape character.
     */
    fun likePattern(query: String): String? {
        val q = fold(query)
        if (q.isEmpty()) return null
        val escaped = buildString {
            for (c in q) {
                if (c == '%' || c == '_' || c == '\\') append('\\')
                append(c)
            }
        }
        return "%$escaped%"
    }

    /**
     * A short piece of [text] around the first place [query] is found, on one line, for the scans list:
     * about [width] characters, with … where it was cut. Null when the query isn't in the text.
     */
    fun snippet(text: String, query: String, width: Int = 60): String? {
        val q = fold(query)
        if (q.isEmpty()) return null
        val flat = text.replace(spaces, " ").trim()
        // Folding only changes case and spaces, and flat has single spaces already, so positions line up
        // except where lower-casing changes a letter's length; then fall back to the start of the text.
        val folded = flat.lowercase(Locale.ROOT)
        val at = folded.indexOf(q)
        if (at < 0) return null
        if (folded.length != flat.length) return clip(flat, 0, width)
        val before = ((width - q.length) / 3).coerceAtLeast(8)
        var start = (at - before).coerceAtLeast(0)
        // Start at a word, not in the middle of one.
        if (start > 0) {
            val space = flat.indexOf(' ', start)
            if (space in start until at) start = space + 1
        }
        return clip(flat, start, width)
    }

    private fun clip(flat: String, start: Int, width: Int): String {
        var end = (start + width).coerceAtMost(flat.length)
        if (end < flat.length) {
            val space = flat.lastIndexOf(' ', end)
            if (space > start + width / 2) end = space
        }
        val body = flat.substring(start, end).trim()
        return (if (start > 0) "…" else "") + body + (if (end < flat.length) "…" else "")
    }
}
