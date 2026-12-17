package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MilestonesTest {

    @Test
    fun rhythmFindsBestStreakFullWeekAndSteadyPace() {
        val days = setOf(
            "2026-01-05", "2026-01-06", "2026-01-07", "2026-01-08",
            "2026-01-09", "2026-01-10", "2026-01-11",
            "2026-01-20", "2026-01-21", "2026-01-22"
        )
        val stats = ActivityRhythm.stats(days)
        assertEquals(7, stats.bestStreak)
        assertTrue(stats.fullWeek)
        assertEquals(2, stats.steadyWeeks)
    }

    @Test
    fun comebackNeedsTwoWeeksAway() {
        assertFalse(ActivityRhythm.stats(setOf("2026-01-01", "2026-01-10")).comeback)
        assertTrue(ActivityRhythm.stats(setOf("2026-01-01", "2026-01-16")).comeback)
    }

    @Test
    fun milestonesEncourageShowingUp() {
        val snapshot = MilestoneSnapshot(daysRead = 7, bestStreak = 7, notes = 10)
        val eligible = Milestones.eligible(snapshot).map { it.id }.toSet()
        assertTrue("first_light" in eligible)
        assertTrue("week_road" in eligible)
        assertTrue("seven_in_row" in eligible)
        assertTrue("scribe_10" in eligible)
        assertFalse("month_manna" in eligible)

        val month = Milestones.progress(snapshot).first { it.milestone.id == "month_manna" }
        assertEquals(7, month.current)
        assertEquals(30, month.target)
        assertEquals(23, month.remaining)
        assertFalse(month.earned)
    }

    @Test
    fun scriptureProgressCountsFinishedBooksAndTestaments() {
        val books = listOf(
            Book(1, "Genesis", "Gen", "OT", "Law", 2),
            Book(40, "Matthew", "Matt", "NT", "Gospel", 2)
        )
        val read = mutableListOf(1 to 1, 1 to 2, 40 to 1)
        assertEquals(1, ScriptureProgress.booksFinished(read, books))
        assertTrue(ScriptureProgress.readBothTestaments(read, books))
        assertFalse(ScriptureProgress.newTestamentFinished(read, books))
        read += 40 to 2
        assertTrue(ScriptureProgress.newTestamentFinished(read, books))
        assertTrue(ScriptureProgress.readBothTestaments(read, books))
        assertEquals(1, ScriptureProgress.gospelsFinished(read, books))
    }

    @Test
    fun guidedPathsAreWellFormed() {
        val ids = GuidedPaths.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (path in GuidedPaths.all) {
            assertTrue(path.stops.size >= 6)
            for (stop in path.stops) {
                assertTrue(stop.book in 1..66)
                assertTrue(stop.chapter > 0)
            }
        }
    }

    @Test
    fun activityRhythmWeekStartIsMonday() {
        val wednesday = LocalDate.of(2026, 1, 7)
        assertEquals(LocalDate.of(2026, 1, 5), ActivityRhythm.weekStart(wednesday))
    }
}
