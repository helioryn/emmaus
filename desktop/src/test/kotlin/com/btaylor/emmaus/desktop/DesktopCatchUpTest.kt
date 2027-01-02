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
    private val today = LocalDate.of(2026, 12, 31)
    private val zone = ZoneId.systemDefault()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private fun millis(daysAgo: Long): Long =
        today.minusDays(daysAgo).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun book(id: Int, chapters: Int) = Book(id, "Book$id", "B$id", "OT", "History", chapters)

    @Test
    fun defaultEmpty() {
        val store = DesktopUserStore(tempFile())
        assertTrue(store.catchUp(today = today).isEmpty())
        assertNull(store.lastReadAt(43, 1))
    }

    @Test
    fun startedStalledBookOffersNextChapter() {
        val store = DesktopUserStore(tempFile())
        store.history["43-1"] = millis(40)
        val result = store.catchUp(listOf(book(43, 10)), today)
        assertEquals(1, result.size)
        assertEquals(2, result[0].chapter)
        assertEquals(1, result[0].lastChapterRead)
        assertEquals(40, result[0].daysSinceRead)
    }

    @Test
    fun activeAndFinishedBooksAreHidden() {
        val store = DesktopUserStore(tempFile())
        store.history["43-1"] = millis(2)
        store.history["43-2"] = millis(2)
        store.history["44-1"] = millis(90)
        store.history["44-2"] = millis(90)
        assertTrue(store.catchUp(listOf(book(43, 21), book(44, 2)), today).isEmpty())
    }

    @Test
    fun firstGapIsSuggestedAndRowsAreCapped() {
        val store = DesktopUserStore(tempFile())
        store.history["1-1"] = millis(20)
        store.history["1-3"] = millis(20)
        for (id in 2..9) store.history["$id-1"] = millis(30L + id)
        val result = store.catchUp((1..9).map { book(it, 10) }, today)
        assertEquals(com.btaylor.emmaus.data.CatchUp.MAX_ROWS, result.size)
        assertEquals(2, result[0].chapter)
        assertTrue(result.all { it.daysSinceRead >= com.btaylor.emmaus.data.CatchUp.STALLED_AFTER_DAYS })
    }
}
