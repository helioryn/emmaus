import Foundation

/// One chapter recorded as read on a day. `source` is "reader" (opened in
/// Emmaus), "manual" (added by hand) or "history" (dated from the older
/// timestamped `history` table). Kept in `user.db` under `reading_log`, with
/// the same day-keyed shape Android and desktop carry in `user.json`.
struct ReadingLogEntry: Hashable, Identifiable {
    var date: String
    var book: Int
    var chapter: Int
    var source: String = "manual"
    var added: Double = 0

    var id: String { "\(date)-\(book)-\(chapter)" }

    static let sourceReader = "reader"
    static let sourceManual = "manual"
    static let sourceHistory = "history"
}

/// One day of the reading log, with its entries and a compact summary.
struct ReadingLogDay: Identifiable, Hashable {
    var date: String
    var entries: [ReadingLogEntry]
    var summary: String
    var chapterCount: Int
    var id: String { date }
}

/// Chapters read out of the total for one book.
struct BookProgress: Identifiable, Hashable {
    var book: Book
    var chaptersRead: Int
    var totalChapters: Int

    var id: Int { book.id }
    var complete: Bool { totalChapters > 0 && chaptersRead >= totalChapters }
    var fraction: Double {
        guard totalChapters > 0 else { return 0 }
        return min(1, max(0, Double(chaptersRead) / Double(totalChapters)))
    }
}

/// "Bible read so far": per-book progress and overall percentage.
struct BibleProgress {
    var books: [BookProgress]
    var chaptersRead: Int
    var totalChapters: Int

    var fraction: Double {
        guard totalChapters > 0 else { return 0 }
        return min(1, max(0, Double(chaptersRead) / Double(totalChapters)))
    }
    var percentLabel: String {
        String(format: "%.1f%%", fraction * 100)
    }
    var booksFinished: Int { books.filter { $0.complete }.count }
    var booksStarted: Int { books.filter { $0.chaptersRead > 0 }.count }
}

/// Month/year reading totals plus streaks, all derived from local data.
struct ReadingStats {
    var daysThisMonth: Int
    var chaptersThisMonth: Int
    var daysThisYear: Int
    var chaptersThisYear: Int
    var totalDays: Int
    var currentStreak: Int
    var bestStreak: Int
    var totalChaptersLogged: Int
    var booksFinished: Int
    var biblePercentLabel: String
}

/// Pure reading-log model: merging the stored log with the older timestamped
/// history, day summaries, per-book progress and month/year stats. Mirrors
/// desktop `DesktopReadingLog` and Android `ReadingLogModel`.
enum ReadingLog {
    private static let sourcePriority = [
        ReadingLogEntry.sourceReader: 0,
        ReadingLogEntry.sourceManual: 1,
        ReadingLogEntry.sourceHistory: 2
    ]

    static func sourceLabel(_ source: String) -> String {
        if source == ReadingLogEntry.sourceReader { return "read here" }
        if source == ReadingLogEntry.sourceHistory { return "from earlier reading" }
        return "added by hand"
    }

    static func dayLabel(_ day: String, today: String) -> String {
        if day == today { return "Today" }
        if day == DayKey.add(-1, to: today) { return "Yesterday" }
        if day == DayKey.add(1, to: today) { return "Tomorrow" }
        guard let date = DayKey.date(from: day) else { return day }
        let f = DateFormatter()
        f.dateFormat = "EEE d MMM yyyy"
        return f.string(from: date)
    }

    /// Parses the older `history` keys ("book-chapter") into pairs.
    static func historyPairs(_ history: [String: Double]) -> [(Int, Int)] {
        history.keys.compactMap { key in
            let parts = key.split(separator: "-")
            guard parts.count == 2,
                  let book = Int(parts[0]), let chapter = Int(parts[1]),
                  (1...66).contains(book), chapter >= 1 else { return nil }
            return (book, chapter)
        }
    }

    /// The effective day-by-day log: stored entries plus one entry per chapter
    /// in the older timestamped history, dated by when that chapter was last
    /// opened. Entries sharing day, book and chapter merge once
    /// (reader > manual > history). Newest day first.
    static func merge(
        log: [ReadingLogEntry],
        history: [String: Double],
        calendar: Calendar = .current
    ) -> [ReadingLogEntry] {
        var combined = log
        for (key, ts) in history {
            guard ts > 0 else { continue }
            let parts = key.split(separator: "-")
            guard parts.count == 2,
                  let book = Int(parts[0]), let chapter = Int(parts[1]),
                  (1...66).contains(book), chapter >= 1 else { continue }
            let date = DayKey.key(for: Date(timeIntervalSince1970: ts), calendar: calendar)
            combined.append(ReadingLogEntry(
                date: date, book: book, chapter: chapter,
                source: ReadingLogEntry.sourceHistory, added: ts
            ))
        }
        let sorted = combined
            .filter { (1...66).contains($0.book) && $0.chapter >= 1 }
            .sorted { a, b in
                if a.date != b.date { return a.date < b.date }
                if a.book != b.book { return a.book < b.book }
                if a.chapter != b.chapter { return a.chapter < b.chapter }
                let ap = sourcePriority[a.source] ?? 3
                let bp = sourcePriority[b.source] ?? 3
                if ap != bp { return ap < bp }
                return a.added < b.added
            }
        var seen = Set<String>()
        var deduped: [ReadingLogEntry] = []
        for entry in sorted {
            let key = "\(entry.date)-\(entry.book)-\(entry.chapter)"
            if seen.insert(key).inserted { deduped.append(entry) }
        }
        return deduped.sorted { a, b in
            if a.date != b.date { return a.date > b.date }
            if a.book != b.book { return a.book < b.book }
            return a.chapter < b.chapter
        }
    }

