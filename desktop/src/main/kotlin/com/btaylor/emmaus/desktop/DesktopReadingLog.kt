package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.ActivityRhythm
import com.btaylor.emmaus.data.Book
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * One chapter recorded as read on a day. `source` is "reader" (opened in
 * Emmaus), "manual" (added by hand for reading done elsewhere) or "history"
 * (synthesised at display time from the older timestamped `history` map so
 * existing reading still appears in the day-by-day log).
 */
data class ReadingLogEntry(
    val date: LocalDate,
    val book: Int,
    val chapter: Int,
    val source: String = SOURCE_MANUAL,
    val added: Long = 0L
) {
    val key: String get() = "$date-$book-$chapter"

    companion object {
        const val SOURCE_READER = "reader"
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_HISTORY = "history"
    }
}

/** One day of the reading log, with its entries and a compact summary. */
data class ReadingLogDay(
    val date: LocalDate,
    val entries: List<ReadingLogEntry>,
    val summary: String,
    val chapterCount: Int
)

/** Chapters read out of the total for one book. */
data class BookProgress(
    val book: Book,
    val chaptersRead: Int,
    val totalChapters: Int
) {
    val complete: Boolean get() = totalChapters > 0 && chaptersRead >= totalChapters
    val fraction: Float
        get() = if (totalChapters <= 0) 0f else (chaptersRead.toFloat() / totalChapters).coerceIn(0f, 1f)
}

/** "Bible read so far": per-book progress and overall percentage. */
data class BibleProgress(
    val books: List<BookProgress>,
    val chaptersRead: Int,
    val totalChapters: Int
) {
    val fraction: Float
        get() = if (totalChapters <= 0) 0f else (chaptersRead.toFloat() / totalChapters).coerceIn(0f, 1f)

    val percentLabel: String
        get() = DesktopStrings.percent(fraction)

    val booksFinished: Int get() = books.count { it.complete }
    val booksStarted: Int get() = books.count { it.chaptersRead > 0 }
}

/** Month/year reading totals, all derived from local data. */
data class ReadingStats(
    val daysThisMonth: Int,
    val chaptersThisMonth: Int,
    val daysThisYear: Int,
    val chaptersThisYear: Int,
    val totalDays: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val totalChaptersLogged: Int,
    val booksFinished: Int,
    val biblePercentLabel: String
)

/**
 * Pure reading-log model: JSON parsing, merging the stored log with the older
 * timestamped `history` map, day summaries, per-book progress and month/year
 * stats. No Compose or file access, so everything here is unit-tested.
 */
object DesktopReadingLog {
    private fun dayFormat(): DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE d MMM yyyy", DesktopStrings.javaLocale)
    private val SOURCE_PRIORITY = mapOf(
        ReadingLogEntry.SOURCE_READER to 0,
        ReadingLogEntry.SOURCE_MANUAL to 1,
        ReadingLogEntry.SOURCE_HISTORY to 2
    )

    fun parseDate(raw: String?): LocalDate? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return try {
            LocalDate.parse(clean)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> DesktopStrings.text(DesktopStringKeys.desktop_reading_log_today)
        today.minusDays(1) -> DesktopStrings.text(DesktopStringKeys.desktop_reading_log_yesterday)
        today.plusDays(1) -> DesktopStrings.text(DesktopStringKeys.desktop_reading_log_tomorrow)
        else -> date.format(dayFormat())
    }

    fun sourceLabel(source: String): String = when (source) {
        ReadingLogEntry.SOURCE_READER -> DesktopStrings.text(DesktopStringKeys.desktop_reading_log_source_reader)
        ReadingLogEntry.SOURCE_HISTORY -> DesktopStrings.text(DesktopStringKeys.desktop_reading_log_source_history)
        else -> DesktopStrings.text(DesktopStringKeys.desktop_reading_log_source_manual)
    }

    // JSON (stored under the top-level `readingLog` array)

