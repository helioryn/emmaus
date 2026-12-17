package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class PersonalProgressTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun threadsAutoSaveAndReload() {
        val file = File(temp.root, "user.json")
        val store = UserStore(file)
        val first = TrailLocation(43, 3, 16)
        val second = TrailLocation(45, 5, 8)
        store.followLocation(first)
        store.followLocation(first)
        store.followLocation(second)
        val active = store.activeThread
        assertNotNull(active)
        assertEquals(listOf(first, second), active!!.stops)
        store.renameThread(active.id, "Grace")

        val reopened = UserStore(file)
        assertEquals("Grace", reopened.activeThread?.title)
        assertEquals(listOf(first, second), reopened.activeThread?.stops)

        reopened.endActiveThread()
        assertNull(reopened.activeThread)
        assertEquals(1, reopened.threads.size)
        reopened.deleteThread(active.id)
        assertTrue(reopened.threads.isEmpty())
    }

    @Test
    fun milestonesBackfillQuietlyThenCelebrateNewUnlocks() {
        val file = File(temp.root, "user.json")
        val store = UserStore(file)
        val first = MilestoneSnapshot(daysRead = 1)
        assertTrue(store.syncMilestones(first).isEmpty())
        assertTrue("first_light" in store.earnedMilestoneIds())
        assertTrue(store.milestoneSeen["first_light"] == true)
        assertEquals(1, store.backfillCount)

        val newly = store.syncMilestones(MilestoneSnapshot(daysRead = 7))
        assertEquals(listOf("week_road"), newly.map { it.id })
        assertTrue(store.milestoneSeen["week_road"] != true)
        assertEquals(listOf("week_road"), store.unseenMilestones().map { it.id })
        store.markMilestoneSeen("week_road")
        assertTrue(store.unseenMilestones().isEmpty())
    }

    @Test
    fun pathProgressCompletesAndReloads() {
        val file = File(temp.root, "user.json")
        val store = UserStore(file)
        val path = GuidedPaths.path("i-am")!!
        store.setPathStop(path.id, 0, true)
        store.togglePathStop(path.id, 1)
        assertEquals(2, store.completedPathStops(path))
        assertFalse(store.isPathComplete(path))
        for (i in path.stops.indices) store.setPathStop(path.id, i, true)
        assertTrue(store.isPathComplete(path))
        assertEquals(1, store.completedPathCount())

        val reopened = UserStore(file)
        assertTrue(reopened.isPathComplete(path))
    }

    @Test
    fun activityDaysDriveReadingCounts() {
        val file = File(temp.root, "user.json")
        val store = UserStore(file)
        store.recordRead(43, 3)
        assertTrue(store.didRead(LocalDate.now()))
        assertEquals(1, store.chaptersRead)
        assertEquals(1, store.readingDaysTotal)
        assertTrue(store.streak >= 1)
    }
}
