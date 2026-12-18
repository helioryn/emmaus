package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ReadingLocation
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopHomeTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-home-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private val books = listOf(
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(43, "John", "John", "NT", "Gospel", 21),
        Book(45, "Romans", "Romans", "NT", "Epistle", 16)
    )

    @Test
    fun dailyVerseIsDeterministicAndRotatesByDay() {
        assertEquals(45, DesktopDailyVerse.references.size)
        val first = LocalDate.of(2026, 1, 1)
        assertEquals(DesktopDailyVerse.Reference(45, 8, 28), DesktopDailyVerse.referenceFor(first))
        assertEquals(DesktopDailyVerse.referenceFor(first), DesktopDailyVerse.referenceFor(first))
        assertEquals(
            DesktopDailyVerse.referenceFor(first),
            DesktopDailyVerse.referenceFor(LocalDate.of(2027, 1, 1))
        )
        assertEquals(DesktopDailyVerse.Reference(19, 23, 1), DesktopDailyVerse.referenceFor(first.plusDays(1)))
        assertEquals(DesktopDailyVerse.Reference(43, 3, 16), DesktopDailyVerse.references.first())
        val seen = (0 until 45).map { offset ->
            DesktopDailyVerse.referenceFor(LocalDate.of(2026, 1, 1).plusDays(offset.toLong()))
        }
        assertEquals(45, seen.distinct().size)
        assertTrue(DesktopDailyVerse.references.all { it.book in 1..66 && it.chapter >= 1 && it.verse >= 1 })
    }

    @Test
    fun dailyVerseTextUsesTranslationThenKjvFallback() {
        val date = LocalDate.of(2026, 1, 1)
        val requested = mutableListOf<String>()
        val verse = DesktopDailyVerse.resolve(date, "WEB") { code, book, chapter, verse ->
            requested += "$code:$book:$chapter:$verse"
            if (code == "WEB") "from WEB" else null
        }
        assertEquals(45, verse.book)
        assertEquals(8, verse.chapter)
        assertEquals(28, verse.verse)
        assertEquals("from WEB", verse.text)
        assertEquals(listOf("WEB:45:8:28"), requested)

        requested.clear()
        val fallback = DesktopDailyVerse.resolve(date, "TUR") { code, book, chapter, verse ->
            requested += code
            if (code == "KJV") "from KJV" else null
        }
        assertEquals("from KJV", fallback.text)
        assertEquals(listOf("TUR", "KJV"), requested)

        val blank = DesktopDailyVerse.resolve(date, "TUR") { _, _, _, _ -> null }
        assertEquals("", blank.text)
    }

    @Test
    fun jumpBackInReadsRecentHistoryNewestFirstAndSurvivesReopen() {
        val file = tempFile()
        file.writeText(
            """
            {
              "history": {
                "43-3": 100,
                "45-8": 300,
                "19-23": 200,
                "bad": 50,
                "999-1": 150,
                "44-1": 250
              }
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        assertEquals(
            listOf(
                ReadingLocation(45, 8),
                ReadingLocation(44, 1),
                ReadingLocation(19, 23),
                ReadingLocation(43, 3)
            ),
            store.recentReadings(6)
        )
        assertEquals(listOf(ReadingLocation(45, 8), ReadingLocation(44, 1)), store.recentReadings(2))
        assertTrue(store.recentReadings(0).isEmpty())
        assertTrue(store.recentReadings(-1).isEmpty())

        store.recordRead(43, 4)
        val reopened = DesktopUserStore(file)
        assertEquals(ReadingLocation(43, 4), reopened.recentReadings(1).single())
        assertTrue(reopened.recentReadings(6).contains(ReadingLocation(43, 3)))
    }

    @Test
    fun installedPacksCountFeedsMilestones() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.updateBooks(books)
        assertEquals(0, store.snapshot(books).packsInstalled)

        store.updateInstalledPacks(1)
        assertEquals(1, store.snapshot(books).packsInstalled)
        store.refreshMilestones(books)
        assertTrue("library_grows" in store.earnedMilestoneIds())
        assertTrue(store.celebrationQueue.isEmpty(), "backfill marks should not celebrate immediately")

        val freshFile = tempFile()
        val fresh = DesktopUserStore(freshFile)
        fresh.updateBooks(books)
        fresh.updateInstalledPacks(-3)
        assertEquals(0, fresh.snapshot(books).packsInstalled)
    }
}
