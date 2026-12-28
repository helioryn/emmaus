package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class CatchUpTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun store() = UserStore(File(temp.root, "user.json"))

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun defaultEmpty() {
        val store = store()
        assertTrue(store.chaptersNotReadSince(30).isEmpty())
        assertTrue(store.lastReadAt(43, 1) == null)
    }

    @Test
    fun nDayFilter() {
        val store = store()
        val today = LocalDate.now()
        store.history["43-1"] = millis(today.minusDays(40))
        val result = store.chaptersNotReadSince(30, today = today)
        assertEquals(listOf(43 to 1), result)
    }

    @Test
    fun perChapter() {
        val store = store()
        val today = LocalDate.now()
        store.history["43-1"] = millis(today.minusDays(2))
        store.history["43-2"] = millis(today.minusDays(40))
        val result = store.chaptersNotReadSince(30, today = today)
        assertEquals(listOf(43 to 2), result)
    }

    @Test
    fun unreadChapters() {
        val store = store()
        val today = LocalDate.now()
        store.history["43-1"] = millis(today.minusDays(2))
        val book = Book(43, "John", "Jn", "NT", "Gospel", 3)
        val result = store.chaptersNotReadSince(30, books = listOf(book), today = today)
        assertEquals(listOf(43 to 2, 43 to 3), result)
    }

    @Test
    fun lastReadAtConvertsTimestamp() {
        val store = store()
        val today = LocalDate.now()
        store.history["43-1"] = millis(today)
        assertEquals(today, store.lastReadAt(43, 1))
    }
}