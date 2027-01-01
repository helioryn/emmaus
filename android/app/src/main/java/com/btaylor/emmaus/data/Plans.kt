package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject

/** Portable saved schedule; each id keeps its own progress on every platform. */
data class SavedThemeDay(val book: Int, val chapter: Int, val focus: String, val prompt: String)
data class SavedCustomPlan(
    val id: String,
    val name: String,
    val scope: IntRange,
    val days: Int,
    val themeDays: List<SavedThemeDay> = emptyList()
)

object SavedCustomPlans {
    fun decode(raw: String): List<SavedCustomPlan> = runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            val name = item.optString("name").trim().take(60)
            val scope = PlanLibrary.parseScope(item.optString("scope"))
            val days = item.optInt("days")
            val entries = item.optJSONArray("themeDays")
            val themeDays = if (entries == null) emptyList() else (0 until entries.length()).mapNotNull { dayIndex ->
                val day = entries.optJSONObject(dayIndex) ?: return@mapNotNull null
                val book = day.optInt("book")
                val chapter = day.optInt("chapter")
                val focus = day.optString("focus").trim().take(120)
                val prompt = day.optString("prompt").trim().take(300)
                if (book !in 1..66 || chapter < 1 || focus.isBlank() || prompt.isBlank()) null
                else SavedThemeDay(book, chapter, focus, prompt)
            }
            val validLength = if (entries != null) themeDays.size == days && days in 1..14
                else days in 7..730
            if (!id.startsWith("custom-") || name.isBlank() || scope == null || !validLength) null
            else SavedCustomPlan(id, name, scope, days, themeDays)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    fun encode(plans: List<SavedCustomPlan>): String = JSONArray().apply {
        plans.forEach { plan ->
            val item = JSONObject().put("id", plan.id).put("name", plan.name)
                .put("scope", "${plan.scope.first}-${plan.scope.last}").put("days", plan.days)
            if (plan.themeDays.isNotEmpty()) {
                item.put("themeDays", JSONArray().apply {
                    plan.themeDays.forEach { day ->
                        put(JSONObject().put("book", day.book).put("chapter", day.chapter)
                            .put("focus", day.focus).put("prompt", day.prompt))
                    }
                })
            }
            put(item)
        }
    }.toString()
}

/** A named reading plan: every chapter in a range, spread over a fixed number of days. */
data class PlanDefinition(
    val id: String,
    val name: String,
    val subtitle: String,
    val days: Int,
    val bookRange: IntRange
)

data class PlanDay(
    val plan: String,
    val day: Int,
    val readings: List<ReadingLocation>,
    val label: String,
    /** Thematic plans: what to notice today. Empty for schedule plans. */
    val focus: String = "",
    /** Thematic plans: one concrete way to live it today. */
    val prompt: String = ""
)

data class ReadingPlan(
    val id: String,
    val name: String,
    val subtitle: String,
    val days: List<PlanDay>
)

/** A range of books offered when building a plan. */
data class PlanScope(val label: String, val bookRange: IntRange)

/**
 * Plans are derived from the canon at runtime, matching `Sources/Emmaus/Plans.swift`.
 * Nothing is stored until a day is marked complete.
 */
object PlanLibrary {
    /** The user-built plan reuses this id for its definition and its "custom:day" progress keys. */
    const val CUSTOM_PLAN_ID = "custom"

    val scopes = listOf(
        PlanScope("Whole Bible", 1..66),
        PlanScope("New Testament", 40..66),
        PlanScope("Old Testament", 1..39),
        PlanScope("Gospels", 40..43),
        PlanScope("Psalms & Proverbs", 19..20),
        PlanScope("Paul", 45..57),
        PlanScope("Wisdom", 18..22)
    )

