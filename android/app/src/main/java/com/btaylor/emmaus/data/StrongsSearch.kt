package com.btaylor.emmaus.data

/**
 * Ranking for the lexicon search. A plain `LIKE '%Christ%' ORDER BY id` put Gaius
 * first because "Christ" appeared in its definition; the gloss and KJV usage were
 * never consulted, and inflected words ("sanctified") missed entirely.
 */
object StrongsSearch {
    /** The query plus common inflections, so "sanctified" finds "sanctify". */
    fun terms(query: String): List<String> {
        val base = query.trim().lowercase()
        if (base.isEmpty()) return emptyList()
        val out = mutableListOf(base)
        fun add(value: String) {
            if (value.length > 2 && value !in out) out += value
        }
        when {
            base.endsWith("ied") && base.length > 4 -> add(base.dropLast(3) + "y")
            base.endsWith("ed") && base.length > 4 -> {
                add(base.dropLast(2)); add(base.dropLast(1))
            }
            base.endsWith("ing") && base.length > 5 -> {
                add(base.dropLast(3)); add(base.dropLast(3) + "e")
            }
            base.endsWith("es") && base.length > 3 -> add(base.dropLast(2))
            base.endsWith("s") && base.length > 3 -> add(base.dropLast(1))
        }
        return out
    }

    /** Lower is better; null means no match. */
    fun score(entry: StrongsEntry, terms: List<String>): Int? {
        var best: Int? = null
        fun consider(value: Int) { if (best == null || value < best!!) best = value }

        val id = entry.id.lowercase()
        val lemma = entry.lemma.lowercase()
        val translit = entry.translit.lowercase()
        val gloss = entry.gloss.lowercase()
        val usage = entry.kjvUsage.lowercase()
        val definition = entry.definition.lowercase()
        val glossTokens = tokens(entry.gloss)
        val usageTokens = tokens(entry.kjvUsage)

        for (term in terms) {
            if (id == term) consider(0)
            if (lemma == term || translit == term) consider(1)
            if (term in glossTokens) consider(2)
            if (term in usageTokens) consider(3)
            if (term in gloss) consider(4)
            if (term in usage) consider(5)
            if (term in lemma || term in translit) consider(6)
            if (term in definition) consider(8)
        }
        return best
    }

    fun ranked(entries: List<StrongsEntry>, query: String, limit: Int): List<StrongsEntry> {
        val terms = terms(query)
        if (terms.isEmpty()) return emptyList()
        return entries
            .mapNotNull { entry -> score(entry, terms)?.let { entry to it } }
            .sortedWith(compareBy({ it.second }, { number(it.first.id) }, { it.first.id }))
            .take(limit)
            .map { it.first }
    }

    /** Strong's number without the language prefix or trailing variant letter. */
    fun number(id: String): Int =
        id.dropWhile { !it.isDigit() }.takeWhile { it.isDigit() }.toIntOrNull() ?: Int.MAX_VALUE

    private fun tokens(text: String): Set<String> =
        text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }.toSet()
}
