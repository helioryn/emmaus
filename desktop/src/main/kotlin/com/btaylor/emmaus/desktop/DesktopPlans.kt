package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.PlanDay
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.ThematicPlans
import com.btaylor.emmaus.data.ReadingPlan
import com.btaylor.emmaus.data.SavedCustomPlan
import com.btaylor.emmaus.data.SavedCustomPlans
import com.btaylor.emmaus.data.SavedThemeDay
import org.json.JSONArray
import org.json.JSONObject

/** One passage in a reading-plan day. Ranges are kept compact for display and editing. */
data class PlanReading(
    val book: Int,
    val chapter: Int,
    val verse: Int? = null,
    val endChapter: Int? = null,
    val endVerse: Int? = null
)

data class PlanDayView(
    val day: Int,
    val readings: List<PlanReading>,
    val label: String,
    val focus: String = "",
    val prompt: String = ""
)

data class PlanView(
    val id: String,
    val name: String,
    val subtitle: String,
    val days: List<PlanDayView>,
    val custom: Boolean = false,
    val bookRange: IntRange? = null
)

/** What Home's Today's Reading card should show for the active plan. */
sealed class TodayReading {
    data object NoPlan : TodayReading()
    data class Active(
        val plan: PlanView,
        val day: PlanDayView,
        val completed: Int,
        val total: Int
    ) : TodayReading()

    data class Completed(
        val plan: PlanView,
        val completed: Int,
        val total: Int
    ) : TodayReading()
}

/** Validation result for the custom plan builder; empty errors means the plan can be saved. */
data class CustomPlanValidation(
    val nameError: String? = null,
    val dayErrors: Map<Int, String> = emptyMap(),
    val generalError: String? = null,
    val name: String = "",
    val days: List<PlanDayView> = emptyList()
) {
    val isValid: Boolean
        get() = nameError == null && generalError == null && dayErrors.isEmpty() && days.isNotEmpty()
}

/**
 * Desktop reading plans built on the synced [PlanLibrary] model and Android's
 * `user.json` keys: `planDays` entries are `"planId:day"` timestamps, the active
 * plan lives in `settings.activePlan`, and a custom plan keeps Android/macOS
 * compatible `customPlan.scope` + `customPlan.days` plus a desktop extension
 * (`customPlan.name`, `customPlan.entries`) for named days with own passages.
 */
object DesktopPlans {
    const val KEY_ACTIVE_PLAN = "activePlan"
    const val KEY_CUSTOM_SCOPE = "customPlan.scope"
    const val KEY_CUSTOM_DAYS = "customPlan.days"
    const val KEY_CUSTOM_NAME = "customPlan.name"
    const val KEY_CUSTOM_ENTRIES = "customPlan.entries"
    const val KEY_CUSTOM_PLANS = "customPlans"
    const val MAX_CUSTOM_DAYS = 730

    private val MAC_SCOPES = mapOf(
        "bible" to 1..66,
        "nt" to 40..66,
        "ot" to 1..39,
        "gospels" to 40..43,
        "psalms" to 19..20,
        "paul" to 45..57,
        "wisdom" to 18..22
    )

    private val TOKEN_PATTERN = Regex(
        """^([1-3]?\s*[a-z][a-z .]*?)\s*(\d+)(?:\s*[:.]\s*(\d+)(?:\s*[-–—]\s*(\d+))?|\s*[-–—]\s*(\d+))?$"""
    )

    /** Changes whenever the stored custom plan changes, for Compose remember keys. */
    fun customSignature(store: DesktopUserStore): String = listOf(
        KEY_CUSTOM_NAME,
        KEY_CUSTOM_DAYS,
        KEY_CUSTOM_SCOPE,
        KEY_CUSTOM_ENTRIES,
        KEY_CUSTOM_PLANS
    ).joinToString("\u0000") { store.setting(it) }

    // Plans and progress

