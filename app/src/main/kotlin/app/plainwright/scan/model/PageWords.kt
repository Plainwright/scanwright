package app.plainwright.scan.model

/** One word read on a page, with its box in the page picture's pixels. */
data class Word(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    /** Which line of the page it is on, counted from 0 in reading order. */
    val line: Int,
    /** Which paragraph that line belongs to, counted from 0; a new paragraph gets a blank line in [PageWords.text]. */
    val paragraph: Int,
)

/** Every word read on a page [width] by [height] pixels, in reading order. */
data class PageWords(val width: Int, val height: Int, val words: List<Word>) {
    /** The page's text: words on a line joined by spaces, one line per line, a blank line between paragraphs. */
    fun text(): String = buildString {
        var line = -1
        var paragraph = -1
        for (word in words) {
            if (line >= 0) {
                when {
                    word.paragraph != paragraph -> append("\n\n")
                    word.line != line -> append('\n')
                    else -> append(' ')
                }
            }
            append(word.text)
            line = word.line
            paragraph = word.paragraph
        }
    }

    /** One header line, then one word a line: line, paragraph, left, top, right, bottom and the word, tab-separated. */
    fun encode(): String = buildString {
        append(MAGIC).append(' ').append(width).append(' ').append(height).append('\n')
        for (w in words) {
            append(w.line).append('\t').append(w.paragraph).append('\t')
            append(w.left).append('\t').append(w.top).append('\t').append(w.right).append('\t').append(w.bottom).append('\t')
            append(clean(w.text)).append('\n')
        }
    }

    companion object {
        private const val MAGIC = "scanwright-words-1"

        /** Words can't hold tabs or line breaks, or the file couldn't be read back. */
        fun clean(text: String) = text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

        /** Reads what [encode] wrote, or null if it isn't that. Lines it can't read are left out. */
        fun decode(data: String): PageWords? {
            val lines = data.split('\n')
            val head = lines.firstOrNull()?.split(' ') ?: return null
            if (head.size != 3 || head[0] != MAGIC) return null
            val width = head[1].toIntOrNull() ?: return null
            val height = head[2].toIntOrNull() ?: return null
            if (width <= 0 || height <= 0) return null
            val words = lines.drop(1).mapNotNull { row ->
                val f = row.split('\t', limit = 7)
                if (f.size != 7 || f[6].isEmpty()) return@mapNotNull null
                val n = f.take(6).map { it.toIntOrNull() ?: return@mapNotNull null }
                Word(f[6], left = n[2], top = n[3], right = n[4], bottom = n[5], line = n[0], paragraph = n[1])
            }
            return PageWords(width, height, words)
        }
    }
}

/** A word to write into a PDF page's hidden text: where its baseline starts, its size and how wide it must be. */
data class PlacedWord(val text: String, val x: Float, val baseline: Float, val size: Float, val width: Float)

/**
 * Lays out a page's words over its picture in the PDF, so that the hidden text sits where the words are printed:
 * selecting text or searching in a PDF viewer then finds them in the right place.
 */
object TextLayer {
    /** How far up from the bottom of a line its baseline sits, as a share of the line's height (the descenders). */
    private const val DESCENT = 0.22f

    fun place(words: PageWords, placement: PdfPlacement): List<PlacedWord> {
        val sx = placement.width / words.width
        val sy = placement.height / words.height
        val lines = words.words.groupBy { it.line }
        return lines.values.flatMap { line ->
            // One size for the whole line, from its full height, so small letters aren't written smaller.
            val top = line.minOf { it.top }
            val bottom = line.maxOf { it.bottom }
            val height = ((bottom - top) * sy).coerceAtLeast(1f)
            val baseline = placement.top + bottom * sy - height * DESCENT
            line.mapIndexed { i, w ->
                // A space after each word but the last, so copied text keeps its spaces.
                val text = if (i < line.size - 1) w.text + " " else w.text
                val right = if (i < line.size - 1) line[i + 1].left else w.right
                PlacedWord(
                    text = text,
                    x = placement.left + w.left * sx,
                    baseline = baseline,
                    size = height,
                    width = ((right - w.left) * sx).coerceAtLeast(1f),
                )
            }
        }
    }
}
