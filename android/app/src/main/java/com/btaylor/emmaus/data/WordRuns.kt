package com.btaylor.emmaus.data

/**
 * Pure construction of the reader's tappable word runs for one verse.
 *
 * Accuracy contract: a run is exactly the surface text the reader tapped,
 * carrying its token's full Strong's ID list and morphology codes plus the
 * token index, so deliberate word selection can show that word — never a
 * neighbouring word, never just the first attached ID, never another
 * occurrence's parsing.
 */
object WordRuns {
    fun build(verse: Verse): List<WordRun> {
        val out = mutableListOf<WordRun>()
        out += WordRun("${verse.number}", verseNumber = true)
        val tokens = verse.tokens ?: listOf(Token(verse.text))
        tokens.forEachIndexed { tokenIndex, token ->
            for (raw in splitSurface(token.text)) {
                if (raw.isEmpty()) continue
                val punctuationOnly = raw.none { it.isLetterOrDigit() }
                if (punctuationOnly && out.isNotEmpty() && !out.last().verseNumber) {
                    out[out.lastIndex] = out.last().copy(text = out.last().text + raw)
                    continue
                }
                out += WordRun(
                    text = raw,
                    strongs = token.strongs,
                    morph = token.morph,
                    tokenIndex = tokenIndex,
                    red = token.red,
                    italic = token.italic || token.heading,
                    heading = token.heading
                )
            }
        }
        return out
    }

    /**
     * Splits token text into surface words. Spaces separate words; em/en
     * dashes join two words in the text ("word—word") but each side must be
     * separately selectable, so the dash stays attached to the left word.
     */
    fun splitSurface(text: String): List<String> {
        val out = mutableListOf<String>()
        for (chunk in text.split(' ')) {
            if (chunk.isEmpty()) continue
            var start = 0
            for (i in chunk.indices) {
                if ((chunk[i] == '—' || chunk[i] == '–') && i > start && i < chunk.lastIndex) {
                    out += chunk.substring(start, i + 1)
                    start = i + 1
                }
            }
            if (start < chunk.length) out += chunk.substring(start)
        }
        return out
    }
}
