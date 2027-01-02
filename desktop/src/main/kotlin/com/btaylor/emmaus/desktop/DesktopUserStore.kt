package com.btaylor.emmaus.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.btaylor.emmaus.data.ActivityDay
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.CatchUp
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.GuidedPath
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.Milestones
import com.btaylor.emmaus.data.NoteSearch
import com.btaylor.emmaus.data.ReadingLocation
import com.btaylor.emmaus.data.SavedThread
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SermonBuilder
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.Threads
import com.btaylor.emmaus.data.Trail
import com.btaylor.emmaus.data.TrailLocation
import com.btaylor.emmaus.data.verseKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * A small local store for the desktop preview: reading activity, history,
 * saved threads, path progress and milestones. Same file shape ideas as the
 * phone and Mac apps, kept simple for the shared desktop app.
 */
class DesktopUserStore(private val file: File = defaultFile()) {
    private val lock = Any()

    /** Set when the saved file existed but could not be parsed. A copy was kept. */
    var readError by mutableStateOf<String?>(null)
        private set

    /** Set when the last write failed. Cleared by the next successful save. */
    var saveError by mutableStateOf<String?>(null)
        private set

    /** Where this store keeps its JSON, shown in Settings → Data. */
    val storageFile: File get() = file

    val history = mutableStateMapOf<String, Long>()
    val activityDays = mutableStateMapOf<String, Long>()
    val translationsUsed = mutableStateMapOf<String, Boolean>()
    /** Completed reading-plan days, keyed "planId:day" like Android's `planDays`. */
    val planDays = mutableStateMapOf<String, Long>()
    val threads = mutableStateListOf<SavedThread>()
    var activeThreadId by mutableStateOf<String?>(null)
    val milestones = mutableStateMapOf<String, Long>()
    val milestoneSeen = mutableStateMapOf<String, Boolean>()
    val pathProgress = mutableStateMapOf<String, Boolean>()
    val settings = mutableStateMapOf<String, String>()
    val celebrationQueue = mutableStateListOf<Milestone>()
    val searchHistory = mutableStateListOf<String>()
    /** Sermons, newest edit first, using Android's `sermons` JSON array shape. */
    val sermons = mutableStateListOf<Sermon>()
    /** During-service sermon notes, newest edit first (`sermonNotes` array). */
    val sermonNotes = mutableStateListOf<SermonNote>()
    /** Verses saved for memory practice, keyed by verse key (see [DesktopMemory]). */
    val memoryVerses = mutableStateMapOf<String, MemoryVerse>()
    /** Days on which at least one memory review was completed ("yyyy-MM-dd" -> millis). */
    val memoryReviewDays = mutableStateMapOf<String, Long>()
    /** Chapter-level reading log (in-app reading and hand-added reading elsewhere). */
    val readingLog = mutableStateListOf<ReadingLogEntry>()

    // Personal study data, using the same JSON object shapes and verse keys
    // ("book-chapter-verse") as Android's `user.json`.
    val notes = mutableStateMapOf<String, String>()
    val noteTimes = mutableStateMapOf<String, Long>()
    val highlights = mutableStateMapOf<String, Int>()
    val bookmarks = mutableStateMapOf<String, Boolean>()
    /** Tags on a verse's note, keyed by verse key; independent of the note body. */
    val noteTags = mutableStateMapOf<String, List<String>>()

    /**
     * Top-level keys written by other apps/versions (for example Android's
     * `events` key) that this build doesn't use yet. Kept verbatim so saving
     * desktop data never drops them from a shared backup.
     */
    private val preservedKeys = linkedMapOf<String, Any>()

    init {
        DesktopPlatform.restrictDirectory(file.absoluteFile.parentFile)
        if (file.exists()) DesktopPlatform.restrictFile(file)
        load()
    }

    companion object {
        const val MAX_SEARCH_HISTORY = 20

        private val KNOWN_KEYS = setOf(
            "notes", "noteTimes", "highlights", "bookmarks", "noteTags",
            "history", "activityDays", "translationsUsed", "planDays",
            "threads", "activeThreadId", "milestones", "milestoneSeen",
            "pathProgress", "settings", "searchHistory", "sermons", "sermonNotes",
            "memoryVerses", "memoryReviewDays", "readingLog"
        )

        fun defaultFile(
            osName: String = DesktopPlatform.currentOsName(),
            env: Map<String, String> = System.getenv(),
            home: File = File(System.getProperty("user.home"))
        ): File = File(DesktopPlatform.appDataDirectory(osName, env, home), "user.json")

        /** One JVM-side monitor per user.json so two store objects in one process
         *  do not race for the same OS file lock. */
        private val jvmLocks = ConcurrentHashMap<String, Any>()
    }

