package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Token

/**
 * Finds the ranges of [verseText] that come from red-letter tokens (the words
 * of Christ) so the reader can colour them without changing the text.
 *
 * The stored plain text is the token text with every run of whitespace
 * collapsed to one space and the ends trimmed (see `tools/import_bible.py`).
 * The ranges are computed from the stored tokens and only returned when the
 * rebuilt text is exactly [verseText]; if tokens are missing or out of sync the
 * result is empty, so the reader falls back to plain ink rather than marking
 * the wrong words.
 */
object DesktopRedLetter {
    data class Span(val start: Int, val end: Int)
    data class TokenSpan(val token: Token, val start: Int, val end: Int)

    /**
     * Maps stored word tokens back to exact character ranges in the verse.
     * Like red-letter rendering, this refuses to guess if importer text and
     * verse text no longer line up after whitespace normalization.
     */
    fun tokenSpans(verseText: String, tokens: List<Token>?): List<TokenSpan> {
        if (verseText.isEmpty() || tokens.isNullOrEmpty()) return emptyList()
        val raw = StringBuilder()
        val ranges = ArrayList<IntRange>(tokens.size)
        for (token in tokens) {
            val start = raw.length
            raw.append(token.text)
            ranges += start until raw.length
        }
        val mapped = IntArray(raw.length) { -1 }
        val normalized = StringBuilder()
        var pendingSpace = false
        for (index in raw.indices) {
            val ch = raw[index]
            if (ch.isSpace()) {
                if (normalized.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    normalized.append(' ')
                    pendingSpace = false
                }
                mapped[index] = normalized.length
                normalized.append(ch)
            }
        }
        if (normalized.toString() != verseText) return emptyList()

        return tokens.mapIndexedNotNull { index, token ->
            val range = ranges[index]
            val offsets = range.mapNotNull { mapped.getOrNull(it)?.takeIf { value -> value >= 0 } }
            if (offsets.isEmpty()) null else TokenSpan(token, offsets.first(), offsets.last() + 1)
        }
    }

    fun spans(verseText: String, tokens: List<Token>?): List<Span> {
        if (tokens.isNullOrEmpty()) return emptyList()
        val spans = mutableListOf<Span>()
        for ((token, start, end) in tokenSpans(verseText, tokens)) {
            if (!token.red) continue
            val last = spans.lastOrNull()
            if (last != null && start <= last.end) {
                spans[spans.lastIndex] = Span(last.start, maxOf(last.end, end))
            } else {
                spans += Span(start, end)
            }
        }
        return spans
    }

    private fun Char.isSpace(): Boolean = isWhitespace() || Character.isSpaceChar(this)
}
