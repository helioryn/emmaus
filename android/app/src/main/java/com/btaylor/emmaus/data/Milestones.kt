package com.btaylor.emmaus.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class MilestoneCategory(val label: String) {
    RHYTHM("Rhythm"),
    SCRIPTURE("Scripture"),
    STUDY("Study"),
    PATHS("Paths")
}

/** One encouragement mark, earned from local personal data only. */
data class Milestone(
    val id: String,
    val title: String,
    val detail: String,
    val category: MilestoneCategory,
    val target: Int,
    val metric: (MilestoneSnapshot) -> Int
)

/** Everything a milestone can ask about, computed locally from user.json / user.db. */
data class MilestoneSnapshot(
    val daysRead: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val fullWeek: Boolean = false,
    val steadyWeeks: Int = 0,
    val comeback: Boolean = false,
    val booksFinished: Int = 0,
    val bothTestaments: Boolean = false,
    val gospelsFinished: Int = 0,
    val newTestament: Boolean = false,
    val oldTestament: Boolean = false,
    val psalmsAndProverbs: Boolean = false,
    val translationsUsed: Int = 0,
    val packsInstalled: Int = 0,
    val notes: Int = 0,
    val highlights: Int = 0,
    val bookmarks: Int = 0,
    val wordStudies: Int = 0,
    val parsingSearches: Int = 0,
    val threads: Int = 0,
    val sermons: Int = 0,
    val plansStarted: Int = 0,
    val pathsCompleted: Int = 0
)

data class MilestoneProgress(
    val milestone: Milestone,
    val current: Int,
    val earned: Boolean
) {
    val target: Int get() = milestone.target
    val fraction: Float get() = if (target <= 0) 1f else (current.toFloat() / target).coerceIn(0f, 1f)
    val remaining: Int get() = (target - current).coerceAtLeast(0)
}

/** Rhythm statistics derived from the stored `yyyy-MM-dd` activity days. */
object ActivityRhythm {
    data class Stats(
        val bestStreak: Int,
        val fullWeek: Boolean,
        val steadyWeeks: Int,
        val comeback: Boolean
    )

    fun parse(days: Collection<String>): List<LocalDate> =
        days.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.distinct().sorted()

    fun weekStart(date: LocalDate): LocalDate =
        date.minusDays((date.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())

    fun bestStreak(dates: List<LocalDate>): Int {
        if (dates.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until dates.size) {
            if (dates[i - 1].plusDays(1) == dates[i]) {
                run++
                if (run > best) best = run
            } else if (dates[i] != dates[i - 1]) {
                run = 1
            }
        }
        return best
    }

    fun stats(days: Collection<String>): Stats {
        val dates = parse(days)
        val grouped = dates.groupBy { weekStart(it) }
        val fullWeek = grouped.values.any { it.size >= 7 }
        val steadyWeeks = grouped.values.count { it.size >= 3 }
        var comeback = false
        for (i in 1 until dates.size) {
            if (ChronoUnit.DAYS.between(dates[i - 1], dates[i]) >= 15) {
                comeback = true
                break
            }
        }
        return Stats(bestStreak(dates), fullWeek, steadyWeeks, comeback)
    }
}

/** Book-level progress derived from the chapters stored in reading history. */
object ScriptureProgress {
    private val GOSPELS = setOf(40, 41, 42, 43)

    private fun byBook(history: Collection<Pair<Int, Int>>): Map<Int, Set<Int>> {
        val out = mutableMapOf<Int, MutableSet<Int>>()
        for ((book, chapter) in history) out.getOrPut(book) { mutableSetOf() }.add(chapter)
        return out
    }

    private fun finished(book: Book, read: Map<Int, Set<Int>>): Boolean =
        book.chapters > 0 && (read[book.id]?.size ?: 0) >= book.chapters

    fun booksFinished(history: Collection<Pair<Int, Int>>, books: List<Book>): Int {
        val read = byBook(history)
        return books.count { finished(it, read) }
    }

    fun gospelsFinished(history: Collection<Pair<Int, Int>>, books: List<Book>): Int {
        val read = byBook(history)
        return books.count { it.id in GOSPELS && finished(it, read) }
    }

    fun newTestamentFinished(history: Collection<Pair<Int, Int>>, books: List<Book>): Boolean {
        val read = byBook(history)
        val nt = books.filter { it.testament == "NT" }
        return nt.isNotEmpty() && nt.all { finished(it, read) }
    }

    fun oldTestamentFinished(history: Collection<Pair<Int, Int>>, books: List<Book>): Boolean {
        val read = byBook(history)
        val ot = books.filter { it.testament == "OT" }
        return ot.isNotEmpty() && ot.all { finished(it, read) }
    }

    fun psalmsAndProverbs(history: Collection<Pair<Int, Int>>): Boolean {
        val read = byBook(history)
        return !(read[19].isNullOrEmpty()) && !(read[20].isNullOrEmpty())
    }

