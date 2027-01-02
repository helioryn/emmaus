package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * One verse (or short verse range) saved for memory practice. Stored in
 * `user.json` under `memoryVerses` keyed by [key] ("book-chapter-verse" or
 * "book-chapter-verse-endVerse"). Everything is local; nothing is scored or
 * sent anywhere.
 */
data class MemoryVerse(
    val book: Int,
    val chapter: Int,
    val verse: Int,
    val endVerse: Int? = null,
    val translation: String,
    val added: Long = 0L,
    val due: LocalDate,
    val intervalDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewed: LocalDate? = null
) {
    val key: String get() = DesktopMemory.verseKey(book, chapter, verse, endVerse)

    /** True until the verse has been reviewed at least once. */
    val isNew: Boolean get() = reps == 0 && lastReviewed == null

    fun label(books: List<Book>): String {
        val name = books.firstOrNull { it.id == book }?.name
            ?: com.btaylor.emmaus.data.ComicBookNames[book]
            ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, book)
        val end = endVerse
        return if (end != null && end != verse) {
            "$name $chapter:$verse–$end"
        } else {
            "$name $chapter:$verse"
        }
    }
}

/** Three gentle choices; none of them is a failure. */
enum class MemoryGrade {
    AGAIN, GOOD, EASY;

    val label: String
        get() = when (this) {
            AGAIN -> DesktopStrings.text(DesktopStringKeys.desktop_memory_grade_again)
            GOOD -> DesktopStrings.text(DesktopStringKeys.desktop_memory_grade_good)
            EASY -> DesktopStrings.text(DesktopStringKeys.desktop_memory_grade_easy)
        }

    val detail: String
        get() = when (this) {
            AGAIN -> DesktopStrings.text(DesktopStringKeys.desktop_memory_grade_again_detail)
            GOOD -> DesktopStrings.text(DesktopStringKeys.desktop_memory_grade_good_detail)
            EASY -> DesktopStrings.text(DesktopStringKeys.desktop_memory_grade_easy_detail)
        }
}

/**
 * Pure spaced-repetition schedule. New verses are due the day they are saved.
 * "Again" keeps the verse due today (no punishment), "Good" starts at 1 day
 * then 3 days and doubles, and "Easy" starts at 4 days and grows by 2.5x.
 */
object MemorySchedule {
    const val FIRST_GOOD_DAYS = 1
    const val SECOND_GOOD_DAYS = 3
    const val FIRST_EASY_DAYS = 4
    const val GOOD_FACTOR = 2.0
    const val EASY_FACTOR = 2.5
    const val MAX_INTERVAL_DAYS = 365

    fun newVerse(
        book: Int,
        chapter: Int,
        verse: Int,
        endVerse: Int? = null,
        translation: String,
        today: LocalDate,
        now: Long = 0L
    ): MemoryVerse = MemoryVerse(
        book = book,
        chapter = chapter,
        verse = verse,
        endVerse = endVerse?.takeIf { it != verse },
        translation = translation,
        added = now.coerceAtLeast(0L),
        due = today,
        intervalDays = 0,
        reps = 0,
        lapses = 0,
        lastReviewed = null
    )

    fun isDue(verse: MemoryVerse, today: LocalDate): Boolean = !verse.due.isAfter(today)

    fun next(verse: MemoryVerse, grade: MemoryGrade, today: LocalDate): MemoryVerse {
        if (grade == MemoryGrade.AGAIN) {
            return verse.copy(
                intervalDays = 0,
                lapses = verse.lapses + 1,
                lastReviewed = today,
                due = today
            )
        }
        val raw = when (grade) {
            MemoryGrade.GOOD -> when {
                verse.intervalDays <= 0 -> FIRST_GOOD_DAYS
                verse.intervalDays == 1 -> SECOND_GOOD_DAYS
                else -> max((verse.intervalDays * GOOD_FACTOR).roundToInt(), verse.intervalDays + 1)
            }
            MemoryGrade.EASY -> when {
                verse.intervalDays <= 0 -> FIRST_EASY_DAYS
                // Never shorter than Good: floor at 4 days so a 1-day verse
                // goes 4 days on Easy rather than matching Good's 3 days.
                else -> max(
                    FIRST_EASY_DAYS,
                    max((verse.intervalDays * EASY_FACTOR).roundToInt(), verse.intervalDays + 2)
                )
            }
            MemoryGrade.AGAIN -> FIRST_GOOD_DAYS
        }
        val interval = raw.coerceIn(1, MAX_INTERVAL_DAYS)
        return verse.copy(
            intervalDays = interval,
            reps = verse.reps + 1,
            lastReviewed = today,
            due = today.plusDays(interval.toLong())
        )
    }

