package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/** One outline point: heading, passage, notes and the hand-off to the next point. */
data class SermonPoint(
    val id: String = UUID.randomUUID().toString(),
    val heading: String = "",
    val reference: String = "",
    val notes: String = "",
    val transition: String = ""
)

/**
 * A sermon in progress. Everything is local; nothing is generated for the
 * pastor. Mirrors the macOS model so the two apps stay in step.
 */
data class Sermon(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val series: String = "",
    val dateISO: String = "",
    val template: String = SermonTemplate.EXPOSITORY.rawValue,
    val reference: String = "",
    val context: String = "",
    val observation: String = "",
    val interpretation: String = "",
    val bigIdea: String = "",
    val fallenCondition: String = "",
    val christConnection: String = "",
    val audience: String = "",
    val introduction: String = "",
    val points: List<SermonPoint> = emptyList(),
    val illustration: String = "",
    val application: String = "",
    val conclusion: String = "",
    val response: String = "",
    val prayer: String = "",
    val notes: String = "",
    val status: String = "draft",
    val updated: Double = 0.0
) {
    val displayTitle: String get() = title.ifBlank { "Untitled sermon" }
    val isEmpty: Boolean
        get() = title.isBlank() && bigIdea.isBlank() &&
            points.all { it.heading.isBlank() && it.notes.isBlank() }
}

/** The structures pastors actually preach from. Prompts are placeholders. */
enum class SermonTemplate(val rawValue: String, val title: String, val summary: String) {
    EXPOSITORY("expository", "Expository", "Work through one passage: context, point, application."),
    TOPICAL("topical", "Topical", "Gather what Scripture says on a subject, then apply it."),
    NARRATIVE("narrative", "Narrative", "Tell the scene, the turn, and the invitation."),
    TEXTUAL("textual", "Textual", "Open one verse or phrase, word by word."),
    EASTER("easter", "Easter", "The resurrection account, its meaning, and the response."),
    ADVENT("advent", "Advent", "Waiting, coming, and the promise kept."),
    FUNERAL("funeral", "Funeral", "Promise, grief, hope, and commendation.");

    val bigIdeaPrompt: String
        get() = when (this) {
            EXPOSITORY -> "In one sentence: what does this passage say, and why does it matter?"
            TOPICAL -> "In one sentence: what is the whole counsel of Scripture on this subject?"
            NARRATIVE -> "In one sentence: what does this story reveal about God and about us?"
            TEXTUAL -> "In one sentence: what does this verse say, and why does it matter?"
            ADVENT -> "In one sentence: what does waiting on God teach us about him?"
            EASTER -> "In one sentence: what does the empty tomb change?"
            FUNERAL -> "In one sentence: what is the hope we hold in the face of death?"
        }

    val fallenPrompt: String
        get() = when (this) {
            EXPOSITORY -> "What human need, failure or fear does this text speak to?"
            TOPICAL -> "Why does this subject press on us now?"
            NARRATIVE -> "What ache does this story meet?"
            TEXTUAL -> "What need does this verse expose?"
            EASTER -> "What death, doubt or fear are we facing?"
            ADVENT -> "What are we waiting for, and why does it hurt?"
            FUNERAL -> "Name the loss this family carries."
        }

    val christPrompt: String
        get() = when (this) {
            EXPOSITORY -> "How does this text point to Christ, and to grace rather than effort?"
            TOPICAL -> "How does the gospel answer this subject?"
            NARRATIVE -> "Where is Christ in this story?"
            TEXTUAL -> "How does this verse lead us to Christ?"
            EASTER -> "What does the risen Christ secure for us?"
            ADVENT -> "How is the promise kept in Christ?"
            FUNERAL -> "Where is the resurrection in this hope?"
        }

    val points: List<Pair<String, String>>
        get() = when (this) {
            EXPOSITORY -> listOf(
                "The text in context" to "What comes before and after? What kind of writing is this?",
                "The point the text makes" to "What is the author saying? Work through the words and the flow.",
                "What the text asks of us" to "Where does this meet how we live, and what does it call for?"
            )
            TOPICAL -> listOf(
                "What Scripture says" to "Which passages speak to this? Note the breadth and any tensions.",
                "Why it matters" to "What is at stake for the hearer this week?",
                "How we respond" to "What is one concrete step?"
            )
            NARRATIVE -> listOf(
                "The scene" to "Set the place, the people, the tension.",
                "The turn" to "Where does the story pivot? What does God do?",
                "The invitation" to "What are we being drawn into?"
            )
            TEXTUAL -> listOf(
                "The words" to "Slow down on the words: what is said, and in what order?",
                "The weight" to "What does this verse assume or promise?",
                "The word to us" to "What does it ask of the hearer?"
            )
            ADVENT -> listOf(
                "The waiting" to "What did Israel wait for, and what do we wait for?",
                "The coming" to "What did God do, and where does the text turn?",
                "The promise kept" to "What is ours to trust and to do now?"
            )
            EASTER -> listOf(
                "The empty tomb" to "What did the witnesses see, and what did they not yet understand?",
                "Why it matters" to "What rests on the resurrection?",
                "Our response" to "What does belief look like this week?"
            )
            FUNERAL -> listOf(
                "The promise" to "Which promises of God carry this family now?",
                "The grief" to "Name the loss honestly; do not rush past it.",
                "The hope" to "Where does resurrection anchor us?",
                "Commendation" to "Entrust them to God, with their name."
            )
        }

    /** A fresh scaffold: blank fields with the template's shape ready. */
    fun scaffold(reference: String = "", date: LocalDate = LocalDate.now()): Sermon = Sermon(
        template = rawValue,
        reference = reference,
        dateISO = date.toString(),
        points = points.map { SermonPoint(heading = it.first) }
    )