    private data class StagedState(
        val notes: Map<String, String>,
        val noteTimes: Map<String, Long>,
        val highlights: Map<String, Int>,
        val bookmarks: Map<String, Boolean>,
        val noteTags: Map<String, List<String>>,
        val history: Map<String, Long>,
        val activityDays: Map<String, Long>,
        val translationsUsed: Map<String, Boolean>,
        val planDays: Map<String, Long>,
        val threads: List<SavedThread>,
        val activeThreadId: String?,
        val milestones: Map<String, Long>,
        val milestoneSeen: Map<String, Boolean>,
        val pathProgress: Map<String, Boolean>,
        val settings: Map<String, String>,
        val searchHistory: List<String>,
        val sermons: List<Sermon>,
        val sermonNotes: List<SermonNote>,
        val memoryVerses: Map<String, MemoryVerse>,
        val memoryReviewDays: Map<String, Long>,
        val readingLog: List<ReadingLogEntry>,
        val preservedKeys: Map<String, Any>
    ) {
        /** True when this snapshot holds anything worth keeping as a safety copy. */
        fun hasUserData(): Boolean =
            notes.isNotEmpty() || noteTimes.isNotEmpty() || highlights.isNotEmpty() ||
                bookmarks.isNotEmpty() || noteTags.isNotEmpty() || history.isNotEmpty() ||
                activityDays.isNotEmpty() || translationsUsed.isNotEmpty() ||
                planDays.isNotEmpty() || threads.isNotEmpty() || activeThreadId != null ||
                milestones.isNotEmpty() || milestoneSeen.isNotEmpty() ||
                pathProgress.isNotEmpty() || settings.isNotEmpty() ||
                searchHistory.isNotEmpty() || sermons.isNotEmpty() ||
                sermonNotes.isNotEmpty() ||
                memoryVerses.isNotEmpty() || memoryReviewDays.isNotEmpty() ||
                readingLog.isNotEmpty() ||
                preservedKeys.isNotEmpty()
    }

    private fun load() {
        if (!file.exists()) return
        val root = try {
            JSONObject(file.readText())
        } catch (_: Exception) {
            readError = unreadableMessage(keepUnreadableCopy())
            return
        }
        applyState(parseState(root, unknownKeys(root)))
    }

    /** Top-level keys written by other apps/versions that this build does not know. */
    private fun unknownKeys(root: JSONObject): Map<String, Any> {
        val out = linkedMapOf<String, Any>()
        for (key in root.keys()) {
            if (key !in KNOWN_KEYS) root.opt(key)?.let { out[key] = it }
        }
        return out
    }

