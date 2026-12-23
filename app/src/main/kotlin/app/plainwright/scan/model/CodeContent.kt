package app.plainwright.scan.model

import java.net.URI

/** What a QR code or barcode says. */
sealed interface CodeContent {
    /** Everything in the code, as it is written there. */
    val text: String

    /** A web page. [host] is the site it really goes to, whatever the rest of the address looks like. */
    data class Web(override val text: String, val host: String) : CodeContent

    /** Something another app can open: a phone number, an email address, a place on a map. */
    data class Other(override val text: String) : CodeContent

    data class Wifi(override val text: String, val name: String, val password: String) : CodeContent

    data class Plain(override val text: String) : CodeContent

    companion object {
        private val OPENABLE = setOf("tel", "mailto", "geo", "sms", "smsto")

        fun of(text: String): CodeContent {
            val t = text.trim()
            if (t.startsWith("WIFI:", ignoreCase = true)) wifi(t)?.let { return it }
            // Only an address and nothing else: words with an address in them stay words.
            val scheme = t.substringBefore(':', "").lowercase()
            if (scheme.isNotEmpty() && t.none { it.isWhitespace() || it.isISOControl() }) {
                if (scheme == "http" || scheme == "https") {
                    val host = runCatching { URI(t).host }.getOrNull()
                    if (!host.isNullOrBlank()) return Web(t, host.lowercase())
                }
                if (scheme in OPENABLE && t.length > scheme.length + 1) return Other(t)
            }
            return Plain(text)
        }

        /** `WIFI:S:name;T:WPA;P:password;;`, where `\` stands before a `;`, `:`, `,`, `"` or `\` that is part of a word. */
        private fun wifi(text: String): Wifi? {
            val fields = HashMap<String, String>()
            val part = StringBuilder()
            var key: String? = null
            var i = "WIFI:".length
            while (i < text.length) {
                val c = text[i]
                when {
                    c == '\\' && i + 1 < text.length -> part.append(text[++i])
                    c == ':' && key == null -> {
                        key = part.toString().uppercase()
                        part.clear()
                    }
                    c == ';' -> {
                        key?.let { fields.putIfAbsent(it, part.toString()) }
                        key = null
                        part.clear()
                    }
                    else -> part.append(c)
                }
                i++
            }
            key?.let { fields.putIfAbsent(it, part.toString()) }
            val name = fields["S"]?.ifEmpty { null } ?: return null
            return Wifi(text, name, fields["P"].orEmpty())
        }
    }
}
