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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class ReadingLogTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val utc: ZoneId = ZoneOffset.UTC

    private fun tempFile(): File = File(temp.newFolder(), "user.json")

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(43, "John", "John", "NT", "Gospel", 21)
    )

    private fun ts(iso: String): Long = Instant.parse(iso).toEpochMilli()

    @Test
    fun jsonRoundtripSkipsMalformedEntriesAndNormalisesSource() {
        val entries = listOf(
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 3, ReadingLogEntry.SOURCE_READER, 100L),
            ReadingLogEntry(LocalDate.of(2026, 12, 10), 19, 23, ReadingLogEntry.SOURCE_MANUAL, 50L)
        )
        val array = ReadingLogModel.toJsonArray(entries)
        assertEquals(2, array.length())
        assertEquals(entries, ReadingLogModel.parse(array))

        val mixed = JSONArray()
            .put(JSONObject().put("date", "2026-12-21").put("book", 43).put("chapter", 3).put("source", "reader").put("added", 9))
            .put(JSONObject().put("date", "2026-12-20").put("book", 43).put("chapter", 4).put("source", "weird").put("added", -3))
            .put(JSONObject().put("date", "bad-date").put("book", 43).put("chapter", 5))
            .put(JSONObject().put("date", "2026-12-20").put("book", 0).put("chapter", 1))
            .put(JSONObject().put("date", "2026-12-20").put("book", 67).put("chapter", 1))
            .put(JSONObject().put("date", "2026-12-20").put("book", 1).put("chapter", 0))
            .put("junk")
        val parsed = ReadingLogModel.parse(mixed)
        assertEquals(2, parsed.size)
        assertEquals(ReadingLogEntry.SOURCE_READER, parsed[0].source)
        assertEquals(ReadingLogEntry.SOURCE_MANUAL, parsed[1].source)
        assertEquals(0L, parsed[1].added)
        assertTrue(ReadingLogModel.parse(null).isEmpty())
    }

    @Test
    fun mergeAddsDatedHistoryAndPrefersReaderOverManualOverHistory() {
        val log = listOf(
            ReadingLogEntry(LocalDate.of(2026, 12, 20), 43, 3, ReadingLogEntry.SOURCE_MANUAL, 10L),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 4, ReadingLogEntry.SOURCE_MANUAL, 11L),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 4, ReadingLogEntry.SOURCE_READER, 12L),
            ReadingLogEntry(LocalDate.of(2026, 12, 19), 1, 1, ReadingLogEntry.SOURCE_HISTORY, 13L)
        )
        val history = mapOf(
            "43-3" to ts("2026-12-20T10:00:00Z"),
            "1-1" to ts("2026-12-19T10:00:00Z"),
            "19-23" to ts("2026-12-18T23:30:00Z"),
            "bad" to ts("2026-12-18T10:00:00Z"),
            "67-1" to ts("2026-12-18T10:00:00Z"),
            "43-0" to ts("2026-12-18T10:00:00Z"),
            "45-8" to 0L
        )
        val merged = ReadingLogModel.merge(log, history, utc)
        assertEquals(
            listOf(
                Triple(LocalDate.of(2026, 12, 21), 43, 4) to ReadingLogEntry.SOURCE_READER,
                Triple(LocalDate.of(2026, 12, 20), 43, 3) to ReadingLogEntry.SOURCE_MANUAL,
                Triple(LocalDate.of(2026, 12, 19), 1, 1) to ReadingLogEntry.SOURCE_HISTORY,
                Triple(LocalDate.of(2026, 12, 18), 19, 23) to ReadingLogEntry.SOURCE_HISTORY
            ),
            merged.map { Triple(it.date, it.book, it.chapter) to it.source }
        )
        assertEquals(listOf(43 to 4, 43 to 3, 1 to 1, 19 to 23), merged.map { it.book to it.chapter })
        assertTrue(merged.all { it.date in LocalDate.of(2026, 12, 18)..LocalDate.of(2026, 12, 21) })

        val historyOnly = ReadingLogModel.merge(emptyList(), mapOf("43-3" to ts("2026-12-20T10:00:00Z")), utc)
        assertEquals(1, historyOnly.size)
        assertEquals(ReadingLogEntry.SOURCE_HISTORY, historyOnly.single().source)
        assertTrue(ReadingLogModel.merge(emptyList(), emptyMap(), utc).isEmpty())
    }

    @Test
    fun compressJoinsConsecutiveChaptersAndKeepsBookOrder() {
        val entries = listOf(
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 5),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 3),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 4),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 19, 23),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 19, 24),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 1, 1),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 4)
        )
        assertEquals(
            listOf("Genesis 1", "Psalms 23–24", "John 3–5"),
            ReadingLogModel.compress(entries, books)
        )
        assertEquals(
            "Genesis 1, Psalms 23–24, John 3–5",
            ReadingLogModel.summarize(entries, books)
        )
        val gapped = listOf(
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 5),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 3)
        )
        assertEquals(listOf("John 3", "John 5"), ReadingLogModel.compress(gapped, books))
        assertEquals(
            listOf("Romans 8"),
            ReadingLogModel.compress(listOf(ReadingLogEntry(LocalDate.of(2026, 12, 21), 45, 8)), books)
        )
        assertTrue(ReadingLogModel.compress(emptyList(), books).isEmpty())
    }

    @Test
    fun daysGroupsNewestFirstWithCountsAndSummaries() {
        val entries = listOf(
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 4, ReadingLogEntry.SOURCE_READER, 2L),
            ReadingLogEntry(LocalDate.of(2026, 12, 20), 19, 23, ReadingLogEntry.SOURCE_MANUAL, 1L),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 3, ReadingLogEntry.SOURCE_MANUAL, 1L),
            ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 3, ReadingLogEntry.SOURCE_READER, 3L)
        )
        val days = ReadingLogModel.days(entries, books)
        assertEquals(2, days.size)
        assertEquals(LocalDate.of(2026, 12, 21), days[0].date)
        assertEquals("John 3–4", days[0].summary)
        assertEquals(2, days[0].chapterCount)
        assertEquals(3, days[0].entries.size)
        assertEquals(ReadingLogEntry.SOURCE_READER, days[0].entries.first { it.chapter == 3 }.source)
        assertEquals(LocalDate.of(2026, 12, 20), days[1].date)
        assertEquals("Psalms 23", days[1].summary)
        assertEquals(1, days[1].chapterCount)
    }

    @Test
    fun dayLabelAndSourceLabelsAreHumanReadable() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val today = LocalDate.of(2026, 12, 21)
            assertEquals("Today", ReadingLogModel.dayLabel(today, today))
            assertEquals("Yesterday", ReadingLogModel.dayLabel(today.minusDays(1), today))
            assertEquals("Tomorrow", ReadingLogModel.dayLabel(today.plusDays(1), today))
            assertEquals("Mon 21 Dec 2026", ReadingLogModel.dayLabel(today, LocalDate.of(2026, 12, 1)))
            assertEquals("read here", ReadingLogModel.sourceLabel(ReadingLogEntry.SOURCE_READER))
            assertEquals("added by hand", ReadingLogModel.sourceLabel(ReadingLogEntry.SOURCE_MANUAL))
            assertEquals("from earlier reading", ReadingLogModel.sourceLabel(ReadingLogEntry.SOURCE_HISTORY))
            assertEquals("added by hand", ReadingLogModel.sourceLabel("something-else"))
            assertEquals(LocalDate.of(2026, 12, 21), ReadingLogModel.parseDate(" 2026-12-21 "))
            assertNull(ReadingLogModel.parseDate("21/12/2026"))
            assertNull(ReadingLogModel.parseDate(""))
        } finally {
            Locale.setDefault(old)
        }
    }

    @Test
    fun progressUnionsHistoryAndLogAndIgnoresOutOfRangeChapters() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val progress = ReadingLogModel.buildProgress(
                books = books,
                history = listOf(1 to 1, 1 to 2, 43 to 3, 1 to 900, 99 to 1),
                entries = listOf(
                    ReadingLogEntry(LocalDate.of(2026, 12, 21), 1, 1),
                    ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 4),
                    ReadingLogEntry(LocalDate.of(2026, 12, 21), 19, 23),
                    ReadingLogEntry(LocalDate.of(2026, 12, 21), 43, 99)
                )
            )
            assertEquals(
                listOf("Genesis" to (2 to 50), "Psalms" to (1 to 150), "John" to (2 to 21)),
                progress.books.map { it.book.name to (it.chaptersRead to it.totalChapters) }
            )
            assertEquals(5, progress.chaptersRead)
            assertEquals(221, progress.totalChapters)
            assertEquals("2.3%", progress.percentLabel)
            assertEquals(0, progress.booksFinished)
            assertEquals(3, progress.booksStarted)

            val completeBooks = listOf(
                Book(1, "Genesis", "Gen", "OT", "Law", 2),
                Book(43, "John", "John", "NT", "Gospel", 21)
            )
            val full = ReadingLogModel.buildProgress(
                books = completeBooks,
                history = listOf(1 to 1, 1 to 2) + (1..21).map { 43 to it },
                entries = emptyList()
            )
            assertEquals(23, full.chaptersRead)
            assertEquals(23, full.totalChapters)
            assertEquals("100.0%", full.percentLabel)
            assertEquals(2, full.booksFinished)
            assertTrue(full.books.all { it.complete })
            assertEquals(1f, full.books[0].fraction)
        } finally {
            Locale.setDefault(old)
        }
    }

    @Test
    fun statsCombineDatedLogWithActivityDaysAndHistory() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val today = LocalDate.of(2026, 12, 21)
            val history = mapOf("43-3" to ts("2026-12-20T10:00:00Z"))
            val entries = listOf(
                ReadingLogEntry(LocalDate.of(2026, 12, 21), 45, 8, ReadingLogEntry.SOURCE_MANUAL, 1L),
                ReadingLogEntry(LocalDate.of(2026, 12, 21), 45, 9, ReadingLogEntry.SOURCE_READER, 2L),
                ReadingLogEntry(LocalDate.of(2026, 11, 30), 1, 1, ReadingLogEntry.SOURCE_MANUAL, 3L),
                ReadingLogEntry(LocalDate.of(2025, 12, 31), 45, 7, ReadingLogEntry.SOURCE_MANUAL, 4L)
            )
            val activity = listOf("2026-12-19", "2026-12-20", "2026-12-21")
            val statsBooks = books + Book(45, "Romans", "Romans", "NT", "Epistle", 16)
            val stats = ReadingLogModel.stats(statsBooks, history, entries, activity, today, utc)
            assertEquals(3, stats.daysThisMonth)
            assertEquals(3, stats.chaptersThisMonth)
            assertEquals(4, stats.daysThisYear)
            assertEquals(4, stats.chaptersThisYear)
            assertEquals(5, stats.totalDays)
            assertEquals(3, stats.currentStreak)
            assertEquals(3, stats.bestStreak)
            assertEquals(5, stats.totalChaptersLogged)
            assertEquals(0, stats.booksFinished)
            assertEquals("2.1%", stats.biblePercentLabel)

            val nextDay = ReadingLogModel.stats(statsBooks, history, entries, activity, LocalDate.of(2026, 12, 22), utc)
            assertEquals(3, nextDay.currentStreak)
            assertEquals(4, nextDay.daysThisYear)

            val days = setOf(today, today.minusDays(1), today.minusDays(3))
            assertEquals(2, ReadingLogModel.streak(days, today))
            assertEquals(0, ReadingLogModel.streak(emptySet(), today))
            assertEquals(0, ReadingLogModel.streak(setOf(today.minusDays(2)), today))
            assertEquals(1, ReadingLogModel.streak(setOf(today.minusDays(1)), today))

        } finally {
            Locale.setDefault(old)
        }
    }

    @Test
    fun recordReadWritesChapterLogOncePerDayAndPersists() {
        val file = tempFile()
        val store = UserStore(file)
        val today = LocalDate.now()
        store.recordRead(43, 3)
        store.recordRead(43, 3)
        store.recordRead(43, 4)
        assertEquals(2, store.readingLog.size)
        assertTrue(store.readingLog.all { it.date == today && it.source == ReadingLogEntry.SOURCE_READER })
        assertEquals(listOf(3, 4), store.readingLog.map { it.chapter }.sorted())

        val merged = store.readingLogEntries()
        assertEquals("history and log should merge without duplicates", 2, merged.size)
        assertEquals(listOf(3, 4), merged.map { it.chapter })
        assertTrue(merged.all { it.source == ReadingLogEntry.SOURCE_READER && it.date == today })

        val reopened = UserStore(file)
        assertNull(reopened.readError)
        assertEquals(2, reopened.readingLog.size)
        assertEquals(2, reopened.readingLogEntries().size)
        assertTrue(reopened.activityDays.containsKey(today.toString()))
    }

    @Test
    fun manualReadingMarksDayAsReadCanBeRemovedAndPersists() {
        val file = tempFile()
        val store = UserStore(file)
        val day = LocalDate.of(2026, 12, 10)
        assertTrue(store.addManualReading(day, 19, 23))
        assertFalse("same day/book/chapter is deduped", store.addManualReading(day, 19, 23))
        assertFalse(store.addManualReading(day, 0, 1))
        assertFalse(store.addManualReading(day, 1, 0))
        assertTrue("manual reading counts as a reading day", store.activityDays.containsKey(day.toString()))

        val entries = store.readingLogEntries()
        assertEquals(1, entries.size)
        assertEquals(day, entries.single().date)
        assertEquals(19, entries.single().book)
        assertEquals(23, entries.single().chapter)
        assertEquals(ReadingLogEntry.SOURCE_MANUAL, entries.single().source)

        val reopened = UserStore(file)
        assertEquals(1, reopened.readingLog.size)
        assertTrue(reopened.activityDays.containsKey(day.toString()))
        assertTrue(reopened.removeManualReading(day, 19, 23))
        assertFalse(reopened.removeManualReading(day, 19, 23))
        assertTrue(reopened.readingLog.isEmpty())
        assertTrue(reopened.readingLogEntries().isEmpty())
        assertFalse(
            "removing the only hand-added entry drops the day marker it created",
            reopened.activityDays.containsKey(day.toString())
        )
        assertTrue(UserStore(file).readingLog.isEmpty())
        assertFalse(UserStore(file).activityDays.containsKey(day.toString()))

        reopened.recordRead(43, 3)
        assertFalse(reopened.removeManualReading(LocalDate.now(), 43, 3))
        assertEquals(1, reopened.readingLog.size)
    }

    private fun manualStore(
        day: LocalDate,
        entries: List<Triple<Int, Int, Long>>,
        marker: Long? = entries.minOfOrNull { it.third }
    ): Pair<File, UserStore> {
        val file = tempFile()
        val root = JSONObject()
        if (marker != null) root.put("activityDays", JSONObject().put(day.toString(), marker))
        root.put(
            "readingLog",
            JSONArray().apply {
                entries.forEach { (book, chapter, added) ->
                    put(
                        JSONObject()
                            .put("date", day.toString())
                            .put("book", book)
                            .put("chapter", chapter)
                            .put("source", ReadingLogEntry.SOURCE_MANUAL)
                            .put("added", added)
                    )
                }
            }
        )
        file.writeText(root.toString())
        return file to UserStore(file)
    }

    @Test
    fun removingManualEntriesInEitherOrderClearsTheDayMarkerDeterministically() {
        val day = LocalDate.of(2026, 12, 10)
        val entries = listOf(Triple(19, 23, 1_000L), Triple(19, 24, 2_000L))

        val (fileA, storeA) = manualStore(day, entries)
        assertEquals(1_000L, storeA.activityDays[day.toString()])
        assertTrue(storeA.removeManualReading(day, 19, 23))
        assertEquals(2_000L, storeA.activityDays[day.toString()])
        assertEquals(1, storeA.readingLog.size)
        val reopenedA = UserStore(fileA)
        assertEquals(2_000L, reopenedA.activityDays[day.toString()])
        assertTrue(reopenedA.removeManualReading(day, 19, 24))
        assertTrue(reopenedA.readingLog.isEmpty())
        assertTrue(reopenedA.readingLogEntries().isEmpty())
        assertFalse(reopenedA.activityDays.containsKey(day.toString()))
        assertTrue(UserStore(fileA).activityDays.isEmpty())

        val (fileB, storeB) = manualStore(day, entries)
        assertTrue(storeB.removeManualReading(day, 19, 24))
        assertEquals(1_000L, storeB.activityDays[day.toString()])
        assertTrue(storeB.removeManualReading(day, 19, 23))
        assertTrue(storeB.readingLog.isEmpty())
        assertFalse(storeB.activityDays.containsKey(day.toString()))
        assertTrue(UserStore(fileB).activityDays.isEmpty())

        for (firstRemoved in listOf(23, 24)) {
            val (_, sameMs) = manualStore(day, listOf(Triple(19, 23, 1_000L), Triple(19, 24, 1_000L)))
            assertTrue(sameMs.removeManualReading(day, 19, firstRemoved))
            assertTrue(sameMs.activityDays.containsKey(day.toString()))
            val other = if (firstRemoved == 23) 24 else 23
            assertTrue(sameMs.removeManualReading(day, 19, other))
            assertFalse(sameMs.activityDays.containsKey(day.toString()))
            assertTrue(sameMs.readingLog.isEmpty())
        }
    }

    @Test
    fun removingFirstOfThreeManualEntriesHandsMarkerToEarliestRemaining() {
        val day = LocalDate.of(2026, 12, 10)
        val (_, store) = manualStore(
            day,
            listOf(Triple(19, 23, 5_000L), Triple(19, 24, 3_000L), Triple(19, 25, 4_000L))
        )
        assertEquals(3_000L, store.activityDays[day.toString()])
        assertTrue(store.removeManualReading(day, 19, 24))
        assertEquals(4_000L, store.activityDays[day.toString()])
        assertTrue(store.removeManualReading(day, 19, 23))
        assertEquals(4_000L, store.activityDays[day.toString()])
        assertTrue(store.removeManualReading(day, 19, 25))
        assertFalse(store.activityDays.containsKey(day.toString()))
        assertTrue(store.readingLog.isEmpty())
    }

    @Test
    fun legacyDayMarkerNotMatchingManualEntriesIsLeftUntouched() {
        val day = LocalDate.of(2026, 12, 10)
        val (file, store) = manualStore(day, listOf(Triple(19, 23, 1_000L)), marker = 7_777L)
        assertTrue(store.removeManualReading(day, 19, 23))
        assertTrue(store.readingLog.isEmpty())
        assertEquals(7_777L, store.activityDays[day.toString()])
        assertEquals(7_777L, UserStore(file).activityDays[day.toString()])
    }

    @Test
    fun removingManualEntryKeepsDayWhenInAppReadingOrHistoryRemains() {
        val file = tempFile()
        val store = UserStore(file)
        val today = LocalDate.now()
        store.recordRead(43, 3)
        assertTrue(store.addManualReading(today, 1, 1))
        assertTrue(store.removeManualReading(today, 1, 1))
        assertTrue(store.activityDays.containsKey(today.toString()))
        assertTrue(store.readingLogEntries().any { it.book == 43 && it.chapter == 3 })

        val historyFile = tempFile()
        val day = LocalDate.of(2026, 12, 10)
        historyFile.writeText(
            JSONObject()
                .put("history", JSONObject().put("43-3", ts("2026-12-10T09:00:00Z")))
                .toString()
        )
        val historyStore = UserStore(historyFile)
        assertTrue(historyStore.addManualReading(day, 19, 23))
        assertTrue(historyStore.activityDays.containsKey(day.toString()))
        assertTrue(historyStore.removeManualReading(day, 19, 23))
        // The history entry falls on the same UTC date; use the system zone to
        // mirror the store's own merge check.
        val sameLocalDay = historyStore.readingLogEntries().any {
            it.book == 43 && it.chapter == 3 && it.date == day
        }
        assertEquals(sameLocalDay, historyStore.activityDays.containsKey(day.toString()))
        assertTrue(historyStore.readingLogEntries().any { it.book == 43 && it.chapter == 3 })
        assertFalse(historyStore.readingLogEntries().any { it.book == 19 && it.chapter == 23 })
    }

    @Test
    fun inAppReadingAfterManualEntrySameDayDoesNotDuplicate() {
        val file = tempFile()
        val store = UserStore(file)
        val today = LocalDate.now()
        assertTrue(store.addManualReading(today, 43, 3))
        store.recordRead(43, 3)
        assertEquals(1, store.readingLog.size)
        assertEquals(ReadingLogEntry.SOURCE_MANUAL, store.readingLog.single().source)
        assertEquals(1, store.readingLogEntries().size)
    }

    @Test
    fun storeProgressAndStatsUseHistoryAndLogTogether() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val file = tempFile()
            val historyDay = LocalDate.of(2026, 12, 20)
            file.writeText(
                JSONObject()
                    .put(
                        "history",
                        JSONObject()
                            .put("1-1", ts("2026-12-20T10:00:00Z"))
                            .put("43-3", ts("2026-12-21T08:00:00Z"))
                    )
                    .toString()
            )
            val store = UserStore(file)
            assertEquals(
                setOf(1 to 1, 43 to 3),
                ReadingLogModel.historyPairs(store.history.toMap()).toSet()
            )
            assertTrue(store.addManualReading(LocalDate.of(2026, 12, 21), 19, 23))

            val progress = store.readingProgress(books)
            assertEquals(3, progress.chaptersRead)
            assertEquals(221, progress.totalChapters)
            assertEquals("1.4%", progress.percentLabel)

            val entries = store.readingLogEntries()
            assertTrue(entries.any {
                it.book == 1 && it.chapter == 1 && it.source == ReadingLogEntry.SOURCE_HISTORY && it.date == historyDay
            })
            assertTrue(entries.any { it.book == 19 && it.chapter == 23 && it.source == ReadingLogEntry.SOURCE_MANUAL })
            assertTrue(entries.any {
                it.book == 43 && it.chapter == 3 && it.source == ReadingLogEntry.SOURCE_HISTORY
            })

            val stats = store.readingStats(books, LocalDate.of(2026, 12, 21), utc)
            assertEquals(2, stats.daysThisMonth)
            assertEquals(3, stats.chaptersThisMonth)
            assertEquals(2, stats.daysThisYear)
            assertEquals(3, stats.chaptersThisYear)
            assertEquals(2, stats.totalDays)
            assertEquals(2, stats.currentStreak)
            assertEquals(2, stats.bestStreak)
            assertEquals(3, stats.totalChaptersLogged)
            assertEquals("1.4%", stats.biblePercentLabel)
        } finally {
            Locale.setDefault(old)
        }
    }

    @Test
    fun readingLogAndMemoryTravelInBackupAndMalformedLogEntriesAreSkipped() {
        val source = UserStore(tempFile())
        val manualDay = LocalDate.of(2026, 12, 10)
        source.recordRead(43, 3)
        assertTrue(source.addManualReading(manualDay, 19, 23))
        assertTrue(source.addMemoryVerse(43, 3, 16, null, "KJV"))
        val exported = source.exportJson()
        val root = JSONObject(exported)
        assertEquals(2, root.getJSONArray("readingLog").length())
        assertEquals(1, root.getJSONObject("memoryVerses").length())

        val target = UserStore(tempFile())
        assertTrue(target.importJson(exported))
        assertEquals(2, target.readingLog.size)
        assertEquals(1, target.memoryVerses.size)
        assertTrue(target.readingLog.any {
            it.date == manualDay && it.book == 19 && it.chapter == 23 && it.source == ReadingLogEntry.SOURCE_MANUAL
        })
        assertTrue(
            target.activityDays.containsKey(manualDay.toString()) ||
                target.readingLog.any { it.date == manualDay }
        )

        val partial = UserStore(tempFile())
        assertTrue(
            partial.importJson(
                """{"readingLog":[
                    {"date":"2026-12-10","book":19,"chapter":23,"source":"manual","added":5},
                    {"date":"nope","book":1,"chapter":1},
                    {"date":"2026-12-10","book":0,"chapter":1},
                    {"date":"2026-12-10","book":1,"chapter":0},
                    "junk"
                ]}"""
            )
        )
        assertEquals(1, partial.readingLog.size)
        assertEquals(19, partial.readingLog.single().book)
        assertEquals(23, partial.readingLog.single().chapter)
        assertEquals(ReadingLogEntry.SOURCE_MANUAL, partial.readingLog.single().source)
    }
}