    val definitions = listOf(
        PlanDefinition("bible-year", "The Bible in a Year", "Every chapter, Old and New Testaments", 365, 1..66),
        PlanDefinition("nt-90", "New Testament in 90 Days", "Matthew through Revelation", 90, 40..66),
        PlanDefinition("gospels-60", "The Gospels in 60 Days", "Walk with Jesus through all four accounts", 60, 40..43),
        PlanDefinition("psalms-proverbs-31", "Psalms & Proverbs in 31 Days", "A month of wisdom and prayer", 31, 19..20),
        PlanDefinition("paul-30", "Paul in 30 Days", "Romans through Philemon", 30, 45..57),
        PlanDefinition("wisdom-30", "Wisdom Literature in 30 Days", "Job, Psalms, Proverbs, Ecclesiastes, Song", 30, 18..22)
    )

    fun definition(id: String): PlanDefinition? =
        definitions.firstOrNull { it.id == id }
            ?: ThematicPlans.definitions.firstOrNull { it.id == id }

    /** The user-built plan, or null when they have not created one yet. */
    fun customDefinition(scope: IntRange, days: Int, name: String = "", id: String = CUSTOM_PLAN_ID): PlanDefinition {
        val cleanDays = days.coerceIn(7, 730)
        val cleanName = name.trim().take(60).ifBlank { "Your plan" }
        return PlanDefinition(id, cleanName, scopeLabel(scope), cleanDays, scope)
    }

    fun scopeLabel(scope: IntRange): String =
        scopes.firstOrNull { it.bookRange == scope }?.label
            ?: "Books ${scope.first}–${scope.last}"

    /** Reads the "1-66" form stored in UserStore. Invalid values return null. */
    fun parseScope(value: String): IntRange? {
        val parts = value.split('-')
        if (parts.size != 2) return null
        val first = parts[0].toIntOrNull() ?: return null
        val last = parts[1].toIntOrNull() ?: return null
        if (first !in 1..66 || last !in 1..66 || first > last) return null
        return first..last
    }

    fun chapters(definition: PlanDefinition, books: List<Book>): List<ReadingLocation> {
        val out = mutableListOf<ReadingLocation>()
        for (book in books) {
            if (book.id !in definition.bookRange) continue
            for (chapter in 1..maxOf(1, book.chapters)) {
                out += ReadingLocation(book.id, chapter)
            }
        }
        return out
    }

    fun plan(definition: PlanDefinition, books: List<Book>): ReadingPlan {
        val thematic = ThematicPlans.plans[definition.id]
        if (thematic != null) {
            val days = thematic.mapIndexed { index, day ->
                PlanDay(
                    definition.id, index + 1, day.readings,
                    label(day.readings, books), day.focus, day.prompt
                )
            }
            return ReadingPlan(definition.id, definition.name, definition.subtitle, days)
        }
        val chunks = distribute(chapters(definition, books), definition.days)
        val days = chunks.mapIndexed { index, readings ->
            PlanDay(definition.id, index + 1, readings, label(readings, books))
        }
        return ReadingPlan(definition.id, definition.name, definition.subtitle, days)
    }

    fun distribute(items: List<ReadingLocation>, dayCount: Int): List<List<ReadingLocation>> {
        if (dayCount <= 0) return emptyList()
        val base = items.size / dayCount
        val extra = items.size % dayCount
        val result = mutableListOf<List<ReadingLocation>>()
        var index = 0
        for (day in 0 until dayCount) {
            val size = base + if (day < extra) 1 else 0
            val end = minOf(items.size, index + size)
            result += items.subList(index, end).toList()
            index = end
        }
        return result
    }

    fun label(readings: List<ReadingLocation>, books: List<Book>): String {
        if (readings.isEmpty()) return "—"
        val parts = mutableListOf<String>()
        var i = 0
        while (i < readings.size) {
            val start = readings[i]
            var j = i
            while (j + 1 < readings.size &&
                readings[j + 1].book == start.book &&
                readings[j + 1].chapter == readings[j].chapter + 1
            ) {
                j++
            }
            val book = books.firstOrNull { it.id == start.book }?.name ?: ""
            parts += if (j > i) "$book ${start.chapter}–${readings[j].chapter}" else "$book ${start.chapter}"
            i = j + 1
        }
        return parts.joinToString(" · ")
    }
}