    /**
     * Due queue for today. Verses due earlier come first; among verses due the
     * same day, ones already reviewed today go last so "Again" does not pin a
     * verse to the front of the queue.
     */
    fun dueQueue(verses: Collection<MemoryVerse>, today: LocalDate): List<MemoryVerse> =
        verses.filter { isDue(it, today) }
            .sortedWith(
                compareBy(
                    { it.due },
                    { if (it.lastReviewed == today) 1 else 0 },
                    { it.book },
                    { it.chapter },
                    { it.verse }
                )
            )

    fun reviewedTodayCount(verses: Collection<MemoryVerse>, today: LocalDate): Int =
        verses.count { it.lastReviewed == today }

    /** Consecutive review days ending today, or yesterday when today is not done yet. */
    fun reviewStreak(reviewDays: Collection<String>, today: LocalDate): Int {
        val days = reviewDays.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
        if (days.isEmpty()) return 0
        var day = if (today in days) today else today.minusDays(1)
        if (day !in days) return 0
        var count = 0
        while (day in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun dueLabel(verse: MemoryVerse, today: LocalDate): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, verse.due)
        return when {
            days < 0L -> when (days) {
                -1L -> DesktopStrings.text(DesktopStringKeys.desktop_memory_due_yesterday)
                else -> DesktopStrings.text(DesktopStringKeys.desktop_memory_due_days_ago, (-days).toInt())
            }
            days == 0L -> when {
                verse.isNew -> DesktopStrings.text(DesktopStringKeys.desktop_memory_new_due_today)
                verse.lastReviewed == today ->
                    DesktopStrings.text(DesktopStringKeys.desktop_memory_reviewed_today_due)
                else -> DesktopStrings.text(DesktopStringKeys.desktop_memory_due_today)
            }
            days == 1L -> DesktopStrings.text(DesktopStringKeys.desktop_memory_due_tomorrow)
            else -> DesktopStrings.text(DesktopStringKeys.desktop_memory_due_in_days, days.toInt())
        }
    }
}

/** Assist levels for memory practice, from least to most help. */
enum class RevealStage {
    FIRST_LETTERS, PEEK_WORDS, FULL;

    val label: String
        get() = when (this) {
            FIRST_LETTERS -> DesktopStrings.text(DesktopStringKeys.memory_stage_first_letters)
            PEEK_WORDS -> DesktopStrings.text(DesktopStringKeys.memory_stage_peek_words)
            FULL -> DesktopStrings.text(DesktopStringKeys.memory_stage_full)
        }
}

/**
 * First-letter prompts and gentle reveal steps. Pure text helpers so word
 * splitting, punctuation and scripts can be unit-tested.
 */
