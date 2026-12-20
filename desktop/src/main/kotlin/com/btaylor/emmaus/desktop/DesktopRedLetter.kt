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

    fun spans(verseText: String, tokens: List<Token>?): List<Span> {
        if (verseText.isEmpty() || tokens.isNullOrEmpty()) return emptyList()
        if (tokens.none { it.red && it.text.isNotBlank() }) return emptyList()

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

        val spans = mutableListOf<Span>()
        for ((index, token) in tokens.withIndex()) {
            if (!token.red) continue
            val range = ranges[index]
            if (range.isEmpty()) continue
            var start = -1
            var end = -1
            for (position in range) {
                val offset = mapped[position]
                if (offset >= 0) {
                    if (start < 0) start = offset
                    end = offset + 1
                }
            }
            if (start < 0) continue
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
