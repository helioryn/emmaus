package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.TrailLocation
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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

    @Test
    fun personalDataUsesOwnerOnlyPermissionsOnPosix() {
        if (DesktopPlatform.isWindows()) return
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.setSetting("theme", "dark")

        val directory = file.parentFile
        assertEquals(
            setOf(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.OWNER_EXECUTE
            ),
            Files.getPosixFilePermissions(directory.toPath())
        )
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file.toPath())
        )

        // An existing file with looser permissions is tightened on open and save.
        Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-r--r--"))
        val reopened = DesktopUserStore(file)
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file.toPath())
        )
        reopened.setSetting("theme", "light")
        assertEquals(
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            Files.getPosixFilePermissions(file.toPath())
        )
    }

    @Test
    fun concurrentStoresWriteWithoutCorruptingTheFile() {
        val file = tempFile()
        val workers = 4
        val iterations = 12
        val ready = CountDownLatch(workers)
        val start = CountDownLatch(1)
        val errors = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val pool = Executors.newFixedThreadPool(workers)
        try {
            val futures = (0 until workers).map { worker ->
                pool.submit {
                    try {
                        val store = DesktopUserStore(file)
                        ready.countDown()
                        start.await(10, TimeUnit.SECONDS)
                        repeat(iterations) { step ->
                            store.setSetting("worker$worker", step.toString())
                            store.setPlanDay("bible-year", step + 1, step % 2 == 0)
                            store.recordRead(43, (step % 21) + 1)
                        }
                    } catch (error: Throwable) {
                        errors += error
                    }
                }
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "workers did not start")
            start.countDown()
            futures.forEach { it.get(20, TimeUnit.SECONDS) }
        } finally {
            pool.shutdown()
            pool.awaitTermination(20, TimeUnit.SECONDS)
        }
        assertTrue(errors.isEmpty(), "concurrent saves threw: $errors")
        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertNull(reopened.saveError)
        // The file always parses as one complete JSON snapshot.
        val json = JSONObject(file.readText())
        assertTrue(json.has("settings"))
        assertTrue(json.has("planDays"))
        val leftovers = file.parentFile.listFiles().orEmpty()
            .filter { it.name.startsWith("user.json.tmp-") }
        assertTrue(leftovers.isEmpty(), "temporary save files should be removed: $leftovers")
    }

    @Test
    fun readingPositionDefaultsToNull() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertNull(store.readingPosition(43, 1))
    }

    @Test
    fun readingPositionRoundTripsThroughSetSetting() {
        val file = tempFile()
        val first = DesktopUserStore(file)
        first.setReadingPosition(43, 1, 7, 120)
        val second = DesktopUserStore(file)
        assertEquals(7 to 120, second.readingPosition(43, 1))
    }

    @Test
    fun readingPositionSurvivesRestartAndIsPerChapter() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.setReadingPosition(1, 1, 3, 40)
        store.setReadingPosition(1, 2, 0, 0)
        assertNull(store.readingPosition(43, 1))
        assertEquals(3 to 40, store.readingPosition(1, 1))
        assertEquals(0 to 0, store.readingPosition(1, 2))
    }
}