object MemoryPrompt {
    fun words(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /**
     * Masks a word to its first letter plus one underscore per remaining letter
     * or digit. Leading, trailing and in-word punctuation is kept so the shape
     * of the verse stays visible. Words with no letters (for example "—") stay
     * as they are.
     */
    fun maskWord(word: String): String {
        var seenFirst = false
        val out = StringBuilder(word.length)
        for (c in word) {
            when {
                !c.isLetterOrDigit() -> out.append(c)
                !seenFirst -> {
                    out.append(c)
                    seenFirst = true
                }
                else -> out.append('_')
            }
        }
        return out.toString()
    }

    private fun opensSentence(previous: String): Boolean {
        val trimmed = previous.trimEnd('"', '\'', ')', ']', '”', '’', '»')
        return trimmed.lastOrNull()?.let { it in ".!?;:" } == true
    }

    /** Renders [text] at [stage]: first-letter prompt, sentence-opening words, or the full verse. */
    fun render(text: String, stage: RevealStage): String {
        if (stage == RevealStage.FULL) return text.trim()
        val words = words(text)
        return when (stage) {
            RevealStage.FIRST_LETTERS -> words.joinToString(" ") { maskWord(it) }
            RevealStage.PEEK_WORDS -> words.mapIndexed { index, word ->
                if (index == 0 || opensSentence(words[index - 1])) word else maskWord(word)
            }.joinToString(" ")
            RevealStage.FULL -> text.trim()
        }
    }

    fun nextStage(stage: RevealStage): RevealStage = when (stage) {
        RevealStage.FIRST_LETTERS -> RevealStage.PEEK_WORDS
        RevealStage.PEEK_WORDS -> RevealStage.FULL
        RevealStage.FULL -> RevealStage.FULL
    }

    fun accessibilityLabel(reference: String, stage: RevealStage): String = when (stage) {
        RevealStage.FIRST_LETTERS -> DesktopStrings.text(DesktopStringKeys.memory_prompt_a11y_first, reference)
        RevealStage.PEEK_WORDS -> DesktopStrings.text(DesktopStringKeys.memory_prompt_a11y_peek, reference)
        RevealStage.FULL -> DesktopStrings.text(DesktopStringKeys.memory_prompt_a11y_full, reference)
    }
}

/** Result of the optional self-check; nothing is graded or stored. */
data class RecallResult(
    val totalWords: Int,
    val matchedWords: Int,
    val perfect: Boolean,
    val firstMismatchIndex: Int?,
    val message: String
)

/** Gentle self-check comparing a typed recall with the verse. Never punitive. */
object MemoryRecall {
    fun normalizeWords(text: String): List<String> {
        val out = StringBuilder(text.length)
        for (raw in text.lowercase()) {
            when {
                raw == '\'' || raw == '’' -> Unit
                raw.isLetterOrDigit() -> out.append(raw)
                else -> out.append(' ')
            }
        }
        return out.toString().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    fun check(typed: String, actual: String): RecallResult {
        val expected = normalizeWords(actual)
        val given = normalizeWords(typed)
        if (expected.isEmpty()) {
            return RecallResult(
                0, 0, false, null,
                DesktopStrings.text(DesktopStringKeys.desktop_memory_recall_unavailable)
            )
        }
        val matched = (0 until minOf(expected.size, given.size))
            .count { expected[it] == given[it] }
        val perfect = given == expected
        val mismatch = if (perfect) {
            null
        } else {
            (0 until max(expected.size, given.size)).firstOrNull {
                expected.getOrNull(it) != given.getOrNull(it)
            }
        }
        val message = when {
            given.isEmpty() -> DesktopStrings.text(DesktopStringKeys.desktop_memory_recall_empty)
            perfect -> DesktopStrings.text(DesktopStringKeys.desktop_memory_recall_perfect)
            else -> DesktopStrings.text(
                DesktopStringKeys.desktop_memory_recall_partial,
                matched,
                expected.size
            )
        }
        return RecallResult(
            totalWords = expected.size,
            matchedWords = matched,
            perfect = perfect,
            firstMismatchIndex = mismatch,
            message = message
        )
    }
}

/**
 * What the UI should show for a saved verse's text. [Ready.fallbackFrom] is
 * set when the stored translation's text is unavailable (for example a pack
 * was removed) and the KJV fallback is shown instead, so the screen can say so
 * honestly. [Missing] means neither the stored translation nor the fallback
 * has the verse, which should offer a way to remove the bad reference.
 */
sealed interface VerseText {
    data class Ready(
        val text: String,
        val translation: String,
        val fallbackFrom: String? = null
    ) : VerseText