    fun readBothTestaments(history: Collection<Pair<Int, Int>>, books: List<Book>): Boolean {
        val testaments = books.associate { it.id to it.testament }
        val read = byBook(history).keys
        val ot = read.any { testaments[it] == "OT" }
        val nt = read.any { testaments[it] == "NT" }
        return ot && nt
    }
}

object Milestones {
    val all: List<Milestone> = listOf(
        // Rhythm
        Milestone(
            "first_light", "First Light",
            "You opened the Word. A beginning worth marking.",
            MilestoneCategory.RHYTHM, 1, { it.daysRead }
        ),
        Milestone(
            "week_road", "A Week on the Road",
            "Seven days of reading — a rhythm is forming.",
            MilestoneCategory.RHYTHM, 7, { it.daysRead }
        ),
        Milestone(
            "month_manna", "A Month of Manna",
            "Thirty days in the Word.",
            MilestoneCategory.RHYTHM, 30, { it.daysRead }
        ),
        Milestone(
            "hundred_days", "A Hundred Days",
            "A hundred days of showing up.",
            MilestoneCategory.RHYTHM, 100, { it.daysRead }
        ),
        Milestone(
            "year_word", "A Year in the Word",
            "365 days of reading.",
            MilestoneCategory.RHYTHM, 365, { it.daysRead }
        ),
        Milestone(
            "full_week", "A Full Week",
            "You read every day this week.",
            MilestoneCategory.RHYTHM, 1, { if (it.fullWeek) 1 else 0 }
        ),
        Milestone(
            "steady_pace", "A Steady Pace",
            "Twelve weeks with three or more reading days.",
            MilestoneCategory.RHYTHM, 12, { it.steadyWeeks }
        ),
        Milestone(
            "comeback", "Welcome Back",
            "You returned to the Word — that is worth celebrating.",
            MilestoneCategory.RHYTHM, 1, { if (it.comeback) 1 else 0 }
        ),
        Milestone(
            "seven_in_row", "Seven in a Row",
            "Seven consecutive days of reading.",
            MilestoneCategory.RHYTHM, 7, { it.bestStreak }
        ),
        Milestone(
            "thirty_in_row", "Thirty in a Row",
            "Thirty consecutive days of reading.",
            MilestoneCategory.RHYTHM, 30, { it.bestStreak }
        ),

        // Scripture
        Milestone(
            "first_book", "A Book Finished",
            "You read through a whole book.",
            MilestoneCategory.SCRIPTURE, 1, { it.booksFinished }
        ),
        Milestone(
            "five_books", "Five Books",
            "Five books read through.",
            MilestoneCategory.SCRIPTURE, 5, { it.booksFinished }
        ),
        Milestone(
            "ten_books", "Ten Books",
            "Ten books read through.",
            MilestoneCategory.SCRIPTURE, 10, { it.booksFinished }
        ),
        Milestone(
            "both_testaments", "Both Testaments",
            "You have read from Old and New.",
            MilestoneCategory.SCRIPTURE, 1, { if (it.bothTestaments) 1 else 0 }
        ),
        Milestone(
            "four_witnesses", "Four Witnesses",
            "Matthew, Mark, Luke and John — all four Gospels read.",
            MilestoneCategory.SCRIPTURE, 4, { it.gospelsFinished }
        ),
        Milestone(
            "new_testament", "The New Testament",
            "Every New Testament chapter read.",
            MilestoneCategory.SCRIPTURE, 1, { if (it.newTestament) 1 else 0 }
        ),
        Milestone(
            "old_testament", "The Old Testament",
            "Every Old Testament chapter read.",
            MilestoneCategory.SCRIPTURE, 1, { if (it.oldTestament) 1 else 0 }
        ),
        Milestone(
            "songs_wisdom", "Songs and Wisdom",
            "You have spent time in Psalms and Proverbs.",
            MilestoneCategory.SCRIPTURE, 1, { if (it.psalmsAndProverbs) 1 else 0 }
        ),
        Milestone(
            "many_voices", "Many Voices",
            "You have read from three translations.",
            MilestoneCategory.SCRIPTURE, 3, { it.translationsUsed }
        ),
        Milestone(
            "library_grows", "The Library Grows",
            "You added a new translation pack.",
            MilestoneCategory.SCRIPTURE, 1, { it.packsInstalled }
        ),

        // Study
        Milestone(
            "first_note", "First Note",
            "A thought worth keeping.",
            MilestoneCategory.STUDY, 1, { it.notes }
        ),
        Milestone(
            "scribe_10", "Scribe",
            "Ten notes in your notebook.",
            MilestoneCategory.STUDY, 10, { it.notes }
        ),
        Milestone(
            "scribe_50", "Faithful Scribe",
            "Fifty notes in your notebook.",
            MilestoneCategory.STUDY, 50, { it.notes }
        ),
        Milestone(
            "first_highlight", "First Highlight",
            "A verse marked for remembering.",
            MilestoneCategory.STUDY, 1, { it.highlights }
        ),
        Milestone(
            "highlight_25", "A Marked Bible",
            "25 highlighted verses.",
            MilestoneCategory.STUDY, 25, { it.highlights }
        ),
        Milestone(
            "first_bookmark", "First Bookmark",
            "A place to return to.",
            MilestoneCategory.STUDY, 1, { it.bookmarks }
        ),
        Milestone(
            "bookmark_10", "Ten Bookmarks",
            "Ten places you are keeping.",
            MilestoneCategory.STUDY, 10, { it.bookmarks }
        ),
        Milestone(
            "first_word_study", "Digging Deeper",
            "You looked at a word in its original language.",
            MilestoneCategory.STUDY, 1, { it.wordStudies }
        ),
        Milestone(
            "first_parsing", "Words in Detail",
            "You tried a parsing search.",
            MilestoneCategory.STUDY, 1, { it.parsingSearches }
        ),
        Milestone(
            "first_thread", "Following the Thread",
            "You saved your first thread.",
            MilestoneCategory.STUDY, 1, { it.threads }
        ),
        Milestone(
            "five_threads", "Thread-Follower",
            "Five threads saved.",
            MilestoneCategory.STUDY, 5, { it.threads }
        ),
        Milestone(
            "first_sermon", "The Preacher's Desk",
            "You started a sermon.",
            MilestoneCategory.STUDY, 1, { it.sermons }
        ),
        Milestone(
            "three_sermons", "Outlines to Spare",
            "Three sermons prepared.",
            MilestoneCategory.STUDY, 3, { it.sermons }
        ),
        Milestone(
            "first_plan", "A Plan Begun",
            "You started a reading plan.",
            MilestoneCategory.STUDY, 1, { it.plansStarted }
        ),
        Milestone(
            "three_plans", "Three Plans",
            "Three reading plans started.",
            MilestoneCategory.STUDY, 3, { it.plansStarted }
        ),

        // Paths
        Milestone(
            "first_path", "Path Walker",
            "You completed a guided path.",
            MilestoneCategory.PATHS, 1, { it.pathsCompleted }
        ),
        Milestone(
            "three_paths", "Three Paths",
            "Three guided paths completed.",
            MilestoneCategory.PATHS, 3, { it.pathsCompleted }
        )
    )

