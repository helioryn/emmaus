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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
class UserStore(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "user.json"))

    private val lock = Any()

    /** Called after personal progress changes, so milestones can be re-checked. */
    var onChange: (() -> Unit)? = null

    private fun changed() {
        onChange?.invoke()
    }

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
    /** During-service sermon notes, newest edit first. */
    val sermonNotes = mutableStateListOf<SermonNote>()
    /** Saved threads the reader is following. */
    val threads = mutableStateListOf<SavedThread>()
    var activeThreadId by mutableStateOf<String?>(null)
    /** Earned milestones: id -> timestamp (ms). */
    val milestones = mutableStateMapOf<String, Long>()
    /** Whether an earned milestone has been celebrated/dismissed. */
    val milestoneSeen = mutableStateMapOf<String, Boolean>()
    /** Guided path progress, keyed "pathId:stopIndex". */
    val pathProgress = mutableStateMapOf<String, Boolean>()
    /** Translation codes the reader has opened a chapter in. */
    val translationsUsed = mutableStateMapOf<String, Boolean>()
    /** Local event counters for study actions that are not stored elsewhere. */
    val events = mutableStateMapOf<String, Int>()
    /** Verses saved for memory practice, keyed by verse key (see [MemoryPractice]). */
    val memoryVerses = mutableStateMapOf<String, MemoryVerse>()
    /** Days on which at least one memory review was completed ("yyyy-MM-dd" -> millis). */
    val memoryReviewDays = mutableStateMapOf<String, Long>()
    /** Chapter-level reading log (in-app reading and hand-added reading elsewhere). */
    val readingLog = mutableStateListOf<ReadingLogEntry>()

    /**
     * Top-level keys written by other apps/versions that this build does not
     * use yet. Kept verbatim so saving Android data never drops them from a
     * shared backup (same behaviour as desktop `DesktopUserStore`).
     */
    private val preservedKeys = linkedMapOf<String, Any>()

    private val knownKeys = setOf(
        "notes", "noteTimes", "highlights", "bookmarks", "noteTags",
        "history", "activityDays", "translationsUsed", "planDays",
        "threads", "activeThreadId", "milestones", "milestoneSeen",
        "pathProgress", "settings", "sermons", "sermonNotes", "events",
        "memoryVerses", "memoryReviewDays", "readingLog"
    )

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
        preservedKeys.clear()
        for (key in root.keys()) {
            if (key !in knownKeys) root.opt(key)?.let { preservedKeys[key] = it }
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
        readSermonNotes(root.optJSONArray("sermonNotes"))
        threads.clear()
        threads.addAll(Threads.fromJsonArray(root.optJSONArray("threads")))
        activeThreadId = root.optString("activeThreadId").takeIf { it.isNotBlank() }
            ?.takeIf { id -> threads.any { it.id == id } }
        root.optJSONObject("milestones")?.let { o ->
            o.keys().forEach { k -> milestones[k] = o.optLong(k) }
        }
        root.optJSONObject("milestoneSeen")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) milestoneSeen[k] = true }
        }
        root.optJSONObject("pathProgress")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) pathProgress[k] = true }
        }
        root.optJSONObject("translationsUsed")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) translationsUsed[k] = true }
        }
        root.optJSONObject("events")?.let { o ->
            o.keys().forEach { k -> events[k] = o.optInt(k) }
        }
        memoryVerses.clear()
        memoryVerses.putAll(MemoryPractice.parseVerses(root.optJSONObject(MemoryPractice.KEY_VERSES)))
        memoryReviewDays.clear()
        memoryReviewDays.putAll(MemoryPractice.parseReviewDays(root.optJSONObject(MemoryPractice.KEY_REVIEW_DAYS)))
        readingLog.clear()
        readingLog.addAll(ReadingLogModel.parse(root.optJSONArray("readingLog")))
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

    private fun putMemoryAndLog(root: JSONObject) {
        root.put(MemoryPractice.KEY_VERSES, MemoryPractice.toJsonObject(memoryVerses.values))
        root.put(MemoryPractice.KEY_REVIEW_DAYS, MemoryPractice.toReviewDaysJson(memoryReviewDays.toMap()))
        root.put("readingLog", ReadingLogModel.toJsonArray(readingLog))
    }

    private fun snapshot(): String {
        val root = JSONObject()
        preservedKeys.forEach { (key, value) -> root.put(key, value) }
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
        root.put("sermonNotes", SermonNotes.toJsonArray(sermonNotes))
        root.put("threads", Threads.toJsonArray(threads))
        activeThreadId?.let { root.put("activeThreadId", it) }
        root.put("milestones", JSONObject(milestones.toMap() as Map<*, *>))
        root.put("milestoneSeen", JSONObject(milestoneSeen.toMap() as Map<*, *>))
        root.put("pathProgress", JSONObject(pathProgress.toMap() as Map<*, *>))
        root.put("translationsUsed", JSONObject(translationsUsed.toMap() as Map<*, *>))
        root.put("events", JSONObject(events.toMap() as Map<*, *>))
        putMemoryAndLog(root)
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
        changed()
    }

    fun restoreNote(book: Int, chapter: Int, verse: Int, body: String, updatedAt: Long): Boolean {
        val key = verseKey(book, chapter, verse)
        if (key in notes || body.isBlank()) return false
        notes[key] = body
        noteTimes[key] = updatedAt
        save()
        changed()
        return true
    }

    fun highlight(book: Int, chapter: Int, verse: Int): Int? =
        highlights[verseKey(book, chapter, verse)]

    fun setHighlight(book: Int, chapter: Int, verse: Int, color: Int?) {
        val key = verseKey(book, chapter, verse)
        if (color == null) highlights.remove(key) else highlights[key] = color
        save()
        changed()
    }

    fun setHighlightRange(book: Int, chapter: Int, first: Int, last: Int, color: Int?) {
        if (first < 1 || last < first) return
        for (verse in first..last) {
            val key = verseKey(book, chapter, verse)
            if (color == null) highlights.remove(key) else highlights[key] = color
        }
        save()
        changed()
    }

    fun isBookmarked(book: Int, chapter: Int, verse: Int): Boolean =
        bookmarks[verseKey(book, chapter, verse)] == true

    fun toggleBookmark(book: Int, chapter: Int, verse: Int) {
        val key = verseKey(book, chapter, verse)
        if (bookmarks[key] == true) bookmarks.remove(key) else bookmarks[key] = true
        save()
        changed()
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
        val today = LocalDate.now()
        history[chapterKey(book, chapter)] = now
        activityDays[today.toString()] = now
        // Chapter-level log going forward: the older `history` map only keeps the
        // last-opened time per chapter, so day-by-day entries start from here.
        if (book in 1..66 && chapter >= 1 && !hasReadingLogEntry(today, book, chapter)) {
            readingLog.add(ReadingLogEntry(today, book, chapter, ReadingLogEntry.SOURCE_READER, now))
        }
        save()
        changed()
    }

    // Reading log (chapter-level, day by day)

    private fun hasReadingLogEntry(date: LocalDate, book: Int, chapter: Int): Boolean =
        readingLog.any { it.date == date && it.book == book && it.chapter == chapter }

    /**
     * Records a chapter read outside the app (paper, another app) on [date].
     * The date also counts as a reading day for rhythm and streaks. Returns
     * false when the chapter is already logged for that day or is invalid.
     */
    fun addManualReading(date: LocalDate, book: Int, chapter: Int): Boolean {
        if (book !in 1..66 || chapter < 1) return false
        if (hasReadingLogEntry(date, book, chapter)) return false
        val now = System.currentTimeMillis()
        readingLog.add(ReadingLogEntry(date, book, chapter, ReadingLogEntry.SOURCE_MANUAL, now))
        if (activityDays[date.toString()] == null) activityDays[date.toString()] = now
        save()
        changed()
        return true
    }

    /**
     * Removes a hand-added reading entry; in-app and history entries are
     * untouched. A day marker (`activityDays[date]`) created by a hand-added
     * entry stays while other hand-added entries remain on that date, handed to
     * the earliest remaining manual entry's timestamp so removal order cannot
     * strand it; it is removed once no manual, in-app or history entry remains
     * on that date. Legacy pre-existing markers whose timestamp matches no
     * manual entry are left untouched.
     */
    fun removeManualReading(date: LocalDate, book: Int, chapter: Int): Boolean {
        val matching = readingLog.filter {
            it.date == date && it.book == book && it.chapter == chapter &&
                it.source == ReadingLogEntry.SOURCE_MANUAL
        }
        if (matching.isEmpty()) return false
        val dayKey = date.toString()
        val marker = activityDays[dayKey]
        val ownedMarker = marker != null && matching.any { it.added == marker }
        readingLog.removeAll(matching)
        if (ownedMarker) {
            val remainingManual = readingLog.filter {
                it.date == date && it.source == ReadingLogEntry.SOURCE_MANUAL
            }
            if (remainingManual.isNotEmpty()) {
                // Hand ownership to the earliest remaining manual entry so
                // removing the entries in any order ends with no stale marker.
                activityDays[dayKey] = remainingManual.minOf { it.added }
            } else {
                val remainingOnDate = ReadingLogModel.merge(
                    readingLog.toList(),
                    history.toMap(),
                    java.time.ZoneId.systemDefault()
                ).any { it.date == date }
                if (!remainingOnDate) activityDays.remove(dayKey)
            }
        }
        save()
        changed()
        return true
    }

    /** Day-by-day entries: stored log merged with the older timestamped history. */
    fun readingLogEntries(): List<ReadingLogEntry> =
        ReadingLogModel.merge(readingLog.toList(), history.toMap(), java.time.ZoneId.systemDefault())

    fun readingProgress(books: List<Book>): BibleProgress =
        ReadingLogModel.buildProgress(books, ReadingLogModel.historyPairs(history.toMap()), readingLog.toList())

    fun readingStats(
        books: List<Book>,
        today: LocalDate = LocalDate.now(),
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): ReadingStats = ReadingLogModel.stats(
        books = books,
        history = history.toMap(),
        entries = readingLog.toList(),
        activityDays = activityDays.keys.toList(),
        today = today,
        zone = zone
    )

    // Memory practice

    fun memoryVerseKey(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): String =
        MemoryPractice.verseKey(book, chapter, verse, endVerse)

    fun memoryVerse(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): MemoryVerse? =
        memoryVerses[memoryVerseKey(book, chapter, verse, endVerse)]

    fun isMemoryVerse(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): Boolean =
        memoryVerses.containsKey(memoryVerseKey(book, chapter, verse, endVerse))

    /**
     * Saves a verse (or short range) for memory practice, due today. Returns
     * false when the reference is invalid or already saved.
     */
    fun addMemoryVerse(
        book: Int,
        chapter: Int,
        verse: Int,
        endVerse: Int? = null,
        translation: String,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (book !in 1..66 || chapter < 1 || verse < 1) return false
        if (endVerse != null && endVerse < verse) return false
        if (endVerse != null && endVerse - verse + 1 > MemoryPractice.MAX_RANGE_VERSES) return false
        val code = translation.trim()
        if (code.isEmpty()) return false
        val key = MemoryPractice.verseKey(book, chapter, verse, endVerse)
        if (memoryVerses.containsKey(key)) return false
        memoryVerses[key] = MemorySchedule.newVerse(
            book = book,
            chapter = chapter,
            verse = verse,
            endVerse = endVerse,
            translation = code,
            today = today,
            now = System.currentTimeMillis()
        )
        save()
        return true
    }

    fun removeMemoryVerse(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): Boolean {
        val removed = memoryVerses.remove(memoryVerseKey(book, chapter, verse, endVerse)) != null
        if (removed) save()
        return removed
    }

    /** Adds a single verse when missing, removes it when present. Returns the new saved state. */
    fun toggleMemoryVerse(book: Int, chapter: Int, verse: Int, translation: String): Boolean {
        if (isMemoryVerse(book, chapter, verse)) {
            removeMemoryVerse(book, chapter, verse)
            return false
        }
        return addMemoryVerse(book, chapter, verse, null, translation)
    }

    /** Applies a review rating, records the review day and saves. Returns the updated verse. */
    fun reviewMemoryVerse(
        key: String,
        grade: MemoryGrade,
        today: LocalDate = LocalDate.now()
    ): MemoryVerse? {
        val current = memoryVerses[key] ?: return null
        val next = MemorySchedule.next(current, grade, today)
        memoryVerses[key] = next
        memoryReviewDays[today.toString()] = System.currentTimeMillis()
        save()
        return next
    }

    fun memoryDue(today: LocalDate = LocalDate.now()): List<MemoryVerse> =
        MemorySchedule.dueQueue(memoryVerses.values, today)

    fun memoryReviewedToday(today: LocalDate = LocalDate.now()): Int =
        MemorySchedule.reviewedTodayCount(memoryVerses.values, today)

    fun memoryReviewStreak(today: LocalDate = LocalDate.now()): Int =
        MemorySchedule.reviewStreak(memoryReviewDays.keys, today)

    fun memorySavedOrdered(): List<MemoryVerse> =
        memoryVerses.values.sortedWith(
            compareBy<MemoryVerse> { it.book }.thenBy { it.chapter }.thenBy { it.verse }.thenBy { it.endVerse ?: 0 }
        )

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

    /**
     * Persisted scroll position for a chapter, as (firstVisibleItemIndex, offset)
     * in the reader's LazyColumn. Stored under the setting key
     * `readingPos_{book}_{chapter}` so it survives app restart. Null when no
     * position has been saved (start at the top).
     */
    fun readingPosition(book: Int, chapter: Int): Pair<Int, Int>? {
        val raw = settings["readingPos_${book}_${chapter}"] ?: return null
        val parts = raw.split(",")
        val index = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val offset = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return index to offset
    }

    fun setReadingPosition(book: Int, chapter: Int, index: Int, offset: Int) {
        setSetting("readingPos_${book}_${chapter}", "$index,$offset")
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

    /** Last-read date for a chapter, derived from the history timestamp (null if never read). */
    fun lastReadAt(book: Int, chapter: Int): LocalDate? {
        val ts = history["${book}-${chapter}"] ?: return null
        return Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    /**
     * Bounded, meaningful "Catch up" rows: stalled in-progress books only.
     * See [CatchUp] for the selection rules.
     */
    fun catchUp(
        books: List<Book> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): List<CatchUp.Row> = CatchUp.select(history, books, today)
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

    fun noteKeys(): List<String> = NotebookOrganizer.sortedKeys(notes.keys)
    fun bookmarkKeys(): List<String> = NotebookOrganizer.sortedKeys(bookmarks.keys)
    fun highlightKeys(): List<String> = NotebookOrganizer.sortedKeys(highlights.keys)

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
        preservedKeys.forEach { (key, value) -> root.put(key, value) }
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
        root.put("sermonNotes", SermonNotes.toJsonArray(sermonNotes))
        root.put("threads", Threads.toJsonArray(threads))
        activeThreadId?.let { root.put("activeThreadId", it) }
        root.put("milestones", JSONObject(milestones.toMap() as Map<*, *>))
        root.put("milestoneSeen", JSONObject(milestoneSeen.toMap() as Map<*, *>))
        root.put("pathProgress", JSONObject(pathProgress.toMap() as Map<*, *>))
        root.put("translationsUsed", JSONObject(translationsUsed.toMap() as Map<*, *>))
        root.put("events", JSONObject(events.toMap() as Map<*, *>))
        putMemoryAndLog(root)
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
        root.optJSONArray("sermonNotes")?.let { array ->
            sermonNotes.clear()
            sermonNotes.addAll(SermonNotes.parseArray(array))
        }
        root.optJSONArray("threads")?.let { array ->
            threads.clear()
            threads.addAll(Threads.fromJsonArray(array))
        }
        activeThreadId = root.optString("activeThreadId").takeIf { it.isNotBlank() }
            ?.takeIf { id -> threads.any { it.id == id } }
        root.optJSONObject("pathProgress")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) pathProgress[k] = true }
        }
        root.optJSONObject("translationsUsed")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) translationsUsed[k] = true }
        }
        root.optJSONObject("events")?.let { o ->
            o.keys().forEach { k -> events[k] = o.optInt(k) }
        }
        root.optJSONObject("milestones")?.let { o ->
            o.keys().forEach { k -> milestones[k] = o.optLong(k) }
        }
        root.optJSONObject("milestoneSeen")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) milestoneSeen[k] = true }
        }
        root.optJSONObject(MemoryPractice.KEY_VERSES)?.let { o ->
            memoryVerses.clear()
            memoryVerses.putAll(MemoryPractice.parseVerses(o))
        }
        root.optJSONObject(MemoryPractice.KEY_REVIEW_DAYS)?.let { o ->
            memoryReviewDays.clear()
            memoryReviewDays.putAll(MemoryPractice.parseReviewDays(o))
        }
        root.optJSONArray("readingLog")?.let { array ->
            readingLog.clear()
            readingLog.addAll(ReadingLogModel.parse(array))
        }
        // Keep unknown top-level keys from the backup (and any we already
        // preserved) so a desktop/macOS round-trip does not drop newer data.
        val incoming = linkedMapOf<String, Any>()
        for (key in root.keys()) {
            if (key !in knownKeys) root.opt(key)?.let { incoming[key] = it }
        }
        preservedKeys.forEach { (key, value) -> if (key !in incoming) incoming[key] = value }
        preservedKeys.clear()
        preservedKeys.putAll(incoming)
        return save()
    }

    /**
     * Replaces all personal data with a merged Emmaus Sync document mapped to
     * user.json. Unlike [importJson] (a backup merge), absent records are
     * removed, so deletions propagate through sync.
     */
    fun applySyncJson(text: String): Boolean = synchronized(lock) {
        val root = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return false
        }
        notes.clear()
        noteTimes.clear()
        highlights.clear()
        bookmarks.clear()
        settings.clear()
        history.clear()
        activityDays.clear()
        planDays.clear()
        noteTags.clear()
        sermons.clear()
        sermonNotes.clear()
        threads.clear()
        activeThreadId = null
        milestones.clear()
        milestoneSeen.clear()
        pathProgress.clear()
        translationsUsed.clear()
        events.clear()
        memoryVerses.clear()
        memoryReviewDays.clear()
        readingLog.clear()
        preservedKeys.clear()
        if (!importJson(root.toString())) return false
        root.optJSONObject("settings")?.let { o ->
            for (k in o.keys()) settings[k] = o.optString(k)
        }
        save()
        changed()
        true
    }

    // Threads and guided paths

    fun recordTranslationUse(code: String) {
        if (code.isBlank() || translationsUsed[code] == true) return
        translationsUsed[code] = true
        save()
        changed()
    }

    fun bumpEvent(name: String, by: Int = 1) {
        events[name] = (events[name] ?: 0) + by
        save()
        changed()
    }

    fun eventCount(name: String): Int = events[name] ?: 0

    val activeThread: SavedThread?
        get() = activeThreadId?.let { id -> threads.firstOrNull { it.id == id } }

    fun followLocation(location: TrailLocation): SavedThread {
        val current = activeThread
        if (current != null) {
            val updated = current.copy(
                stops = Trail.add(current.stops, location),
                updatedAt = System.currentTimeMillis()
            )
            replaceThread(updated)
            save()
            changed()
            return updated
        }
        val created = SavedThread(
            id = "t${System.currentTimeMillis()}",
            title = "Thread ${threads.size + 1}",
            stops = listOf(location),
            updatedAt = System.currentTimeMillis()
        )
        threads.add(0, created)
        activeThreadId = created.id
        save()
        changed()
        return created
    }

    fun clearActiveThread() {
        val current = activeThread ?: return
        threads.removeAll { it.id == current.id }
        activeThreadId = null
        save()
        changed()
    }

    fun renameThread(id: String, title: String) {
        val thread = threads.firstOrNull { it.id == id } ?: return
        val clean = title.trim().ifBlank { "Thread" }
        replaceThread(thread.copy(title = clean, updatedAt = System.currentTimeMillis()))
        save()
    }

    fun deleteThread(id: String) {
        if (threads.removeAll { it.id == id }) {
            if (activeThreadId == id) activeThreadId = null
            save()
            changed()
        }
    }

    fun activateThread(id: String) {
        if (threads.none { it.id == id }) return
        activeThreadId = id
        save()
    }

    /** Stops adding to the current thread without deleting it. */
    fun endActiveThread() {
        activeThreadId = null
        save()
    }

    private fun replaceThread(updated: SavedThread) {
        val index = threads.indexOfFirst { it.id == updated.id }
        if (index >= 0) threads[index] = updated else threads.add(0, updated)
    }

    fun pathKey(pathId: String, stop: Int): String = "$pathId:$stop"

    fun isPathStopDone(pathId: String, stop: Int): Boolean =
        pathProgress[pathKey(pathId, stop)] == true

    fun setPathStop(pathId: String, stop: Int, done: Boolean) {
        val key = pathKey(pathId, stop)
        val current = pathProgress[key] == true
        if (current == done) return
        if (done) pathProgress[key] = true else pathProgress.remove(key)
        save()
        changed()
    }

    fun togglePathStop(pathId: String, stop: Int) =
        setPathStop(pathId, stop, !isPathStopDone(pathId, stop))

    fun completedPathStops(path: GuidedPath): Int =
        path.stops.indices.count { isPathStopDone(path.id, it) }

    fun isPathComplete(path: GuidedPath): Boolean =
        path.stops.isNotEmpty() && path.stops.indices.all { isPathStopDone(path.id, it) }

    fun completedPathCount(): Int = GuidedPaths.all.count { isPathComplete(it) }

    // Milestones

    fun earnedMilestoneIds(): Set<String> = milestones.keys.toSet()

    /**
     * Records any newly eligible milestones. The first run backfills existing
     * progress quietly (seen = true) so upgrading users are not buried in
     * celebrations. Returns newly earned marks that should be celebrated.
     */
    fun syncMilestones(snapshot: MilestoneSnapshot): List<Milestone> {
        val eligible = Milestones.eligible(snapshot)
        val now = System.currentTimeMillis()
        if (settings["milestonesBackfilled"] != "1") {
            for (m in eligible) {
                if (milestones[m.id] == null) {
                    milestones[m.id] = now
                    milestoneSeen[m.id] = true
                }
            }
            settings["milestonesBackfilled"] = "1"
            settings["milestonesBackfillCount"] = eligible.size.toString()
            save()
            return emptyList()
        }
        val newly = mutableListOf<Milestone>()
        for (m in eligible) {
            if (milestones[m.id] == null) {
                milestones[m.id] = now
                milestoneSeen[m.id] = false
                newly += m
            }
        }
        if (newly.isNotEmpty()) save()
        return newly
    }

    fun markMilestoneSeen(id: String) {
        if (milestoneSeen[id] == true) return
        milestoneSeen[id] = true
        save()
    }

    fun unseenMilestones(): List<Milestone> =
        Milestones.all.filter { milestones[it.id] != null && milestoneSeen[it.id] != true }

    val backfillCount: Int get() = intSetting("milestonesBackfillCount", 0)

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
        changed()
        return saved
    }

    fun deleteSermon(id: String) {
        if (sermons.removeAll { it.id == id }) {
            save()
            changed()
        }
    }

    fun sermon(id: String): Sermon? = sermons.firstOrNull { it.id == id }

    // Sermon notes (during-service notes)

    private fun readSermonNotes(array: JSONArray?) {
        val byId = sermonNotes.associateBy { it.id }.toMutableMap()
        for (note in SermonNotes.parseArray(array)) byId[note.id] = note
        sermonNotes.clear()
        sermonNotes.addAll(byId.values.sortedByDescending { it.updated })
    }

    /** Saves a sermon note, stamping its edit time. Returns the stored copy. */
    fun saveSermonNote(note: SermonNote): SermonNote {
        val saved = note.copy(updated = System.currentTimeMillis() / 1000.0)
        val next = (sermonNotes.filter { it.id != saved.id } + saved)
            .sortedByDescending { it.updated }
        sermonNotes.clear()
        sermonNotes.addAll(next)
        save()
        changed()
        return saved
    }

    fun deleteSermonNote(id: String) {
        if (sermonNotes.removeAll { it.id == id }) {
            save()
            changed()
        }
    }

    fun sermonNote(id: String): SermonNote? = sermonNotes.firstOrNull { it.id == id }

    // Reading plans

    private fun planDayKey(plan: String, day: Int) = "$plan:$day"

    fun isPlanDayDone(plan: String, day: Int): Boolean = planDays[planDayKey(plan, day)] != null

    fun setPlanDay(plan: String, day: Int, done: Boolean) {
        val key = planDayKey(plan, day)
        if (done) planDays[key] = System.currentTimeMillis() else planDays.remove(key)
        save()
        changed()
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
