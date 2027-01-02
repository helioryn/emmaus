package com.btaylor.emmaus.data

import java.text.Normalizer

/**
 * Turns typed text into a safe FTS4 MATCH expression.
 *
 * Mirrors `Sources/Emmaus/SearchQuery.swift` so both platforms interpret a
 * query the same way. Every term is quoted, so punctuation can never be read
 * as FTS syntax; `AND`, `OR` and `NOT` survive as operators.
 */
object SearchQuery {
    const val MAX_LENGTH = 200

    sealed class Token {
        data class Word(val text: String, val prefix: Boolean = false) : Token()
        data class Phrase(val text: String) : Token()
        data class Op(val name: String) : Token()
    }

    fun ftsExpression(raw: String): String? {
        val tokens = tokenize(raw).toMutableList()
        if (tokens.isEmpty()) return null

        val last = tokens.lastOrNull()
        if (last is Token.Word && !last.prefix && last.text.length >= 2) {
            tokens[tokens.size - 1] = Token.Word(last.text, prefix = true)
        }

        val pieces = mutableListOf<String>()
        for (token in tokens) {
            when (token) {
                is Token.Op -> {
                    if (pieces.isEmpty() || isOperator(pieces.last())) continue
                    pieces += token.name
                }
                is Token.Word -> {
                    val word = sanitize(token.text, allowSpaces = false) ?: continue
                    if (word.none { it.isLetterOrDigit() }) continue
                    pieces += "\"$word\"" + if (token.prefix) "*" else ""
                }
                is Token.Phrase -> {
                    val phrase = sanitize(token.text, allowSpaces = true) ?: continue
                    pieces += "\"$phrase\""
                }
            }
        }
        while (pieces.isNotEmpty() && isOperator(pieces.last())) {
            pieces.removeAt(pieces.size - 1)
        }
        return join(pieces).ifEmpty { null }
    }

    fun tokenize(raw: String): List<Token> {
        val chars = raw.take(MAX_LENGTH)
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < chars.length) {
            val c = chars[i]
            if (c.isWhitespace()) { i++; continue }
            if (c == '"') {
                var j = i + 1
                val body = StringBuilder()
                var closed = false
                while (j < chars.length) {
                    if (chars[j] == '"') { closed = true; break }
                    body.append(chars[j])
                    j++
                }
                if (closed) {
                    if (body.isNotBlank()) tokens += Token.Phrase(body.toString())
                    i = j + 1
                } else {
                    i++
                }
                continue
            }
            var j = i
            val body = StringBuilder()
            while (j < chars.length && !chars[j].isWhitespace() && chars[j] != '"') {
                body.append(chars[j])
                j++
            }
            tokens += bareWords(body.toString())
            i = j
        }
        return tokens
    }

    private fun bareWords(raw: String): List<Token> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val upper = trimmed.uppercase()
        if (upper == "AND" || upper == "OR" || upper == "NOT") return listOf(Token.Op(upper))
        var text = trimmed
        var prefix = false
        while (text.endsWith("*")) {
            text = text.dropLast(1)
            prefix = true
        }
        if (text.isEmpty()) return emptyList()
        return listOf(Token.Word(text, prefix))
    }

    private fun isOperator(piece: String): Boolean =
        piece == "AND" || piece == "OR" || piece == "NOT"

    private fun join(pieces: List<String>): String {
        val out = StringBuilder()
        var lastWasOperator = false
        for (piece in pieces) {
            when {
                isOperator(piece) -> {
                    out.append(' ').append(piece)
                    lastWasOperator = true
                }
                out.isEmpty() -> {
                    out.append(piece)
                    lastWasOperator = false
                }
                lastWasOperator -> {
                    out.append(' ').append(piece)
                    lastWasOperator = false
                }
                else -> {
                    out.append(" AND ").append(piece)
                    lastWasOperator = false
                }
            }
        }
        return out.toString()
    }

    fun sanitize(raw: String, allowSpaces: Boolean): String? {
        val out = StringBuilder()
        for (ch in raw) {
            val type = Character.getType(ch)
            val keep = ch.isLetterOrDigit() ||
                ch == '\'' || ch == '’' || ch == '-' ||
                type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt() ||
                (allowSpaces && ch.isWhitespace())
            if (keep) out.append(if (allowSpaces && ch.isWhitespace()) ' ' else ch)
        }
        val collapsed = out.toString().replace(Regex(" {2,}"), " ").trim()
        return collapsed.ifEmpty { null }
    }

    /** Words a literal (LIKE) fallback should all require. */
    fun literalTerms(raw: String): List<String> = tokenize(raw).mapNotNull { token ->
        when (token) {
            is Token.Word -> sanitize(token.text, allowSpaces = false)
            is Token.Phrase -> null
            is Token.Op -> null
        }
    }

    /**
     * Letters only, lowercased, with marks and punctuation removed.
     *
     * The original-language texts carry points and accents, so a query typed
     * without them is matched against this folded form instead.
     */
    fun plain(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD).lowercase()
        val out = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            when (Character.getType(ch)) {
                Character.NON_SPACING_MARK.toInt(),
                Character.COMBINING_SPACING_MARK.toInt(),
                Character.ENCLOSING_MARK.toInt(),
                Character.FORMAT.toInt() -> Unit
                Character.SPACE_SEPARATOR.toInt() -> out.append(' ')
                Character.DECIMAL_DIGIT_NUMBER.toInt(),
                Character.LETTER_NUMBER.toInt(),
                Character.OTHER_NUMBER.toInt(),
                Character.UPPERCASE_LETTER.toInt(),
                Character.LOWERCASE_LETTER.toInt(),
                Character.TITLECASE_LETTER.toInt(),
                Character.MODIFIER_LETTER.toInt(),
                Character.OTHER_LETTER.toInt() ->
                    out.append(if (ch == '\u03C2') '\u03C3' else ch)
                else -> Unit
            }
        }
        return out.toString()
    }
}

