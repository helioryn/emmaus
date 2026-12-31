package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CatchUpTest {
    private val today: LocalDate = LocalDate.of(2027, 1, 15)
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun millis(daysAgo: Long): Long =
        today.minusDays(daysAgo).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun book(id: Int, chapters: Int) = Book(id, "Book$id", "B$id", "OT", "History", chapters)

    @Test
    fun openingPsalmsOnceYieldsAtMostOneRow() {
        val rows = CatchUp.select(
            history = mapOf("19-1" to millis(40)),
            books = listOf(book(19, 150)),
            today = today,
            zone = zone
        )
        assertEquals(1, rows.size)
        assertEquals(2, rows[0].chapter)
        assertEquals(1, rows[0].lastChapterRead)
        assertEquals(40, rows[0].daysSinceRead)
    }

    @Test
    fun activeAndFinishedBooksAreHidden() {
        val rows = CatchUp.select(
            history = mapOf(
                "43-1" to millis(2), // still active
                "43-2" to millis(2),
                "44-1" to millis(90), // finished (2 chapters)
                "44-2" to millis(90)
            ),
            books = listOf(book(43, 21), book(44, 2)),
            today = today,
            zone = zone
        )
        assertTrue(rows.isEmpty())
    }

    @Test
    fun nextChapterIsFirstGapAndRowsAreCappedMostRecentFirst() {
        val history = mutableMapOf<String, Long>()
        history["1-1"] = millis(20)
        history["1-3"] = millis(20) // gap at chapter 2
        for (id in 2..9) history["$id-1"] = millis(30L + id)
        val rows = CatchUp.select(
            history = history,
            books = (1..9).map { book(it, 10) },
            today = today,
            zone = zone
        )
        assertEquals(CatchUp.MAX_ROWS, rows.size)
        assertEquals(1, rows[0].book) // most recently stalled first
        assertEquals(2, rows[0].chapter)
    }

    @Test
    fun emptyHistoryIsEmpty() {
        assertTrue(CatchUp.select(emptyMap(), listOf(book(1, 50)), today, zone).isEmpty())
    }
}
