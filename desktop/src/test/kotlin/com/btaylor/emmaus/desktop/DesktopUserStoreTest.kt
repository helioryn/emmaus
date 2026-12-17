package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.TrailLocation
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopUserStoreTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    @Test
    fun threadsAndActivityPersist() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.recordRead(43, 3)
        store.followLocation(TrailLocation(43, 3, 16))
        store.followLocation(TrailLocation(45, 5, 8))
        val active = store.activeThread
        assertNotNull(active)
        assertEquals(2, active.stops.size)
        assertEquals(1, store.chaptersRead)

        val reopened = DesktopUserStore(file)
        assertEquals(2, reopened.activeThread?.stops?.size)
        assertTrue(reopened.readingDaysTotal >= 1)
    }

    @Test
    fun milestonesBackfillQuietlyThenCelebrate() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        val books = listOf(
            Book(1, "Genesis", "Gen", "OT", "Law", 50),
            Book(43, "John", "John", "NT", "Gospel", 21)
        )
        store.recordRead(43, 3)
        store.refreshMilestones(books)
        assertTrue("first_light" in store.earnedMilestoneIds())
        assertTrue(store.backfillCount >= 1)
        assertTrue(store.celebrationQueue.isEmpty())

        val path = GuidedPaths.all.first()
        for (i in path.stops.indices) store.setPathStop(path.id, i, true)
        val first = store.celebrationQueue.firstOrNull { it.id == "first_path" }
        assertNotNull(first)
        store.dismissCelebration()
        assertTrue(store.milestoneSeen[first.id] == true)
    }

    @Test
    fun searchHistoryDedupesCapsAndPersists() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.addSearchHistory("  love  ")
        store.addSearchHistory("grace")
        store.addSearchHistory("")
        store.addSearchHistory("love")
        assertEquals(listOf("love", "grace"), store.recentSearches())
        assertEquals(listOf("love"), store.recentSearches(limit = 1))

        val reopened = DesktopUserStore(file)
        assertEquals(listOf("love", "grace"), reopened.recentSearches())

        reopened.clearSearchHistory()
        assertTrue(reopened.recentSearches().isEmpty())
        assertTrue(DesktopUserStore(file).recentSearches().isEmpty())

        for (i in 1..30) store.addSearchHistory("query $i")
        assertEquals(DesktopUserStore.MAX_SEARCH_HISTORY, store.recentSearches(limit = 100).size)
        assertEquals("query 30", store.recentSearches(limit = 100).first())
    }

    @Test
    fun pathProgressCompletes() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        val path = GuidedPaths.path("i-am")!!
        for (i in path.stops.indices) store.setPathStop(path.id, i, true)
        assertTrue(store.isPathComplete(path))
        assertEquals(1, store.completedPathCount())

        store.togglePathStop(path.id, 0)
        assertFalse(store.isPathComplete(path))
    }
}
