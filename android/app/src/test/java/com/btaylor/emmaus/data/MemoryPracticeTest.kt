package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class MemoryPracticeTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun tempFile(): File = File(temp.newFolder(), "user.json")

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(23, "Isaiah", "Isa", "OT", "Prophets", 66),
        Book(43, "John", "John", "NT", "Gospel", 21),
        Book(45, "Romans", "Romans", "NT", "Epistle", 16),
        Book(50, "Philippians", "Phil", "NT", "Epistle", 4)
    )

    private val today = LocalDate.of(2026, 12, 21)

    @Test
    fun newVerseIsDueTodayAndStartsUnreviewed() {
        val verse = MemorySchedule.newVerse(43, 3, 16, translation = "KJV", today = today, now = 100L)
        assertEquals(today, verse.due)
        assertEquals(0, verse.intervalDays)
        assertEquals(0, verse.reps)
        assertEquals(0, verse.lapses)
        assertNull(verse.lastReviewed)
        assertTrue(verse.isNew)
        assertTrue(MemorySchedule.isDue(verse, today))
        assertEquals("43-3-16", verse.key)
        assertEquals("John 3:16", verse.label(books))
        assertEquals("New · due today", MemorySchedule.dueLabel(verse, today))
    }

    @Test
    fun againKeepsVerseDueTodayWithoutPunishment() {
        val verse = MemorySchedule.newVerse(43, 3, 16, translation = "KJV", today = today)
        val next = MemorySchedule.next(verse, MemoryGrade.AGAIN, today)
        assertEquals(today, next.due)
        assertTrue(MemorySchedule.isDue(next, today))
        assertEquals(0, next.intervalDays)
        assertEquals(1, next.lapses)
        assertEquals(0, next.reps)
        assertEquals(today, next.lastReviewed)
        assertEquals("Reviewed today", MemorySchedule.dueLabel(next, today))
        assertEquals(listOf(next), MemorySchedule.dueQueue(listOf(next), today))
    }

    @Test
    fun goodGrowsOneThenThreeThenDoublesAndIsCapped() {
        var verse = MemorySchedule.newVerse(43, 3, 16, translation = "KJV", today = today)
        verse = MemorySchedule.next(verse, MemoryGrade.GOOD, today)
        assertEquals(1, verse.intervalDays)
        assertEquals(today.plusDays(1), verse.due)
        assertEquals(1, verse.reps)
        assertFalse(MemorySchedule.isDue(verse, today))
        assertEquals("Due tomorrow", MemorySchedule.dueLabel(verse, today))

        verse = MemorySchedule.next(verse, MemoryGrade.GOOD, today.plusDays(1))
        assertEquals(3, verse.intervalDays)
        assertEquals(today.plusDays(4), verse.due)
        assertEquals(2, verse.reps)

        verse = MemorySchedule.next(verse, MemoryGrade.GOOD, today.plusDays(4))
        assertEquals(6, verse.intervalDays)
        assertEquals(3, verse.reps)

        verse = MemorySchedule.next(verse, MemoryGrade.GOOD, today.plusDays(10))
        assertEquals(12, verse.intervalDays)

        val far = verse.copy(intervalDays = 300)
        val capped = MemorySchedule.next(far, MemoryGrade.GOOD, today)
        assertEquals(MemorySchedule.MAX_INTERVAL_DAYS, capped.intervalDays)
        assertEquals(today.plusDays(MemorySchedule.MAX_INTERVAL_DAYS.toLong()), capped.due)
    }

    @Test
    fun easyStartsAtFourDaysThenGrowsByTwoAndAHalf() {
        var verse = MemorySchedule.newVerse(45, 8, 28, translation = "BSB", today = today)
        verse = MemorySchedule.next(verse, MemoryGrade.EASY, today)
        assertEquals(4, verse.intervalDays)
        assertEquals(today.plusDays(4), verse.due)
        assertEquals(1, verse.reps)
        verse = MemorySchedule.next(verse, MemoryGrade.EASY, today.plusDays(4))
        assertEquals(10, verse.intervalDays)
        assertEquals(2, verse.reps)
        verse = MemorySchedule.next(verse, MemoryGrade.EASY, today.plusDays(14))
        assertEquals(25, verse.intervalDays)
        assertEquals(3, verse.reps)
    }

    @Test
    fun lapseThenGoodRestartsGentlyAtOneDay() {
        var verse = MemorySchedule.newVerse(43, 3, 16, translation = "KJV", today = today)
        repeat(3) { verse = MemorySchedule.next(verse, MemoryGrade.GOOD, today.plusDays(verse.intervalDays.toLong())) }
        val lapsed = MemorySchedule.next(verse, MemoryGrade.AGAIN, today.plusDays(30))
        assertEquals(0, lapsed.intervalDays)
        assertEquals(1, lapsed.lapses)
        val recovered = MemorySchedule.next(lapsed, MemoryGrade.GOOD, today.plusDays(30))
        assertEquals(1, recovered.intervalDays)
        assertEquals(today.plusDays(31), recovered.due)
    }

    @Test
    fun dueQueueOrdersEarlierDueFirstAndReviewedTodayLast() {
        val newVerse = MemorySchedule.newVerse(43, 3, 16, translation = "KJV", today = today)
        val reviewedToday = MemorySchedule.next(
            MemorySchedule.newVerse(1, 1, 1, translation = "KJV", today = today),
            MemoryGrade.AGAIN,
            today
        )
        val overdue = MemorySchedule.newVerse(19, 23, 1, translation = "KJV", today = today)
            .copy(due = today.minusDays(2))
        val future = MemorySchedule.newVerse(45, 8, 28, translation = "KJV", today = today)
            .copy(due = today.plusDays(1))
        val queue = MemorySchedule.dueQueue(listOf(newVerse, reviewedToday, overdue, future), today)
        assertEquals(listOf(overdue.key, newVerse.key, reviewedToday.key), queue.map { it.key })
        assertFalse(future in queue)
        assertEquals(1, MemorySchedule.reviewedTodayCount(listOf(newVerse, reviewedToday, overdue), today))
        assertEquals("Due 2 days ago", MemorySchedule.dueLabel(overdue, today))
        assertEquals("Due in 3 days", MemorySchedule.dueLabel(newVerse.copy(due = today.plusDays(3)), today))
        assertEquals("Due yesterday", MemorySchedule.dueLabel(newVerse.copy(due = today.minusDays(1)), today))
    }

    @Test
    fun reviewStreakCountsConsecutiveDaysEndingTodayOrYesterday() {
        val days = listOf(
            today.toString(),
            today.minusDays(1).toString(),
            today.minusDays(2).toString(),
            today.minusDays(5).toString()
        )
        assertEquals(3, MemorySchedule.reviewStreak(days, today))
        assertEquals(2, MemorySchedule.reviewStreak(days.drop(1), today))
        assertEquals(2, MemorySchedule.reviewStreak(days.drop(1), today.minusDays(1)))
        assertEquals(0, MemorySchedule.reviewStreak(days.drop(2), today))
        assertEquals(0, MemorySchedule.reviewStreak(emptyList(), today))
        assertEquals(2, MemorySchedule.reviewStreak(
            listOf("not-a-date", today.toString(), today.minusDays(1).toString()), today
        ))
    }

    @Test
    fun maskWordKeepsFirstLetterAndPunctuation() {
        assertEquals("F__", MemoryPrompt.maskWord("For"))
        assertEquals("w____,", MemoryPrompt.maskWord("world,"))
        assertEquals("(F__", MemoryPrompt.maskWord("(For"))
        assertEquals("G__'_", MemoryPrompt.maskWord("God's"))
        assertEquals("I", MemoryPrompt.maskWord("I"))
        assertEquals("—", MemoryPrompt.maskWord("—"))
        assertEquals("ἀ____", MemoryPrompt.maskWord("ἀγάπη"))
        assertEquals(listOf("For", "God", "so"), MemoryPrompt.words("  For   God\nso  "))
        assertEquals(emptyList<String>(), MemoryPrompt.words("   "))
    }

    @Test
    fun renderFirstLettersPeekWordsAndFullVerse() {
        val text = "For God so loved. He gave his Son!"
        assertEquals("F__ G__ s_ l____. H_ g___ h__ S__!", MemoryPrompt.render(text, RevealStage.FIRST_LETTERS))
        assertEquals("For G__ s_ l____. He g___ h__ S__!", MemoryPrompt.render(text, RevealStage.PEEK_WORDS))
        assertEquals(text, MemoryPrompt.render(text, RevealStage.FULL))
        assertEquals("Padded text", MemoryPrompt.render("  Padded text  ", RevealStage.FULL))
        assertEquals(RevealStage.PEEK_WORDS, MemoryPrompt.nextStage(RevealStage.FIRST_LETTERS))
        assertEquals(RevealStage.FULL, MemoryPrompt.nextStage(RevealStage.PEEK_WORDS))
        assertEquals(RevealStage.FULL, MemoryPrompt.nextStage(RevealStage.FULL))
        assertEquals(
            "First-letter prompt for John 3:16",
            MemoryPrompt.accessibilityLabel("John 3:16", RevealStage.FIRST_LETTERS)
        )
        assertEquals("Word hints for John 3:16", MemoryPrompt.accessibilityLabel("John 3:16", RevealStage.PEEK_WORDS))
        assertEquals("Full verse for John 3:16", MemoryPrompt.accessibilityLabel("John 3:16", RevealStage.FULL))
    }

    @Test
    fun peekWordsRevealsOpeningWordsAfterSentencePunctuation() {
        val text = "\"Come to me,\" he said. All who are weary; I will give rest."
        assertEquals(
            "\"C___ t_ m_,\" h_ s___. A__ w__ a__ w____; I w___ g___ r___.",
            MemoryPrompt.render(text, RevealStage.FIRST_LETTERS)
        )
        assertEquals(
            "\"Come t_ m_,\" h_ s___. All w__ a__ w____; I w___ g___ r___.",
            MemoryPrompt.render(text, RevealStage.PEEK_WORDS)
        )
    }

    @Test
    fun recallSelfCheckIgnoresCaseAndPunctuationAndIsGentle() {
        assertEquals(listOf("gods", "love", "world"), MemoryRecall.normalizeWords("God's  love, world!"))
        val actual = "For God so loved the world, that he gave his only Son."
        val perfect = MemoryRecall.check("for god so loved the world that he gave his only son", actual)
        assertTrue(perfect.perfect)
        assertEquals(12, perfect.totalWords)
        assertEquals(12, perfect.matchedWords)
        assertNull(perfect.firstMismatchIndex)
        assertTrue(perfect.message.contains("Matches"))

        val partial = MemoryRecall.check("For God so", actual)
        assertFalse(partial.perfect)
        assertEquals(3, partial.matchedWords)
        assertEquals(12, partial.totalWords)
        assertEquals(3, partial.firstMismatchIndex)
        assertTrue(partial.message.contains("3 of 12"))

        val wrongStart = MemoryRecall.check("Far God so", actual)
        assertEquals(0, wrongStart.firstMismatchIndex)
        assertEquals(2, wrongStart.matchedWords)

        val empty = MemoryRecall.check("   ", actual)
        assertEquals(0, empty.matchedWords)
        assertFalse(empty.perfect)
        assertTrue(empty.message.contains("Nothing is scored"))

        val missingText = MemoryRecall.check("anything", "   ")
        assertEquals(0, missingText.totalWords)
        assertTrue(missingText.message.contains("not available"))
    }

    @Test
    fun startersAreReferencesOnlyAndValid() {
        val starters = MemoryStarters.all
        assertEquals(5, starters.size)
        assertEquals(5, starters.map { it.key }.distinct().size)
        assertTrue(starters.all { it.book in 1..66 && it.chapter >= 1 && it.verse >= 1 })
        assertTrue(starters.all { it.label.contains(":") })
        val phil = starters.first { it.book == 50 }
        assertEquals(6, phil.verse)
        assertEquals(7, phil.endVerse)
        assertEquals("50-4-6-7", phil.key)
        assertEquals("Philippians 4:6–7", phil.label)
        val verse = MemoryVerse(50, 4, 6, 7, "KJV", 0L, today)
        assertEquals("Philippians 4:6–7", verse.label(books))
        assertEquals("50-4-6-7", verse.key)
    }

    @Test
    fun jsonRoundtripAndMalformedEntriesAreSkipped() {
        val verse = MemoryVerse(
            book = 43,
            chapter = 3,
            verse = 16,
            translation = "KJV",
            added = 1234L,
            due = today.plusDays(3),
            intervalDays = 3,
            reps = 2,
            lapses = 1,
            lastReviewed = today
        )
        assertEquals(verse, MemoryPractice.fromJson(MemoryPractice.toJson(verse), today))

        val range = MemoryVerse(50, 4, 6, 7, "BSB", 10L, today, intervalDays = 1, reps = 1, lastReviewed = today)
        val rangeRestored = MemoryPractice.fromJson(MemoryPractice.toJson(range), today)
        assertEquals(range, rangeRestored)
        assertEquals("50-4-6-7", rangeRestored?.key)

        assertNull(MemoryPractice.fromJson(JSONObject().put("book", 0).put("chapter", 1).put("verse", 1).put("translation", "KJV"), today))
        assertNull(MemoryPractice.fromJson(JSONObject().put("book", 67).put("chapter", 1).put("verse", 1).put("translation", "KJV"), today))
        assertNull(MemoryPractice.fromJson(JSONObject().put("book", 1).put("chapter", 0).put("verse", 1).put("translation", "KJV"), today))
        assertNull(MemoryPractice.fromJson(JSONObject().put("book", 1).put("chapter", 1).put("verse", 0).put("translation", "KJV"), today))
        assertNull(MemoryPractice.fromJson(JSONObject().put("book", 1).put("chapter", 1).put("verse", 3).put("endVerse", 2).put("translation", "KJV"), today))
        assertNull(MemoryPractice.fromJson(JSONObject().put("book", 1).put("chapter", 1).put("verse", 1).put("translation", "  "), today))

        val fallback = MemoryPractice.fromJson(
            JSONObject()
                .put("book", 1).put("chapter", 1).put("verse", 1)
                .put("translation", "KJV").put("due", "not-a-date")
                .put("intervalDays", -5).put("reps", -2).put("lapses", -1)
                .put("added", -9),
            today
        )
        assertNotNull(fallback)
        assertEquals(today, fallback!!.due)
        assertEquals(0, fallback.intervalDays)
        assertEquals(0, fallback.reps)
        assertEquals(0, fallback.lapses)
        assertEquals(0L, fallback.added)

        val root = JSONObject()
            .put("wrong-key", MemoryPractice.toJson(verse))
            .put("bad", JSONObject().put("book", 99))
            .put("text", "nope")
            .put("arr", JSONArray())
        val parsed = MemoryPractice.parseVerses(root, today)
        assertEquals(setOf("43-3-16"), parsed.keys)
        assertEquals(verse, parsed["43-3-16"])
        assertTrue(MemoryPractice.parseVerses(null, today).isEmpty())

        val days = JSONObject()
            .put("2026-12-21", 100L)
            .put("2026-12-20", 50L)
            .put("not-a-date", 99L)
            .put("2026-12-19", 0L)
        assertEquals(
            mapOf("2026-12-21" to 100L, "2026-12-20" to 50L),
            MemoryPractice.parseReviewDays(days)
        )
        assertEquals(
            mapOf("2026-12-21" to 100L),
            MemoryPractice.parseReviewDays(MemoryPractice.toReviewDaysJson(mapOf("2026-12-21" to 100L)))
        )
    }

    @Test
    fun storePersistsMemoryVersesReviewsAndStreak() {
        val file = tempFile()
        val store = UserStore(file)
        assertTrue(store.addMemoryVerse(43, 3, 16, null, "KJV", today))
        assertFalse("duplicate is ignored", store.addMemoryVerse(43, 3, 16, null, "BSB", today))
        assertFalse(store.addMemoryVerse(0, 1, 1, null, "KJV", today))
        assertFalse(store.addMemoryVerse(1, 1, 1, null, "   ", today))
        assertFalse(store.addMemoryVerse(43, 3, 10, 9, "KJV", today))
        assertFalse("ranges are capped at ${MemoryPractice.MAX_RANGE_VERSES} verses", store.addMemoryVerse(1, 1, 1, 20, "KJV", today))
        assertTrue(store.addMemoryVerse(50, 4, 6, 7, "BSB", today))

        assertEquals(2, store.memoryVerses.size)
        assertEquals(listOf("43-3-16", "50-4-6-7"), store.memoryDue(today).map { it.key })
        assertEquals(0, store.memoryReviewedToday(today))
        assertEquals(0, store.memoryReviewStreak(today))

        val reviewed = store.reviewMemoryVerse("43-3-16", MemoryGrade.GOOD, today)
        assertNotNull(reviewed)
        assertEquals(today.plusDays(1), reviewed!!.due)
        assertEquals(1, reviewed.reps)
        assertEquals(1, store.memoryReviewedToday(today))
        assertEquals(1, store.memoryReviewStreak(today))
        assertEquals(listOf("50-4-6-7"), store.memoryDue(today).map { it.key })
        assertNull(store.reviewMemoryVerse("99-1-1", MemoryGrade.GOOD, today))

        val reopened = UserStore(file)
        assertNull(reopened.readError)
        assertEquals(2, reopened.memoryVerses.size)
        val persisted = reopened.memoryVerse(43, 3, 16)
        assertNotNull(persisted)
        assertEquals("KJV", persisted!!.translation)
        assertEquals(today.plusDays(1), persisted.due)
        assertEquals(1, persisted.reps)
        assertEquals(today, persisted.lastReviewed)
        assertEquals(today, reopened.memoryVerse(50, 4, 6, 7)?.due)
        assertTrue(reopened.memoryReviewDays.containsKey(today.toString()))
        assertEquals(1, reopened.memoryReviewStreak(today))

        assertFalse(reopened.toggleMemoryVerse(43, 3, 16, "KJV"))
        assertNull(reopened.memoryVerse(43, 3, 16))
        assertTrue(reopened.toggleMemoryVerse(43, 3, 16, "KJV"))
        assertEquals("KJV", reopened.memoryVerse(43, 3, 16)?.translation)

        assertTrue(reopened.removeMemoryVerse(50, 4, 6, 7))
        assertFalse(reopened.removeMemoryVerse(50, 4, 6, 7))
        assertNull(UserStore(file).memoryVerse(50, 4, 6, 7))
    }

    @Test
    fun memoryDataIsIncludedInBackupAndImportAndUnknownKeysSurvive() {
        val file = tempFile()
        val store = UserStore(file)
        store.addMemoryVerse(43, 3, 16, null, "KJV", today)
        store.reviewMemoryVerse("43-3-16", MemoryGrade.GOOD, today)
        store.setSetting("futureSetting", "kept")
        // Simulate a newer app/backup writing an unknown top-level key.
        val raw = JSONObject(file.readText())
        raw.put("futureThing", JSONObject().put("a", 1))
        file.writeText(raw.toString())
        val loaded = UserStore(file)
        assertEquals(1, loaded.memoryVerses.size)
        assertTrue(loaded.save())
        assertTrue(JSONObject(file.readText()).has("futureThing"))

        val exported = loaded.exportJson()
        val root = JSONObject(exported)
        assertTrue(root.has("memoryVerses"))
        assertTrue(root.has("memoryReviewDays"))
        assertTrue(root.has("readingLog"))
        assertTrue(root.has("futureThing"))
        assertEquals(1, root.getJSONObject("memoryVerses").length())
        assertEquals("KJV", root.getJSONObject("memoryVerses").getJSONObject("43-3-16").getString("translation"))
        assertTrue(root.getJSONObject("memoryReviewDays").has(today.toString()))

        val target = UserStore(tempFile())
        assertTrue(target.importJson(exported))
        assertEquals(1, target.memoryVerses.size)
        assertEquals("KJV", target.memoryVerse(43, 3, 16)?.translation)
        assertTrue(target.memoryReviewDays.containsKey(today.toString()))
        assertTrue(JSONObject(target.exportJson()).has("futureThing"))

        // A backup holding only memory keys still imports, skipping bad entries.
        val partial = UserStore(tempFile())
        assertTrue(
            partial.importJson(
                """{"memoryVerses":{"ok":{"book":43,"chapter":3,"verse":16,"translation":"BSB","due":"2026-12-22"},"bad":{"book":0}}}"""
            )
        )
        assertEquals(1, partial.memoryVerses.size)
        assertEquals("BSB", partial.memoryVerse(43, 3, 16)?.translation)
        assertEquals(LocalDate.of(2026, 12, 22), partial.memoryVerse(43, 3, 16)?.due)
    }

    @Test
    fun easyIsAlwaysMoreGenerousThanGoodForPositiveIntervals() {
        for (interval in listOf(1, 2, 3, 6, 12, 30, 120)) {
            val base = MemoryVerse(43, 3, 16, null, "KJV", 0L, today, intervalDays = interval, reps = 3)
            val good = MemorySchedule.next(base, MemoryGrade.GOOD, today)
            val easy = MemorySchedule.next(base, MemoryGrade.EASY, today)
            assertTrue(
                "interval $interval: easy ${easy.intervalDays} should exceed good ${good.intervalDays}",
                easy.intervalDays > good.intervalDays
            )
            assertTrue(easy.intervalDays >= MemorySchedule.FIRST_EASY_DAYS)
        }
        val oneDay = MemoryVerse(43, 3, 16, null, "KJV", 0L, today, intervalDays = 1, reps = 1)
        assertEquals(3, MemorySchedule.next(oneDay, MemoryGrade.GOOD, today).intervalDays)
        assertEquals(4, MemorySchedule.next(oneDay, MemoryGrade.EASY, today).intervalDays)
    }

    @Test
    fun validateReferenceRejectsMissingVersesUninstalledPacksAndBadRanges() {
        val john = books.first { it.id == 43 }
        val present = setOf(16, 17)
        assertNull(MemoryPractice.validateReference(john, 3, 16, null, "KJV", true) { it in present })
        assertNull(MemoryPractice.validateReference(john, 3, 16, 17, "KJV", true) { it in present })

        val missing = MemoryPractice.validateReference(john, 3, 999, null, "KJV", true) { it in present }
        assertNotNull(missing)
        assertTrue(missing!!.contains("John 3:999"))
        assertTrue(missing.contains("KJV"))
        val missingRange = MemoryPractice.validateReference(john, 3, 16, 18, "KJV", true) { it in present }
        assertNotNull(missingRange)
        assertTrue(missingRange!!.contains("John 3:16–18"))

        val uninstalled = MemoryPractice.validateReference(john, 3, 16, null, "WEB", translationInstalled = false) {
            error("should not look up verses for an uninstalled translation")
        }
        assertNotNull(uninstalled)
        assertTrue(uninstalled!!.contains("WEB"))
        assertTrue(uninstalled.contains("isn't installed"))

        assertTrue(MemoryPractice.validateReference(null, 1, 1, null, "KJV", true) { true }!!.contains("book"))
        assertTrue(MemoryPractice.validateReference(john, 22, 1, null, "KJV", true) { true }!!.contains("21 chapters"))
        assertTrue(MemoryPractice.validateReference(john, 3, 0, null, "KJV", true) { true }!!.contains("verse number"))
        assertTrue(MemoryPractice.validateReference(john, 3, 10, 9, "KJV", true) { true }!!.contains("range"))
        assertTrue(
            MemoryPractice.validateReference(
                john, 3, 1, 1 + MemoryPractice.MAX_RANGE_VERSES, "KJV", true
            ) { true }!!.contains("shorter range")
        )
    }

    @Test
    fun loadVerseTextDistinguishesReadyFallbackAndMissing() {
        val stored = MemoryPractice.loadVerseText("BSB") { code ->
            if (code == "BSB") "For God so loved the world" else null
        }
        assertEquals(
            VerseText.Ready("For God so loved the world", "BSB", fallbackFrom = null),
            stored
        )

        val fallback = MemoryPractice.loadVerseText("WEB") { code ->
            if (code == "KJV") "  For God so loved the world  " else null
        }
        assertEquals(
            VerseText.Ready("For God so loved the world", "KJV", fallbackFrom = "WEB"),
            fallback
        )

        assertEquals(
            VerseText.Missing,
            MemoryPractice.loadVerseText("WEB") { code -> if (code == "KJV") "   " else "" }
        )
        assertEquals(VerseText.Missing, MemoryPractice.loadVerseText("KJV") { null })
        val reads = mutableListOf<String>()
        MemoryPractice.loadVerseText("KJV") { code ->
            reads += code
            null
        }
        assertEquals(listOf("KJV"), reads)
    }

    @Test
    fun practiceTargetFollowsDueQueueAndPinnedChoice() {
        val first = MemoryVerse(43, 3, 16, null, "KJV", 0L, today)
        val second = MemoryVerse(19, 23, 1, null, "KJV", 0L, today)
        val saved = listOf(second, first)
        assertEquals(first.key, MemoryPractice.practiceTarget(saved, listOf(first, second), null)?.key)
        assertEquals(second.key, MemoryPractice.practiceTarget(saved, listOf(first, second), second.key)?.key)
        assertEquals(second.key, MemoryPractice.practiceTarget(saved, emptyList(), null)?.key)
        assertEquals(first.key, MemoryPractice.practiceTarget(saved, listOf(first), "99-1-1")?.key)
        assertNull(MemoryPractice.practiceTarget(emptyList(), emptyList(), null))
    }
}
