package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.StrongsEntry
import kotlinx.coroutines.CancellationException

/** A jump waiting on an uninstalled translation pack. */
data class PendingJump(
    val translationCode: String,
    val book: Int,
    val chapter: Int,
    val verse: Int?
)

/** A parsed reference such as "John 3:16" or "Ps 23". */
data class SearchReference(
    val book: Int,
    val chapter: Int,
    val verse: Int? = null
) {
    fun label(books: List<Book>): String =
        DesktopReferenceParser.label(books.firstOrNull { it.id == book }, chapter, verse)
}

/**
 * Reference parsing shared by the search box, the home shortcut and the
 * reader's Go to dialog. Mirrors Android's `parseReference` and macOS
 * `ReferenceParser` (names, short names, OSIS-ish abbreviations, leading
 * numerals with or without a space, and an optional verse or verse range).
 */
object DesktopReferenceParser {
    private val STRONGS_PATTERN = Regex("""^[HG]\s*0*\d{1,5}[A-Z]?$""", RegexOption.IGNORE_CASE)
    private val REFERENCE_PATTERN = Regex(
        """^([1-3]?\s*[a-z][a-z .]*?)\s*(\d+)(?:\s*[:.]\s*(\d+)(?:\s*[-–—]\s*\d+)?)?$"""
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

    fun looksLikeStrongs(input: String): Boolean = STRONGS_PATTERN.matches(input.trim())

    fun aliasMap(books: List<Book>): Map<String, Int> {
        val map = HashMap<String, Int>()
        for (book in books) {
            map[book.name.lowercase()] = book.id
            map[book.short.lowercase().replace(".", "")] = book.id
        }
        for ((alias, id) in extraAliases) map.putIfAbsent(alias, id)
        return map
    }

    fun parse(input: String, books: List<Book>): SearchReference? {
        val s = input.trim().lowercase().replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return null
        val match = REFERENCE_PATTERN.matchEntire(s) ?: return null
        var rawBook = match.groupValues[1].trim().replace(".", "").replace(Regex("\\s+"), " ")
        if (rawBook.isEmpty()) return null
        // "1john 3:16" and "1 Cor 13:4" share the same book.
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
            return SearchReference(book, 1, chapter)
        }
        if (maxChapter > 0 && chapter > maxChapter) return null
        return SearchReference(book, chapter, verse)
    }

    fun label(book: Book?, chapter: Int, verse: Int? = null): String {
        val name = book?.name ?: DesktopStrings.text(DesktopStringKeys.home_book_fallback)
        return if (verse != null) "$name $chapter:$verse" else "$name $chapter"
    }
}

/** Which translations a search looks in: every installed one, or a single installed code. */
sealed class SearchTranslationMode {
    data object AllInstalled : SearchTranslationMode()
    data class Only(val code: String) : SearchTranslationMode()

    fun storageValue(): String = when (this) {
        AllInstalled -> ALL
        is Only -> code
    }

    companion object {
        const val ALL = "all"

        fun parse(stored: String?): SearchTranslationMode {
            val clean = stored?.trim().orEmpty()
            return if (clean.isEmpty() || clean.equals(ALL, ignoreCase = true)) AllInstalled else Only(clean)
        }
    }
}

/** One verse hit and the translation it came from. */
data class DesktopSearchHit(
    val hit: SearchHit,
    val translation: String
)

data class DesktopSearchResults(
    val query: String = "",
    val hits: List<DesktopSearchHit> = emptyList(),
    val truncated: Boolean = false,
    val commentary: List<CommentaryEntry> = emptyList(),
    val dictionary: List<DictionaryEntry> = emptyList(),
    val strongs: List<StrongsEntry> = emptyList(),
    val correctedQuery: String? = null,
    val error: String? = null
) {
    val totalCount: Int get() = hits.size + commentary.size + dictionary.size + strongs.size
    val isEmpty: Boolean get() = hits.isEmpty() && commentary.isEmpty() && dictionary.isEmpty() && strongs.isEmpty()
}

/**
 * Runs the one-box search: verses across the chosen installed translations,
 * plus commentary, dictionary and Strong's matches. Database work stays in
 * [DesktopBible] under its core/pack locks; this object only coordinates the
 * per-translation queries, ranking, limits and cancellation checks.
 */
object DesktopSearchEngine {
    const val DEFAULT_LIMIT = 200
    const val PAGE_STEP = 200
    const val VISIBLE_INITIAL = 8
    const val COMMENTARY_LIMIT = 12
    const val DICTIONARY_LIMIT = 8
    const val STRONGS_LIMIT = 8

    fun installedTranslations(bible: DesktopBible): List<String> =
        bible.translations.map { it.code }.filter { bible.isInstalled(it) }

    /** The translation to fall back to when the current one needs an uninstalled pack. */
    fun fallbackTranslation(bible: DesktopBible): String? {
        val installed = installedTranslations(bible)
        return installed.firstOrNull { it == "KJV" } ?: installed.firstOrNull()
    }

    fun resolveTranslations(bible: DesktopBible, mode: SearchTranslationMode): List<String> = when (mode) {
        SearchTranslationMode.AllInstalled -> installedTranslations(bible)
        is SearchTranslationMode.Only -> if (bible.isInstalled(mode.code)) listOf(mode.code) else emptyList()
    }

