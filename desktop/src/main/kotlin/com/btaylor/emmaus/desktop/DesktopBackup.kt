package com.btaylor.emmaus.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** What a parsed backup contains, shown before replacing the user's data. */
data class BackupSummary(
    val notes: Int,
    val highlights: Int,
    val bookmarks: Int,
    val planDays: Int,
    val sermons: Int,
    val threads: Int,
    val settings: Int,
    val history: Int,
    val memoryVerses: Int = 0,
    val readingLog: Int = 0,
    val sermonNotes: Int = 0
) {
    fun line(): String = listOf(
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_notes, notes),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_highlights, highlights),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_bookmarks, bookmarks),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_plan_days, planDays),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_sermons, sermons),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_threads, threads),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_history, history),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_memory, memoryVerses),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_reading_log, readingLog),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_settings, settings),
        DesktopStrings.plural(DesktopStringKeys.desktop_backup_summary_sermon_notes, sermonNotes)
    ).joinToString(", ")
}

sealed interface BackupParse {
    data class Valid(val root: JSONObject, val summary: BackupSummary) : BackupParse
    data class Invalid(val message: String) : BackupParse
}

data class BackupImportResult(
    val ok: Boolean,
    val message: String,
    val safetyBackup: File? = null
)

/**
 * Validation and naming for JSON backups. The shape is the same `user.json`
 * object Android and macOS use: notes, noteTimes, highlights, bookmarks,
 * noteTags, history, activityDays, translationsUsed, planDays, threads,
 * activeThreadId, milestones, milestoneSeen, pathProgress, settings, sermons
 * (plus desktop's searchHistory, memoryVerses, memoryReviewDays, readingLog
 * and any unknown top-level keys).
 */
object DesktopBackup {
    private val OBJECT_KEYS = setOf(
        "notes", "noteTimes", "highlights", "bookmarks", "noteTags",
        "history", "activityDays", "translationsUsed", "planDays",
        "milestones", "milestoneSeen", "pathProgress", "settings",
        "memoryVerses", "memoryReviewDays"
    )
    private val ARRAY_KEYS = setOf("threads", "searchHistory", "sermons", "sermonNotes", "readingLog")
    private const val STRING_KEY = "activeThreadId"
    private val KNOWN_KEYS = OBJECT_KEYS + ARRAY_KEYS + STRING_KEY
    private val SECRET_PARTS = listOf("apikey", "secret", "token", "password")

    fun isKnownKey(key: String): Boolean = key in KNOWN_KEYS

    fun parse(text: String): BackupParse {
        if (text.isBlank()) {
            return BackupParse.Invalid(DesktopStrings.text(DesktopStringKeys.desktop_backup_empty))
        }
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return BackupParse.Invalid(DesktopStrings.text(DesktopStringKeys.desktop_backup_invalid_json))
        }
        if (KNOWN_KEYS.none { root.has(it) && !root.isNull(it) }) {
            return BackupParse.Invalid(DesktopStrings.text(DesktopStringKeys.desktop_backup_not_emmaus))
        }
        for (key in OBJECT_KEYS) {
            if (root.has(key) && !root.isNull(key) && root.opt(key) !is JSONObject) {
                return BackupParse.Invalid(
                    DesktopStrings.text(DesktopStringKeys.desktop_backup_key_object, key)
                )
            }
        }
        for (key in ARRAY_KEYS) {
            if (root.has(key) && !root.isNull(key) && root.opt(key) !is JSONArray) {
                return BackupParse.Invalid(
                    DesktopStrings.text(DesktopStringKeys.desktop_backup_key_list, key)
                )
            }
        }
        if (root.has(STRING_KEY) && !root.isNull(STRING_KEY) && root.opt(STRING_KEY) !is String) {
            return BackupParse.Invalid(
                DesktopStrings.text(DesktopStringKeys.desktop_backup_key_text, STRING_KEY)
            )
        }
        return BackupParse.Valid(root, summary(root))
    }

    fun summary(root: JSONObject): BackupSummary = BackupSummary(
        notes = root.optJSONObject("notes")?.length() ?: 0,
        highlights = root.optJSONObject("highlights")?.length() ?: 0,
        bookmarks = root.optJSONObject("bookmarks")?.length() ?: 0,
        planDays = root.optJSONObject("planDays")?.length() ?: 0,
        sermons = root.optJSONArray("sermons")?.length() ?: 0,
        threads = root.optJSONArray("threads")?.length() ?: 0,
        settings = root.optJSONObject("settings")?.length() ?: 0,
        history = root.optJSONObject("history")?.length() ?: 0,
        memoryVerses = root.optJSONObject("memoryVerses")?.length() ?: 0,
        readingLog = root.optJSONArray("readingLog")?.length() ?: 0,
        sermonNotes = root.optJSONArray("sermonNotes")?.length() ?: 0
    )

    /** Matches Android's export rule: never write secret-shaped settings to a backup. */
    fun exportableSettings(settings: Map<String, String>): Map<String, String> =
        settings.filterKeys { key ->
            val normalized = key.lowercase().filter { it.isLetterOrDigit() }
            SECRET_PARTS.none { normalized.contains(it) }
        }

    fun fileName(today: LocalDate = LocalDate.now()): String =
        DesktopStrings.text(DesktopStringKeys.desktop_backup_filename, today.toString())

    /** Sibling safety copy written before an import replaces the current file. */
    fun safetyBackup(source: File, now: Long = System.currentTimeMillis()): File {
        val target = source.absoluteFile
        val parent = target.parentFile ?: File(".")
        return File(parent, "${target.name}.pre-import-$now")
    }
}
