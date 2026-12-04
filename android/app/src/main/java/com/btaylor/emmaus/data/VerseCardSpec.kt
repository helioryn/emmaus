package com.btaylor.emmaus.data

/**
 * Everything a share card shows, kept free of Android types so the content rules
 * (attribution, background rotation) can be tested on the JVM.
 */
data class VerseCardSpec(
    val verseText: String,
    val reference: String,
    val translationName: String,
    val attribution: String,
    val background: Int = 0
) {
    companion object {
        const val PALETTE_COUNT = 4

        fun nextBackground(index: Int): Int = (index + 1) % PALETTE_COUNT

        /**
         * One readable credit line. Licences often repeat the attribution, so
         * duplicates are dropped, whitespace collapsed, and the result capped at
         * a single line's worth of text.
         */
        fun creditLine(license: String, attribution: String): String {
            val parts = listOf(license, attribution)
                .map { it.trim().trimEnd('.') }
                .filter { it.isNotEmpty() }
                .distinct()
            val joined = parts.joinToString(". ")
                .replace(Regex("\\s+"), " ")
            return if (joined.length <= 140) joined else joined.take(137).trimEnd() + "…"
        }
    }
}