    companion object {
        fun from(raw: String): SermonTemplate =
            entries.firstOrNull { it.rawValue == raw } ?: EXPOSITORY
    }
}

/** Pure sermon helpers, shared by the editor and the tests. */
object SermonBuilder {
    /** Rough speaking time at 130 words per minute, with a one-minute floor. */
    fun wordStats(sermon: Sermon): Pair<Int, Int> {
        val text = buildList {
            add(sermon.title)
            add(sermon.bigIdea)
            add(sermon.introduction)
            add(sermon.illustration)
            add(sermon.application)
            add(sermon.conclusion)
            add(sermon.prayer)
            add(sermon.notes)
            sermon.points.forEach {
                add(it.heading)
                add(it.notes)
            }
        }.joinToString(" ")
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return words to maxOf(1, Math.round(words / 130.0).toInt())
    }

    /** A clean Markdown handout the pastor can print or edit elsewhere. */
    fun markdown(sermon: Sermon, translationName: String): String {
        val out = StringBuilder()
        out.append("# ").append(sermon.title.ifBlank { "Untitled sermon" }).append("\n\n")
        if (sermon.series.isNotBlank()) out.append("*").append(sermon.series).append("*\n\n")
        if (sermon.reference.isNotBlank()) {
            out.append("**Text:** ").append(sermon.reference).append(" · ").append(translationName).append("\n\n")
        }
        if (sermon.dateISO.isNotBlank()) out.append("**Date:** ").append(sermon.dateISO).append("\n\n")

        fun section(heading: String, body: String) {
            if (body.isBlank()) return
            out.append("## ").append(heading).append("\n\n")
                .append(body.trim()).append("\n\n")
        }

        section("Big idea", sermon.bigIdea)
        section("Fallen condition", sermon.fallenCondition)
        section("Christ connection", sermon.christConnection)
        val filled = sermon.points.filter {
            it.heading.isNotBlank() || it.notes.isNotBlank() || it.reference.isNotBlank()
        }
        if (filled.isNotEmpty()) {
            out.append("## Outline\n\n")
            filled.forEachIndexed { index, point ->
                out.append("### ").append(index + 1).append(". ")
                    .append(point.heading.ifBlank { "Point ${index + 1}" }).append("\n\n")
                if (point.reference.isNotBlank()) out.append("*").append(point.reference).append("*\n\n")
                if (point.notes.isNotBlank()) out.append(point.notes).append("\n\n")
                if (point.transition.isNotBlank()) out.append("*").append(point.transition).append("*\n\n")
            }
        }
        section("Introduction", sermon.introduction)
        section("Illustration", sermon.illustration)
        section("Application", sermon.application)
        section("Response", sermon.response)
        section("Conclusion", sermon.conclusion)
        section("Prayer", sermon.prayer)
        section("For this hearer", sermon.audience)
        section("Study: context", sermon.context)
        section("Study: observations", sermon.observation)
        section("Study: interpretation", sermon.interpretation)
        section("Study notes", sermon.notes)
        return out.toString()
    }

    fun toJson(sermon: Sermon): JSONObject = JSONObject().apply {
        put("id", sermon.id)
        put("title", sermon.title)
        put("series", sermon.series)
        put("dateISO", sermon.dateISO)
        put("template", sermon.template)
        put("reference", sermon.reference)
        put("context", sermon.context)
        put("observation", sermon.observation)
        put("interpretation", sermon.interpretation)
        put("bigIdea", sermon.bigIdea)
        put("fallenCondition", sermon.fallenCondition)
        put("christConnection", sermon.christConnection)
        put("audience", sermon.audience)
        put("introduction", sermon.introduction)
        put("points", JSONArray(sermon.points.map { point ->
            JSONObject().apply {
                put("id", point.id)
                put("heading", point.heading)
                put("reference", point.reference)
                put("notes", point.notes)
                put("transition", point.transition)
            }
        }))
        put("illustration", sermon.illustration)
        put("application", sermon.application)
        put("conclusion", sermon.conclusion)
        put("response", sermon.response)
        put("prayer", sermon.prayer)
        put("notes", sermon.notes)
        put("status", sermon.status)
        put("updated", sermon.updated)
    }

    fun fromJson(o: JSONObject): Sermon? {
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val points = o.optJSONArray("points")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let { p ->
                    SermonPoint(
                        id = p.optString("id").ifBlank { UUID.randomUUID().toString() },
                        heading = p.optString("heading"),
                        reference = p.optString("reference"),
                        notes = p.optString("notes"),
                        transition = p.optString("transition")
                    )
                }
            }
        } ?: emptyList()
        return Sermon(
            id = id,
            title = o.optString("title"),
            series = o.optString("series"),
            dateISO = o.optString("dateISO"),
            template = o.optString("template", SermonTemplate.EXPOSITORY.rawValue),
            reference = o.optString("reference"),
            context = o.optString("context"),
            observation = o.optString("observation"),
            interpretation = o.optString("interpretation"),
            bigIdea = o.optString("bigIdea"),
            fallenCondition = o.optString("fallenCondition"),
            christConnection = o.optString("christConnection"),
            audience = o.optString("audience"),
            introduction = o.optString("introduction"),
            points = points,
            illustration = o.optString("illustration"),
            application = o.optString("application"),
            conclusion = o.optString("conclusion"),
            response = o.optString("response"),
            prayer = o.optString("prayer"),
            notes = o.optString("notes"),
            status = o.optString("status", "draft"),
            updated = o.optDouble("updated", 0.0)
        )
    }
}