    private fun parseState(root: JSONObject, preserved: Map<String, Any>): StagedState {
        val parsedNotes = linkedMapOf<String, String>()
        root.optJSONObject("notes")?.let { o ->
            o.keys().forEach { k -> parsedNotes[k] = o.optString(k) }
        }
        val parsedNoteTimes = linkedMapOf<String, Long>()
        root.optJSONObject("noteTimes")?.let { o ->
            o.keys().forEach { k -> parsedNoteTimes[k] = o.optLong(k) }
        }
        val parsedHighlights = linkedMapOf<String, Int>()
        root.optJSONObject("highlights")?.let { o ->
            o.keys().forEach { k ->
                val index = o.optInt(k, -1)
                if (index in 0 until DesktopHighlights.COUNT) parsedHighlights[k] = index
            }
        }
        val parsedBookmarks = linkedMapOf<String, Boolean>()
        root.optJSONObject("bookmarks")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) parsedBookmarks[k] = true }
        }
        val parsedHistory = linkedMapOf<String, Long>()
        root.optJSONObject("history")?.let { o ->
            o.keys().forEach { k -> parsedHistory[k] = o.optLong(k) }
        }
        val parsedActivityDays = linkedMapOf<String, Long>()
        root.optJSONObject("activityDays")?.let { o ->
            o.keys().forEach { k -> parsedActivityDays[k] = o.optLong(k) }
        }
        val parsedTranslationsUsed = linkedMapOf<String, Boolean>()
        root.optJSONObject("translationsUsed")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) parsedTranslationsUsed[k] = true }
        }
        val parsedPlanDays = linkedMapOf<String, Long>()
        root.optJSONObject("planDays")?.let { o ->
            o.keys().forEach { k -> parsedPlanDays[k] = o.optLong(k) }
        }
        val parsedThreads = Threads.fromJsonArray(root.optJSONArray("threads"))
        val parsedActiveThreadId = root.optString("activeThreadId").takeIf { it.isNotBlank() }
            ?.takeIf { id -> parsedThreads.any { it.id == id } }
        val parsedMilestones = linkedMapOf<String, Long>()
        root.optJSONObject("milestones")?.let { o ->
            o.keys().forEach { k -> parsedMilestones[k] = o.optLong(k) }
        }
        val parsedMilestoneSeen = linkedMapOf<String, Boolean>()
        root.optJSONObject("milestoneSeen")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) parsedMilestoneSeen[k] = true }
        }
        val parsedPathProgress = linkedMapOf<String, Boolean>()
        root.optJSONObject("pathProgress")?.let { o ->
            o.keys().forEach { k -> if (o.optBoolean(k)) parsedPathProgress[k] = true }
        }
        val parsedSettings = linkedMapOf<String, String>()
        root.optJSONObject("settings")?.let { o ->
            o.keys().forEach { k -> parsedSettings[k] = o.optString(k) }
        }
        val parsedSearchHistory = mutableListOf<String>()
        root.optJSONArray("searchHistory")?.let { array ->
            for (i in 0 until array.length()) {
                array.optString(i).trim()
                    .takeIf { it.isNotEmpty() && it !in parsedSearchHistory }
                    ?.let { parsedSearchHistory += it }
            }
        }
        return StagedState(
            notes = parsedNotes,
            noteTimes = parsedNoteTimes,
            highlights = parsedHighlights,
            bookmarks = parsedBookmarks,
            noteTags = parseNoteTags(root.optJSONObject("noteTags")),
            history = parsedHistory,
            activityDays = parsedActivityDays,
            translationsUsed = parsedTranslationsUsed,
            planDays = parsedPlanDays,
            threads = parsedThreads,
            activeThreadId = parsedActiveThreadId,
            milestones = parsedMilestones,
            milestoneSeen = parsedMilestoneSeen,
            pathProgress = parsedPathProgress,
            settings = parsedSettings,
            searchHistory = parsedSearchHistory,
            sermons = parseSermons(root.optJSONArray("sermons")),
            sermonNotes = SermonNotes.parseArray(root.optJSONArray("sermonNotes")),
            memoryVerses = DesktopMemory.parseVerses(root.optJSONObject("memoryVerses")),
            memoryReviewDays = DesktopMemory.parseReviewDays(root.optJSONObject("memoryReviewDays")),
            readingLog = DesktopReadingLog.parse(root.optJSONArray("readingLog")),
            preservedKeys = preserved
        )
    }

    /** Reads Android/macOS `sermons` entries, skipping malformed items safely. */
    private fun parseSermons(array: JSONArray?): List<Sermon> {
        if (array == null) return emptyList()
        val byId = linkedMapOf<String, Sermon>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = runCatching { SermonBuilder.fromJson(obj) }.getOrNull() ?: continue
            val sermon = if (!parsed.updated.isFinite() || parsed.updated < 0.0) {
                parsed.copy(updated = 0.0)
            } else {
                parsed
            }
            byId[sermon.id] = sermon
        }
        return byId.values.sortedByDescending { it.updated }
    }

    private fun parseNoteTags(objects: JSONObject?): Map<String, List<String>> {
        if (objects == null) return emptyMap()
        val out = linkedMapOf<String, List<String>>()
        objects.keys().forEach { key ->
            val array = objects.optJSONArray(key) ?: return@forEach
            val tags = (0 until array.length())
                .mapNotNull { index -> array.optString(index).trim().lowercase().takeIf { it.isNotEmpty() } }
                .distinct()
                .sorted()
            if (tags.isNotEmpty()) out[key] = tags
        }
        return out
    }

    private fun currentState(): StagedState = StagedState(
        notes = notes.toMap(),
        noteTimes = noteTimes.toMap(),
        highlights = highlights.toMap(),
        bookmarks = bookmarks.toMap(),
        noteTags = noteTags.toMap(),
        history = history.toMap(),
        activityDays = activityDays.toMap(),
        translationsUsed = translationsUsed.toMap(),
        planDays = planDays.toMap(),
        threads = threads.toList(),
        activeThreadId = activeThreadId,
        milestones = milestones.toMap(),
        milestoneSeen = milestoneSeen.toMap(),
        pathProgress = pathProgress.toMap(),
        settings = settings.toMap(),
        searchHistory = searchHistory.toList(),
        sermons = sermons.toList(),
        sermonNotes = sermonNotes.toList(),
        memoryVerses = memoryVerses.toMap(),
        memoryReviewDays = memoryReviewDays.toMap(),
        readingLog = readingLog.toList(),
        preservedKeys = preservedKeys.toMap()
    )

    private fun applyState(state: StagedState) {
        preservedKeys.clear()
        preservedKeys.putAll(state.preservedKeys)
        notes.clear(); notes.putAll(state.notes)
        noteTimes.clear(); noteTimes.putAll(state.noteTimes)
        highlights.clear(); highlights.putAll(state.highlights)
        bookmarks.clear(); bookmarks.putAll(state.bookmarks)
        noteTags.clear(); noteTags.putAll(state.noteTags)
        history.clear(); history.putAll(state.history)
        activityDays.clear(); activityDays.putAll(state.activityDays)
        translationsUsed.clear(); translationsUsed.putAll(state.translationsUsed)
        planDays.clear(); planDays.putAll(state.planDays)
        threads.clear(); threads.addAll(state.threads)
        activeThreadId = state.activeThreadId
        milestones.clear(); milestones.putAll(state.milestones)
        milestoneSeen.clear(); milestoneSeen.putAll(state.milestoneSeen)
        pathProgress.clear(); pathProgress.putAll(state.pathProgress)
        settings.clear(); settings.putAll(state.settings)
        searchHistory.clear(); searchHistory.addAll(state.searchHistory)
        sermons.clear(); sermons.addAll(state.sermons)
        sermonNotes.clear(); sermonNotes.addAll(state.sermonNotes)
        memoryVerses.clear(); memoryVerses.putAll(state.memoryVerses)
        memoryReviewDays.clear(); memoryReviewDays.putAll(state.memoryReviewDays)
        readingLog.clear(); readingLog.addAll(state.readingLog)
        celebrationQueue.clear()
    }

    private fun buildRoot(state: StagedState, filterSecrets: Boolean): JSONObject {
        val root = JSONObject()
        state.preservedKeys.forEach { (key, value) -> root.put(key, value) }
        root.put("notes", JSONObject(state.notes as Map<*, *>))
        root.put("noteTimes", JSONObject(state.noteTimes as Map<*, *>))
        root.put("highlights", JSONObject(state.highlights as Map<*, *>))
        root.put("bookmarks", JSONObject(state.bookmarks as Map<*, *>))
        val tagsJson = JSONObject()
        for ((key, tags) in state.noteTags) tagsJson.put(key, JSONArray(tags))
        root.put("noteTags", tagsJson)
        root.put("history", JSONObject(state.history as Map<*, *>))
        root.put("activityDays", JSONObject(state.activityDays as Map<*, *>))
        root.put("translationsUsed", JSONObject(state.translationsUsed as Map<*, *>))
        root.put("planDays", JSONObject(state.planDays as Map<*, *>))
        root.put("threads", Threads.toJsonArray(state.threads))
        state.activeThreadId?.let { root.put("activeThreadId", it) }
        root.put("milestones", JSONObject(state.milestones as Map<*, *>))
        root.put("milestoneSeen", JSONObject(state.milestoneSeen as Map<*, *>))
        root.put("pathProgress", JSONObject(state.pathProgress as Map<*, *>))
        val outSettings = if (filterSecrets) {
            DesktopBackup.exportableSettings(state.settings)
        } else {
            state.settings
        }
        root.put("settings", JSONObject(outSettings as Map<*, *>))
        root.put("searchHistory", JSONArray().apply { state.searchHistory.forEach { put(it) } })
        root.put("sermons", JSONArray(state.sermons.map { SermonBuilder.toJson(it) }))
        root.put("sermonNotes", SermonNotes.toJsonArray(state.sermonNotes))
        root.put(DesktopMemory.KEY_VERSES, DesktopMemory.toJsonObject(state.memoryVerses.values))
        root.put(DesktopMemory.KEY_REVIEW_DAYS, DesktopMemory.toReviewDaysJson(state.memoryReviewDays))
        root.put("readingLog", DesktopReadingLog.toJsonArray(state.readingLog))
        return root
    }

    /**
     * Copies an unparseable file aside before the next save replaces it. Returns the
     * copy's name, or null if even the copy failed.
     */
    private fun keepUnreadableCopy(): String? {
        val copy = File(file.absoluteFile.parentFile, "${file.name}.unreadable-${System.currentTimeMillis()}")
        return try {
            file.copyTo(copy)
            DesktopPlatform.restrictFile(copy)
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
     * Writes the full snapshot atomically. Returns false and sets [saveError] if the
     * write fails. In-memory state is kept either way, so the next successful save
     * writes everything.
     */
    private fun save(): Boolean = synchronized(lock) {
        try {
            writeAtomically(buildRoot(currentState(), filterSecrets = false).toString())
            saveError = null
            true
        } catch (_: Exception) {
            // Saving personal data is best effort; keep the app usable.
            saveError = "Couldn't save your notes and settings. Check available storage, then retry."
            false
        }
    }

    /**
     * Write + replace, so a crash mid-save cannot truncate the only copy. Each
     * save uses a unique temp name and, when another Emmaus window is saving
     * the same file, waits on a best-effort advisory lock before replacing it.
     */
    private fun writeAtomically(text: String) {
        val destination = file.absoluteFile
        val directory = destination.parentFile
        if (directory != null) {
            val existed = directory.isDirectory
            directory.mkdirs()
            if (!existed) DesktopPlatform.restrictDirectory(directory)
        }
        val jvmLock = synchronized(jvmLocks) {
            jvmLocks.computeIfAbsent(destination.path) { Any() }
        }
        synchronized(jvmLock) {
            val lockFile = File(directory, ".${destination.name}.lock")
            val channel = try {
                FileChannel.open(
                    lockFile.toPath(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE
                )
            } catch (_: Exception) {
                null
            }
            DesktopPlatform.restrictFile(lockFile)
            val lock = try {
                channel?.lock()
            } catch (_: Exception) {
                null
            }
            try {
                val temp = File(
                    directory,
                    "${destination.name}.tmp-${ProcessHandle.current().pid()}-${System.nanoTime()}"
                )
                try {
                    if (!temp.exists()) temp.createNewFile()
                    DesktopPlatform.restrictFile(temp)
                    temp.writeText(text)
                    DesktopPlatform.restrictFile(temp)
                    try {
                        Files.move(
                            temp.toPath(),
                            destination.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                    DesktopPlatform.restrictFile(destination)
                } finally {
                    if (temp.exists()) temp.delete()
                }
            } finally {
                try {
                    lock?.release()
                } catch (_: Exception) {
                    // Best effort; closing the channel releases the lock too.
                }
                try {
                    channel?.close()
                } catch (_: Exception) {
                    // Best effort.
                }
            }
        }
    }

    fun retrySave(): Boolean = save()

    /** Pretty-printed JSON backup of every desktop value, without secret-shaped settings. */
    fun exportJson(): String = synchronized(lock) {
        buildRoot(currentState(), filterSecrets = true).toString(2)
    }

    /**
     * Replaces this store's data with a validated backup. The current file is
     * copied aside first and the new snapshot is written atomically; a broken
     * backup or a failed write leaves existing data untouched.
     */
    fun importJson(text: String): BackupImportResult = synchronized(lock) {
        val root = when (val parsed = DesktopBackup.parse(text)) {
            is BackupParse.Invalid -> return BackupImportResult(false, parsed.message)
            is BackupParse.Valid -> parsed.root
        }
        val mergedUnknown = linkedMapOf<String, Any>()
        unknownKeys(root).forEach { (key, value) -> mergedUnknown[key] = value }
        preservedKeys.forEach { (key, value) -> if (key !in mergedUnknown) mergedUnknown[key] = value }
        val staged = parseState(root, mergedUnknown)
        val existingState = currentState()
        val safety: File? = if (file.exists() || existingState.hasUserData()) {
            val destination = DesktopBackup.safetyBackup(file)
            try {
                // Serialise memory, not the on-disk file: if an earlier save failed,
                // the in-memory edits are the current data the user expects to keep.
                val safetyText = buildRoot(existingState, filterSecrets = false).toString(2)
                if (!destination.createNewFile()) {
                    throw java.nio.file.FileAlreadyExistsException(destination.path)
                }
                DesktopPlatform.restrictFile(destination)
                Files.write(
                    destination.toPath(),
                    safetyText.toByteArray(Charsets.UTF_8),
                    StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING
                )
                DesktopPlatform.restrictFile(destination)
                destination
            } catch (error: Exception) {
                val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                return BackupImportResult(
                    false,
                    "Could not keep a safety copy of your current data, so nothing was changed: $reason"
                )
            }
        } else {
            null
        }
        try {
            writeAtomically(buildRoot(staged, filterSecrets = false).toString())
            applyState(staged)
            readError = null
            saveError = null
            val message = if (safety != null) {
                "Backup imported. Your previous data was saved as ${safety.name}."
            } else {
                "Backup imported."
            }
            BackupImportResult(true, message, safety)
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            BackupImportResult(
                false,
                "Could not write the imported backup; your current data was not changed: $reason"
            )
        }
    }

    /**
     * Replaces all personal data with a merged Emmaus Sync document mapped to
     * user.json. No safety copy is kept here: Sync keeps its own snapshot
     * history, so every merge stays reachable.
     */
    fun applySyncJson(text: String): Boolean = synchronized(lock) {
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return false
        }
        return try {
            val mergedUnknown = linkedMapOf<String, Any>()
            unknownKeys(root).forEach { (key, value) -> mergedUnknown[key] = value }
            preservedKeys.forEach { (key, value) -> if (key !in mergedUnknown) mergedUnknown[key] = value }
            val staged = parseState(root, mergedUnknown)
            writeAtomically(buildRoot(staged, filterSecrets = false).toString())
            applyState(staged)
            readError = null
            saveError = null
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dismissReadError() {
        readError = null
    }

    fun setting(key: String, fallback: String = ""): String = settings[key] ?: fallback

    fun setSetting(key: String, value: String) {
        settings[key] = value
        save()
    }

    /** Writes several settings in one save, for changes that are applied together. */
    fun setSettings(values: Map<String, String>) {
        if (values.isEmpty()) return
        values.forEach { (key, value) -> settings[key] = value }
        save()
    }

    /** Removes one setting and saves. Missing keys are left untouched. */
    fun removeSetting(key: String) {
        if (settings.remove(key) != null) save()
    }

    /** Removes several settings in one save. Missing keys are left untouched. */
    fun removeSettings(keys: Collection<String>) {
        var changed = false
        for (key in keys) {
            if (settings.remove(key) != null) changed = true
        }
        if (changed) save()
    }

    // Search history (most recent first, matching macOS `recentSearches`)

    fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        searchHistory.remove(clean)
        searchHistory.add(0, clean)
        while (searchHistory.size > MAX_SEARCH_HISTORY) {
            searchHistory.removeAt(searchHistory.lastIndex)
        }
        save()
    }

    fun recentSearches(limit: Int = 8): List<String> = searchHistory.take(limit.coerceAtLeast(0))

    fun clearSearchHistory() {
        if (searchHistory.isEmpty()) return
        searchHistory.clear()
        save()
    }

    // Notes, highlights and bookmarks

    fun parseKey(key: String): Triple<Int, Int, Int>? {
        val parts = key.split("-")
        if (parts.size != 3) return null
        val book = parts[0].toIntOrNull() ?: return null
        val chapter = parts[1].toIntOrNull() ?: return null
        val verse = parts[2].toIntOrNull() ?: return null
        return Triple(book, chapter, verse)
    }

    fun note(book: Int, chapter: Int, verse: Int): String? =
        notes[verseKey(book, chapter, verse)]

    private fun setNoteBody(key: String, body: String) {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            notes.remove(key)
            noteTimes.remove(key)
        } else {
            notes[key] = trimmed
            noteTimes[key] = System.currentTimeMillis()
        }
    }

    /** Saves a note body; a blank body removes the note but keeps its tags, as on Android. */
    fun saveNote(book: Int, chapter: Int, verse: Int, body: String) {
        setNoteBody(verseKey(book, chapter, verse), body)
        save()
        refreshMilestonesIfPossible()
    }

    /** Saves the note body and its tags together with a single write. */
    fun saveNoteWithTags(
        book: Int,
        chapter: Int,
        verse: Int,
        body: String,
        rawTags: Collection<String>
    ) {
        val key = verseKey(book, chapter, verse)
        setNoteBody(key, body)
        applyTags(key, rawTags)
        save()
        refreshMilestonesIfPossible()
    }

    fun deleteNote(book: Int, chapter: Int, verse: Int) = saveNote(book, chapter, verse, "")

    fun restoreNote(note: BookNote): Boolean {
        val key = verseKey(note.book, note.chapter, note.verse)
        if (key in notes || note.body.isBlank()) return false
        notes[key] = note.body
        noteTimes[key] = note.updated
        save()
        return true
    }

    fun highlight(book: Int, chapter: Int, verse: Int): Int? =
        highlights[verseKey(book, chapter, verse)]

    fun setHighlight(book: Int, chapter: Int, verse: Int, color: Int?) {
        if (color != null && color !in 0 until DesktopHighlights.COUNT) return
        val key = verseKey(book, chapter, verse)
        if (color == null) highlights.remove(key) else highlights[key] = color
        save()
        refreshMilestonesIfPossible()
    }

    fun setHighlightRange(book: Int, chapter: Int, first: Int, last: Int, color: Int?) {
        if (first < 1 || last < first || (color != null && color !in 0 until DesktopHighlights.COUNT)) return
        for (verse in first..last) {
            val key = verseKey(book, chapter, verse)
            if (color == null) highlights.remove(key) else highlights[key] = color
        }
        save()
        refreshMilestonesIfPossible()
    }

    fun isBookmarked(book: Int, chapter: Int, verse: Int): Boolean =
        bookmarks[verseKey(book, chapter, verse)] == true

    fun setBookmark(book: Int, chapter: Int, verse: Int, marked: Boolean) {
        val key = verseKey(book, chapter, verse)
        if (marked) bookmarks[key] = true else bookmarks.remove(key)
        save()
        refreshMilestonesIfPossible()
    }

    /** Returns the new bookmarked state. */
    fun toggleBookmark(book: Int, chapter: Int, verse: Int): Boolean {
        val next = !isBookmarked(book, chapter, verse)
        setBookmark(book, chapter, verse, next)
        return next
    }

    fun tags(book: Int, chapter: Int, verse: Int): List<String> =
        noteTags[verseKey(book, chapter, verse)] ?: emptyList()

    val allTags: List<String>
        get() = noteTags.values.flatten().toSet().sorted()

    private fun cleanTag(raw: String): String = raw.trim().lowercase()

    private fun cleanTags(rawTags: Collection<String>): List<String> =
        rawTags.map(::cleanTag).filter { it.isNotEmpty() }.distinct().sorted()

    private fun applyTags(key: String, rawTags: Collection<String>): Boolean {
        val clean = cleanTags(rawTags)
        return if (clean.isEmpty()) {
            noteTags.remove(key) != null
        } else if (noteTags[key] != clean) {
            noteTags[key] = clean
            true
        } else {
            false
        }
    }

    /** Replaces a verse's tags. Blank and duplicate tags are dropped; tags are stored sorted. */
    fun setTags(book: Int, chapter: Int, verse: Int, rawTags: Collection<String>) {
        val key = verseKey(book, chapter, verse)
        if (applyTags(key, rawTags)) save()
    }

    /** Adds a trimmed, lower-case tag. Ignores blanks and duplicates. */
    fun addTag(book: Int, chapter: Int, verse: Int, raw: String): Boolean {
        val tag = cleanTag(raw)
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
        if (tag !in current) return
        val next = current - tag
        if (next.isEmpty()) noteTags.remove(key) else noteTags[key] = next
        save()
    }

    /** All notes, most recently edited first. */
    fun notesInBookAll(): List<BookNote> {
        val out = mutableListOf<BookNote>()
        for ((key, body) in notes) {
            val (book, chapter, verse) = parseKey(key) ?: continue
            out += BookNote(book, chapter, verse, body, noteTimes[key] ?: 0L)
        }
        return out.sortedByDescending { it.updated }
    }

    fun notesInBook(book: Int): List<BookNote> = notesInBookAll().filter { it.book == book }

    /** Notes whose text contains [query], most recently edited first (shared NoteSearch). */
    fun notesMatching(query: String, limit: Int = 12): List<BookNote> =
        NoteSearch.matching(notesInBookAll(), query, limit)

    private fun mentionsPassage(note: BookNote, label: String, book: Int, chapter: Int, verse: Int): Boolean =
        !(note.book == book && note.chapter == chapter && note.verse == verse) &&
            note.body.contains(label, ignoreCase = true)

    /** How many other notes mention this passage by reference, without a cap. */
    fun mentionCount(label: String, book: Int, chapter: Int, verse: Int): Int {
        if (label.length <= 3) return 0
        return notesInBookAll().count { mentionsPassage(it, label, book, chapter, verse) }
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
            .filter { mentionsPassage(it, label, book, chapter, verse) }
            .take(limit.coerceAtLeast(0))
    }

    fun noteKeys(): List<String> = notes.keys.sorted()
    fun highlightKeys(): List<String> = highlights.keys.sorted()
    fun bookmarkKeys(): List<String> = bookmarks.keys.sorted()

    fun chapterHasMarks(book: Int, chapter: Int): Boolean {
        val prefix = "$book-$chapter-"
        return notes.keys.any { it.startsWith(prefix) } ||
            highlights.keys.any { it.startsWith(prefix) } ||
            bookmarks.keys.any { it.startsWith(prefix) }
    }

    // Reading activity & history

    fun recordRead(book: Int, chapter: Int) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        history["$book-$chapter"] = now
        activityDays[today.toString()] = now
        // Chapter-level log going forward: the older `history` map only keeps the
        // last-opened time per chapter, so day-by-day entries start from here.
        if (book in 1..66 && chapter >= 1 && !hasReadingLogEntry(today, book, chapter)) {
            readingLog.add(ReadingLogEntry(today, book, chapter, ReadingLogEntry.SOURCE_READER, now))
        }
        save()
        refreshMilestonesIfPossible()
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
        refreshMilestonesIfPossible()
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
                val remainingOnDate = DesktopReadingLog.merge(
                    readingLog.toList(),
                    history.toMap(),
                    java.time.ZoneId.systemDefault()
                ).any { it.date == date }
                if (!remainingOnDate) activityDays.remove(dayKey)
            }
        }
        save()
        refreshMilestonesIfPossible()
        return true
    }

    /** Day-by-day entries: stored log merged with the older timestamped history. */
    fun readingLogEntries(): List<ReadingLogEntry> =
        DesktopReadingLog.merge(readingLog.toList(), history.toMap(), java.time.ZoneId.systemDefault())

    fun readingProgress(books: List<Book> = cachedBooks): BibleProgress =
        DesktopReadingLog.buildProgress(books, historyPairs(), readingLog.toList())

    fun readingStats(
        books: List<Book> = cachedBooks,
        today: LocalDate = LocalDate.now(),
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): ReadingStats = DesktopReadingLog.stats(
        books = books,
        history = history.toMap(),
        entries = readingLog.toList(),
        activityDays = activityDays.keys.toList(),
        today = today,
        zone = zone
    )

    // Memory practice

    fun memoryVerseKey(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): String =
        DesktopMemory.verseKey(book, chapter, verse, endVerse)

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
        if (endVerse != null && endVerse - verse + 1 > DesktopMemory.MAX_RANGE_VERSES) return false
        val code = translation.trim()
        if (code.isEmpty()) return false
        val key = DesktopMemory.verseKey(book, chapter, verse, endVerse)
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

    fun recordTranslationUse(code: String) {
        if (code.isBlank() || translationsUsed[code] == true) return
        translationsUsed[code] = true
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
    val readingDaysTotal: Int get() = activityDays.size

    val readingDaysThisYear: Int
        get() {
            val prefix = "${LocalDate.now().year}-"
            return activityDays.keys.count { it.startsWith(prefix) }
        }

    val lastReading: ReadingLocation?
        get() {
            val entry = history.maxByOrNull { it.value } ?: return null
            val parts = entry.key.split("-")
            val book = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val chapter = parts.getOrNull(1)?.toIntOrNull() ?: return null
            return ReadingLocation(book, chapter)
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

    fun recentActivityDays(count: Int = 14): List<ActivityDay> {
        val today = LocalDate.now()
        return (count - 1 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            ActivityDay(day, activityDays[day.toString()] != null)
        }
    }

    fun readChapters(book: Int): Set<Int> {
        val out = mutableSetOf<Int>()
        for (key in history.keys) {
            val parts = key.split("-")
            if (parts.size == 2 && parts[0].toIntOrNull() == book) {
                parts[1].toIntOrNull()?.let { out += it }
            }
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

    private fun historyPairs(): List<Pair<Int, Int>> =
        history.keys.mapNotNull { key ->
            val parts = key.split("-")
            val book = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val chapter = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            book to chapter
        }

    /** Most recently read chapters first, for Home's Jump Back In row. */
    fun recentReadings(limit: Int = 6): List<ReadingLocation> {
        if (limit <= 0) return emptyList()
        return history.entries
            .sortedByDescending { it.value }
            .mapNotNull { entry ->
                val parts = entry.key.split("-")
                val book = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                val chapter = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                if (book !in 1..66 || chapter < 1) return@mapNotNull null
                ReadingLocation(book, chapter)
            }
            .take(limit)
    }

    // Threads

    val activeThread: SavedThread?
        get() = activeThreadId?.let { id -> threads.firstOrNull { it.id == id } }

    fun followLocation(location: TrailLocation): SavedThread {
        val current = activeThread
        if (current != null) {
            val updated = current.copy(
                stops = Trail.add(current.stops, location),
                updatedAt = System.currentTimeMillis()
            )
            val index = threads.indexOfFirst { it.id == updated.id }
            if (index >= 0) threads[index] = updated
            save()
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
        return created
    }

    fun endActiveThread() {
        activeThreadId = null
        save()
    }

    fun clearActiveThread() {
        val current = activeThread ?: return
        threads.removeAll { it.id == current.id }
        activeThreadId = null
        save()
    }

    fun activateThread(id: String) {
        if (threads.none { it.id == id }) return
        activeThreadId = id
        save()
    }

    fun renameThread(id: String, title: String) {
        val thread = threads.firstOrNull { it.id == id } ?: return
        val clean = title.trim().ifBlank { "Thread" }
        val index = threads.indexOfFirst { it.id == id }
        threads[index] = thread.copy(title = clean, updatedAt = System.currentTimeMillis())
        save()
    }

    fun deleteThread(id: String) {
        if (threads.removeAll { it.id == id }) {
            if (activeThreadId == id) activeThreadId = null
            save()
        }
    }

    // Guided paths

    fun pathKey(pathId: String, stop: Int): String = "$pathId:$stop"
    fun isPathStopDone(pathId: String, stop: Int): Boolean = pathProgress[pathKey(pathId, stop)] == true

    fun setPathStop(pathId: String, stop: Int, done: Boolean) {
        val key = pathKey(pathId, stop)
        if ((pathProgress[key] == true) == done) return
        if (done) pathProgress[key] = true else pathProgress.remove(key)
        save()
        refreshMilestonesIfPossible()
    }

    fun togglePathStop(pathId: String, stop: Int) =
        setPathStop(pathId, stop, !isPathStopDone(pathId, stop))

    fun completedPathStops(path: GuidedPath): Int =
        path.stops.indices.count { isPathStopDone(path.id, it) }

    fun isPathComplete(path: GuidedPath): Boolean =
        path.stops.isNotEmpty() && path.stops.indices.all { isPathStopDone(path.id, it) }

    fun completedPathCount(): Int = GuidedPaths.all.count { isPathComplete(it) }

    // Reading plans, matching Android's `planDays` keys ("planId:day")

    fun planDayKey(planId: String, day: Int): String = "$planId:$day"

    fun isPlanDayDone(planId: String, day: Int): Boolean =
        planDays[planDayKey(planId, day)] != null

    fun setPlanDay(planId: String, day: Int, done: Boolean) {
        val key = planDayKey(planId, day)
        if (done) {
            if (planDays[key] == null) planDays[key] = System.currentTimeMillis()
            else return
        } else {
            if (planDays.remove(key) == null) return
        }
        save()
        refreshMilestonesIfPossible()
    }

    fun togglePlanDay(planId: String, day: Int) =
        setPlanDay(planId, day, !isPlanDayDone(planId, day))

    fun completedPlanDays(planId: String): Int =
        planDays.keys.count { it.startsWith("$planId:") }

    /** Clears every completed day for one plan, e.g. when it is restarted or edited. */
    fun clearPlanDays(planId: String) {
        val keys = planDays.keys.filter { it.startsWith("$planId:") }
        if (keys.isEmpty()) return
        keys.forEach { planDays.remove(it) }
        save()
        refreshMilestonesIfPossible()
    }

    // Sermons, using Android's `sermons` JSON array shape and `updated` seconds

    /** Saves a sermon, stamping its edit time. Returns the stored copy. */
    fun saveSermon(sermon: Sermon): Sermon {
        val saved = sermon.copy(updated = System.currentTimeMillis() / 1000.0)
        val next = (sermons.filter { it.id != saved.id } + saved)
            .sortedByDescending { it.updated }
        sermons.clear()
        sermons.addAll(next)
        save()
        refreshMilestonesIfPossible()
        return saved
    }

    fun deleteSermon(id: String) {
        if (sermons.removeAll { it.id == id }) {
            save()
            refreshMilestonesIfPossible()
        }
    }

    fun sermon(id: String): Sermon? = sermons.firstOrNull { it.id == id }

    /** Saves a separate copy of [id] with fresh ids and returns it, or null if missing. */
    fun duplicateSermon(id: String): Sermon? {
        val original = sermon(id) ?: return null
        return saveSermon(DesktopSermons.duplicate(original))
    }

    // Sermon notes (during-service notes), same `sermonNotes` array shape as Android

    /** Saves a sermon note, stamping its edit time. Returns the stored copy. */
    fun saveSermonNote(note: SermonNote): SermonNote {
        val saved = note.copy(updated = System.currentTimeMillis() / 1000.0)
        val next = (sermonNotes.filter { it.id != saved.id } + saved)
            .sortedByDescending { it.updated }
        sermonNotes.clear()
        sermonNotes.addAll(next)
        save()
        return saved
    }

    fun deleteSermonNote(id: String) {
        if (sermonNotes.removeAll { it.id == id }) save()
    }

    fun sermonNote(id: String): SermonNote? = sermonNotes.firstOrNull { it.id == id }

    // Milestones

    private var cachedBooks: List<Book> = emptyList()
    private var cachedPacksInstalled: Int = 0

    fun updateBooks(books: List<Book>) {
        cachedBooks = books
    }

    /** Count of installed translation packs, refreshed when packs change. */
    fun updateInstalledPacks(count: Int) {
        cachedPacksInstalled = count.coerceAtLeast(0)
    }

    private fun refreshMilestonesIfPossible() {
        if (cachedBooks.isNotEmpty()) refreshMilestones(cachedBooks)
    }

    fun snapshot(books: List<Book> = cachedBooks) = Milestones.buildSnapshot(
        activityDays = activityDays.keys,
        currentStreak = streak,
        history = historyPairs(),
        books = books,
        translationsUsed = translationsUsed.size,
        packsInstalled = cachedPacksInstalled,
        notes = notes.size,
        highlights = highlights.size,
        bookmarks = bookmarks.size,
        wordStudies = 0,
        parsingSearches = 0,
        threads = threads.count { it.stops.isNotEmpty() },
        sermons = sermons.size,
        plansStarted = planDays.keys.map { it.substringBefore(":") }.filter { it.isNotEmpty() }.distinct().size,
        pathsCompleted = completedPathCount()
    )

    fun refreshMilestones(books: List<Book>) {
        cachedBooks = books
        val snapshot = snapshot(books)
        val eligible = Milestones.eligible(snapshot)
        val now = System.currentTimeMillis()
        if (setting("milestonesBackfilled") != "1") {
            for (m in eligible) {
                if (milestones[m.id] == null) {
                    milestones[m.id] = now
                    milestoneSeen[m.id] = true
                }
            }
            settings["milestonesBackfilled"] = "1"
            settings["milestonesBackfillCount"] = eligible.size.toString()
            save()
            return
        }
        val newly = mutableListOf<Milestone>()
        for (m in eligible) {
            if (milestones[m.id] == null) {
                milestones[m.id] = now
                milestoneSeen[m.id] = false
                newly += m
            }
        }
        val pending = (newly + Milestones.all.filter {
            milestones[it.id] != null && milestoneSeen[it.id] != true
        }).distinctBy { it.id }
        val existing = celebrationQueue.map { it.id }.toSet()
        pending.filter { it.id !in existing }.forEach { celebrationQueue.add(it) }
        if (newly.isNotEmpty()) save()
    }

    fun dismissCelebration() {
        val first = celebrationQueue.firstOrNull() ?: return
        milestoneSeen[first.id] = true
        celebrationQueue.removeAt(0)
        save()
    }

    fun earnedMilestoneIds(): Set<String> = milestones.keys.toSet()
    fun progress(books: List<Book> = cachedBooks) =
        Milestones.progress(snapshot(books), earnedMilestoneIds())
    val backfillCount: Int get() = setting("milestonesBackfillCount", "0").toIntOrNull() ?: 0
}
