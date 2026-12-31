package com.btaylor.emmaus.data

/**
 * Pure organization for saved verses (notes, highlights, bookmarks).
 *
 * Keys are "book-chapter-verse" strings. Sorting them as strings puts
 * book 10 before book 2 and chapter 10 before chapter 2, which made the
 * Notebook look scrambled. Everything here sorts and groups numerically,
 * in Bible order.
 */
object NotebookOrganizer {
    fun parse(key: String): Triple<Int, Int, Int>? {
        val parts = key.split("-")
        if (parts.size != 3) return null
        val book = parts[0].toIntOrNull() ?: return null
        val chapter = parts[1].toIntOrNull() ?: return null
        val verse = parts[2].toIntOrNull() ?: return null
        return Triple(book, chapter, verse)
    }

    /** Bible order: book, then chapter, then verse, all numeric. */
    fun sortedKeys(keys: Collection<String>): List<String> =
        keys.sortedWith(
            compareBy(
                { parse(it)?.first ?: Int.MAX_VALUE },
                { parse(it)?.second ?: Int.MAX_VALUE },
                { parse(it)?.third ?: Int.MAX_VALUE }
            )
        )

    /** Groups sorted keys by book, preserving Bible order of books and keys. */
    fun groupByBook(keys: Collection<String>): List<Pair<Int, List<String>>> {
        val groups = linkedMapOf<Int, MutableList<String>>()
        for (key in sortedKeys(keys)) {
            val book = parse(key)?.first ?: continue
            groups.getOrPut(book) { mutableListOf() } += key
        }
        return groups.entries.map { it.key to it.value.toList() }
    }
}