    fun builtInPlans(books: List<Book>): List<PlanView> =
        (PlanLibrary.definitions + ThematicPlans.definitions).map { definition ->
            fromLibraryPlan(PlanLibrary.plan(definition, books), custom = false, bookRange = definition.bookRange)
        }

    fun allPlans(store: DesktopUserStore, books: List<Book>): List<PlanView> =
        savedSchedulePlans(store, books) + listOfNotNull(customPlan(store, books)) + builtInPlans(books)

    fun planById(store: DesktopUserStore, books: List<Book>, id: String): PlanView? {
        if (id == PlanLibrary.CUSTOM_PLAN_ID) return customPlan(store, books)
        savedSchedulePlans(store, books).firstOrNull { it.id == id }?.let { return it }
        val definition = PlanLibrary.definition(id) ?: return null
        return fromLibraryPlan(PlanLibrary.plan(definition, books), custom = false, bookRange = definition.bookRange)
    }

    /** Raw active plan setting, or null after stopping a plan. */
    fun activePlanId(store: DesktopUserStore): String? =
        store.setting(KEY_ACTIVE_PLAN).trim().takeIf { it.isNotEmpty() }

    /** The active plan if its setting still points at an existing plan. */
    fun activePlan(store: DesktopUserStore, books: List<Book>): PlanView? =
        activePlanId(store)?.let { planById(store, books, it) }

    /** Starts, resumes or switches to a plan without clearing existing progress. */
    fun startPlan(store: DesktopUserStore, planId: String) {
        if (activePlanId(store) == planId) return
        store.setSetting(KEY_ACTIVE_PLAN, planId)
    }

    /** Stops showing the plan on Home; completed days stay saved for later resuming. */
    fun stopPlan(store: DesktopUserStore) {
        store.removeSetting(KEY_ACTIVE_PLAN)
    }

    /** Clears a plan's completed days and makes it active again from day 1. */
    fun restartPlan(store: DesktopUserStore, planId: String) {
        store.clearPlanDays(planId)
        store.setSetting(KEY_ACTIVE_PLAN, planId)
    }

    fun completedDays(store: DesktopUserStore, plan: PlanView): Int =
        plan.days.count { store.isPlanDayDone(plan.id, it.day) }

    fun currentDay(store: DesktopUserStore, plan: PlanView): PlanDayView? =
        plan.days.firstOrNull { !store.isPlanDayDone(plan.id, it.day) }

    fun isComplete(store: DesktopUserStore, plan: PlanView): Boolean =
        plan.days.isNotEmpty() && plan.days.all { store.isPlanDayDone(plan.id, it.day) }

    fun progressFraction(completed: Int, total: Int): Float =
        if (total <= 0) 0f else (completed.toFloat() / total).coerceIn(0f, 1f)

    fun todayReading(plan: PlanView?, store: DesktopUserStore): TodayReading {
        if (plan == null) return TodayReading.NoPlan
        val completed = completedDays(store, plan)
        val next = currentDay(store, plan)
        return if (next == null) {
            TodayReading.Completed(plan, completed, plan.days.size)
        } else {
            TodayReading.Active(plan, next, completed, plan.days.size)
        }
    }

    fun todayReading(store: DesktopUserStore, books: List<Book>): TodayReading =
        todayReading(activePlan(store, books), store)

    // Custom plan

    fun savedSchedules(store: DesktopUserStore): List<SavedCustomPlan> =
        SavedCustomPlans.decode(store.setting(KEY_CUSTOM_PLANS))

    private fun savedSchedulePlans(store: DesktopUserStore, books: List<Book>): List<PlanView> =
        savedSchedules(store).map { saved ->
            if (saved.themeDays.isNotEmpty()) {
                PlanView(
                    id = saved.id, name = saved.name,
                    subtitle = DesktopStrings.text(DesktopStringKeys.plans_custom_theme_subtitle),
                    days = saved.themeDays.mapIndexed { index, day ->
                        val reading = PlanReading(day.book, day.chapter)
                        PlanDayView(index + 1, listOf(reading), readingsLabel(listOf(reading), books),
                            day.focus, day.prompt)
                    },
                    custom = true, bookRange = saved.scope
                )
            } else {
                val definition = PlanLibrary.customDefinition(saved.scope, saved.days, saved.name, saved.id)
                fromLibraryPlan(PlanLibrary.plan(definition, books), custom = true, bookRange = saved.scope)
            }
        }

