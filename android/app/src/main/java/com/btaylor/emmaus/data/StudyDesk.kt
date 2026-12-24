package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject

/** Where the Study desk should open; [work] is optional. */
data class StudyRequest(
    val book: Int,
    val chapter: Int,
    val verse: Int,
    val work: String? = null
)

/** A verse covered by a commentary work (one [CommentaryEntry] range). */
data class CommentaryRangeRef(
    val book: Int,
    val chapter: Int,
    val verseStart: Int,
    val verseEnd: Int
) {
    fun label(books: List<Book>): String =
        refLabel(books.firstOrNull { it.id == book }, chapter, verseStart) +
            if (verseEnd > verseStart) "–${verseEnd}" else ""
}

/** The previous and next commentary entries for a work at a position. */
data class CommentaryNeighbors(
    val previous: CommentaryRangeRef?,
    val next: CommentaryRangeRef?
)

/** A work + passage the reader opened recently in the Study desk. */
data class RecentCommentary(
    val work: String,
    val book: Int,
    val chapter: Int,
    val verse: Int
) {
    val key: String get() = "$work:$book:$chapter:$verse"
}

/** Direction for [StudyDesk.neighborQuery]. */
enum class NeighborDirection { PREVIOUS, NEXT }

/**
 * Pure Study-desk helpers: catalogue grouping, reference/range labels, initial
 * work selection, recent-work persistence, snippets and SQL builders. Kept free
 * of Compose and Android imports so the behaviour can be tested without a UI
 * harness. Mirrors `DesktopCommentary`.
 */
object StudyDesk {
    const val MAX_RECENT = 8
    const val RECENT_SETTING = "commentaryRecent"

    /** Minimum target height (dp) for Study desk controls and rows. */
    const val MIN_TARGET_DP = 44

    fun workName(id: String): String = CommentaryCatalog.shortName(id)

    fun work(id: String): CommentaryWork = CommentaryCatalog.displayWork(id)

    fun groupedWorks(availableIds: Collection<String>): List<CommentaryGroup> =
        CommentaryCatalog.groupedByEra(availableIds)

    /** Sorts work ids by the catalogue's era/author order, unknown ids last. */
    fun sortWorks(workIds: Collection<String>): List<String> {
        val order = CommentaryCatalog.WORKS.mapIndexed { index, work -> work.id to index }.toMap()
        return workIds.distinct().sortedWith(
            compareBy<String> { order[it] ?: Int.MAX_VALUE }.thenBy { it }
        )
    }

    /** "Also at this verse" chips: every work covering the verse except the current one. */
    fun otherWorksAtVerse(workIds: Collection<String>, current: String?): List<String> =
        sortByPreference(workIds.filter { it != current })

    /**
     * Picks the work to show when opening the Study desk: a requested work when
     * it is installed, otherwise the first work covering the verse, otherwise
     * the first available work in catalogue order.
     */
    fun pickInitialWork(
        available: Collection<String>,
        covering: Collection<String>,
        requested: String?
    ): String? {
        if (requested != null && requested in available) return requested
        val cover = sortByPreference(covering.filter { it in available })
        if (cover.isNotEmpty()) return cover.first()
        return sortByPreference(available).firstOrNull()
    }

    /** Sorts work ids by the reading preference used by every platform. */
    fun sortByPreference(workIds: Collection<String>): List<String> {
        val order = CommentaryCatalog.preferenceOrder()
            .mapIndexed { index, id -> id to index }
            .toMap()
        return workIds.distinct().sortedWith(
            compareBy<String> { order[it] ?: Int.MAX_VALUE }.thenBy { it }
        )
    }

    /** Range inside one chapter, e.g. `3:16` or `3:16–18`. */
    fun rangeLabel(chapter: Int, verseStart: Int, verseEnd: Int): String =
        if (verseEnd > verseStart) "$chapter:$verseStart–$verseEnd" else "$chapter:$verseStart"

    fun rangeLabel(entry: CommentaryEntry): String =
        rangeLabel(entry.chapter, entry.verseStart, entry.verseEnd)

    fun rangeLabel(ref: CommentaryRangeRef): String =
        rangeLabel(ref.chapter, ref.verseStart, ref.verseEnd)

    /** Entries of one work that cover [verse], in verse order. */
    fun entriesCovering(entries: List<CommentaryEntry>, verse: Int): List<CommentaryEntry> =
        entries.filter { verse in it.verseStart..it.verseEnd }.sortedBy { it.verseStart }

    /** True when any entry of the work covers [verse]. */
    fun coversVerse(entries: List<CommentaryEntry>, verse: Int): Boolean =
        entries.any { verse in it.verseStart..it.verseEnd }

    /** One-line search/overview snippet with collapsed whitespace. */
    fun plainSnippet(body: String, limit: Int = 220): String {
        val clean = body.replace(Regex("\\s+"), " ").trim()
        if (limit <= 0) return ""
        if (clean.length <= limit) return clean
        val cut = clean.take(limit).trimEnd()
        return "$cut…"
    }

    /** Reference label for a work at a position, e.g. `John 3:16`. */
    fun referenceLabel(books: List<Book>, book: Int, chapter: Int, verse: Int): String =
        refLabel(books.firstOrNull { it.id == book }, chapter, verse)

