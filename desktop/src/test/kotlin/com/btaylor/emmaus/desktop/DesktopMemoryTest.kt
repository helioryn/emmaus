package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopMemoryTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-memory-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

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
        val queue = MemorySchedule.dueQueue(listOf(next), today)
        assertEquals(listOf(next), queue)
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
        assertEquals("Due in 3 days", MemorySchedule.dueLabel(
            newVerse.copy(due = today.plusDays(3)), today
        ))
        assertEquals("Due yesterday", MemorySchedule.dueLabel(
            newVerse.copy(due = today.minusDays(1)), today
        ))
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
        assertEquals(2, MemorySchedule.reviewStreak(listOf("not-a-date", today.toString(), today.minusDays(1).toString()), today))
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
        assertEquals(emptyList(), MemoryPrompt.words("   "))
    }

    @Test
    fun renderFirstLettersPeekWordsAndFullVerse() {
        val text = "For God so loved. He gave his Son!"
        assertEquals(
            "F__ G__ s_ l____. H_ g___ h__ S__!",
            MemoryPrompt.render(text, RevealStage.FIRST_LETTERS)
        )
        assertEquals(
            "For G__ s_ l____. He g___ h__ S__!",
            MemoryPrompt.render(text, RevealStage.PEEK_WORDS)
        )
        assertEquals(text, MemoryPrompt.render(text, RevealStage.FULL))
        assertEquals("  Padded text  ".trim(), MemoryPrompt.render("  Padded text  ", RevealStage.FULL))
        assertEquals(RevealStage.PEEK_WORDS, MemoryPrompt.nextStage(RevealStage.FIRST_LETTERS))
        assertEquals(RevealStage.FULL, MemoryPrompt.nextStage(RevealStage.PEEK_WORDS))
        assertEquals(RevealStage.FULL, MemoryPrompt.nextStage(RevealStage.FULL))
        assertEquals("First-letter prompt for John 3:16", MemoryPrompt.accessibilityLabel("John 3:16", RevealStage.FIRST_LETTERS))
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
        assertEquals(
            listOf("gods", "love", "world"),
            MemoryRecall.normalizeWords("God's  love, world!")
        )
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
        val restored = DesktopMemory.fromJson(DesktopMemory.toJson(verse), today)
        assertEquals(verse, restored)

        val range = MemoryVerse(50, 4, 6, 7, "BSB", 10L, today, intervalDays = 1, reps = 1, lastReviewed = today)
        val rangeRestored = DesktopMemory.fromJson(DesktopMemory.toJson(range), today)
        assertEquals(range, rangeRestored)
        assertEquals("50-4-6-7", rangeRestored?.key)

        assertNull(DesktopMemory.fromJson(JSONObject().put("book", 0).put("chapter", 1).put("verse", 1).put("translation", "KJV"), today))
        assertNull(DesktopMemory.fromJson(JSONObject().put("book", 67).put("chapter", 1).put("verse", 1).put("translation", "KJV"), today))
        assertNull(DesktopMemory.fromJson(JSONObject().put("book", 1).put("chapter", 0).put("verse", 1).put("translation", "KJV"), today))
        assertNull(DesktopMemory.fromJson(JSONObject().put("book", 1).put("chapter", 1).put("verse", 0).put("translation", "KJV"), today))
        assertNull(DesktopMemory.fromJson(JSONObject().put("book", 1).put("chapter", 1).put("verse", 3).put("endVerse", 2).put("translation", "KJV"), today))
        assertNull(DesktopMemory.fromJson(JSONObject().put("book", 1).put("chapter", 1).put("verse", 1).put("translation", "  "), today))

        val fallback = assertNotNull(
            DesktopMemory.fromJson(
                JSONObject()
                    .put("book", 1).put("chapter", 1).put("verse", 1)
                    .put("translation", "KJV").put("due", "not-a-date")
                    .put("intervalDays", -5).put("reps", -2).put("lapses", -1)
                    .put("added", -9),
                today
            )
        )
        assertEquals(today, fallback.due)
        assertEquals(0, fallback.intervalDays)
        assertEquals(0, fallback.reps)
        assertEquals(0, fallback.lapses)
        assertEquals(0L, fallback.added)

        val root = JSONObject()
            .put("wrong-key", DesktopMemory.toJson(verse))
            .put("bad", JSONObject().put("book", 99))
            .put("text", "nope")
            .put("arr", JSONArray())
        val parsed = DesktopMemory.parseVerses(root, today)
        assertEquals(setOf("43-3-16"), parsed.keys)
        assertEquals(verse, parsed["43-3-16"])
        assertTrue(DesktopMemory.parseVerses(null, today).isEmpty())

        val days = JSONObject()
            .put("2026-12-21", 100L)
            .put("2026-12-20", 50L)
            .put("not-a-date", 99L)
            .put("2026-12-19", 0L)
        assertEquals(
            mapOf("2026-12-21" to 100L, "2026-12-20" to 50L),
            DesktopMemory.parseReviewDays(days)
        )
        assertEquals(days.keys().asSequence().count { it != "not-a-date" && it != "2026-12-19" }, DesktopMemory.parseReviewDays(days).size)
        assertEquals(
            mapOf("2026-12-21" to 100L),
            DesktopMemory.parseReviewDays(DesktopMemory.toReviewDaysJson(mapOf("2026-12-21" to 100L)))
        )
    }

    @Test
    fun storePersistsMemoryVersesReviewsAndStreak() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertTrue(store.addMemoryVerse(43, 3, 16, null, "KJV", today))
        assertFalse(store.addMemoryVerse(43, 3, 16, null, "BSB", today), "duplicate is ignored")
        assertFalse(store.addMemoryVerse(0, 1, 1, null, "KJV", today))
        assertFalse(store.addMemoryVerse(1, 1, 1, null, "   ", today))
        assertFalse(store.addMemoryVerse(43, 3, 10, 9, "KJV", today))
        assertFalse(store.addMemoryVerse(1, 1, 1, 20, "KJV", today), "ranges are capped at ${DesktopMemory.MAX_RANGE_VERSES} verses")
        assertTrue(store.addMemoryVerse(50, 4, 6, 7, "BSB", today))

        assertEquals(2, store.memoryVerses.size)
        assertEquals(listOf("43-3-16", "50-4-6-7"), store.memoryDue(today).map { it.key })
        assertEquals(2, store.memoryDue(today).size)
        assertEquals(0, store.memoryReviewedToday(today))
        assertEquals(0, store.memoryReviewStreak(today))

        val reviewed = assertNotNull(store.reviewMemoryVerse("43-3-16", MemoryGrade.GOOD, today))
        assertEquals(today.plusDays(1), reviewed.due)
        assertEquals(1, reviewed.reps)
        assertEquals(1, store.memoryReviewedToday(today))
        assertEquals(1, store.memoryReviewStreak(today))
        assertEquals(listOf("50-4-6-7"), store.memoryDue(today).map { it.key })
        assertNull(store.reviewMemoryVerse("99-1-1", MemoryGrade.GOOD, today))

        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertEquals(2, reopened.memoryVerses.size)
        val persisted = assertNotNull(reopened.memoryVerse(43, 3, 16))
        assertEquals("KJV", persisted.translation)
        assertEquals(today.plusDays(1), persisted.due)
        assertEquals(1, persisted.reps)
        assertEquals(today, persisted.lastReviewed)
        assertEquals(today, reopened.memoryVerse(50, 4, 6, 7)?.due)
        assertTrue(reopened.memoryReviewDays.containsKey(today.toString()))
        assertEquals(1, reopened.memoryReviewStreak(today))

        // Toggle used by the reader verse action bar.
        assertFalse(reopened.toggleMemoryVerse(43, 3, 16, "KJV"))
        assertNull(reopened.memoryVerse(43, 3, 16))
        assertTrue(reopened.toggleMemoryVerse(43, 3, 16, "KJV"))
        assertEquals("KJV", reopened.memoryVerse(43, 3, 16)?.translation)

        assertTrue(reopened.removeMemoryVerse(50, 4, 6, 7))
        assertFalse(reopened.removeMemoryVerse(50, 4, 6, 7))
        assertNull(DesktopUserStore(file).memoryVerse(50, 4, 6, 7))
    }

    @Test
    fun memoryDataIsIncludedInBackupAndImportSummary() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.addMemoryVerse(43, 3, 16, null, "KJV", today)
        store.reviewMemoryVerse("43-3-16", MemoryGrade.GOOD, today)
        val exported = store.exportJson()
        val root = JSONObject(exported)
        assertTrue(root.has("memoryVerses"))
        assertTrue(root.has("memoryReviewDays"))
        assertTrue(root.has("readingLog"))
        assertEquals(1, root.getJSONObject("memoryVerses").length())
        assertEquals("KJV", root.getJSONObject("memoryVerses").getJSONObject("43-3-16").getString("translation"))
        assertTrue(root.getJSONObject("memoryReviewDays").has(today.toString()))

        val parsed = assertNotNull(DesktopBackup.parse(exported) as? BackupParse.Valid)
        val summary = parsed.summary
        assertEquals(1, summary.memoryVerses)
        assertEquals(0, summary.readingLog)
        assertTrue(summary.line().contains("1 memory verse"))
        assertTrue(summary.line().contains("0 reading entries"))

        val target = DesktopUserStore(tempFile())
        val result = target.importJson(exported)
        assertTrue(result.ok, result.message)
        assertEquals(1, target.memoryVerses.size)
        assertEquals("KJV", target.memoryVerse(43, 3, 16)?.translation)
        assertTrue(target.memoryReviewDays.containsKey(today.toString()))

        // New keys are validated as the right JSON shape.
        val badObject = DesktopBackup.parse("""{"memoryVerses":[]}""")
        assertTrue(badObject is BackupParse.Invalid && badObject.message.contains("memoryVerses"))
        val badArray = DesktopBackup.parse("""{"readingLog":{}}""")
        assertTrue(badArray is BackupParse.Invalid && badArray.message.contains("readingLog"))
        val badDays = DesktopBackup.parse("""{"memoryReviewDays":"oops"}""")
        assertTrue(badDays is BackupParse.Invalid && badDays.message.contains("memoryReviewDays"))

        // A backup holding only memory keys still parses, and malformed entries are skipped.
        val partial = DesktopUserStore(tempFile())
        val importResult = partial.importJson(
            """{"memoryVerses":{"ok":{"book":43,"chapter":3,"verse":16,"translation":"BSB","due":"2026-12-22"},"bad":{"book":0}}}"""
        )
        assertTrue(importResult.ok, importResult.message)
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
                easy.intervalDays > good.intervalDays,
                "interval $interval: easy ${easy.intervalDays} should exceed good ${good.intervalDays}"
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
        // Valid single verse and valid range.
        assertNull(
            DesktopMemory.validateReference(john, 3, 16, null, "KJV", true) { it in present }
        )
        assertNull(
            DesktopMemory.validateReference(john, 3, 16, 17, "KJV", true) { it in present }
        )
        // Out-of-range verse is rejected with a clear message, not saved to wedge the queue.
        val missing = DesktopMemory.validateReference(john, 3, 999, null, "KJV", true) { it in present }
        assertNotNull(missing)
        assertTrue(missing.contains("John 3:999"), "message was: $missing")
        assertTrue(missing.contains("KJV"), "message was: $missing")
        val missingRange = assertNotNull(
            DesktopMemory.validateReference(john, 3, 16, 18, "KJV", true) { it in present }
        )
        assertTrue(missingRange.contains("John 3:16–18"), "message was: $missingRange")
        // Uninstalled translation is rejected before any lookup.
        val uninstalled = assertNotNull(
            DesktopMemory.validateReference(john, 3, 16, null, "WEB", translationInstalled = false) {
                error("should not look up verses for an uninstalled translation")
            }
        )
        assertTrue(uninstalled.contains("WEB"), "message was: $uninstalled")
        assertTrue(uninstalled.contains("isn't installed"), "message was: $uninstalled")
        // Structural problems.
        assertTrue(
            assertNotNull(DesktopMemory.validateReference(null, 1, 1, null, "KJV", true) { true })
                .contains("book")
        )
        assertTrue(
            assertNotNull(DesktopMemory.validateReference(john, 22, 1, null, "KJV", true) { true })
                .contains("21 chapters")
        )
        assertTrue(
            assertNotNull(DesktopMemory.validateReference(john, 3, 0, null, "KJV", true) { true })
                .contains("verse number")
        )
        assertTrue(
            assertNotNull(DesktopMemory.validateReference(john, 3, 10, 9, "KJV", true) { true })
                .contains("range")
        )
        assertTrue(
            assertNotNull(
                DesktopMemory.validateReference(john, 3, 1, 1 + DesktopMemory.MAX_RANGE_VERSES, "KJV", true) { true }
            ).contains("shorter range")
        )
    }

    @Test
    fun loadVerseTextDistinguishesReadyFallbackAndMissing() {
        val stored = DesktopMemory.loadVerseText("BSB") { code ->
            if (code == "BSB") "For God so loved the world" else null
        }
        assertEquals(VerseText.Ready("For God so loved the world", "BSB", fallbackFrom = null), stored)

        // Stored pack missing: fall back to KJV and say so honestly.
        val fallback = DesktopMemory.loadVerseText("WEB") { code ->
            if (code == "KJV") "  For God so loved the world  " else null
        }
        assertEquals(
            VerseText.Ready("For God so loved the world", "KJV", fallbackFrom = "WEB"),
            fallback
        )

        // Blank text counts as missing; both translations missing is Missing.
        val blank = DesktopMemory.loadVerseText("WEB") { code ->
            if (code == "KJV") "   " else ""
        }
        assertEquals(VerseText.Missing, blank)
        val missing = DesktopMemory.loadVerseText("KJV") { null }
        assertEquals(VerseText.Missing, missing)
        // No pointless second read when the stored translation is already KJV.
        val reads = mutableListOf<String>()
        DesktopMemory.loadVerseText("KJV") { code ->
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
        assertEquals(first.key, DesktopMemory.practiceTarget(saved, listOf(first, second), null)?.key)
        // Grading the default due verse Good removes it from today's due queue,
        // so practice moves to the next due verse and its state resets.
        assertEquals(second.key, DesktopMemory.practiceTarget(saved, listOf(second), null)?.key)
        // Grading it Again moves it to the back of today's queue, so the key still changes.
        assertEquals(second.key, DesktopMemory.practiceTarget(saved, listOf(second, first), null)?.key)
        // A chip choice stays pinned while that verse exists.
        assertEquals(second.key, DesktopMemory.practiceTarget(saved, listOf(first), second.key)?.key)
        // A removed choice falls back to the due queue, then to the first saved verse.
        assertEquals(first.key, DesktopMemory.practiceTarget(saved, listOf(first), "gone-key")?.key)
        assertEquals(second.key, DesktopMemory.practiceTarget(saved, emptyList(), null)?.key)
        assertNull(DesktopMemory.practiceTarget(emptyList(), emptyList(), null))
    }
}