    fun saveSchedule(store: DesktopUserStore, name: String, scope: IntRange, days: Int, editId: String? = null): String {
        val id = editId ?: "custom-${java.util.UUID.randomUUID()}"
        val clean = PlanLibrary.customDefinition(scope, days, name, id)
        val current = savedSchedules(store).filterNot { it.id == id }
        if (editId != null) store.clearPlanDays(id)
        store.setSetting(KEY_CUSTOM_PLANS, SavedCustomPlans.encode(current +
            SavedCustomPlan(id, clean.name, clean.bookRange, clean.days)))
        if (editId == null) startPlan(store, id)
        return id
    }

    fun saveThematic(store: DesktopUserStore, name: String, days: List<SavedThemeDay>, editId: String? = null): String {
        require(name.isNotBlank() && days.isNotEmpty() && days.size <= 14)
        val id = editId ?: "custom-${java.util.UUID.randomUUID()}"
        val scope = days.minOf { it.book }..days.maxOf { it.book }
        val current = savedSchedules(store).filterNot { it.id == id }
        if (editId != null) store.clearPlanDays(id)
        store.setSetting(KEY_CUSTOM_PLANS, SavedCustomPlans.encode(current +
            SavedCustomPlan(id, name.trim().take(60), scope, days.size, days)))
        if (editId == null) startPlan(store, id)
        return id
    }

    /** Reads the custom plan from Android/macOS scope+days keys or desktop's named entries. */
    fun customPlan(store: DesktopUserStore, books: List<Book>): PlanView? {
        val storedName = store.setting(KEY_CUSTOM_NAME).trim()
        val detailed = decodeEntries(store.setting(KEY_CUSTOM_ENTRIES), books)
        if (detailed != null) {
            val name = storedName.ifBlank {
                DesktopStrings.text(DesktopStringKeys.plans_custom_name)
            }
            val count = detailed.size
            return PlanView(
                id = PlanLibrary.CUSTOM_PLAN_ID,
                name = name,
                subtitle = DesktopStrings.plural(
                    DesktopStringKeys.desktop_plans_custom_subtitle,
                    count
                ),
                days = detailed,
                custom = true,
                bookRange = spanOf(detailed)
            )
        }
        val scope = parseScope(store.setting(KEY_CUSTOM_SCOPE)) ?: return null
        val days = store.setting(KEY_CUSTOM_DAYS).trim().toIntOrNull() ?: return null
        if (days <= 0) return null
        val definition = PlanLibrary.customDefinition(scope, days)
        val plan = PlanLibrary.plan(definition, books)
        val name = storedName.ifBlank {
            DesktopStrings.text(DesktopStringKeys.plans_custom_name)
        }
        return fromLibraryPlan(plan, custom = true, bookRange = scope)
            .copy(name = name, subtitle = planScopeLabel(scope))
    }

