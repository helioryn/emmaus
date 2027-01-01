package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.AfterTest

class DesktopCatchUpTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun defaultEmpty() {
        val store = DesktopUserStore(tempFile())
        assertTrue(store.catchUp().isEmpty())
        assertNull(store.lastReadAt(43, 1))
    }

    @Test
    fun nDayFilter() {
        val store = DesktopUserStore(tempFile())
        val today = LocalDate.now()
        store.history["43-1"] = millis(today.minusDays(20))
        val books = listOf(Book(43, "John", "Jn", "NT", "Gospel", 3))
        val result = store.catchUp(books, today)
        assertEquals(listOf(43 to 2), result.map { it.book to it.chapter })
    }

    @Test
    fun perChapter() {
        val store = DesktopUserStore(tempFile())
        val today = LocalDate.now()
        store.history["43-1"] = millis(today.minusDays(20))
        store.history["43-2"] = millis(today.minusDays(2))
        val books = listOf(Book(43, "John", "Jn", "NT", "Gospel", 3))
        val result = store.catchUp(books, today)
        assertTrue(result.isEmpty()) // Recent activity keeps the book off the catch-up list.
    }

    @Test
    fun unreadChapters() {
        val store = DesktopUserStore(tempFile())
        val today = LocalDate.now()
        store.history["43-1"] = millis(today.minusDays(20))
        val book = Book(43, "John", "Jn", "NT", "Gospel", 3)
        val result = store.catchUp(books = listOf(book), today = today)
        assertEquals(listOf(43 to 2), result.map { it.book to it.chapter })
    }

    @Test
    fun lastReadAtConvertsTimestamp() {
        val store = DesktopUserStore(tempFile())
        val today = LocalDate.now()
        store.history["43-1"] = millis(today)
        assertEquals(today, store.lastReadAt(43, 1))
    }
}