    /**
     * Drops a verse that is not in the loaded chapter (e.g. "John 3:99"), so
     * the reader opens the chapter without selecting or recording an invalid
     * verse.
     */
    fun validatedReference(
        bible: DesktopBible,
        translation: String,
        reference: SearchReference
    ): SearchReference {
        val verse = reference.verse ?: return reference
        return if (bible.hasVerse(translation, reference.book, reference.chapter, verse)) {
            reference
        } else {
            reference.copy(verse = null)
        }
    }

    fun search(
        bible: DesktopBible,
        query: String,
        scope: SearchScope = SearchScope.All,
        mode: SearchTranslationMode = SearchTranslationMode.AllInstalled,
        limit: Int = DEFAULT_LIMIT,
        isActive: () -> Boolean = { true }
    ): DesktopSearchResults {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return DesktopSearchResults(query = "")
        val perLimit = maxOf(limit, 1)
        val targets = resolveTranslations(bible, mode)
        if (targets.isEmpty()) {
            val error = when (mode) {
                is SearchTranslationMode.Only -> {
                    val short = bible.translation(mode.code)?.short ?: mode.code
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_search_translation_not_installed,
                        short
                    )
                }
                SearchTranslationMode.AllInstalled ->
                    DesktopStrings.text(DesktopStringKeys.desktop_search_no_translations)
            }
            return DesktopSearchResults(query = trimmed, error = error)
        }
        checkActive(isActive)
        val merged = mutableListOf<DesktopSearchHit>()
        var truncated = false
        var failure: Throwable? = null
        for (code in targets) {
            checkActive(isActive)
            try {
                val hits = bible.searchExact(trimmed, code, scope, perLimit + 1, isActive)
                if (hits.size > perLimit) truncated = true
                hits.take(perLimit).forEach { merged += DesktopSearchHit(it, code) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (failure == null) failure = t
            }
        }
        if (failure != null && merged.isEmpty()) {
            val message = failure.message?.takeIf { it.isNotBlank() }
                ?: DesktopStrings.text(
                    DesktopStringKeys.desktop_search_library_failed,
                    failure.javaClass.simpleName
                )
            return DesktopSearchResults(query = trimmed, error = message)
        }
        var correctedQuery: String? = null
        if (merged.isEmpty()) {
            val corrected = bestCorrection(bible, trimmed, targets, isActive)
            correctedQuery = corrected
            if (corrected != null) {
                for (code in targets) {
                    checkActive(isActive)
                    try {
                        val hits = bible.searchExact(corrected, code, scope, perLimit + 1, isActive)
                        if (hits.size > perLimit) truncated = true
                        hits.take(perLimit).forEach { merged += DesktopSearchHit(it, code) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        if (failure == null) failure = t
                    }
                }
                if (failure != null && merged.isEmpty()) {
                    val message = failure.message?.takeIf { it.isNotBlank() }
                        ?: DesktopStrings.text(
                            DesktopStringKeys.desktop_search_library_failed,
                            failure.javaClass.simpleName
                        )
                    return DesktopSearchResults(query = trimmed, error = message)
                }
            }
        }
        checkActive(isActive)
        val sorted = merged.sortedWith(
            compareByDescending<DesktopSearchHit> { it.hit.score }
                .thenBy { it.hit.book }
                .thenBy { it.hit.chapter }
                .thenBy { it.hit.verse }
                .thenBy { it.translation }
        )
        if (sorted.size > perLimit) truncated = true
        val verseHits = sorted.take(perLimit)
        val commentary = bible.searchCommentary(trimmed, COMMENTARY_LIMIT)
        checkActive(isActive)
        val dictionary = bible.dictionarySearch(trimmed, limit = DICTIONARY_LIMIT)
        checkActive(isActive)
        val strongs = strongsMatches(bible, trimmed, STRONGS_LIMIT, isActive)
        checkActive(isActive)
        return DesktopSearchResults(
            query = trimmed,
            hits = verseHits,
            truncated = truncated,
            commentary = commentary,
            dictionary = dictionary,
            strongs = strongs,
            correctedQuery = correctedQuery
        )
    }

    /**
     * Picks the correction suggested by the most target translations (the
     * earliest installed target breaks ties), or null when none has one.
     */
    private fun bestCorrection(
        bible: DesktopBible,
        query: String,
        targets: List<String>,
        isActive: () -> Boolean
    ): String? {
        val votes = LinkedHashMap<String, Int>()
        for (code in targets) {
            checkActive(isActive)
            val suggestion = try {
                bible.correctedQuery(query, code, isActive)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            } ?: continue
            votes[suggestion] = (votes[suggestion] ?: 0) + 1
        }
        var best: String? = null
        var bestCount = 0
        for ((candidate, count) in votes) {
            if (count > bestCount) {
                best = candidate
                bestCount = count
            }
        }
        return best
    }

    private fun strongsMatches(
        bible: DesktopBible,
        query: String,
        limit: Int,
        isActive: () -> Boolean
    ): List<StrongsEntry> {
        if (DesktopReferenceParser.looksLikeStrongs(query)) {
            val direct = bible.strongs(query)
            if (direct != null) return listOf(direct)
        }
        if (query.length < 2) return emptyList()
        checkActive(isActive)
        return bible.searchStrongs(query, limit)
    }

    private fun checkActive(isActive: () -> Boolean) {
        if (!isActive()) throw CancellationException("Search cancelled")
    }
}