    fun byId(id: String): Milestone? = all.firstOrNull { it.id == id }

    fun progress(snapshot: MilestoneSnapshot, earned: Set<String> = emptySet()): List<MilestoneProgress> =
        all.map { milestone ->
            val current = milestone.metric(snapshot).coerceAtLeast(0)
            MilestoneProgress(
                milestone = milestone,
                current = current.coerceAtMost(milestone.target),
                earned = milestone.id in earned || current >= milestone.target
            )
        }

    fun eligible(snapshot: MilestoneSnapshot): List<Milestone> =
        all.filter { it.metric(snapshot) >= it.target }

    fun buildSnapshot(
        activityDays: Collection<String>,
        currentStreak: Int,
        history: Collection<Pair<Int, Int>>,
        books: List<Book>,
        translationsUsed: Int,
        packsInstalled: Int,
        notes: Int,
        highlights: Int,
        bookmarks: Int,
        wordStudies: Int,
        parsingSearches: Int,
        threads: Int,
        sermons: Int,
        plansStarted: Int,
        pathsCompleted: Int
    ): MilestoneSnapshot {
        val rhythm = ActivityRhythm.stats(activityDays)
        return MilestoneSnapshot(
            daysRead = activityDays.distinct().size,
            currentStreak = currentStreak,
            bestStreak = rhythm.bestStreak,
            fullWeek = rhythm.fullWeek,
            steadyWeeks = rhythm.steadyWeeks,
            comeback = rhythm.comeback,
            booksFinished = ScriptureProgress.booksFinished(history, books),
            bothTestaments = ScriptureProgress.readBothTestaments(history, books),
            gospelsFinished = ScriptureProgress.gospelsFinished(history, books),
            newTestament = ScriptureProgress.newTestamentFinished(history, books),
            oldTestament = ScriptureProgress.oldTestamentFinished(history, books),
            psalmsAndProverbs = ScriptureProgress.psalmsAndProverbs(history),
            translationsUsed = translationsUsed,
            packsInstalled = packsInstalled,
            notes = notes,
            highlights = highlights,
            bookmarks = bookmarks,
            wordStudies = wordStudies,
            parsingSearches = parsingSearches,
            threads = threads,
            sermons = sermons,
            plansStarted = plansStarted,
            pathsCompleted = pathsCompleted
        )
    }
}