    data object Missing : VerseText
}

/** One of the optional built-in starter verses, referenced by book/chapter/verse. */
data class StarterVerse(
    val book: Int,
    val chapter: Int,
    val verse: Int,
    val endVerse: Int? = null,
    val label: String
) {
    val key: String get() = DesktopMemory.verseKey(book, chapter, verse, endVerse)
}

/**
 * Optional starter set. Only references live here; the verse text is always
 * read from the installed `bible.db` in whichever translation the user picks,
 * so no translation text is hardcoded in the app.
 */
object MemoryStarters {
    val all: List<StarterVerse> = listOf(
        StarterVerse(19, 23, 1, label = "Psalm 23:1"),
        StarterVerse(43, 3, 16, label = "John 3:16"),
        StarterVerse(45, 8, 28, label = "Romans 8:28"),
        StarterVerse(50, 4, 6, 7, label = "Philippians 4:6–7"),
        StarterVerse(23, 41, 10, label = "Isaiah 41:10")
    )
}

/**
 * Storage helpers for the memory practice data in `user.json`:
 * `memoryVerses` (object keyed by verse key) and `memoryReviewDays`
 * (object of ISO date -> epoch millis). Malformed entries are skipped safely.
 */
object DesktopMemory {
    const val KEY_VERSES = "memoryVerses"
    const val KEY_REVIEW_DAYS = "memoryReviewDays"
    /** Longest verse range a single saved memory item may cover. */
    const val MAX_RANGE_VERSES = 13

    fun verseKey(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): String =
        if (endVerse != null && endVerse != verse) "$book-$chapter-$verse-$endVerse"
        else "$book-$chapter-$verse"

    /**
     * Checks a reference before it is saved for memory practice. Returns a
     * user-facing error message, or null when the reference is valid and every
     * verse exists in [translation]. [hasVerse] looks verses up in the library
     * (all installed translations are checked through the caller's lambda).
     */
    fun validateReference(
        book: Book?,
        chapter: Int,
        verse: Int,
        endVerse: Int?,
        translation: String,
        translationInstalled: Boolean,
        hasVerse: (Int) -> Boolean
    ): String? {
        if (book == null) return DesktopStrings.text(DesktopStringKeys.desktop_memory_err_no_book)
        if (chapter < 1 || chapter > book.chapters) {
            return DesktopStrings.plural(
                DesktopStringKeys.desktop_memory_err_chapters,
                book.chapters,
                book.name
            )
        }
        if (verse < 1) {
            return DesktopStrings.text(
                DesktopStringKeys.desktop_memory_err_add_verse,
                "${book.name} $chapter:1"
            )
        }
        val end = endVerse ?: verse
        if (end < verse) return DesktopStrings.text(DesktopStringKeys.desktop_memory_err_range_order)
        if (end - verse + 1 > MAX_RANGE_VERSES) {
            return DesktopStrings.text(DesktopStringKeys.desktop_memory_err_range_long, MAX_RANGE_VERSES)
        }
        if (!translationInstalled) {
            return DesktopStrings.text(DesktopStringKeys.desktop_memory_err_not_installed, translation)
        }
        for (number in verse..end) {
            if (!hasVerse(number)) {
                return if (end == verse) {
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_memory_err_verse_missing,
                        "${book.name} $chapter:$verse",
                        translation
                    )
                } else {
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_memory_err_range_missing,
                        "${book.name} $chapter:$verse–$end",
                        translation
                    )
                }
            }
        }
        return null
    }

    /**
     * Resolves verse text for display: the stored translation first, then the
     * fallback (KJV) when the stored text is unavailable. Never pretends the
     * fallback is the stored translation.
     */
    fun loadVerseText(
        storedTranslation: String,
        fallbackTranslation: String = "KJV",
        read: (String) -> String?
    ): VerseText {
        fun clean(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }
        clean(read(storedTranslation))?.let { return VerseText.Ready(it, storedTranslation) }
        if (storedTranslation != fallbackTranslation) {
            clean(read(fallbackTranslation))?.let {
                return VerseText.Ready(it, fallbackTranslation, fallbackFrom = storedTranslation)
            }
        }
        return VerseText.Missing
    }