    private static func bookName(_ id: Int, books: [Book]) -> String {
        books.first { $0.id == id }?.name ?? DemoBooks.book(id)?.name ?? "Book \(id)"
    }

    /// Compresses a day's entries into labels, joining consecutive chapters.
    static func compress(_ entries: [ReadingLogEntry], books: [Book]) -> [String] {
        var seen = Set<String>()
        let sorted = entries
            .filter { (1...66).contains($0.book) && $0.chapter >= 1 }
            .filter { seen.insert("\($0.book)-\($0.chapter)").inserted }
            .sorted { a, b in
                if a.book != b.book { return a.book < b.book }
                return a.chapter < b.chapter
            }
        if sorted.isEmpty { return [] }
        var out: [String] = []
        var i = 0
        while i < sorted.count {
            let book = sorted[i].book
            let start = sorted[i].chapter
            var end = start
            var j = i + 1
            while j < sorted.count && sorted[j].book == book && sorted[j].chapter == end + 1 {
                end = sorted[j].chapter
                j += 1
            }
            let name = bookName(book, books: books)
            out.append(end > start ? "\(name) \(start)–\(end)" : "\(name) \(start)")
            i = j
        }
        return out
    }

    static func summarize(_ entries: [ReadingLogEntry], books: [Book]) -> String {
        compress(entries, books: books).joined(separator: ", ")
    }

    static func days(_ entries: [ReadingLogEntry], books: [Book]) -> [ReadingLogDay] {
        let grouped = Dictionary(grouping: entries, by: { $0.date })
        return grouped.map { pair in
            let date = pair.key
            let list = pair.value
            let sorted = list.sorted { a, b in
                if a.book != b.book { return a.book < b.book }
                if a.chapter != b.chapter { return a.chapter < b.chapter }
                return (sourcePriority[a.source] ?? 3) < (sourcePriority[b.source] ?? 3)
            }
            var seen = Set<String>()
            let chapterCount = sorted.filter { seen.insert("\($0.book)-\($0.chapter)").inserted }.count
            return ReadingLogDay(
                date: date,
                entries: sorted,
                summary: summarize(sorted, books: books),
                chapterCount: chapterCount
            )
        }.sorted { $0.date > $1.date }
    }

    /// Per-book progress from the union of history pairs and logged entries.
    static func buildProgress(
        books: [Book],
        history: [(Int, Int)],
        entries: [ReadingLogEntry]
    ) -> BibleProgress {
        var read: [Int: Set<Int>] = [:]
        let byId = Dictionary(uniqueKeysWithValues: books.map { ($0.id, $0) })
        func add(_ book: Int, _ chapter: Int) {
            guard let info = byId[book], (1...info.chapters).contains(chapter) else { return }
            read[book, default: []].insert(chapter)
        }
        for (book, chapter) in history { add(book, chapter) }
        for entry in entries { add(entry.book, entry.chapter) }
        let items = books.map { book in
            BookProgress(book: book, chaptersRead: read[book.id]?.count ?? 0, totalChapters: book.chapters)
        }
        return BibleProgress(
            books: items,
            chaptersRead: items.reduce(0) { $0 + $1.chaptersRead },
            totalChapters: items.reduce(0) { $0 + $1.totalChapters }
        )
    }

    /// Consecutive reading days ending today, or yesterday when today is not read yet.
    static func streak(days: Set<String>, today: String, calendar: Calendar = .current) -> Int {
        guard !days.isEmpty else { return 0 }
        var day = days.contains(today) ? today : (DayKey.add(-1, to: today, calendar: calendar) ?? today)
        guard days.contains(day) else { return 0 }
        var count = 0
        while days.contains(day) {
            count += 1
            guard let previous = DayKey.add(-1, to: day, calendar: calendar) else { break }
            day = previous
        }
        return count
    }

    static func stats(
        books: [Book],
        history: [String: Double],
        entries: [ReadingLogEntry],
        activityDays: Set<String>,
        today: String,
        calendar: Calendar = .current
    ) -> ReadingStats {
        let effective = merge(log: entries, history: history, calendar: calendar)
        let progress = buildProgress(books: books, history: historyPairs(history), entries: entries)
        let validActivity = activityDays.compactMap { DayKey.valid($0, calendar: calendar) }
        let daySet = Set(validActivity + effective.map { $0.date })
        let parts = today.split(separator: "-")
        let year = parts.first.flatMap { Int($0) } ?? 0
        let month = parts.count > 1 ? (Int(parts[1]) ?? 0) : 0
        let yearPrefix = String(format: "%04d-", year)
        let monthPrefix = String(format: "%04d-%02d-", year, month)
        let monthEntries = effective.filter { $0.date.hasPrefix(monthPrefix) }
        let yearEntries = effective.filter { $0.date.hasPrefix(yearPrefix) }
        let dated = daySet.compactMap { DayKey.date(from: $0, calendar: calendar) }.sorted()
        return ReadingStats(
            daysThisMonth: daySet.filter { $0.hasPrefix(monthPrefix) }.count,
            chaptersThisMonth: Set(monthEntries.map { "\($0.book)-\($0.chapter)" }).count,
            daysThisYear: daySet.filter { $0.hasPrefix(yearPrefix) }.count,
            chaptersThisYear: Set(yearEntries.map { "\($0.book)-\($0.chapter)" }).count,
            totalDays: daySet.count,
            currentStreak: streak(days: daySet, today: today, calendar: calendar),
            bestStreak: ActivityRhythm.bestStreak(dated),
            totalChaptersLogged: Set(effective.map { "\($0.book)-\($0.chapter)" }).count,
            booksFinished: progress.booksFinished,
            biblePercentLabel: progress.percentLabel
        )
    }
}