    fun validateCustomPlan(name: String, rawDays: List<String>, books: List<Book>): CustomPlanValidation {
        val cleanName = name.trim()
        val nameError = if (cleanName.isEmpty()) {
            DesktopStrings.text(DesktopStringKeys.desktop_plans_err_name)
        } else {
            null
        }
        val generalError = when {
            rawDays.isEmpty() -> DesktopStrings.text(DesktopStringKeys.desktop_plans_err_no_days)
            rawDays.size > MAX_CUSTOM_DAYS -> DesktopStrings.text(
                DesktopStringKeys.desktop_plans_err_max_days,
                MAX_CUSTOM_DAYS
            )
            else -> null
        }
        if (generalError != null) {
            return CustomPlanValidation(nameError, emptyMap(), generalError, cleanName)
        }
        val errors = linkedMapOf<Int, String>()
        val parsed = mutableListOf<PlanDayView>()
        rawDays.forEachIndexed { index, raw ->
            val dayNumber = index + 1
            val split = splitDayTokens(raw)
            if (split.isEmpty()) {
                errors[dayNumber] = DesktopStrings.text(DesktopStringKeys.desktop_plans_err_no_passage)
                return@forEachIndexed
            }
            val readings = mutableListOf<PlanReading>()
            var error: String? = null
            for (token in split) {
                val reading = parseReading(token, books)
                if (reading == null) {
                    error = DesktopStrings.text(DesktopStringKeys.desktop_plans_err_token, token)
                    break
                }
                readings += reading
            }
            if (error != null) {
                errors[dayNumber] = error
            } else {
                parsed += PlanDayView(dayNumber, readings, readingsLabel(readings, books))
            }
        }
        return if (nameError != null || errors.isNotEmpty()) {
            CustomPlanValidation(nameError, errors, null, cleanName, emptyList())
        } else {
            CustomPlanValidation(null, emptyMap(), null, cleanName, parsed)
        }
    }

    /** Saves a validated custom plan, clears its old progress and starts it today at day 1. */
    fun saveCustomPlan(store: DesktopUserStore, validation: CustomPlanValidation): Boolean {
        if (!validation.isValid) return false
        val span = spanOf(validation.days) ?: 1..66
        store.clearPlanDays(PlanLibrary.CUSTOM_PLAN_ID)
        store.setSettings(
            mapOf(
                KEY_CUSTOM_NAME to validation.name,
                KEY_CUSTOM_DAYS to validation.days.size.toString(),
                KEY_CUSTOM_SCOPE to "${span.first}-${span.last}",
                KEY_CUSTOM_ENTRIES to encodeEntries(validation.days),
                KEY_ACTIVE_PLAN to PlanLibrary.CUSTOM_PLAN_ID
            )
        )
        return true
    }

    fun deleteCustomPlan(store: DesktopUserStore, id: String = PlanLibrary.CUSTOM_PLAN_ID) {
        if (id != PlanLibrary.CUSTOM_PLAN_ID) {
            store.setSetting(KEY_CUSTOM_PLANS, SavedCustomPlans.encode(savedSchedules(store).filterNot { it.id == id }))
            store.clearPlanDays(id)
            if (activePlanId(store) == id) stopPlan(store)
            return
        }
        val keys = mutableListOf(
            KEY_CUSTOM_NAME,
            KEY_CUSTOM_DAYS,
            KEY_CUSTOM_SCOPE,
            KEY_CUSTOM_ENTRIES
        )
        if (activePlanId(store) == PlanLibrary.CUSTOM_PLAN_ID) keys += KEY_ACTIVE_PLAN
        store.removeSettings(keys)
        store.clearPlanDays(PlanLibrary.CUSTOM_PLAN_ID)
    }

    /** Prefills the builder with one editable line per stored day. */
    fun editDayTexts(plan: PlanView, books: List<Book>): List<String> =
        plan.days.map { day -> day.readings.joinToString(", ") { readingInput(it, books) } }