    /**
     * Which saved verse practice should show: the explicitly chosen one when
     * it still exists, otherwise the first due verse, otherwise the first
     * saved verse. Used as the remember key for practice state, so grading a
     * default due verse moves the practice card to the next verse cleanly.
     */
    fun practiceTarget(
        saved: List<MemoryVerse>,
        due: List<MemoryVerse>,
        chosenKey: String?
    ): MemoryVerse? = saved.firstOrNull { it.key == chosenKey }
        ?: due.firstOrNull()
        ?: saved.firstOrNull()

    fun toJson(verse: MemoryVerse): JSONObject = JSONObject().apply {
        put("book", verse.book)
        put("chapter", verse.chapter)
        put("verse", verse.verse)
        verse.endVerse?.let { put("endVerse", it) }
        put("translation", verse.translation)
        put("added", verse.added)
        put("due", verse.due.toString())
        put("intervalDays", verse.intervalDays)
        put("reps", verse.reps)
        put("lapses", verse.lapses)
        verse.lastReviewed?.let { put("lastReviewed", it.toString()) }
    }

    private fun parseDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return try {
            LocalDate.parse(raw.trim())
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun fromJson(o: JSONObject, today: LocalDate = LocalDate.now()): MemoryVerse? {
        val book = o.optInt("book", -1)
        val chapter = o.optInt("chapter", -1)
        val verse = o.optInt("verse", -1)
        if (book !in 1..66 || chapter < 1 || verse < 1) return null
        val endVerse = if (o.has("endVerse") && !o.isNull("endVerse")) o.optInt("endVerse", -1) else null
        if (endVerse != null && (endVerse < verse || endVerse > 200)) return null
        val translation = o.optString("translation").trim()
        if (translation.isEmpty()) return null
        val added = o.optLong("added", 0L).coerceAtLeast(0L)
        val due = parseDate(o.optString("due")) ?: today
        val interval = o.optInt("intervalDays", 0).coerceIn(0, MemorySchedule.MAX_INTERVAL_DAYS)
        val reps = o.optInt("reps", 0).coerceAtLeast(0)
        val lapses = o.optInt("lapses", 0).coerceAtLeast(0)
        val lastReviewed = parseDate(o.optString("lastReviewed"))
        return MemoryVerse(
            book = book,
            chapter = chapter,
            verse = verse,
            endVerse = endVerse?.takeIf { it != verse },
            translation = translation,
            added = added,
            due = due,
            intervalDays = interval,
            reps = reps,
            lapses = lapses,
            lastReviewed = lastReviewed
        )
    }

    fun parseVerses(root: JSONObject?, today: LocalDate = LocalDate.now()): Map<String, MemoryVerse> {
        if (root == null) return emptyMap()
        val out = linkedMapOf<String, MemoryVerse>()
        for (key in root.keys()) {
            val obj = root.optJSONObject(key) ?: continue
            val parsed = runCatching { fromJson(obj, today) }.getOrNull() ?: continue
            out[parsed.key] = parsed
        }
        return out
    }

    fun toJsonObject(verses: Collection<MemoryVerse>): JSONObject {
        val root = JSONObject()
        for (verse in verses) root.put(verse.key, toJson(verse))
        return root
    }

    fun parseReviewDays(root: JSONObject?): Map<String, Long> {
        if (root == null) return emptyMap()
        val out = linkedMapOf<String, Long>()
        for (key in root.keys()) {
            if (parseDate(key) == null) continue
            val value = root.optLong(key, 0L)
            if (value > 0L) out[key] = value
        }
        return out
    }

    fun toReviewDaysJson(days: Map<String, Long>): JSONObject {
        val out = JSONObject()
        for ((key, value) in days) out.put(key, value)
        return out
    }
}
