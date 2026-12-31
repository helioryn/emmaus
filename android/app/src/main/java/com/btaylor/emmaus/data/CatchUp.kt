package com.btaylor.emmaus.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * "Catch up" selection: only genuinely stalled, in-progress reading.
 *
 * A row exists only for a book the reader actually started, has not
 * finished, and has not touched for at least [STALLED_AFTER_DAYS] days.
 * The row points at the next unread chapter (the first gap, or the chapter
 * after the furthest read) and carries the reason it is shown. At most
 * [MAX_ROWS] rows, most recently stalled first. Opening Psalms once can
 * therefore produce at most one row, never ~149.
 */
object CatchUp {
    const val STALLED_AFTER_DAYS = 14
    const val MAX_ROWS = 5

    data class Row(
        val book: Int,
        val chapter: Int,
        /** Furthest chapter read in this book. */
        val lastChapterRead: Int,
        val daysSinceRead: Int,
        val chaptersRead: Int,
        val chaptersTotal: Int
    )

    fun select(
        history: Map<String, Long>,
        books: List<Book>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Row> {
        val byBook = mutableMapOf<Int, MutableMap<Int, LocalDate>>()
        for ((key, ts) in history) {
            val parts = key.split("-")
            if (parts.size != 2) continue
            val book = parts[0].toIntOrNull() ?: continue
            val chapter = parts[1].toIntOrNull() ?: continue
            val date = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate()
            val chapters = byBook.getOrPut(book) { mutableMapOf() }
            val existing = chapters[chapter]
            if (existing == null || date.isAfter(existing)) chapters[chapter] = date
        }
        val rows = mutableListOf<Row>()
        for ((bookId, chapters) in byBook) {
            val total = books.firstOrNull { it.id == bookId }?.chapters ?: continue
            if (total <= 0) continue
            val read = chapters.keys.filter { it in 1..total }.toSet()
            if (read.isEmpty() || read.size >= total) continue // not started / finished
            val lastActivity = chapters.values.maxOrNull() ?: continue
            val days = ChronoUnit.DAYS.between(lastActivity, today).toInt()
            if (days < STALLED_AFTER_DAYS) continue // still active reading
            val next = (1..total).firstOrNull { it !in read } ?: continue
            rows += Row(
                book = bookId,
                chapter = next,
                lastChapterRead = read.max(),
                daysSinceRead = days,
                chaptersRead = read.size,
                chaptersTotal = total
            )
        }
        return rows
            .sortedWith(compareBy({ it.daysSinceRead }, { it.book }))
            .take(MAX_ROWS)
    }
}