/**
 * Bounded typo tolerance for one-box search: a small per-translation
 * vocabulary and Damerau-Levenshtein suggestions for plain words with no
 * exact/prefix match. Shared by Android and desktop so both platforms suggest
 * the same correction. Mirrors `SearchCorrection` in SearchQuery.swift.
 */
object SearchCorrection {
    /** At most this many candidates per word; only the top one is used. */
    const val MAX_CANDIDATES = 3

    private val STRONGS = Regex("^[HGhg]\\s*0*\\d{1,5}[A-Za-z]?$")

    /** Counts folded words across verse texts in one pass per verse. */
    fun buildVocabulary(texts: Iterable<String>): Map<String, Int> {
        val counts = HashMap<String, Int>(4096)
        for (text in texts) addText(text, counts)
        return counts
    }

    private fun addText(text: String, counts: MutableMap<String, Int>) {
        val folded = SearchQuery.plain(text)
        var start = -1
        for (i in 0..folded.length) {
            if (i == folded.length || folded[i] == ' ') {
                if (start >= 0) {
                    val word = folded.substring(start, i)
                    if (word.any { it.isLetter() }) counts[word] = (counts[word] ?: 0) + 1
                    start = -1
                }
            } else if (start < 0) {
                start = i
            }
        }
    }

    /**
     * Returns up to [MAX_CANDIDATES] vocabulary words within the bounded
     * edit distance of [term], ranked by distance, corpus frequency and
     * alphabetically (deterministic tie-break).
     */
    fun suggest(term: String, vocabulary: Map<String, Int>): List<String> {
        val folded = SearchQuery.plain(term)
        if (folded.length < 3) return emptyList()
        val max = if (folded.length >= 7) 2 else 1
        val scored = ArrayList<Scored>()
        for ((word, count) in vocabulary) {
            if (word == folded) continue
            if (kotlin.math.abs(word.length - folded.length) > max) continue
            val distance = damerauLevenshtein(folded, word, max) ?: continue
            scored += Scored(word, distance, count)
        }
        scored.sortWith(
            compareBy<Scored> { it.distance }
                .thenByDescending { it.count }
                .thenBy { it.word }
        )
        return scored.take(MAX_CANDIDATES).map { it.word }
    }

    private data class Scored(val word: String, val distance: Int, val count: Int)

    /**
     * Rewrites plain-word typos to their best vocabulary candidate, leaving
     * valid words, prefixes, quoted phrases, operators, references and
     * Strong's codes untouched. Returns null when nothing changed.
     */
    fun correctedQuery(raw: String, vocabulary: Map<String, Int>): String? {
        if (vocabulary.isEmpty()) return null
        // References and Strong's codes carry digits; never "correct" them.
        if (raw.any { it.isDigit() }) return null
        val tokens = SearchQuery.tokenize(raw)
        if (tokens.isEmpty()) return null
        var changed = false
        val pieces = ArrayList<String>(tokens.size)
        for ((index, token) in tokens.withIndex()) {
            when (token) {
                is SearchQuery.Token.Op -> pieces += token.name
                is SearchQuery.Token.Phrase -> pieces += "\"${token.text}\""
                is SearchQuery.Token.Word -> {
                    val clean = SearchQuery.sanitize(token.text, allowSpaces = false)
                    if (clean == null) continue
                    val suffix = if (token.prefix) "*" else ""
                    if (STRONGS.matches(token.text.trim())) {
                        pieces += clean + suffix
                        continue
                    }
                    val folded = SearchQuery.plain(clean)
                    val implicitPrefix = token.prefix ||
                        (index == tokens.lastIndex && token.text.length >= 2)
                    val valid = if (implicitPrefix) {
                        hasPrefix(folded, vocabulary)
                    } else {
                        vocabulary.containsKey(folded)
                    }
                    if (valid || folded.length < 3) {
                        pieces += clean + suffix
                        continue
                    }
                    val replacement = suggest(folded, vocabulary).firstOrNull()
                    if (replacement == null) {
                        pieces += clean + suffix
                        continue
                    }
                    pieces += matchCase(clean, replacement) + suffix
                    changed = true
                }
            }
        }
        if (!changed) return null
        return pieces.joinToString(" ")
    }

    private fun hasPrefix(prefix: String, vocabulary: Map<String, Int>): Boolean {
        if (prefix.isEmpty()) return false
        if (vocabulary.containsKey(prefix)) return true
        for (word in vocabulary.keys) {
            if (word.startsWith(prefix)) return true
        }
        return false
    }

    private fun matchCase(original: String, replacement: String): String {
        if (original.isEmpty() || replacement.isEmpty()) return replacement
        return if (original.first().isUpperCase()) {
            replacement.substring(0, 1).uppercase() + replacement.substring(1)
        } else {
            replacement
        }
    }

    /** Optimal string alignment distance, or null when it exceeds [maxDistance]. */
    fun damerauLevenshtein(a: String, b: String, maxDistance: Int): Int? {
        val n = a.length
        val m = b.length
        if (kotlin.math.abs(n - m) > maxDistance) return null
        if (n == 0) return if (m <= maxDistance) m else null
        if (m == 0) return if (n <= maxDistance) n else null
        var prev2 = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var value = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = minOf(value, prev2[j - 2] + 1)
                }
                curr[j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxDistance) return null
            val tmp = prev2
            prev2 = prev
            prev = curr
            curr = tmp
        }
        return if (prev[m] <= maxDistance) prev[m] else null
    }
}
