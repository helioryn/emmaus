import XCTest
@testable import Emmaus

/// Memory practice schedule/prompt validation and the reading log's
/// day-marker ownership rules, matching the desktop and Android tests.
final class MemoryReadingTests: XCTestCase {
    private let books = [
        Book(id: 1, name: "Genesis", short: "Gen", osis: "Gen", testament: "OT", genre: "Law", chapters: 50, sort: 1),
        Book(id: 19, name: "Psalms", short: "Ps", osis: "Ps", testament: "OT", genre: "Poetry", chapters: 150, sort: 19),
        Book(id: 43, name: "John", short: "John", osis: "John", testament: "NT", genre: "Gospel", chapters: 21, sort: 43),
        Book(id: 45, name: "Romans", short: "Romans", osis: "Rom", testament: "NT", genre: "Epistle", chapters: 16, sort: 45),
        Book(id: 50, name: "Philippians", short: "Phil", osis: "Phil", testament: "NT", genre: "Epistle", chapters: 4, sort: 50)
    ]

    private let today = "2026-12-21"

    private func makeStore() throws -> (UserStore, URL) {
        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("emmaus-memory-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: dir) }
        let file = dir.appendingPathComponent("user.db")
        return (UserStore(path: file), file)
    }

    // MARK: - Schedule

    func testNewVerseIsDueTodayAndStartsUnreviewed() {
        let verse = MemorySchedule.newVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", today: today, now: 100)
        XCTAssertEqual(verse.due, today)
        XCTAssertEqual(verse.intervalDays, 0)
        XCTAssertEqual(verse.reps, 0)
        XCTAssertEqual(verse.lapses, 0)
        XCTAssertNil(verse.lastReviewed)
        XCTAssertTrue(verse.isNew)
        XCTAssertTrue(MemorySchedule.isDue(verse, today: today))
        XCTAssertEqual(verse.key, "43-3-16")
        XCTAssertEqual(verse.label(books: books), "John 3:16")
        XCTAssertEqual(MemorySchedule.dueLabel(verse, today: today), "New · due today")
    }

    func testAgainKeepsVerseDueTodayWithoutPunishment() {
        let verse = MemorySchedule.newVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", today: today)
        let next = MemorySchedule.next(verse, grade: .again, today: today)
        XCTAssertEqual(next.due, today)
        XCTAssertTrue(MemorySchedule.isDue(next, today: today))
        XCTAssertEqual(next.intervalDays, 0)
        XCTAssertEqual(next.lapses, 1)
        XCTAssertEqual(next.reps, 0)
        XCTAssertEqual(next.lastReviewed, today)
        XCTAssertEqual(MemorySchedule.dueLabel(next, today: today), "Reviewed today")
    }

    func testGoodGrowsOneThenThreeThenDoublesAndIsCapped() {
        var verse = MemorySchedule.newVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", today: today)
        verse = MemorySchedule.next(verse, grade: .good, today: today)
        XCTAssertEqual(verse.intervalDays, 1)
        XCTAssertEqual(verse.due, "2026-12-22")
        XCTAssertEqual(verse.reps, 1)
        XCTAssertFalse(MemorySchedule.isDue(verse, today: today))
        XCTAssertEqual(MemorySchedule.dueLabel(verse, today: today), "Due tomorrow")

        verse = MemorySchedule.next(verse, grade: .good, today: "2026-12-22")
        XCTAssertEqual(verse.intervalDays, 3)
        XCTAssertEqual(verse.due, "2026-12-25")
        XCTAssertEqual(verse.reps, 2)

        verse = MemorySchedule.next(verse, grade: .good, today: "2026-12-25")
        XCTAssertEqual(verse.intervalDays, 6)

        var far = verse
        far.intervalDays = 300
        let capped = MemorySchedule.next(far, grade: .good, today: today)
        XCTAssertEqual(capped.intervalDays, MemorySchedule.maxIntervalDays)
    }

    func testEasyStartsAtFourDaysThenGrowsByTwoAndAHalf() {
        var verse = MemorySchedule.newVerse(book: 45, chapter: 8, verse: 28, translation: "BSB", today: today)
        verse = MemorySchedule.next(verse, grade: .easy, today: today)
        XCTAssertEqual(verse.intervalDays, 4)
        XCTAssertEqual(verse.due, "2026-12-25")
        verse = MemorySchedule.next(verse, grade: .easy, today: "2026-12-25")
        XCTAssertEqual(verse.intervalDays, 10)
        verse = MemorySchedule.next(verse, grade: .easy, today: "2027-01-04")
        XCTAssertEqual(verse.intervalDays, 25)

        // Easy is always more generous than Good for positive intervals.
        for interval in [1, 2, 3, 6, 12, 30, 120] {
            var base = MemoryVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", due: today)
            base.intervalDays = interval
            base.reps = 3
            let good = MemorySchedule.next(base, grade: .good, today: today)
            let easy = MemorySchedule.next(base, grade: .easy, today: today)
            XCTAssertGreaterThan(easy.intervalDays, good.intervalDays, "interval \(interval)")
            XCTAssertGreaterThanOrEqual(easy.intervalDays, MemorySchedule.firstEasyDays)
        }
    }

    func testDueQueueOrdersEarlierDueFirstAndReviewedTodayLast() {
        let newVerse = MemorySchedule.newVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", today: today)
        let reviewed = MemorySchedule.next(
            MemorySchedule.newVerse(book: 1, chapter: 1, verse: 1, translation: "KJV", today: today),
            grade: .again, today: today
        )
        var overdue = MemorySchedule.newVerse(book: 19, chapter: 23, verse: 1, translation: "KJV", today: today)
        overdue.due = "2026-12-19"
        var future = MemorySchedule.newVerse(book: 45, chapter: 8, verse: 28, translation: "KJV", today: today)
        future.due = "2026-12-22"
        let queue = MemorySchedule.dueQueue([newVerse, reviewed, overdue, future], today: today)
        XCTAssertEqual(queue.map { $0.key }, [overdue.key, newVerse.key, reviewed.key])
        XCTAssertEqual(MemorySchedule.reviewedTodayCount([newVerse, reviewed, overdue], today: today), 1)
        XCTAssertEqual(MemorySchedule.dueLabel(overdue, today: today), "Due 2 days ago")
    }

    func testReviewStreakCountsConsecutiveDaysEndingTodayOrYesterday() {
        let days: Set<String> = ["2026-12-21", "2026-12-20", "2026-12-19", "2026-12-16"]
        XCTAssertEqual(MemorySchedule.reviewStreak(days, today: today), 3)
        XCTAssertEqual(MemorySchedule.reviewStreak(Set(["2026-12-20", "2026-12-19", "2026-12-16"]), today: today), 2)
        XCTAssertEqual(MemorySchedule.reviewStreak(Set(["not-a-date", "2026-12-21", "2026-12-20"]), today: today), 2)
        XCTAssertEqual(MemorySchedule.reviewStreak([], today: today), 0)
    }

    // MARK: - Prompt & recall

    func testMaskAndRenderFirstLettersPeekAndFull() {
        XCTAssertEqual(MemoryPrompt.maskWord("For"), "F__")
        XCTAssertEqual(MemoryPrompt.maskWord("world,"), "w____,")
        XCTAssertEqual(MemoryPrompt.maskWord("God's"), "G__'_")
        XCTAssertEqual(MemoryPrompt.maskWord("I"), "I")
        XCTAssertEqual(MemoryPrompt.maskWord("—"), "—")
        let text = "For God so loved. He gave his Son!"
        XCTAssertEqual(MemoryPrompt.render(text, stage: .firstLetters), "F__ G__ s_ l____. H_ g___ h__ S__!")
        XCTAssertEqual(MemoryPrompt.render(text, stage: .peekWords), "For G__ s_ l____. He g___ h__ S__!")
        XCTAssertEqual(MemoryPrompt.render(text, stage: .full), text)
        XCTAssertEqual(MemoryPrompt.nextStage(.firstLetters), .peekWords)
        XCTAssertEqual(MemoryPrompt.nextStage(.peekWords), .full)
        XCTAssertEqual(MemoryPrompt.accessibilityLabel("John 3:16", stage: .firstLetters), "First-letter prompt for John 3:16")
    }

    func testRecallSelfCheckIsGentle() {
        XCTAssertEqual(MemoryRecall.normalizeWords("God's  love, world!"), ["gods", "love", "world"])
        let actual = "For God so loved the world, that he gave his only Son."
        let perfect = MemoryRecall.check(typed: "for god so loved the world that he gave his only son", actual: actual)
        XCTAssertTrue(perfect.perfect)
        XCTAssertEqual(perfect.totalWords, 12)
        XCTAssertEqual(perfect.matchedWords, 12)
        XCTAssertNil(perfect.firstMismatchIndex)
        let partial = MemoryRecall.check(typed: "For God so", actual: actual)
        XCTAssertFalse(partial.perfect)
        XCTAssertEqual(partial.matchedWords, 3)
        XCTAssertEqual(partial.totalWords, 12)
        XCTAssertTrue(partial.message.contains("3 of 12"))
        let empty = MemoryRecall.check(typed: "   ", actual: actual)
        XCTAssertTrue(empty.message.contains("Nothing is scored"))
    }

    // MARK: - Validation & text

    func testValidateReferenceRejectsMissingVersesUninstalledPacksAndBadRanges() {
        let john = books.first { $0.id == 43 }!
        let present: Set<Int> = [16, 17]
        XCTAssertNil(MemoryPractice.validateReference(
            book: john, chapter: 3, verse: 16, endVerse: nil, translation: "KJV",
            translationInstalled: true, hasVerse: { present.contains($0) }
        ))
        XCTAssertNil(MemoryPractice.validateReference(
            book: john, chapter: 3, verse: 16, endVerse: 17, translation: "KJV",
            translationInstalled: true, hasVerse: { present.contains($0) }
        ))
        let missing = MemoryPractice.validateReference(
            book: john, chapter: 3, verse: 999, endVerse: nil, translation: "KJV",
            translationInstalled: true, hasVerse: { present.contains($0) }
        )
        XCTAssertNotNil(missing)
        XCTAssertTrue(missing?.contains("John 3:999") ?? false)
        let uninstalled = MemoryPractice.validateReference(
            book: john, chapter: 3, verse: 16, endVerse: nil, translation: "WEB",
            translationInstalled: false, hasVerse: { _ in true }
        )
        XCTAssertTrue(uninstalled?.contains("isn't installed") ?? false)
        let range = MemoryPractice.validateReference(
            book: john, chapter: 3, verse: 1, endVerse: 1 + MemoryPractice.maxRangeVerses,
            translation: "KJV", translationInstalled: true, hasVerse: { _ in true }
        )
        XCTAssertTrue(range?.contains("shorter range") ?? false)
        let chapters = MemoryPractice.validateReference(
            book: john, chapter: 22, verse: 1, endVerse: nil, translation: "KJV",
            translationInstalled: true, hasVerse: { _ in true }
        )
        XCTAssertTrue(chapters?.contains("21 chapters") ?? false)
    }

    func testLoadVerseTextDistinguishesReadyFallbackAndMissing() {
        let stored = MemoryPractice.loadVerseText(storedTranslation: "BSB") { code in
            code == "BSB" ? "For God so loved the world" : nil
        }
        XCTAssertEqual(stored, .ready(text: "For God so loved the world", translation: "BSB", fallbackFrom: nil))
        let fallback = MemoryPractice.loadVerseText(storedTranslation: "WEB") { code in
            code == "KJV" ? "  For God so loved the world  " : nil
        }
        XCTAssertEqual(fallback, .ready(text: "For God so loved the world", translation: "KJV", fallbackFrom: "WEB"))
        XCTAssertEqual(MemoryPractice.loadVerseText(storedTranslation: "KJV") { _ in nil }, .missing)
    }

    func testPracticeTargetFollowsDueQueueAndPinnedChoice() {
        let first = MemoryVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", due: today)
        let second = MemoryVerse(book: 19, chapter: 23, verse: 1, translation: "KJV", due: today)
        let saved = [second, first]
        XCTAssertEqual(MemoryPractice.practiceTarget(saved: saved, due: [first, second], chosenKey: nil)?.key, first.key)
        XCTAssertEqual(MemoryPractice.practiceTarget(saved: saved, due: [second], chosenKey: nil)?.key, second.key)
        XCTAssertEqual(MemoryPractice.practiceTarget(saved: saved, due: [first], chosenKey: second.key)?.key, second.key)
        XCTAssertEqual(MemoryPractice.practiceTarget(saved: saved, due: [first], chosenKey: "gone")?.key, first.key)
        XCTAssertEqual(MemoryPractice.practiceTarget(saved: saved, due: [], chosenKey: nil)?.key, second.key)
    }

    // MARK: - Store (memory)

    func testStorePersistsMemoryVersesReviewsAndStreak() throws {
        let (store, file) = try makeStore()
        XCTAssertTrue(store.addMemoryVerse(book: 43, chapter: 3, verse: 16, translation: "KJV", today: today))
        XCTAssertFalse(store.addMemoryVerse(book: 43, chapter: 3, verse: 16, translation: "BSB", today: today))
        XCTAssertFalse(store.addMemoryVerse(book: 1, chapter: 1, verse: 1, translation: "   ", today: today))
        XCTAssertFalse(store.addMemoryVerse(book: 1, chapter: 1, verse: 1, endVerse: 20, translation: "KJV", today: today))
        XCTAssertTrue(store.addMemoryVerse(book: 50, chapter: 4, verse: 6, endVerse: 7, translation: "BSB", today: today))
        XCTAssertEqual(store.memoryDue(today: today).map { $0.key }, ["43-3-16", "50-4-6-7"])

        let reviewed = store.reviewMemoryVerse(key: "43-3-16", grade: .good, today: today)
        XCTAssertEqual(reviewed?.due, "2026-12-22")
        XCTAssertEqual(store.memoryReviewedToday(today: today), 1)
        XCTAssertEqual(store.memoryReviewStreak(today: today), 1)
        XCTAssertEqual(store.memoryDue(today: today).map { $0.key }, ["50-4-6-7"])
        XCTAssertNil(store.reviewMemoryVerse(key: "99-1-1", grade: .good, today: today))

        let reopened = UserStore(path: file)
        XCTAssertNil(reopened.lastError)
        XCTAssertEqual(reopened.memoryVerses.count, 2)
        XCTAssertEqual(reopened.memoryVerse(book: 43, chapter: 3, verse: 16)?.translation, "KJV")
        XCTAssertEqual(reopened.memoryVerse(book: 43, chapter: 3, verse: 16)?.due, "2026-12-22")
        XCTAssertEqual(reopened.memoryVerse(book: 43, chapter: 3, verse: 16)?.reps, 1)
        XCTAssertEqual(reopened.memoryReviewStreak(today: today), 1)

        XCTAssertFalse(reopened.toggleMemoryVerse(book: 43, chapter: 3, verse: 16, translation: "KJV"))
        XCTAssertNil(reopened.memoryVerse(book: 43, chapter: 3, verse: 16))
        XCTAssertTrue(reopened.toggleMemoryVerse(book: 43, chapter: 3, verse: 16, translation: "KJV"))
        XCTAssertTrue(reopened.removeMemoryVerse(book: 50, chapter: 4, verse: 6, endVerse: 7))
        XCTAssertFalse(reopened.removeMemoryVerse(book: 50, chapter: 4, verse: 6, endVerse: 7))
    }

    // MARK: - Reading log

    func testMergeCompressAndProgressMatchDesktopRules() {
        let log = [
            ReadingLogEntry(date: "2026-12-20", book: 43, chapter: 3, source: "manual", added: 10),
            ReadingLogEntry(date: "2026-12-21", book: 43, chapter: 4, source: "manual", added: 11),
            ReadingLogEntry(date: "2026-12-21", book: 43, chapter: 4, source: "reader", added: 12)
        ]
        let noon: (String) -> Double = { day in
            (DayKey.date(from: day)?.timeIntervalSince1970 ?? 0) + 43200
        }
        let history = [
            "43-3": noon("2026-12-20"),
            "19-23": noon("2026-12-18"),
            "bad": noon("2026-12-18"),
            "67-1": noon("2026-12-18")
        ]
        let merged = ReadingLog.merge(log: log, history: history)
        XCTAssertEqual(merged.map { "\($0.date)-\($0.book)-\($0.chapter)" },
                       ["2026-12-21-43-4", "2026-12-20-43-3", "2026-12-18-19-23"])
        XCTAssertEqual(merged.first?.source, ReadingLogEntry.sourceReader)

        let entries = [
            ReadingLogEntry(date: "2026-12-21", book: 43, chapter: 5),
            ReadingLogEntry(date: "2026-12-21", book: 43, chapter: 3),
            ReadingLogEntry(date: "2026-12-21", book: 43, chapter: 4),
            ReadingLogEntry(date: "2026-12-21", book: 19, chapter: 23),
            ReadingLogEntry(date: "2026-12-21", book: 19, chapter: 24),
            ReadingLogEntry(date: "2026-12-21", book: 1, chapter: 1)
        ]
        XCTAssertEqual(ReadingLog.compress(entries, books: books),
                       ["Genesis 1", "Psalms 23–24", "John 3–5"])

        let days = ReadingLog.days(entries, books: books)
        XCTAssertEqual(days.count, 1)
        XCTAssertEqual(days.first?.chapterCount, 6)

        let progress = ReadingLog.buildProgress(
            books: books,
            history: [(1, 1), (1, 2), (43, 3), (1, 900)],
            entries: [
                ReadingLogEntry(date: "2026-12-21", book: 43, chapter: 4),
                ReadingLogEntry(date: "2026-12-21", book: 19, chapter: 23)
            ]
        )
        XCTAssertEqual(progress.chaptersRead, 5)
        XCTAssertEqual(progress.totalChapters, 241)
        XCTAssertEqual(progress.percentLabel, "2.1%")

        let stats = ReadingLog.stats(
            books: books,
            history: ["43-3": noon("2026-12-20")],
            entries: [
                ReadingLogEntry(date: "2026-12-21", book: 45, chapter: 8),
                ReadingLogEntry(date: "2026-11-30", book: 1, chapter: 1),
                ReadingLogEntry(date: "2025-12-31", book: 45, chapter: 7)
            ],
            activityDays: ["2026-12-19", "2026-12-20", "2026-12-21"],
            today: today
        )
        XCTAssertEqual(stats.daysThisMonth, 3)
        XCTAssertEqual(stats.currentStreak, 3)
        XCTAssertEqual(stats.bestStreak, 3)
        XCTAssertEqual(stats.totalDays, 5)
    }

    func testRecordHistoryAddsChapterLogOncePerDay() throws {
        let (store, file) = try makeStore()
        store.recordHistory(book: 43, chapter: 3)
        store.recordHistory(book: 43, chapter: 3)
        store.recordHistory(book: 43, chapter: 4)
        let todayKey = DayKey.today()
        let readerEntries = store.readingLog.filter { $0.date == todayKey && $0.source == ReadingLogEntry.sourceReader }
        XCTAssertEqual(readerEntries.count, 2)
        XCTAssertEqual(store.readingLogEntries().filter { $0.date == todayKey }.count, 2)

        let reopened = UserStore(path: file)
        XCTAssertEqual(reopened.readingLog.filter { $0.date == todayKey }.count, 2)
        XCTAssertTrue(reopened.activityDays.contains(todayKey))
    }

    func testManualReadingMarksDayAndRemovesMarker() throws {
        let (store, file) = try makeStore()
        let day = "2026-12-10"
        XCTAssertTrue(store.addManualReading(date: day, book: 19, chapter: 23))
        XCTAssertFalse(store.addManualReading(date: day, book: 19, chapter: 23))
        XCTAssertFalse(store.addManualReading(date: day, book: 0, chapter: 1))
        XCTAssertFalse(store.addManualReading(date: "12/10/2026", book: 19, chapter: 23))
        XCTAssertTrue(store.activityDays.contains(day))
        XCTAssertEqual(store.readingLogEntries().count, 1)

        let reopened = UserStore(path: file)
        XCTAssertEqual(reopened.readingLog.count, 1)
        XCTAssertTrue(reopened.removeManualReading(date: day, book: 19, chapter: 23))
        XCTAssertFalse(reopened.removeManualReading(date: day, book: 19, chapter: 23))
        XCTAssertTrue(reopened.readingLog.isEmpty)
        XCTAssertFalse(reopened.activityDays.contains(day))
        XCTAssertTrue(UserStore(path: file).readingLog.isEmpty)
        XCTAssertFalse(UserStore(path: file).activityDays.contains(day))

        reopened.recordHistory(book: 43, chapter: 3)
        XCTAssertFalse(reopened.removeManualReading(date: DayKey.today(), book: 43, chapter: 3))
        XCTAssertEqual(reopened.readingLog.count, 1)
    }

    private func seededDayStore(day: String, entries: [(Int, Int, Double)]) throws -> (UserStore, URL) {
        let (store, file) = try makeStore()
        let marker = entries.map { $0.2 }.min() ?? 0
        try store.db.run("INSERT OR REPLACE INTO activity_days(day,last) VALUES(?,?)", [day, marker])
        for (book, chapter, added) in entries {
            try store.db.run(
                "INSERT OR REPLACE INTO reading_log(date,book,chapter,source,added) VALUES(?,?,?,?,?)",
                [day, book, chapter, ReadingLogEntry.sourceManual, added]
            )
        }
        return (UserStore(path: file), file)
    }

    func testRemovingManualEntriesInEitherOrderClearsDayMarker() throws {
        let day = "2026-12-10"
        let entries = [(19, 23, 1000.0), (19, 24, 2000.0)]

        // First-added entry removed first: marker hands over, then is removed.
        let (storeA, fileA) = try seededDayStore(day: day, entries: entries)
        XCTAssertEqual(storeA.readingLogEntries().count, 2)
        XCTAssertTrue(storeA.removeManualReading(date: day, book: 19, chapter: 23))
        XCTAssertTrue(storeA.activityDays.contains(day))
        let markerA = storeA.db.rows("SELECT last FROM activity_days WHERE day=?", [day]).first?["last"] as? Double
        XCTAssertEqual(markerA ?? 0, 2000.0, accuracy: 0.0005)
        let reopenedA = UserStore(path: fileA)
        XCTAssertTrue(reopenedA.removeManualReading(date: day, book: 19, chapter: 24))
        XCTAssertTrue(reopenedA.readingLog.isEmpty)
        XCTAssertFalse(reopenedA.activityDays.contains(day))
        XCTAssertFalse(UserStore(path: fileA).activityDays.contains(day))

        // Second-added entry removed first, then the first.
        let (storeB, fileB) = try seededDayStore(day: day, entries: entries)
        XCTAssertTrue(storeB.removeManualReading(date: day, book: 19, chapter: 24))
        XCTAssertTrue(storeB.activityDays.contains(day))
        XCTAssertTrue(storeB.removeManualReading(date: day, book: 19, chapter: 23))
        XCTAssertFalse(storeB.activityDays.contains(day))
        XCTAssertFalse(UserStore(path: fileB).activityDays.contains(day))
    }

    func testLegacyMarkerNotMatchingManualEntryIsKept() throws {
        let day = "2026-12-10"
        let (store, _) = try seededDayStore(day: day, entries: [(19, 23, 1000.0)])
        try store.db.run("UPDATE activity_days SET last=? WHERE day=?", [7777.0, day])
        XCTAssertTrue(store.removeManualReading(date: day, book: 19, chapter: 23))
        XCTAssertTrue(store.readingLog.isEmpty)
        XCTAssertTrue(store.activityDays.contains(day))
    }

    func testRemovingManualEntryKeepsDayWhenInAppReadingRemains() throws {
        let (store, _) = try makeStore()
        let today = DayKey.today()
        store.recordHistory(book: 43, chapter: 3)
        XCTAssertTrue(store.addManualReading(date: today, book: 1, chapter: 1))
        XCTAssertTrue(store.removeManualReading(date: today, book: 1, chapter: 1))
        XCTAssertTrue(store.activityDays.contains(today))
        XCTAssertTrue(store.readingLogEntries().contains { $0.book == 43 && $0.chapter == 3 })
    }

    func testInAppReadingAfterManualSameDayDoesNotDuplicate() throws {
        let (store, _) = try makeStore()
        let today = DayKey.today()
        XCTAssertTrue(store.addManualReading(date: today, book: 43, chapter: 3))
        store.recordHistory(book: 43, chapter: 3)
        XCTAssertEqual(store.readingLog.count, 1)
        XCTAssertEqual(store.readingLog.first?.source, ReadingLogEntry.sourceManual)
    }
}