    fun chapterLabel(books: List<Book>, book: Int, chapter: Int): String =
        refLabel(books.firstOrNull { it.id == book }, chapter, null)

    // Recently read works ------------------------------------------------

    fun recentKey(work: String, book: Int, chapter: Int, verse: Int): String =
        "$work:$book:$chapter:$verse"

    fun parseRecent(raw: String?): List<RecentCommentary> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        return try {
            val array = JSONArray(text)
            val out = mutableListOf<RecentCommentary>()
            val seen = mutableSetOf<String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val work = obj.optString("work").trim()
                val book = obj.optInt("book", -1)
                val chapter = obj.optInt("chapter", -1)
                val verse = obj.optInt("verse", -1)
                if (work.isEmpty() || book <= 0 || chapter <= 0 || verse <= 0) continue
                val item = RecentCommentary(work, book, chapter, verse)
                if (seen.add(item.key)) out += item
                if (out.size >= MAX_RECENT) break
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeRecent(items: List<RecentCommentary>): String {
        val array = JSONArray()
        items.take(MAX_RECENT).forEach { item ->
            array.put(
                JSONObject().apply {
                    put("work", item.work)
                    put("book", item.book)
                    put("chapter", item.chapter)
                    put("verse", item.verse)
                }
            )
        }
        return array.toString()
    }

    /** Moves the new position to the front, de-duplicating by work + passage. */
    fun addRecent(
        items: List<RecentCommentary>,
        work: String,
        book: Int,
        chapter: Int,
        verse: Int
    ): List<RecentCommentary> {
        if (work.isBlank() || book <= 0 || chapter <= 0 || verse <= 0) return items
        val fresh = RecentCommentary(work, book, chapter, verse)
        return (listOf(fresh) + items.filterNot { it.key == fresh.key }).take(MAX_RECENT)
    }

    fun recentLabel(books: List<Book>, item: RecentCommentary): String =
        "${workName(item.work)} · ${referenceLabel(books, item.book, item.chapter, item.verse)}"

    // SQL builders (pure so the queries are exercised by JVM tests) ----------

    fun worksQuery(): BibleSearchSql.Query = BibleSearchSql.Query(
        "SELECT DISTINCT work FROM commentaries ORDER BY work",
        emptyArray()
    )

    fun workCountsQuery(): BibleSearchSql.Query = BibleSearchSql.Query(
        "SELECT work, COUNT(*) FROM commentaries GROUP BY work",
        emptyArray()
    )

    /** One work's entries covering [verse]. */
    fun forWorkQuery(work: String, book: Int, chapter: Int, verse: Int): BibleSearchSql.Query =
        BibleSearchSql.Query(
            "SELECT work,verse_start,verse_end,body FROM commentaries " +
                "WHERE work=? AND book=? AND chapter=? AND verse_start<=? AND verse_end>=? " +
                "ORDER BY verse_start",
            arrayOf(
                work,
                book.toString(),
                chapter.toString(),
                verse.toString(),
                verse.toString()
            )
        )

    /** All entries of one work in a chapter, for the chapter overview. */
    fun chapterForWorkQuery(work: String, book: Int, chapter: Int): BibleSearchSql.Query =
        BibleSearchSql.Query(
            "SELECT work,verse_start,verse_end,body FROM commentaries " +
                "WHERE work=? AND book=? AND chapter=? ORDER BY verse_start",
            arrayOf(work, book.toString(), chapter.toString())
        )

    /** Anchor verse for previous/next navigation: the range covering [verse], or [verse]. */
    fun anchorQuery(work: String, book: Int, chapter: Int, verse: Int): BibleSearchSql.Query =
        BibleSearchSql.Query(
            "SELECT verse_start FROM commentaries " +
                "WHERE work=? AND book=? AND chapter=? AND verse_start<=? AND verse_end>=? " +
                "ORDER BY verse_start LIMIT 1",
            arrayOf(
                work,
                book.toString(),
                chapter.toString(),
                verse.toString(),
                verse.toString()
            )
        )

    /**
     * The nearest entry before ([NeighborDirection.PREVIOUS]) or after
     * ([NeighborDirection.NEXT]) the anchor across chapters and books.
     */
    fun neighborQuery(
        work: String,
        book: Int,
        chapter: Int,
        anchor: Int,
        direction: NeighborDirection
    ): BibleSearchSql.Query {
        val comparator = if (direction == NeighborDirection.PREVIOUS) "<" else ">"
        val order = if (direction == NeighborDirection.PREVIOUS) "DESC" else "ASC"
        return BibleSearchSql.Query(
            "SELECT book,chapter,verse_start,verse_end FROM commentaries " +
                "WHERE work=? AND (book $comparator ? OR (book = ? AND (chapter $comparator ? " +
                "OR (chapter = ? AND verse_start $comparator ?)))) " +
                "ORDER BY book $order, chapter $order, verse_start $order LIMIT 1",
            arrayOf(
                work,
                book.toString(),
                book.toString(),
                chapter.toString(),
                chapter.toString(),
                anchor.toString()
            )
        )
    }
}
