package com.btaylor.emmaus.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

class UserStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "user.json"))

    private val lock = Any()

    /** Set when the saved file existed but could not be parsed. A copy was kept. */
    var readError by mutableStateOf<String?>(null)
        private set

    /** Set when the last write failed. Cleared by the next successful save. */
    var saveError by mutableStateOf<String?>(null)
        private set

    val notes = mutableStateMapOf<String, String>()
    val noteTimes = mutableStateMapOf<String, Long>()
    val highlights = mutableStateMapOf<String, Int>()
    val bookmarks = mutableStateMapOf<String, Boolean>()
    val settings = mutableStateMapOf<String, String>()
    val history = mutableStateMapOf<String, Long>()
    val activityDays = mutableStateMapOf<String, Long>()
    /** Completed plan days, keyed "planId:day". */
    val planDays = mutableStateMapOf<String, Long>()
    /** Tags on a verse's note, keyed by verse key; independent of the note body. */
    val noteTags = mutableStateMapOf<String, List<String>>()
    /** Sermons, newest edit first. */
    val sermons = mutableStateListOf<Sermon>()

    init {
        load()
        defaults()
    }

    private fun defaults() {
        putDefault("translation", "BSB")
        putDefault("fontSize", "19")
        putDefault("theme", "parchment")
        putDefault("book", "43")
        putDefault("chapter", "1")
        putDefault("showStrongs", "1")
        putDefault("redLetter", "1")
    }

    private fun putDefault(key: String, value: String) {
        if (settings[key].isNullOrBlank()) settings[key] = value
    }

    private fun load() {
        if (!file.exists()) return
        val root = try {
            JSONObject(file.readText())
        } catch (_: Exception) {
            readError = unreadableMessage(keepUnreadableCopy())
            return
        }
        root.optJSONObject("notes")?.let { o ->
            o.keys().forEach { k -> notes[k] = o.optString(k) }
        }
        root.optJSONObject("noteTimes")?.let { o ->
            o.keys().forEach { k -> noteTimes[k] = o.optLong(k) }
        }
        root.optJSONObject("highlights")?.let { o ->
            o.keys().forEach { k -> highlights[k] = o.optInt(k) }
        }
        root.optJSONObject("bookmarks")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) bookmarks[k] = true }
        }
        root.optJSONObject("settings")?.let { o ->
            o.keys().forEach { k -> settings[k] = o.optString(k) }
        }
        root.optJSONObject("history")?.let { o ->
            o.keys().forEach { k -> history[k] = o.optLong(k) }
        }
        root.optJSONObject("activityDays")?.let { o ->
            o.keys().forEach { k -> activityDays[k] = o.optLong(k) }
        }
        root.optJSONObject("planDays")?.let { o ->
            o.keys().forEach { k -> planDays[k] = o.optLong(k) }
        }
        readNoteTags(root.optJSONObject("noteTags"))
        root.optJSONArray("sermons")?.let { readSermons(it) }
    }

    private fun readNoteTags(objects: JSONObject?) {
        if (objects == null) return
        objects.keys().forEach { key ->
            val array = objects.optJSONArray(key) ?: return@forEach
            val tags = (0 until array.length())
                .mapNotNull { index -> array.optString(index).takeIf { it.isNotBlank() } }
            if (tags.isNotEmpty()) noteTags[key] = tags
        }
    }

    private fun noteTagsJson(): JSONObject {
        val out = JSONObject()
        for ((key, tags) in noteTags) out.put(key, JSONArray(tags))
        return out
    }

    /**
     * Copies an unparseable file aside before the next save replaces it. Returns the
     * copy's name, or null if even the copy failed.
     */
    private fun keepUnreadableCopy(): String? {
        val copy = File(file.parentFile, "${file.name}.unreadable-${System.currentTimeMillis()}")
        return try {
            file.copyTo(copy)
            copy.name
        } catch (_: Exception) {
            null
        }
    }

    private fun unreadableMessage(copyName: String?): String =
        if (copyName != null) {
            "Your saved notes could not be read. A copy was kept as $copyName. Starting fresh."
        } else {
            "Your saved notes could not be read, and the copy could not be made. Starting fresh."
        }

    /**
     * Writes the full snapshot. Returns false and sets [saveError] if the write fails.
     * In-memory state is kept either way, so the next successful save writes everything.
     */
    fun save(): Boolean = synchronized(lock) {
        try {
            writeAtomically(snapshot())
            saveError = null
            true
        } catch (_: Exception) {
            saveError = "Couldn't save your notes and settings. Check available storage, then retry."
            false
        }
    }

    fun retrySave(): Boolean = save()

    fun dismissReadError() {
        readError = null
    }

    private fun snapshot(): String {
        val root = JSONObject()
        root.put("notes", JSONObject(notes.toMap() as Map<*, *>))
        root.put("noteTimes", JSONObject(noteTimes.toMap() as Map<*, *>))
        root.put("highlights", JSONObject(highlights.toMap() as Map<*, *>))
        root.put("bookmarks", JSONObject(bookmarks.toMap() as Map<*, *>))
        root.put("settings", JSONObject(settings.toMap() as Map<*, *>))
        root.put("history", JSONObject(history.toMap() as Map<*, *>))
        root.put("activityDays", JSONObject(activityDays.toMap() as Map<*, *>))
        root.put("planDays", JSONObject(planDays.toMap() as Map<*, *>))
        root.put("noteTags", noteTagsJson())
        root.put("sermons", JSONArray(sermons.map { SermonBuilder.toJson(it) }))
        return root.toString()
    }

    /** Write + rename, so a crash mid-save cannot truncate the only copy. */
    private fun writeAtomically(text: String) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(text)
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    fun setting(key: String, fallback: String = ""): String = settings[key] ?: fallback
    fun boolSetting(key: String, fallback: Boolean = false): Boolean =
        settings[key]?.let { it == "1" } ?: fallback
    fun intSetting(key: String, fallback: Int = 0): Int =
        settings[key]?.toIntOrNull() ?: fallback

    fun setSetting(key: String, value: String) {
        settings[key] = value
        save()
    }

    fun removeSetting(key: String) {
        if (settings.remove(key) != null) save()
    }

    fun setSetting(key: String, value: Int) = setSetting(key, value.toString())
    fun setSetting(key: String, value: Boolean) = setSetting(key, if (value) "1" else "0")

    fun note(book: Int, chapter: Int, verse: Int): String? =
        notes[verseKey(book, chapter, verse)]

    fun saveNote(book: Int, chapter: Int, verse: Int, body: String) {
        val key = verseKey(book, chapter, verse)
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            notes.remove(key)
            noteTimes.remove(key)
        } else {
            notes[key] = trimmed
            noteTimes[key] = System.currentTimeMillis()
        }
        save()
    }

    fun highlight(book: Int, chapter: Int, verse: Int): Int? =
        highlights[verseKey(book, chapter, verse)]

    fun setHighlight(book: Int, chapter: Int, verse: Int, color: Int?) {
        val key = verseKey(book, chapter, verse)
        if (color == null) highlights.remove(key) else highlights[key] = color
        save()
    }

    fun isBookmarked(book: Int, chapter: Int, verse: Int): Boolean =
        bookmarks[verseKey(book, chapter, verse)] == true

    fun toggleBookmark(book: Int, chapter: Int, verse: Int) {
        val key = verseKey(book, chapter, verse)
        if (bookmarks[key] == true) bookmarks.remove(key) else bookmarks[key] = true
        save()
    }

    // Tags and links

    fun tags(book: Int, chapter: Int, verse: Int): List<String> =
        noteTags[verseKey(book, chapter, verse)] ?: emptyList()

    val allTags: List<String>
        get() = noteTags.values.flatten().toSet().sorted()

    /** Adds a trimmed, lower-case tag. Ignores blanks and duplicates. */
    fun addTag(book: Int, chapter: Int, verse: Int, raw: String): Boolean {
        val tag = raw.trim().lowercase()
        if (tag.isEmpty()) return false
        val key = verseKey(book, chapter, verse)
        val current = noteTags[key] ?: emptyList()
        if (tag in current) return false
        noteTags[key] = (current + tag).sorted()
        save()
        return true
    }

    fun removeTag(book: Int, chapter: Int, verse: Int, tag: String) {
        val key = verseKey(book, chapter, verse)
        val current = noteTags[key] ?: return
        val next = current - tag
        if (next.isEmpty()) noteTags.remove(key) else noteTags[key] = next
        save()
    }

    /** Notes elsewhere that mention this passage by reference, e.g. "John 3:16". */
    fun notesMentioning(
        label: String,
        book: Int,
        chapter: Int,
        verse: Int,
        limit: Int = 5
    ): List<BookNote> {
        if (label.length <= 3) return emptyList()
        return notesInBookAll()
            .filter { !(it.book == book && it.chapter == chapter && it.verse == verse) }
            .filter { it.body.contains(label, ignoreCase = true) }
            .take(limit)
    }

    // Reading history & activity

    fun recordRead(book: Int, chapter: Int) {
        val now = System.currentTimeMillis()
        history[chapterKey(book, chapter)] = now
        activityDays[LocalDate.now().toString()] = now
        save()
    }

    val streak: Int
        get() {
            var day = LocalDate.now()
            if (activityDays[day.toString()] == null) {
                day = day.minusDays(1)
                if (activityDays[day.toString()] == null) return 0
            }
            var count = 0
            while (activityDays[day.toString()] != null) {
                count++
                day = day.minusDays(1)
            }
            return count
        }

    val chaptersRead: Int get() = history.size

    /** Days a chapter was opened in the current calendar year. */
    val readingDaysThisYear: Int
        get() {
            val prefix = "${LocalDate.now().year}-"
            return activityDays.keys.count { it.startsWith(prefix) }
        }

    /** Every day a chapter has been opened, across all years. */
    val readingDaysTotal: Int get() = activityDays.size

    /** How many times Emmaus has been opened on this device. */
    val appOpens: Int get() = intSetting("appOpens", 0)

    fun recordAppOpen() = setSetting("appOpens", appOpens + 1)

    fun didRead(date: LocalDate): Boolean = activityDays[date.toString()] != null

    /** The last [count] days, oldest first, for the activity strip on Home. */
    fun recentActivityDays(count: Int = 14): List<ActivityDay> {
        val today = LocalDate.now()
        return (count - 1 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            ActivityDay(day, activityDays[day.toString()] != null)
        }
    }

    val lastReading: ReadingLocation?
        get() {
            val entry = history.maxByOrNull { it.value } ?: return null
            return parseChapterKey(entry.key)
        }

    fun lastChapter(book: Int): Int? {
        var best: Long? = null
        var chapter: Int? = null
        for ((key, timestamp) in history) {
            val parsed = parseChapterKey(key) ?: continue
            if (parsed.book != book) continue
            if (best == null || timestamp > best) {
                best = timestamp
                chapter = parsed.chapter
            }
        }
        return chapter
    }

    fun readChapters(book: Int): Set<Int> {
        val out = mutableSetOf<Int>()
        for (key in history.keys) {
            val parsed = parseChapterKey(key) ?: continue
            if (parsed.book == book) out += parsed.chapter
        }
        return out
    }

    fun chapterHasMarks(book: Int, chapter: Int): Boolean {
        val prefix = "$book-$chapter-"
        return notes.keys.any { it.startsWith(prefix) } ||
            highlights.keys.any { it.startsWith(prefix) } ||
            bookmarks.keys.any { it.startsWith(prefix) }
    }

    fun notesInBook(book: Int): List<BookNote> = notesInBookAll().filter { it.book == book }

    /** Notes whose text contains [query], most recently edited first. */
    fun notesMatching(query: String, limit: Int = 12): List<BookNote> =
        NoteSearch.matching(notesInBookAll(), query, limit)

    fun recentNotes(limit: Int = 6): List<BookNote> = notesInBookAll().take(limit)

    private fun notesInBookAll(): List<BookNote> {
        val out = mutableListOf<BookNote>()
        for ((key, body) in notes) {
            val parts = key.split("-")
            if (parts.size != 3) continue
            val b = parts[0].toIntOrNull() ?: continue
            val c = parts[1].toIntOrNull() ?: continue
            val v = parts[2].toIntOrNull() ?: continue
            out += BookNote(b, c, v, body, noteTimes[key] ?: 0L)
        }
        return out.sortedByDescending { it.updated }
    }

    fun recentReadings(limit: Int = 6): List<ReadingLocation> {
        val out = mutableListOf<ReadingLocation>()
        for (entry in history.entries.sortedByDescending { it.value }) {
            val parsed = parseChapterKey(entry.key) ?: continue
            out += parsed
            if (out.size >= limit) break
        }
        return out
    }

    val startedBooks: Int
        get() = history.keys.mapNotNull { parseChapterKey(it)?.book }.toSet().size

    private fun parseChapterKey(key: String): ReadingLocation? {
        val parts = key.split("-")
        if (parts.size != 2) return null
        val b = parts[0].toIntOrNull() ?: return null
        val c = parts[1].toIntOrNull() ?: return null
        return ReadingLocation(b, c)
    }

    fun noteKeys(): List<String> = notes.keys.sorted()
    fun bookmarkKeys(): List<String> = bookmarks.keys.sorted()
    fun highlightKeys(): List<String> = highlights.keys.sorted()

    fun parseKey(key: String): Triple<Int, Int, Int>? {
        val parts = key.split("-")
        if (parts.size != 3) return null
        val b = parts[0].toIntOrNull() ?: return null
        val c = parts[1].toIntOrNull() ?: return null
        val v = parts[2].toIntOrNull() ?: return null
        return Triple(b, c, v)
    }

    /** Human-readable export, matching the macOS Markdown output. */
    fun exportMarkdown(bookName: (Int) -> String): String =
        NoteExport.markdown(notesInBookAll(), bookmarkKeys(), bookName)

    fun exportJson(): String {
        val root = JSONObject()
        root.put("notes", JSONObject(notes.toMap() as Map<*, *>))
        root.put("noteTimes", JSONObject(noteTimes.toMap() as Map<*, *>))
        root.put("highlights", JSONObject(highlights.toMap() as Map<*, *>))
        root.put("bookmarks", JSONObject(bookmarks.toMap() as Map<*, *>))
        // Never export credentials (or anything else secret-shaped).
        root.put("settings", JSONObject(exportableSettings(settings) as Map<*, *>))
        root.put("history", JSONObject(history.toMap() as Map<*, *>))
        root.put("activityDays", JSONObject(activityDays.toMap() as Map<*, *>))
        root.put("planDays", JSONObject(planDays.toMap() as Map<*, *>))
        root.put("noteTags", noteTagsJson())
        root.put("sermons", JSONArray(sermons.map { SermonBuilder.toJson(it) }))
        return root.toString(2)
    }

    /** Returns false if [text] is not a valid backup, or if the result could not be saved. */
    fun importJson(text: String): Boolean {
        val root = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return false
        }
        root.optJSONObject("notes")?.let { o ->
            o.keys().forEach { k -> notes[k] = o.optString(k) }
        }
        root.optJSONObject("noteTimes")?.let { o ->
            o.keys().forEach { k -> noteTimes[k] = o.optLong(k) }
        }
        root.optJSONObject("highlights")?.let { o ->
            o.keys().forEach { k -> highlights[k] = o.optInt(k) }
        }
        root.optJSONObject("bookmarks")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) bookmarks[k] = true }
        }
        root.optJSONObject("history")?.let { o ->
            o.keys().forEach { k -> history[k] = o.optLong(k) }
        }
        root.optJSONObject("activityDays")?.let { o ->
            o.keys().forEach { k -> activityDays[k] = o.optLong(k) }
        }
        root.optJSONObject("planDays")?.let { o ->
            o.keys().forEach { k -> planDays[k] = o.optLong(k) }
        }
        readNoteTags(root.optJSONObject("noteTags"))
        root.optJSONArray("sermons")?.let { readSermons(it) }
        return save()
    }

    // Sermons

    private fun readSermons(array: JSONArray) {
        val byId = sermons.associateBy { it.id }.toMutableMap()
        for (i in 0 until array.length()) {
            val sermon = array.optJSONObject(i)?.let { SermonBuilder.fromJson(it) } ?: continue
            byId[sermon.id] = sermon
        }
        sermons.clear()
        sermons.addAll(byId.values.sortedByDescending { it.updated })
    }

    /** Saves a sermon, stamping its edit time. Returns the stored copy. */
    fun saveSermon(sermon: Sermon): Sermon {
        val saved = sermon.copy(updated = System.currentTimeMillis() / 1000.0)
        val next = (sermons.filter { it.id != saved.id } + saved)
            .sortedByDescending { it.updated }
        sermons.clear()
        sermons.addAll(next)
        save()
        return saved
    }

    fun deleteSermon(id: String) {
        if (sermons.removeAll { it.id == id }) save()
    }

    fun sermon(id: String): Sermon? = sermons.firstOrNull { it.id == id }

    // Reading plans

    private fun planDayKey(plan: String, day: Int) = "$plan:$day"

    fun isPlanDayDone(plan: String, day: Int): Boolean = planDays[planDayKey(plan, day)] != null

    fun setPlanDay(plan: String, day: Int, done: Boolean) {
        val key = planDayKey(plan, day)
        if (done) planDays[key] = System.currentTimeMillis() else planDays.remove(key)
        save()
    }

    fun completedPlanDays(plan: String): Int =
        planDays.keys.count { it.startsWith("$plan:") }

    /** Forget every completed day for one plan, e.g. when the user rebuilds it. */
    fun clearPlanDays(plan: String) {
        val keys = planDays.keys.filter { it.startsWith("$plan:") }
        if (keys.isEmpty()) return
        keys.forEach { planDays.remove(it) }
        save()
    }

    companion object {
        /** Settings that are safe to export: everything except credentials. */
        fun exportableSettings(settings: Map<String, String>): Map<String, String> =
            settings.filterKeys { key ->
                val normalized = key.lowercase().filter { it.isLetterOrDigit() }
                listOf("apikey", "secret", "token", "password").none { normalized.contains(it) }
            }
    }
}
