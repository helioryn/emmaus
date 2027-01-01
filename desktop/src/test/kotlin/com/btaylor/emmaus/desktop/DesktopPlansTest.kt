package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.SavedThemeDay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopPlansTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-plans-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(2, "Exodus", "Exod", "OT", "Law", 40),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(20, "Proverbs", "Prov", "OT", "Wisdom", 31),
        Book(40, "Matthew", "Matt", "NT", "Gospels", 28),
        Book(43, "John", "John", "NT", "Gospels", 21),
        Book(45, "Romans", "Romans", "NT", "Epistle", 16),
        Book(62, "1 John", "1 John", "NT", "General Epistles", 5),
        Book(65, "Jude", "Jude", "NT", "General Epistles", 1),
        Book(66, "Revelation", "Rev", "NT", "Apocalyptic", 22)
    )

    @Test
    fun builtInPlansComeFromSyncedPlanLibrary() {
        val plans = DesktopPlans.builtInPlans(books)
        val definitions = PlanLibrary.definitions + com.btaylor.emmaus.data.ThematicPlans.definitions
        assertEquals(definitions.size, plans.size)
        assertEquals(14, plans.size)
        assertEquals(definitions.map { it.id }, plans.map { it.id })
        assertEquals(definitions.map { it.name }, plans.map { it.name })
        assertEquals(definitions.map { it.days }, plans.map { it.days.size })
        val anxious = plans.first { it.id == "theme-anxiety" }
        assertEquals("God hears", anxious.days.first().focus)
        assertTrue(anxious.days.first().prompt.isNotBlank())

        val year = plans.first { it.id == "bible-year" }
        assertEquals(365, year.days.size)
        assertEquals(1, year.days.first().day)
        assertEquals(365, year.days.last().day)
        assertEquals(PlanReading(1, 1), year.days.first().readings.first())
        assertEquals("Genesis 1", year.days.first().label)
        assertFalse(year.custom)

        val gospels = DesktopPlans.planById(DesktopUserStore(tempFile()), books, "gospels-60")
        assertNotNull(gospels)
        assertEquals("The Gospels in 60 Days", gospels.name)
        assertEquals(60, gospels.days.size)
        assertTrue(gospels.days.first().readings.all { it.book in 40..43 })
    }

    @Test
    fun planProgressRollsOverAndCompletes() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        val plan = assertNotNull(DesktopPlans.planById(store, books, "gospels-60"))
        assertEquals(TodayReading.NoPlan, DesktopPlans.todayReading(store, books))

        DesktopPlans.startPlan(store, plan.id)
        assertEquals(plan.id, DesktopPlans.activePlanId(store))
        val first = DesktopPlans.todayReading(store, books)
        assertTrue(first is TodayReading.Active)
        assertEquals(1, first.day.day)
        assertEquals(0, first.completed)
        assertEquals(plan.days.size, first.total)
        assertEquals(plan.days.first().label, first.day.label)

        // Marking the current day complete rolls over to the next day.
        store.setPlanDay(plan.id, 1, true)
        val second = DesktopPlans.todayReading(store, books) as TodayReading.Active
        assertEquals(2, second.day.day)
        assertEquals(1, second.completed)
        assertEquals(1, DesktopPlans.completedDays(store, plan))

        // Undo brings the current day back.
        store.setPlanDay(plan.id, 1, false)
        assertEquals(1, DesktopPlans.currentDay(store, plan)?.day)
        assertEquals(0, DesktopPlans.completedDays(store, plan))

        // Completing every day moves to the completed state.
        for (day in plan.days) store.setPlanDay(plan.id, day.day, true)
        assertTrue(DesktopPlans.isComplete(store, plan))
        assertNull(DesktopPlans.currentDay(store, plan))
        val done = DesktopPlans.todayReading(store, books)
        assertTrue(done is TodayReading.Completed)
        assertEquals(plan.id, done.plan.id)
        assertEquals(plan.days.size, done.completed)
        assertEquals(plan.days.size, done.total)
        assertEquals(1f, DesktopPlans.progressFraction(done.completed, done.total), 0.0001f)

        // Restart clears progress and puts the plan back on day 1.
        DesktopPlans.restartPlan(store, plan.id)
        assertEquals(plan.id, DesktopPlans.activePlanId(store))
        assertEquals(0, DesktopPlans.completedDays(store, plan))
        assertEquals(1, DesktopPlans.currentDay(store, plan)?.day)
        assertEquals(0, store.completedPlanDays(plan.id))

        val reopened = DesktopUserStore(file)
        assertEquals(plan.id, DesktopPlans.activePlanId(reopened))
        assertEquals(0, DesktopPlans.completedDays(reopened, plan))
    }

    @Test
    fun stopKeepsProgressAndSwitchKeepsPlansIndependent() {
        val store = DesktopUserStore(tempFile())
        val gospels = assertNotNull(DesktopPlans.planById(store, books, "gospels-60"))
        val nt = assertNotNull(DesktopPlans.planById(store, books, "nt-90"))

        DesktopPlans.startPlan(store, gospels.id)
        store.setPlanDay(gospels.id, 1, true)
        DesktopPlans.stopPlan(store)
        assertNull(DesktopPlans.activePlanId(store))
        assertEquals(TodayReading.NoPlan, DesktopPlans.todayReading(store, books))
        assertTrue(store.isPlanDayDone(gospels.id, 1))

        DesktopPlans.startPlan(store, gospels.id)
        val resumed = DesktopPlans.todayReading(store, books) as TodayReading.Active
        assertEquals(2, resumed.day.day)
        assertEquals(1, resumed.completed)

        // Switching changes the active plan without touching the other plan's days.
        DesktopPlans.startPlan(store, nt.id)
        assertEquals(nt.id, DesktopPlans.activePlanId(store))
        val switched = DesktopPlans.todayReading(store, books) as TodayReading.Active
        assertEquals(nt.id, switched.plan.id)
        assertEquals(1, switched.day.day)
        assertEquals(0, switched.completed)
        assertEquals(1, DesktopPlans.completedDays(store, gospels))

        DesktopPlans.startPlan(store, gospels.id)
        assertEquals(2, (DesktopPlans.todayReading(store, books) as TodayReading.Active).day.day)
    }

    @Test
    fun planProgressFeedsMilestoneSnapshot() {
        val store = DesktopUserStore(tempFile())
        assertEquals(0, store.snapshot(books).plansStarted)
        store.setPlanDay("bible-year", 1, true)
        store.setPlanDay("bible-year", 2, true)
        store.setPlanDay("gospels-60", 1, true)
        assertEquals(2, store.snapshot(books).plansStarted)
    }

    @Test
    fun customPlanValidationParsesRangesAndReportsErrors() {
        val valid = DesktopPlans.validateCustomPlan(
            "  Easter walk  ",
            listOf("John 3:16-18, Psalms 23", "Genesis 1-3"),
            books
        )
        assertTrue(valid.isValid)
        assertNull(valid.nameError)
        assertNull(valid.generalError)
        assertTrue(valid.dayErrors.isEmpty())
        assertEquals("Easter walk", valid.name)
        assertEquals(2, valid.days.size)
        assertEquals(
            listOf(
                PlanReading(43, 3, verse = 16, endVerse = 18),
                PlanReading(19, 23)
            ),
            valid.days[0].readings
        )
        assertEquals("John 3:16–18 · Psalms 23", valid.days[0].label)
        assertEquals(listOf(PlanReading(1, 1, endChapter = 3)), valid.days[1].readings)
        assertEquals("Genesis 1–3", valid.days[1].label)

        assertEquals(PlanReading(65, 1, verse = 3), DesktopPlans.parseReading("Jude 3", books))
        assertEquals(PlanReading(62, 2, verse = 3), DesktopPlans.parseReading("1 John 2:3", books))
        assertEquals(PlanReading(62, 2, verse = 3), DesktopPlans.parseReading("1john 2:3", books))

        for (bad in listOf(
            "", "Genesis 0", "Genesis 51", "John 99",
            "Genesis 3-1", "John 3:0", "John 3:18-16",
            "Notabook 1", "John 1:1-2:3"
        )) {
            assertNull(DesktopPlans.parseReading(bad, books), "expected invalid: $bad")
        }

        val invalid = DesktopPlans.validateCustomPlan(
            "   ",
            listOf("", "Genesis 0", "John 99", "Genesis 3-1", "Notabook 1", "John 3:16-2"),
            books
        )
        assertFalse(invalid.isValid)
        assertNotNull(invalid.nameError)
        assertEquals(setOf(1, 2, 3, 4, 5, 6), invalid.dayErrors.keys)
        assertTrue(invalid.days.isEmpty())

        val noDays = DesktopPlans.validateCustomPlan("Name", emptyList(), books)
        assertFalse(noDays.isValid)
        assertNotNull(noDays.generalError)

        val tooMany = DesktopPlans.validateCustomPlan(
            "Name",
            List(DesktopPlans.MAX_CUSTOM_DAYS + 1) { "John 1" },
            books
        )
        assertFalse(tooMany.isValid)
        assertNotNull(tooMany.generalError)
    }

    @Test
    fun customPlanCreateEditDeletePersist() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        val validation = DesktopPlans.validateCustomPlan(
            "Easter walk",
            listOf("John 3:16-18, Psalms 23", "Genesis 1-3"),
            books
        )
        assertTrue(DesktopPlans.saveCustomPlan(store, validation))
        assertEquals(PlanLibrary.CUSTOM_PLAN_ID, DesktopPlans.activePlanId(store))
        assertEquals("Easter walk", store.setting(DesktopPlans.KEY_CUSTOM_NAME))
        assertEquals("2", store.setting(DesktopPlans.KEY_CUSTOM_DAYS))
        assertEquals("1-43", store.setting(DesktopPlans.KEY_CUSTOM_SCOPE))
        val entries = JSONArray(store.setting(DesktopPlans.KEY_CUSTOM_ENTRIES))
        assertEquals(2, entries.length())
        val dayOneReading = entries.getJSONObject(0).getJSONArray("readings").getJSONObject(0)
        assertEquals(43, dayOneReading.getInt("book"))
        assertEquals(3, dayOneReading.getInt("chapter"))
        assertEquals(16, dayOneReading.getInt("verse"))
        assertEquals(18, dayOneReading.getInt("endVerse"))
        assertEquals(3, entries.getJSONObject(1).getJSONArray("readings").getJSONObject(0).getInt("endChapter"))

        val created = assertNotNull(DesktopPlans.planById(store, books, PlanLibrary.CUSTOM_PLAN_ID))
        assertTrue(created.custom)
        assertEquals("Easter walk", created.name)
        assertEquals("Your own readings, 2 days", created.subtitle)
        assertEquals(listOf("John 3:16–18 · Psalms 23", "Genesis 1–3"), created.days.map { it.label })
        assertEquals(listOf("John 3:16-18, Psalms 23", "Genesis 1-3"), DesktopPlans.editDayTexts(created, books))

        val first = DesktopPlans.todayReading(store, books) as TodayReading.Active
        assertEquals(1, first.day.day)
        assertEquals(0, first.completed)
        assertEquals(2, first.total)

        store.setPlanDay(PlanLibrary.CUSTOM_PLAN_ID, 1, true)
        store.setPlanDay("bible-year", 1, true)
        assertEquals(2, (DesktopPlans.todayReading(store, books) as TodayReading.Active).day.day)

        val reopened = DesktopUserStore(file)
        val persisted = assertNotNull(DesktopPlans.planById(reopened, books, PlanLibrary.CUSTOM_PLAN_ID))
        assertEquals("Easter walk", persisted.name)
        assertEquals(created.days.map { it.label }, persisted.days.map { it.label })
        assertEquals(PlanLibrary.CUSTOM_PLAN_ID, DesktopPlans.activePlanId(reopened))
        assertTrue(reopened.isPlanDayDone(PlanLibrary.CUSTOM_PLAN_ID, 1))
        assertTrue(reopened.isPlanDayDone("bible-year", 1))
        val persistedToday = DesktopPlans.todayReading(reopened, books) as TodayReading.Active
        assertEquals(2, persistedToday.day.day)
        assertEquals(1, persistedToday.completed)

        // Editing replaces the plan, clears its progress and starts it again from day 1.
        val edit = DesktopPlans.validateCustomPlan("New name", listOf("Romans 8:28"), books)
        assertTrue(DesktopPlans.saveCustomPlan(reopened, edit))
        val edited = assertNotNull(DesktopPlans.planById(reopened, books, PlanLibrary.CUSTOM_PLAN_ID))
        assertEquals("New name", edited.name)
        assertEquals(1, edited.days.size)
        assertEquals("Romans 8:28", edited.days.single().label)
        assertEquals("1", reopened.setting(DesktopPlans.KEY_CUSTOM_DAYS))
        assertEquals("45-45", reopened.setting(DesktopPlans.KEY_CUSTOM_SCOPE))
        assertFalse(reopened.isPlanDayDone(PlanLibrary.CUSTOM_PLAN_ID, 1))
        assertEquals(0, DesktopPlans.completedDays(reopened, edited))
        assertTrue(reopened.isPlanDayDone("bible-year", 1))
        assertEquals(1, (DesktopPlans.todayReading(reopened, books) as TodayReading.Active).day.day)

        // Deleting removes the custom plan and its progress, not the built-in progress.
        DesktopPlans.deleteCustomPlan(reopened)
        assertNull(DesktopPlans.activePlanId(reopened))
        assertNull(DesktopPlans.planById(reopened, books, PlanLibrary.CUSTOM_PLAN_ID))
        assertEquals("", reopened.setting(DesktopPlans.KEY_CUSTOM_NAME))
        assertEquals("", reopened.setting(DesktopPlans.KEY_CUSTOM_DAYS))
        assertEquals("", reopened.setting(DesktopPlans.KEY_CUSTOM_SCOPE))
        assertEquals("", reopened.setting(DesktopPlans.KEY_CUSTOM_ENTRIES))
        assertFalse(reopened.isPlanDayDone(PlanLibrary.CUSTOM_PLAN_ID, 1))
        assertTrue(reopened.isPlanDayDone("bible-year", 1))
        assertNotNull(DesktopPlans.planById(reopened, books, "bible-year"))
        assertEquals(TodayReading.NoPlan, DesktopPlans.todayReading(reopened, books))

        assertFalse(DesktopPlans.saveCustomPlan(DesktopUserStore(tempFile()), invalidValidation(books)))
    }

    private fun invalidValidation(books: List<Book>) =
        DesktopPlans.validateCustomPlan("", listOf(""), books)

    @Test
    fun readsAndroidAndMacCustomPlanShapesAndPreservesUnknownKeys() {
        val file = tempFile()
        file.writeText(
            """
            {
              "planDays": {"custom:1": 1000, "bible-year:1": 2000, "legacy:7": 3000},
              "sermons": [{"id": "s1", "title": "x"}],
              "events": {"wordStudies": 2},
              "customUnknown": {"nested": [1, 2, 3]},
              "settings": {
                "activePlan": "custom",
                "customPlan.scope": "40-43",
                "customPlan.days": "60"
              }
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        assertNull(store.readError)
        assertEquals("custom", DesktopPlans.activePlanId(store))
        assertTrue(store.isPlanDayDone(PlanLibrary.CUSTOM_PLAN_ID, 1))
        assertTrue(store.isPlanDayDone("bible-year", 1))
        assertTrue(store.isPlanDayDone("legacy", 7))

        val custom = assertNotNull(DesktopPlans.planById(store, books, PlanLibrary.CUSTOM_PLAN_ID))
        assertEquals("Your plan", custom.name)
        assertEquals("Gospels", custom.subtitle)
        assertEquals(60, custom.days.size)
        assertTrue(custom.custom)
        assertEquals(40..43, custom.bookRange)
        assertTrue(custom.days.first().readings.all { it.book in 40..43 })

        val today = DesktopPlans.todayReading(store, books)
        assertTrue(today is TodayReading.Active)
        assertEquals(2, today.day.day)
        assertEquals(1, today.completed)
        assertEquals(60, today.total)

        // Saving keeps Android planDays, unknown plan keys and unknown top-level objects.
        store.setSetting("theme", "night")
        val json = JSONObject(file.readText())
        val planDays = json.getJSONObject("planDays")
        assertEquals(1000L, planDays.getLong("custom:1"))
        assertEquals(2000L, planDays.getLong("bible-year:1"))
        assertEquals(3000L, planDays.getLong("legacy:7"))
        assertEquals("s1", json.getJSONArray("sermons").getJSONObject(0).getString("id"))
        assertEquals(2, json.getJSONObject("events").getInt("wordStudies"))
        assertEquals(3, json.getJSONObject("customUnknown").getJSONArray("nested").length())
        val settings = json.getJSONObject("settings")
        assertEquals("40-43", settings.getString("customPlan.scope"))
        assertEquals("60", settings.getString("customPlan.days"))

        // macOS stores a scope id instead of an Android range.
        val macFile = tempFile()
        macFile.writeText(
            """
            {"settings": {"customPlan.scope": "gospels", "customPlan.days": "60"}}
            """.trimIndent()
        )
        val macStore = DesktopUserStore(macFile)
        val macCustom = assertNotNull(DesktopPlans.planById(macStore, books, PlanLibrary.CUSTOM_PLAN_ID))
        assertEquals(60, macCustom.days.size)
        assertEquals(40..43, macCustom.bookRange)
        assertNull(DesktopPlans.activePlanId(macStore))
        assertEquals(TodayReading.NoPlan, DesktopPlans.todayReading(macStore, books))
    }

    @Test
    fun todayReadingHandlesMissingActivePlan() {
        val missing = DesktopUserStore(tempFile())
        missing.setSetting(DesktopPlans.KEY_ACTIVE_PLAN, "gone-plan")
        assertEquals("gone-plan", DesktopPlans.activePlanId(missing))
        assertEquals(TodayReading.NoPlan, DesktopPlans.todayReading(missing, books))

        val customMissing = DesktopUserStore(tempFile())
        customMissing.setSetting(DesktopPlans.KEY_ACTIVE_PLAN, PlanLibrary.CUSTOM_PLAN_ID)
        assertEquals(TodayReading.NoPlan, DesktopPlans.todayReading(customMissing, books))
    }

    @Test
    fun multipleCustomPlansKeepSeparateProgressAndThematicPrompts() {
        val store = DesktopUserStore(tempFile())
        val first = DesktopPlans.saveSchedule(store, "Morning", 40..43, 30)
        val second = DesktopPlans.saveSchedule(store, "Evening", 19..20, 31)
        store.setPlanDay(first, 1, true)
        val theme = DesktopPlans.saveThematic(store, "Practice prayer",
            listOf(SavedThemeDay(19, 23, "Trust", "Pray for a neighbor")))
        assertEquals(3, DesktopPlans.savedSchedules(store).size)
        assertEquals("Trust", DesktopPlans.planById(store, books, theme)?.days?.first()?.focus)
        assertEquals("Pray for a neighbor", DesktopPlans.planById(store, books, theme)?.days?.first()?.prompt)
        DesktopPlans.deleteCustomPlan(store, second)
        assertTrue(store.isPlanDayDone(first, 1))
        assertNull(DesktopPlans.planById(store, books, second))
        assertNotNull(DesktopPlans.planById(store, books, theme))
    }
}
