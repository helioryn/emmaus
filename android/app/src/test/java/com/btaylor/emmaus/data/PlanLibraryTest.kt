package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanLibraryTest {

    private fun books() = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(2, "Exodus", "Exod", "OT", "Law", 40),
        Book(19, "Psalms", "Ps", "OT", "Wisdom", 150),
        Book(43, "John", "John", "NT", "Gospel", 21)
    )

    private fun locations(count: Int) =
        (1..count).map { ReadingLocation(1, it) }

    @Test
    fun distributeSplitsEvenly() {
        val days = PlanLibrary.distribute(locations(10), 3)
        assertEquals(3, days.size)
        assertEquals(listOf(4, 3, 3), days.map { it.size })
        assertEquals(10, days.flatten().size)
    }

    @Test
    fun distributePadsShortPlans() {
        val days = PlanLibrary.distribute(locations(2), 5)
        assertEquals(listOf(1, 1, 0, 0, 0), days.map { it.size })
    }

    @Test
    fun distributeRejectsZeroDays() {
        assertTrue(PlanLibrary.distribute(locations(3), 0).isEmpty())
    }

    @Test
    fun distributePreservesOrder() {
        val items = locations(7)
        val flattened = PlanLibrary.distribute(items, 3).flatten()
        assertEquals(items.map { it.chapter }, flattened.map { it.chapter })
    }

    @Test
    fun chaptersOnlyCoversThePlanRange() {
        val definition = PlanDefinition("nt", "NT", "", 10, 40..66)
        val chapters = PlanLibrary.chapters(definition, books())
        assertEquals(21, chapters.size)
        assertTrue(chapters.all { it.book == 43 })
    }

    @Test
    fun planHasOneDayPerRequestedDay() {
        val definition = PlanLibrary.definitions.first { it.id == "bible-year" }
        val plan = PlanLibrary.plan(definition, books())
        assertEquals(365, plan.days.size)
        assertEquals(1, plan.days.first().day)
        assertEquals(365, plan.days.last().day)
    }

    @Test
    fun labelCollapsesConsecutiveChapters() {
        val readings = listOf(ReadingLocation(19, 23), ReadingLocation(19, 24))
        assertEquals("Psalms 23–24", PlanLibrary.label(readings, books()))
    }

    @Test
    fun labelHandlesEmptyDay() {
        assertEquals("—", PlanLibrary.label(emptyList(), books()))
    }

    @Test
    fun customDefinitionUsesScopeAndDays() {
        val definition = PlanLibrary.customDefinition(40..43, 60)
        assertEquals(PlanLibrary.CUSTOM_PLAN_ID, definition.id)
        assertEquals("Your plan", definition.name)
        assertEquals("Gospels", definition.subtitle)
        assertEquals(60, definition.days)
        assertEquals(40..43, definition.bookRange)
        assertEquals(60, PlanLibrary.plan(definition, books()).days.size)
    }

    @Test
    fun customDefinitionClampsDays() {
        assertEquals(7, PlanLibrary.customDefinition(1..66, 1).days)
        assertEquals(730, PlanLibrary.customDefinition(1..66, 2000).days)
    }

    @Test
    fun parseScopeRoundTripsStoredRanges() {
        assertEquals(1..66, PlanLibrary.parseScope("1-66"))
        assertEquals(45..57, PlanLibrary.parseScope("45-57"))
        assertNull(PlanLibrary.parseScope(""))
        assertNull(PlanLibrary.parseScope("66-1"))
        assertNull(PlanLibrary.parseScope("0-66"))
    }

    @Test
    fun savedCustomPlansKeepDistinctSchedulesAndThematicDays() {
        val plans = listOf(
            SavedCustomPlan("custom-one", "Morning reading", 40..43, 30),
            SavedCustomPlan("custom-two", "Prayer and action", 19..19, 1,
                listOf(SavedThemeDay(19, 23, "Trust", "Pray for a neighbor")))
        )
        assertEquals(plans, SavedCustomPlans.decode(SavedCustomPlans.encode(plans)))
        assertTrue(SavedCustomPlans.decode("not json").isEmpty())
    }
}

class ThematicPlansTest {
    @org.junit.Test
    fun everyThematicPlanIsWellFormed() {
        val chapterCounts = mapOf(
            1 to 50, 2 to 40, 5 to 34, 18 to 42, 19 to 150, 20 to 31, 21 to 12,
            23 to 66, 25 to 5, 40 to 28, 41 to 16, 42 to 24, 43 to 21, 44 to 28,
            45 to 16, 46 to 16, 47 to 13, 49 to 6, 50 to 4, 51 to 4, 52 to 5,
            54 to 6, 58 to 13, 59 to 5, 60 to 5, 62 to 5, 66 to 22
        )
        org.junit.Assert.assertTrue(ThematicPlans.definitions.size >= 8)
        for (definition in ThematicPlans.definitions) {
            val days = ThematicPlans.plans[definition.id]
            org.junit.Assert.assertNotNull(definition.id, days)
            org.junit.Assert.assertEquals(definition.id, definition.days, days!!.size)
            for (day in days) {
                org.junit.Assert.assertTrue(day.focus.isNotBlank())
                org.junit.Assert.assertTrue(day.prompt.isNotBlank())
                org.junit.Assert.assertTrue(day.readings.isNotEmpty())
                for (reading in day.readings) {
                    org.junit.Assert.assertTrue(reading.book in 1..66)
                    val max = chapterCounts[reading.book]
                    if (max != null) {
                        org.junit.Assert.assertTrue(
                            "${definition.id} ${reading.book}:${reading.chapter}",
                            reading.chapter in 1..max
                        )
                    }
                }
            }
        }
    }
}
