package com.btaylor.emmaus.data

/** One row of the `chapter_guides` table (a chapter-level section piece). */
data class GuideRow(
    val book: Int,
    val chapter: Int,
    val section: String,
    val position: Int,
    val body: String,
    val detail: String?,
    val source: String
)

/** One row of the `book_guides` table (the book-level Christ note or timeline). */
data class BookGuideRow(
    val book: Int,
    val section: String,
    val position: Int,
    val body: String,
    val detail: String?,
    val source: String
)

/** One row of the `guide_sources` attribution table. */
data class GuideSource(
    val id: String,
    val title: String,
    val author: String,
    val edition: String,
    val licence: String,
    val attribution: String,
    val url: String
)

/** A live cross-reference target for the chapter's Connections section. */
data class GuideConnection(
    val book: Int,
    val chapter: Int,
    val verseStart: Int,
    val verseEnd: Int,
    val score: Int
)

/** Where the Chapter guides screen should open. */
data class GuidesRequest(
    val book: Int,
    val chapter: Int
)

/**
 * Runs a query against the shared library and falls back to [fallback] when a
 * table or column is missing on an older library, so a screen can show its
 * honest empty state instead of crashing. Mirrors the desktop `catchSql`.
 */
inline fun <T> queryOrFallback(fallback: T, block: () -> T): T =
    try {
        block()
    } catch (e: Exception) {
        // Never silent: a missing table on an old library must be visible
        // in logcat, not indistinguishable from genuine no-coverage.
        runCatching { android.util.Log.w("Emmaus", "Library query failed, using fallback", e) }
        fallback
    }

/**
 * Pure model helpers and SQL builders for the Chapter guides screen. The data
 * comes verbatim from public-domain works (see `docs/chapter-guides-sources.md`);
 * this file only formats references, parses the stored verse ranges, orders
 * attributions and builds the queries so the behaviour can be unit-tested
 * without Compose or an Android database. Mirrors `DesktopChapterGuides`.
 */
object ChapterGuides {
    const val WHAT_HAPPENS = "what_happens"
    const val OUTLINE = "outline"
    const val QUESTION = "question"
    const val CHRIST = "christ"
    const val TIMELINE = "timeline"

    const val SOURCE_MATTHEW_HENRY = "matthew-henry"
    const val SOURCE_KIDDER = "kidder-questions"
    const val SOURCE_HODGKIN = "hodgkin-christ-scriptures"
    const val SOURCE_SCOFIELD = "scofield"
    const val SOURCE_CROSSREFS = "openbible-crossrefs"

    /** Minimum target height (dp) for question buttons, pickers and connection rows. */
    const val MIN_TARGET_DP = 44

    /** Maximum cross-reference connection rows shown for a chapter. */
    const val MAX_CONNECTIONS = 6

    /**
     * Attribution strings mirror `guide_sources` and `DATA-LICENSES.md`, so an
     * older library without the new tables still shows the correct credits on
     * any rows it does have (and the openbible CC BY 4.0 line for Connections).
     */
    val DEFAULT_ATTRIBUTIONS: Map<String, String> = linkedMapOf(
        SOURCE_MATTHEW_HENRY to
            "Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain.",
        SOURCE_KIDDER to
            "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.",
        SOURCE_HODGKIN to
            "A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain.",
        SOURCE_SCOFIELD to
            "C. I. Scofield, Scofield Reference Notes (1917 edition), public domain.",
        SOURCE_CROSSREFS to
            "Cross references from www.openbible.info (CC BY 4.0)."
    )

    /** Footer order: the chapter texts first, then the book texts, then links. */
    val ATTRIBUTION_ORDER: List<String> = listOf(
        SOURCE_MATTHEW_HENRY,
        SOURCE_KIDDER,
        SOURCE_SCOFIELD,
        SOURCE_HODGKIN,
        SOURCE_CROSSREFS
    )

    val SECTION_ORDER: List<String> = listOf(WHAT_HAPPENS, OUTLINE, QUESTION)

    /**
     * Attribution lines for the sections actually shown: every source referenced
     * by a row, plus openbible.info when Connections are listed. Unknown ids are
     * skipped rather than printed raw.
     */
    fun attributionsFor(
        sources: Map<String, GuideSource>,
        usedSourceIds: Collection<String>,
        hasConnections: Boolean
    ): List<String> {
        val ids = usedSourceIds.toMutableSet()
        if (hasConnections) ids += SOURCE_CROSSREFS
        return ATTRIBUTION_ORDER.filter { it in ids }.map { id ->
            sources[id]?.attribution?.takeIf { it.isNotBlank() } ?: DEFAULT_ATTRIBUTIONS[id].orEmpty()
        }.filter { it.isNotBlank() }
    }