    fun toJson(entry: ReadingLogEntry): JSONObject = JSONObject().apply {
        put("date", entry.date.toString())
        put("book", entry.book)
        put("chapter", entry.chapter)
        put("source", entry.source)
        put("added", entry.added)
    }

    fun toJsonArray(entries: Collection<ReadingLogEntry>): JSONArray {
        val array = JSONArray()
        for (entry in entries) array.put(toJson(entry))
        return array
    }

    /** Reads stored entries, skipping malformed items safely. */
    fun parse(array: JSONArray?): List<ReadingLogEntry> {
        if (array == null) return emptyList()
        val out = mutableListOf<ReadingLogEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val date = parseDate(obj.optString("date")) ?: continue
            val book = obj.optInt("book", -1)
            val chapter = obj.optInt("chapter", -1)
            if (book !in 1..66 || chapter < 1) continue
            val source = when (obj.optString("source").trim().lowercase()) {
                ReadingLogEntry.SOURCE_READER -> ReadingLogEntry.SOURCE_READER
                ReadingLogEntry.SOURCE_HISTORY -> ReadingLogEntry.SOURCE_HISTORY
                else -> ReadingLogEntry.SOURCE_MANUAL
            }
            val added = obj.optLong("added", 0L).coerceAtLeast(0L)
            out += ReadingLogEntry(date, book, chapter, source, added)
        }
        return out
    }

    // Merging with reading history

    /** Parses the older `history` keys ("book-chapter") into pairs, skipping malformed keys. */
    fun historyPairs(history: Map<String, Long>): List<Pair<Int, Int>> =
        history.keys.mapNotNull { key ->
            val parts = key.split("-")
            if (parts.size != 2) return@mapNotNull null
            val book = parts[0].toIntOrNull() ?: return@mapNotNull null
            val chapter = parts[1].toIntOrNull() ?: return@mapNotNull null
            if (book !in 1..66 || chapter < 1) return@mapNotNull null
            book to chapter
        }

    /**
     * The effective day-by-day log: stored entries plus one entry per chapter in
     * the older timestamped `history` map, dated by when that chapter was last
     * opened. Entries sharing the same day, book and chapter are merged once
     * (reader > manual > history). Newest day first.
     */
    fun merge(log: List<ReadingLogEntry>, history: Map<String, Long>, zone: ZoneId): List<ReadingLogEntry> {
        val combined = mutableListOf<ReadingLogEntry>()
        combined += log
        for ((key, ts) in history) {
            if (ts <= 0L) continue
            val parts = key.split("-")
            if (parts.size != 2) continue
            val book = parts[0].toIntOrNull() ?: continue
            val chapter = parts[1].toIntOrNull() ?: continue
            if (book !in 1..66 || chapter < 1) continue
            val date = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
            combined += ReadingLogEntry(date, book, chapter, ReadingLogEntry.SOURCE_HISTORY, ts)
        }
        return combined
            .filter { it.book in 1..66 && it.chapter >= 1 }
            .sortedWith(
                compareBy(
                    { it.date },
                    { it.book },
                    { it.chapter },
                    { SOURCE_PRIORITY[it.source] ?: 3 },
                    { it.added }
                )
            )
            .distinctBy { Triple(it.date, it.book, it.chapter) }
            .sortedWith(
                compareByDescending<ReadingLogEntry> { it.date }
                    .thenBy { it.book }
                    .thenBy { it.chapter }
            )
    }

    // Day summaries

    private fun bookNames(books: List<Book>): Map<Int, String> =
        books.associate { it.id to it.name }

    /**
     * Compresses a day's entries into labels, joining consecutive chapters of
     * the same book: "John 3–4, Psalms 23".
     */
    fun compress(entries: Collection<ReadingLogEntry>, books: List<Book>): List<String> {
        val names = bookNames(books)
        val sorted = entries
            .filter { it.book in 1..66 && it.chapter >= 1 }
            .distinctBy { it.book to it.chapter }
            .sortedWith(compareBy({ it.book }, { it.chapter }))
        if (sorted.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        var i = 0
        while (i < sorted.size) {
            val book = sorted[i].book
            val start = sorted[i].chapter
            var end = start
            var j = i + 1
            while (j < sorted.size && sorted[j].book == book && sorted[j].chapter == end + 1) {
                end = sorted[j].chapter
                j++
            }
            val name = names[book] ?: com.btaylor.emmaus.data.ComicBookNames[book]
                ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, book)
            out += if (end > start) "$name $start–$end" else "$name $start"
            i = j
        }
        return out
    }

    fun summarize(entries: Collection<ReadingLogEntry>, books: List<Book>): String =
        compress(entries, books).joinToString(", ")

    fun days(entries: List<ReadingLogEntry>, books: List<Book>): List<ReadingLogDay> =
        entries.groupBy { it.date }
            .map { (date, list) ->
                val sorted = list.sortedWith(
                    compareBy({ it.book }, { it.chapter }, { SOURCE_PRIORITY[it.source] ?: 3 })
                )
                ReadingLogDay(
                    date = date,
                    entries = sorted,
                    summary = summarize(sorted, books),
                    chapterCount = sorted.map { it.book to it.chapter }.distinct().size
                )
            }
            .sortedByDescending { it.date }

    // Bible read so far

    /**
     * Per-book progress from the union of the older `history` pairs and the
     * logged entries. Chapters outside a book's range are ignored.
     */
    fun buildProgress(
        books: List<Book>,
        history: Collection<Pair<Int, Int>>,
        entries: Collection<ReadingLogEntry>
    ): BibleProgress {
        val byId = books.associateBy { it.id }
        val read = mutableMapOf<Int, MutableSet<Int>>()
        fun add(book: Int, chapter: Int) {
            val info = byId[book] ?: return
            if (chapter in 1..info.chapters) read.getOrPut(book) { mutableSetOf() }.add(chapter)
        }
        for ((book, chapter) in history) add(book, chapter)
        for (entry in entries) add(entry.book, entry.chapter)
        val items = books.map { book ->
            BookProgress(book, read[book.id]?.size ?: 0, book.chapters)
        }
        return BibleProgress(
            books = items,
            chaptersRead = items.sumOf { it.chaptersRead },
            totalChapters = items.sumOf { it.totalChapters }
        )
    }

    // Stats

    /** Consecutive reading days ending today, or yesterday when today is not read yet. */
    /**
     * Month/year totals. Days read come from `activityDays` plus the
     * effective log; chapters this month/year come from the dated log entries
     * (in-app reading recorded now, hand-added reading, and history-derived
     * last-opened entries).
     */
    /** Consecutive reading days ending today, or yesterday when today is not read yet. */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        if (days.isEmpty()) return 0
        var day = if (today in days) today else today.minusDays(1)
        if (day !in days) return 0
        var count = 0
        while (day in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun stats(
        books: List<Book>,
        history: Map<String, Long>,
        entries: List<ReadingLogEntry>,
        activityDays: Collection<String>,
        today: LocalDate,
        zone: ZoneId
    ): ReadingStats {
        val effective = merge(entries, history, zone)
        val progress = buildProgress(books, historyPairs(history), entries)
        val daySet = (ActivityRhythm.parse(activityDays) + effective.map { it.date }).toSet()
        val monthEntries = effective.filter { it.date.year == today.year && it.date.month == today.month }
        val yearEntries = effective.filter { it.date.year == today.year }
        return ReadingStats(
            daysThisMonth = daySet.count { it.year == today.year && it.month == today.month },
            chaptersThisMonth = monthEntries.map { it.book to it.chapter }.distinct().size,
            daysThisYear = daySet.count { it.year == today.year },
            chaptersThisYear = yearEntries.map { it.book to it.chapter }.distinct().size,
            totalDays = daySet.size,
            currentStreak = streak(daySet, today),
            bestStreak = ActivityRhythm.bestStreak(daySet.sorted()),
            totalChaptersLogged = effective.map { it.book to it.chapter }.distinct().size,
            booksFinished = progress.booksFinished,
            biblePercentLabel = progress.percentLabel
        )
    }
}