    fun readingInput(reading: PlanReading, books: List<Book>): String {
        val name = books.firstOrNull { it.id == reading.book }?.name
            ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, reading.book)
        return when {
            reading.verse != null -> {
                val end = reading.endVerse?.takeIf { it != reading.verse }?.let { "-$it" } ?: ""
                "$name ${reading.chapter}:${reading.verse}$end"
            }
            reading.endChapter != null && reading.endChapter != reading.chapter ->
                "$name ${reading.chapter}-${reading.endChapter}"
            else -> "$name ${reading.chapter}"
        }
    }

    /** Parses one passage token such as "John 3:16", "Psalms 23", "Genesis 1-3" or "John 3:16-18". */
    fun parseReading(input: String, books: List<Book>): PlanReading? {
        val s = input.trim().lowercase().replace(Regex("\\s+"), " ")
        if (s.isEmpty()) return null
        val match = TOKEN_PATTERN.matchEntire(s) ?: return null
        var rawBook = match.groupValues[1].trim().replace(".", "").replace(Regex("\\s+"), " ")
        if (rawBook.isEmpty()) return null
        if (rawBook.first() in "123" && !rawBook.contains(' ')) {
            rawBook = rawBook.first() + " " + rawBook.drop(1)
        }
        val aliases = DesktopReferenceParser.aliasMap(books)
        val bookId = aliases[rawBook] ?: aliases[rawBook.replace(" ", "")] ?: return null
        val book = books.firstOrNull { it.id == bookId } ?: return null
        val maxChapter = book.chapters.coerceAtLeast(1)
        val chapter = match.groupValues[2].toIntOrNull() ?: return null
        if (chapter < 1) return null

        val verseStartText = match.groupValues[3]
        val verseEndText = match.groupValues[4]
        val chapterEndText = match.groupValues[5]

        if (chapterEndText.isNotEmpty()) {
            val end = chapterEndText.toIntOrNull() ?: return null
            if (chapter > maxChapter || end < chapter || end > maxChapter) return null
            return PlanReading(bookId, chapter, endChapter = end.takeIf { it != chapter })
        }
        if (verseStartText.isNotEmpty()) {
            if (chapter > maxChapter) return null
            val verse = verseStartText.toIntOrNull() ?: return null
            if (verse < 1) return null
            val endVerse = verseEndText.takeIf { it.isNotEmpty() }?.toIntOrNull()
            if (verseEndText.isNotEmpty() && (endVerse == null || endVerse < verse)) return null
            return PlanReading(
                bookId,
                chapter,
                verse = verse,
                endVerse = endVerse?.takeIf { it != verse }
            )
        }
        // Single-chapter books are commonly cited as "Jude 3" for Jude 1:3.
        if (maxChapter == 1 && chapter > 1) {
            return PlanReading(bookId, 1, verse = chapter)
        }
        if (chapter > maxChapter) return null
        return PlanReading(bookId, chapter)
    }

    fun readingsLabel(readings: List<PlanReading>, books: List<Book>): String {
        if (readings.isEmpty()) return "—"
        val parts = mutableListOf<String>()
        var index = 0
        while (index < readings.size) {
            val reading = readings[index]
            if (isPlainChapter(reading)) {
                var end = index
                while (end + 1 < readings.size &&
                    isPlainChapter(readings[end + 1]) &&
                    readings[end + 1].book == reading.book &&
                    readings[end + 1].chapter == readings[end].chapter + 1
                ) {
                    end++
                }
                val bookName = books.firstOrNull { it.id == reading.book }?.name
                    ?: DesktopStrings.text(
                        DesktopStringKeys.desktop_notebook_book_fallback,
                        reading.book
                    )
                parts += if (end > index) {
                    "$bookName ${reading.chapter}–${readings[end].chapter}"
                } else {
                    "$bookName ${reading.chapter}"
                }
                index = end + 1
            } else {
                parts += readingLabel(reading, books)
                index++
            }
        }
        return parts.joinToString(" · ")
    }

    fun readingLabel(reading: PlanReading, books: List<Book>): String {
        val bookName = books.firstOrNull { it.id == reading.book }?.name
            ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, reading.book)
        return when {
            reading.verse != null -> {
                val end = reading.endVerse?.takeIf { it != reading.verse }?.let { "–$it" } ?: ""
                "$bookName ${reading.chapter}:${reading.verse}$end"
            }
            reading.endChapter != null && reading.endChapter != reading.chapter ->
                "$bookName ${reading.chapter}–${reading.endChapter}"
            else -> "$bookName ${reading.chapter}"
        }
    }

    /** Reads Android's "1-66" scope or macOS's scope ids ("bible", "gospels", ...). */
    fun parseScope(value: String?): IntRange? {
        val clean = value?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty()) return null
        PlanLibrary.parseScope(clean)?.let { return it }
        return MAC_SCOPES[clean]
    }

    // Internals

    private fun fromLibraryPlan(plan: ReadingPlan, custom: Boolean, bookRange: IntRange?): PlanView {
        val definition = PlanLibrary.definition(plan.id)
        return PlanView(
            id = plan.id,
            name = definition?.let { planName(it) } ?: plan.name,
            subtitle = definition?.let { planSubtitle(it) } ?: plan.subtitle,
            days = plan.days.map { day -> convertDay(day) },
            custom = custom,
            bookRange = bookRange
        )
    }

    private fun convertDay(day: PlanDay): PlanDayView = PlanDayView(
        day = day.day,
        readings = day.readings.map { PlanReading(it.book, it.chapter) },
        label = day.label,
        focus = day.focus,
        prompt = day.prompt
    )

    private fun isPlainChapter(reading: PlanReading): Boolean =
        reading.verse == null && reading.endChapter == null && reading.endVerse == null

    private fun splitDayTokens(raw: String): List<String> =
        raw.split(Regex("[,;\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }

    private fun spanOf(days: List<PlanDayView>): IntRange? {
        val books = days.flatMap { day -> day.readings.map { it.book } }
        if (books.isEmpty()) return null
        return books.minOrNull()!!..books.maxOrNull()!!
    }

    private fun encodeEntries(days: List<PlanDayView>): String {
        val array = JSONArray()
        for (day in days) {
            val dayObject = JSONObject()
            dayObject.put("day", day.day)
            val readings = JSONArray()
            for (reading in day.readings) {
                val objectValue = JSONObject()
                objectValue.put("book", reading.book)
                objectValue.put("chapter", reading.chapter)
                reading.verse?.let { objectValue.put("verse", it) }
                reading.endChapter?.let { objectValue.put("endChapter", it) }
                reading.endVerse?.let { objectValue.put("endVerse", it) }
                readings.put(objectValue)
            }
            dayObject.put("readings", readings)
            array.put(dayObject)
        }
        return array.toString()
    }

    private fun decodeEntries(raw: String?, books: List<Book>): List<PlanDayView>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val array = JSONArray(raw)
            if (array.length() == 0) return null
            val days = mutableListOf<PlanDayView>()
            for (index in 0 until array.length()) {
                val dayObject = array.optJSONObject(index) ?: return null
                val readingsArray = dayObject.optJSONArray("readings") ?: return null
                val readings = mutableListOf<PlanReading>()
                for (readingIndex in 0 until readingsArray.length()) {
                    val objectValue = readingsArray.optJSONObject(readingIndex) ?: return null
                    val reading = PlanReading(
                        book = objectValue.optInt("book", 0),
                        chapter = objectValue.optInt("chapter", 0),
                        verse = objectValue.optInt("verse", 0).takeIf { it > 0 },
                        endChapter = objectValue.optInt("endChapter", 0).takeIf { it > 0 },
                        endVerse = objectValue.optInt("endVerse", 0).takeIf { it > 0 }
                    )
                    if (!validStoredReading(reading, books)) return null
                    readings += reading
                }
                if (readings.isEmpty()) return null
                days += PlanDayView(index + 1, readings, readingsLabel(readings, books))
            }
            days
        } catch (_: Exception) {
            null
        }
    }

    private fun validStoredReading(reading: PlanReading, books: List<Book>): Boolean {
        val book = books.firstOrNull { it.id == reading.book } ?: return false
        val maxChapter = book.chapters.coerceAtLeast(1)
        if (reading.chapter !in 1..maxChapter) return false
        if (reading.verse != null) {
            if (reading.verse < 1) return false
            if (reading.endChapter != null) return false
            if (reading.endVerse != null && reading.endVerse < reading.verse) return false
        } else {
            if (reading.endVerse != null) return false
            if (reading.endChapter != null && reading.endChapter !in reading.chapter..maxChapter) return false
        }
        return true
    }
}