    /** Parse the stored verse range (`"1-17"`) into an inclusive range. */
    fun parseRange(detail: String?): IntRange? {
        val text = detail?.trim().orEmpty()
        if (text.isEmpty()) return null
        val parts = text.split('-')
        if (parts.size != 2) return null
        val low = parts[0].trim().toIntOrNull() ?: return null
        val high = parts[1].trim().toIntOrNull() ?: return null
        if (low < 1 || high < low) return null
        return low..high
    }

    /**
     * Clamp a question's source range to the chapter's real verse numbers. A
     * null range means "the whole chapter" (a question with no printed range).
     */
    fun resolveRange(range: IntRange?, maxVerse: Int): IntRange? {
        if (maxVerse < 1) return null
        if (range == null) return 1..maxVerse
        val low = range.first.coerceIn(1, maxVerse)
        val high = range.last.coerceIn(low, maxVerse)
        return low..high
    }

    fun passageLabel(books: List<Book>, book: Int, chapter: Int, range: IntRange?): String {
        val name = books.firstOrNull { it.id == book }?.name ?: book.toString()
        if (range == null) return "$name $chapter"
        return if (range.first == range.last) {
            "$name $chapter:${range.first}"
        } else {
            "$name $chapter:${range.first}–${range.last}"
        }
    }

    fun questionNumber(index: Int): Int = index + 1

    fun paragraphs(text: String): List<String> =
        text.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }

    fun outlinePrefix(detail: String?): String =
        detail?.trim().orEmpty().let { if (it.isEmpty()) "" else "$it. " }

    /** Deterministic split of chapter rows into the three chapter-level sections. */
    fun chapterSections(rows: List<GuideRow>): Map<String, List<GuideRow>> {
        val out = linkedMapOf<String, MutableList<GuideRow>>()
        for (section in SECTION_ORDER) out[section] = mutableListOf()
        for (row in rows) out.getOrPut(row.section) { mutableListOf() }.add(row)
        for (list in out.values) list.sortBy { it.position }
        return out
    }

    fun hasGuideContent(chapterRows: List<GuideRow>, bookRows: List<BookGuideRow>): Boolean =
        chapterRows.isNotEmpty() || bookRows.isNotEmpty()

    /** Inclusive range for a connection row; stored ranges are low-to-high. */
    fun connectionRange(connection: GuideConnection): IntRange =
        if (connection.verseStart <= connection.verseEnd) {
            connection.verseStart..connection.verseEnd
        } else {
            connection.verseEnd..connection.verseStart
        }

    // SQL builders (pure so the queries are exercised by JVM tests) ----------

    fun chapterRowsQuery(book: Int, chapter: Int): BibleSearchSql.Query = BibleSearchSql.Query(
        "SELECT book,chapter,section,position,body,detail,source FROM chapter_guides " +
            "WHERE book=? AND chapter=? ORDER BY section,position",
        arrayOf(book.toString(), chapter.toString())
    )

    fun bookRowsQuery(book: Int): BibleSearchSql.Query = BibleSearchSql.Query(
        "SELECT book,section,position,body,detail,source FROM book_guides " +
            "WHERE book=? ORDER BY section,position",
        arrayOf(book.toString())
    )

    fun sourceRowsQuery(): BibleSearchSql.Query = BibleSearchSql.Query(
        "SELECT id,title,author,edition,licence,attribution,url FROM guide_sources ORDER BY id",
        emptyArray()
    )

    /**
     * Top cross-reference targets for a chapter (Connections), excluding targets
     * inside the chapter itself. Ordered by summed votes, then reference.
     */
    fun connectionsQuery(
        book: Int,
        chapter: Int,
        limit: Int = MAX_CONNECTIONS
    ): BibleSearchSql.Query {
        val capped = limit.coerceIn(1, 20)
        return BibleSearchSql.Query(
            "SELECT to_book,to_chapter,to_verse_start,to_verse_end,SUM(votes) AS score " +
                "FROM cross_refs WHERE from_book=? AND from_chapter=? " +
                "AND NOT (to_book=? AND to_chapter=?) " +
                "GROUP BY to_book,to_chapter,to_verse_start,to_verse_end " +
                "ORDER BY score DESC, to_book, to_chapter, to_verse_start LIMIT ?",
            arrayOf(
                book.toString(),
                chapter.toString(),
                book.toString(),
                chapter.toString(),
                capped.toString()
            )
        )
    }
}
