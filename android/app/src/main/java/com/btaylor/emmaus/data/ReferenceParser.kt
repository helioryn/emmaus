package com.btaylor.emmaus.data

/** A parsed reference such as "John 3:16" or "Ps 23". */
data class ParsedReference(
    val book: Int,
    val chapter: Int,
    val verse: Int? = null
)

/**
 * Reference parsing shared by the search box, the reader and the notebook
 * filter. Mirrors the desktop `DesktopReferenceParser` and macOS
 * `ReferenceParser`: names, short names, common abbreviations, leading numerals
 * with or without a space, and an optional verse. Single-chapter books accept
 * the common "Jude 3" form as chapter 1 verse 3.
 */
object ReferenceParser {
    private val REFERENCE_PATTERN = Regex(
        """^([1-3]?\s*[a-z][a-z .]*?)\s*(\d+)(?:\s*[:.]\s*(\d+))?$"""
    )

    private val extraAliases: Map<String, Int> = mapOf(
        "gen" to 1, "ge" to 1, "gn" to 1, "ex" to 2, "exo" to 2, "lev" to 3, "le" to 3, "lv" to 3,
        "num" to 4, "nu" to 4, "nm" to 4, "nb" to 4, "deut" to 5, "de" to 5, "dt" to 5,
        "josh" to 6, "jos" to 6, "judg" to 7, "jdg" to 7, "jg" to 7, "ruth" to 8, "ru" to 8, "rth" to 8,
        "1sa" to 9, "1sam" to 9, "2sa" to 10, "2sam" to 10, "1ki" to 11, "1kgs" to 11,
        "2ki" to 12, "2kgs" to 12, "1ch" to 13, "1chr" to 13, "2ch" to 14, "2chr" to 14,
        "ezr" to 15, "neh" to 16, "ne" to 16, "est" to 17, "esth" to 17, "job" to 18, "jb" to 18,
        "ps" to 19, "psa" to 19, "pss" to 19, "psalm" to 19, "psalms" to 19,
        "prov" to 20, "pr" to 20, "pro" to 20, "eccl" to 21, "ec" to 21, "ecc" to 21,
        "song" to 22, "sos" to 22, "sng" to 22, "song of solomon" to 22,
        "isa" to 23, "is" to 23, "jer" to 24, "je" to 24, "lam" to 25, "la" to 25,
        "ezek" to 26, "eze" to 26, "ezk" to 26, "dan" to 27, "da" to 27, "dn" to 27,
        "hos" to 28, "ho" to 28, "joel" to 29, "joe" to 29, "jl" to 29, "amos" to 30, "am" to 30,
        "obad" to 31, "ob" to 31, "jonah" to 32, "jon" to 32, "mic" to 33,
        "nah" to 34, "na" to 34, "hab" to 35, "zeph" to 36, "zep" to 36,
        "hag" to 37, "zech" to 38, "zec" to 38, "mal" to 39,
        "matt" to 40, "mt" to 40, "mat" to 40, "mark" to 41, "mk" to 41, "mr" to 41,
        "luke" to 42, "lk" to 42, "luk" to 42, "john" to 43, "jn" to 43, "jhn" to 43,
        "acts" to 44, "ac" to 44, "rom" to 45, "ro" to 45, "rm" to 45,
        "1cor" to 46, "1co" to 46, "2cor" to 47, "2co" to 47, "gal" to 48, "ga" to 48,
        "eph" to 49, "ep" to 49, "phil" to 50, "php" to 50, "col" to 51,
        "1thess" to 52, "1th" to 52, "2thess" to 53, "2th" to 53,
        "1tim" to 54, "1ti" to 54, "2tim" to 55, "2ti" to 55, "titus" to 56, "tit" to 56,
        "phlm" to 57, "phm" to 57, "heb" to 58,
        "jas" to 59, "jam" to 59, "1pet" to 60, "1pe" to 60, "2pet" to 61, "2pe" to 61,
        "1john" to 62, "1jn" to 62, "1jo" to 62, "2john" to 63, "2jn" to 63, "2jo" to 63,
        "3john" to 64, "3jn" to 64, "3jo" to 64, "jude" to 65, "rev" to 66
    )

    fun aliasMap(books: List<Book>): Map<String, Int> {
        val map = HashMap<String, Int>()
        for (book in books) {
            map[book.name.lowercase().replace(".", "")] = book.id
            map[book.short.lowercase().replace(".", "")] = book.id
        }
        for ((alias, id) in extraAliases) map.putIfAbsent(alias, id)
        return map
    }

    fun parse(input: String, books: List<Book>): ParsedReference? {
        val s = input.trim().lowercase().replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return null
        val match = REFERENCE_PATTERN.matchEntire(s) ?: return null
        var rawBook = match.groupValues[1].trim().replace(".", "").replace(Regex("\\s+"), " ")
        if (rawBook.isEmpty()) return null
        if (rawBook.first() in "123" && !rawBook.contains(' ')) {
            rawBook = rawBook.first() + " " + rawBook.drop(1)
        }
        val chapter = match.groupValues[2].toIntOrNull() ?: return null
        if (chapter < 1) return null
        val verseText = match.groupValues[3]
        val verse = if (verseText.isEmpty()) {
            null
        } else {
            verseText.toIntOrNull()?.takeIf { it >= 1 } ?: return null
        }
        val aliases = aliasMap(books)
        val book = aliases[rawBook] ?: aliases[rawBook.replace(" ", "")] ?: return null
        val maxChapter = books.firstOrNull { it.id == book }?.chapters ?: 0
        // Single-chapter books are commonly cited as "Jude 3" or "2 John 5",
        // meaning chapter 1 verse N.
        if (maxChapter == 1 && verse == null && chapter > 1) {
            return ParsedReference(book, 1, chapter)
        }
        if (maxChapter > 0 && chapter > maxChapter) return null
        return ParsedReference(book, chapter, verse)
    }

    /**
     * Drops a verse that is not in the translation, so opening "John 3:99"
     * lands on the chapter without selecting or recording an invalid verse.
     */
    fun validated(
        reference: ParsedReference,
        hasVerse: (book: Int, chapter: Int, verse: Int) -> Boolean
    ): ParsedReference {
        val verse = reference.verse ?: return reference
        return if (hasVerse(reference.book, reference.chapter, verse)) {
            reference
        } else {
            reference.copy(verse = null)
        }
    }
}
