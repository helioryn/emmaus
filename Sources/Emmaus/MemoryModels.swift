import Foundation

/// Day keys are stored as `yyyy-MM-dd` strings, the same format Android and
/// desktop keep in `user.json` (`activityDays`, `memoryReviewDays`, reading log
/// dates) so personal data stays recognisably the same across platforms.
enum DayKey {
    static func key(for date: Date, calendar: Calendar = .current) -> String {
        let parts = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", parts.year ?? 1970, parts.month ?? 1, parts.day ?? 1)
    }

    static func date(from key: String, calendar: Calendar = .current) -> Date? {
        let parts = key.split(separator: "-")
        guard parts.count == 3,
              let y = Int(parts[0]), let m = Int(parts[1]), let d = Int(parts[2]) else { return nil }
        var comps = DateComponents()
        comps.year = y
        comps.month = m
        comps.day = d
        return calendar.date(from: comps)
    }

    /// Strict parse: malformed or impossible dates return nil.
    static func valid(_ raw: String?, calendar: Calendar = .current) -> String? {
        guard let clean = raw?.trimmingCharacters(in: .whitespacesAndNewlines), !clean.isEmpty,
              clean.count == 10, let date = date(from: clean, calendar: calendar) else { return nil }
        return key(for: date, calendar: calendar) == clean ? clean : nil
    }

    static func add(_ days: Int, to key: String, calendar: Calendar = .current) -> String? {
        guard let date = date(from: key, calendar: calendar),
              let next = calendar.date(byAdding: .day, value: days, to: date) else { return nil }
        return self.key(for: next, calendar: calendar)
    }

    static func daysBetween(_ from: String, _ to: String, calendar: Calendar = .current) -> Int? {
        guard let a = date(from: from, calendar: calendar),
              let b = date(from: to, calendar: calendar) else { return nil }
        return calendar.dateComponents([.day], from: a, to: b).day
    }

    static func today(calendar: Calendar = .current) -> String {
        key(for: Date(), calendar: calendar)
    }
}

/// One verse (or short verse range) saved for memory practice. Stored in
/// `user.db` under `memory_verses`; everything is local and nothing is scored.
struct MemoryVerse: Hashable, Identifiable {
    var book: Int
    var chapter: Int
    var verse: Int
    var endVerse: Int? = nil
    var translation: String
    var added: Double = 0
    var due: String
    var intervalDays: Int = 0
    var reps: Int = 0
    var lapses: Int = 0
    var lastReviewed: String? = nil

    var key: String { MemoryPractice.verseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse) }
    var id: String { key }

    /// True until the verse has been reviewed at least once.
    var isNew: Bool { reps == 0 && lastReviewed == nil }

    func label(books: [Book]) -> String {
        let name = books.first { $0.id == book }?.name
            ?? DemoBooks.book(book)?.name
            ?? "Book \(book)"
        if let end = endVerse, end != verse {
            return "\(name) \(chapter):\(verse)–\(end)"
        }
        return "\(name) \(chapter):\(verse)"
    }
}

/// Three gentle choices; none of them is a failure.
enum MemoryGrade: String, CaseIterable {
    case again, good, easy

    var label: String {
        switch self {
        case .again: return "Again"
        case .good: return "Good"
        case .easy: return "Easy"
        }
    }

    var detail: String {
        switch self {
        case .again: return "Show it again today"
        case .good: return "See it a little later"
        case .easy: return "See it much later"
        }
    }
}

/// Pure spaced-repetition schedule. New verses are due the day they are saved.
/// "Again" keeps the verse due today (no punishment), "Good" starts at 1 day
/// then 3 days and doubles, and "Easy" starts at 4 days and grows by 2.5x.
enum MemorySchedule {
    static let firstGoodDays = 1
    static let secondGoodDays = 3
    static let firstEasyDays = 4
    static let goodFactor = 2.0
    static let easyFactor = 2.5
    static let maxIntervalDays = 365

    static func newVerse(
        book: Int,
        chapter: Int,
        verse: Int,
        endVerse: Int? = nil,
        translation: String,
        today: String,
        now: Double = 0
    ) -> MemoryVerse {
        MemoryVerse(
            book: book,
            chapter: chapter,
            verse: verse,
            endVerse: endVerse == verse ? nil : endVerse,
            translation: translation,
            added: max(0, now),
            due: today,
            intervalDays: 0,
            reps: 0,
            lapses: 0,
            lastReviewed: nil
        )
    }

    static func isDue(_ verse: MemoryVerse, today: String) -> Bool {
        verse.due <= today
    }

    static func next(_ verse: MemoryVerse, grade: MemoryGrade, today: String) -> MemoryVerse {
        if grade == .again {
            var updated = verse
            updated.intervalDays = 0
            updated.lapses += 1
            updated.lastReviewed = today
            updated.due = today
            return updated
        }
        let raw: Int
        switch grade {
        case .good:
            if verse.intervalDays <= 0 {
                raw = firstGoodDays
            } else if verse.intervalDays == 1 {
                raw = secondGoodDays
            } else {
                raw = max(Int((Double(verse.intervalDays) * goodFactor).rounded()), verse.intervalDays + 1)
            }
        case .easy:
            if verse.intervalDays <= 0 {
                raw = firstEasyDays
            } else {
                // Never shorter than Good: floor at 4 days so a 1-day verse
                // goes 4 days on Easy rather than matching Good's 3 days.
                raw = max(
                    firstEasyDays,
                    max(Int((Double(verse.intervalDays) * easyFactor).rounded()), verse.intervalDays + 2)
                )
            }
        case .again:
            raw = firstGoodDays
        }
        let interval = min(max(raw, 1), maxIntervalDays)
        var updated = verse
        updated.intervalDays = interval
        updated.reps += 1
        updated.lastReviewed = today
        updated.due = DayKey.add(interval, to: today) ?? today
        return updated
    }

    /// Due queue for today. Verses due earlier come first; among verses due the
    /// same day, ones already reviewed today go last.
    static func dueQueue(_ verses: [MemoryVerse], today: String) -> [MemoryVerse] {
        verses.filter { isDue($0, today: today) }.sorted { a, b in
            if a.due != b.due { return a.due < b.due }
            let aReviewed = a.lastReviewed == today
            let bReviewed = b.lastReviewed == today
            if aReviewed != bReviewed { return !aReviewed }
            if a.book != b.book { return a.book < b.book }
            if a.chapter != b.chapter { return a.chapter < b.chapter }
            return a.verse < b.verse
        }
    }

    static func reviewedTodayCount(_ verses: [MemoryVerse], today: String) -> Int {
        verses.filter { $0.lastReviewed == today }.count
    }

    /// Consecutive review days ending today, or yesterday when today is not done yet.
    static func reviewStreak(_ reviewDays: Set<String>, today: String) -> Int {
        let days = Set(reviewDays.compactMap { DayKey.valid($0) })
        if days.isEmpty { return 0 }
        var day = days.contains(today) ? today : (DayKey.add(-1, to: today) ?? today)
        guard days.contains(day) else { return 0 }
        var count = 0
        while days.contains(day) {
            count += 1
            guard let previous = DayKey.add(-1, to: day) else { break }
            day = previous
        }
        return count
    }

    static func dueLabel(_ verse: MemoryVerse, today: String) -> String {
        let days = DayKey.daysBetween(today, verse.due) ?? 0
        if days < 0 {
            return days == -1 ? "Due yesterday" : "Due \(-days) days ago"
        }
        if days == 0 {
            if verse.isNew { return "New · due today" }
            if verse.lastReviewed == today { return "Reviewed today" }
            return "Due today"
        }
        if days == 1 { return "Due tomorrow" }
        return "Due in \(days) days"
    }
}

/// Assist levels for memory practice, from least to most help.
enum RevealStage: String, CaseIterable {
    case firstLetters, peekWords, full

    var label: String {
        switch self {
        case .firstLetters: return "First letters"
        case .peekWords: return "Peek words"
        case .full: return "Full verse"
        }
    }
}

/// First-letter prompts and gentle reveal steps. Pure text helpers.
enum MemoryPrompt {
    static func words(_ text: String) -> [String] {
        text.trimmingCharacters(in: .whitespacesAndNewlines)
            .split(whereSeparator: { $0.isWhitespace })
            .map(String.init)
    }

    /// Masks a word to its first letter plus one underscore per remaining letter
    /// or digit. Punctuation is kept so the shape of the verse stays visible.
    static func maskWord(_ word: String) -> String {
        var seenFirst = false
        var out = ""
        for c in word {
            if !c.isLetter && !c.isNumber {
                out.append(c)
            } else if !seenFirst {
                out.append(c)
                seenFirst = true
            } else {
                out.append("_")
            }
        }
        return out
    }

    private static func opensSentence(_ previous: String) -> Bool {
        let trailing: Set<Character> = ["\"", "'", ")", "]", "”", "’", "»"]
        let trimmed = String(previous.reversed().drop { trailing.contains($0) }.reversed())
        guard let last = trimmed.last else { return false }
        return [".", "!", "?", ";", ":"].contains(last)
    }

    static func render(_ text: String, stage: RevealStage) -> String {
        if stage == .full { return text.trimmingCharacters(in: .whitespacesAndNewlines) }
        let words = words(text)
        switch stage {
        case .firstLetters:
            return words.map(maskWord).joined(separator: " ")
        case .peekWords:
            return words.enumerated().map { index, word in
                if index == 0 || opensSentence(words[index - 1]) { return word }
                return maskWord(word)
            }.joined(separator: " ")
        case .full:
            return text.trimmingCharacters(in: .whitespacesAndNewlines)
        }
    }

    static func nextStage(_ stage: RevealStage) -> RevealStage {
        switch stage {
        case .firstLetters: return .peekWords
        case .peekWords: return .full
        case .full: return .full
        }
    }

    static func accessibilityLabel(_ reference: String, stage: RevealStage) -> String {
        switch stage {
        case .firstLetters: return "First-letter prompt for \(reference)"
        case .peekWords: return "Word hints for \(reference)"
        case .full: return "Full verse for \(reference)"
        }
    }
}

/// Result of the optional self-check; nothing is graded or stored.
struct RecallResult: Equatable {
    var totalWords: Int
    var matchedWords: Int
    var perfect: Bool
    var firstMismatchIndex: Int?
    var message: String
}

/// Gentle self-check comparing a typed recall with the verse.
enum MemoryRecall {
    static func normalizeWords(_ text: String) -> [String] {
        var out = ""
        for raw in text.lowercased() {
            if raw == "'" || raw == "’" {
                continue
            } else if raw.isLetter || raw.isNumber {
                out.append(raw)
            } else {
                out.append(" ")
            }
        }
        return out.trimmingCharacters(in: .whitespacesAndNewlines)
            .split(whereSeparator: { $0.isWhitespace })
            .map(String.init)
    }

    static func check(typed: String, actual: String) -> RecallResult {
        let expected = normalizeWords(actual)
        let given = normalizeWords(typed)
        if expected.isEmpty {
            return RecallResult(
                totalWords: 0, matchedWords: 0, perfect: false,
                firstMismatchIndex: nil, message: "This verse text is not available yet."
            )
        }
        let matched = (0..<min(expected.count, given.count)).filter { expected[$0] == given[$0] }.count
        let perfect = given == expected
        var mismatch: Int? = nil
        if !perfect {
            for i in 0..<max(expected.count, given.count) {
                if (i < expected.count ? expected[i] : nil) != (i < given.count ? given[i] : nil) {
                    mismatch = i
                    break
                }
            }
        }
        let message: String
        if given.isEmpty {
            message = "Type what you remember, then check. Nothing is scored."
        } else if perfect {
            message = "Matches the verse — well done."
        } else {
            message = "You recalled \(matched) of \(expected.count) words in place. " +
                "Peek at the verse again whenever you like; nothing is scored."
        }
        return RecallResult(
            totalWords: expected.count,
            matchedWords: matched,
            perfect: perfect,
            firstMismatchIndex: mismatch,
            message: message
        )
    }
}

/// What the UI should show for a saved verse's text.
enum VerseText: Equatable {
    case ready(text: String, translation: String, fallbackFrom: String?)
    case missing
}

/// One of the optional built-in starter verses.
struct StarterVerse: Hashable, Identifiable {
    var book: Int
    var chapter: Int
    var verse: Int
    var endVerse: Int? = nil
    var label: String

    var key: String { MemoryPractice.verseKey(book: book, chapter: chapter, verse: verse, endVerse: endVerse) }
    var id: String { key }
}

/// Optional starter set. References only; verse text always comes from the library.
enum MemoryStarters {
    static let all: [StarterVerse] = [
        StarterVerse(book: 19, chapter: 23, verse: 1, label: "Psalm 23:1"),
        StarterVerse(book: 43, chapter: 3, verse: 16, label: "John 3:16"),
        StarterVerse(book: 45, chapter: 8, verse: 28, label: "Romans 8:28"),
        StarterVerse(book: 50, chapter: 4, verse: 6, endVerse: 7, label: "Philippians 4:6–7"),
        StarterVerse(book: 23, chapter: 41, verse: 10, label: "Isaiah 41:10")
    ]
}

/// Validation and text helpers shared by MemoryView and the store.
enum MemoryPractice {
    static let maxRangeVerses = 13

    static func verseKey(book: Int, chapter: Int, verse: Int, endVerse: Int? = nil) -> String {
        if let end = endVerse, end != verse {
            return "\(book)-\(chapter)-\(verse)-\(end)"
        }
        return "\(book)-\(chapter)-\(verse)"
    }

    static func validateReference(
        book: Book?,
        chapter: Int,
        verse: Int,
        endVerse: Int?,
        translation: String,
        translationInstalled: Bool,
        hasVerse: (Int) -> Bool
    ) -> String? {
        guard let book else { return "That book isn't in your library." }
        if chapter < 1 || chapter > book.chapters {
            return "\(book.name) has \(book.chapters) \(book.chapters == 1 ? "chapter" : "chapters")."
        }
        if verse < 1 { return "Add a verse number, like \(book.name) \(chapter):1." }
        let end = endVerse ?? verse
        if end < verse { return "The range ends before it starts." }
        if end - verse + 1 > maxRangeVerses {
            return "Choose a shorter range (up to \(maxRangeVerses) verses)."
        }
        if !translationInstalled {
            return "\(translation) isn't installed. Install it or pick another translation before saving."
        }
        for number in verse...end where !hasVerse(number) {
            if end == verse {
                return "\(book.name) \(chapter):\(verse) isn't in \(translation). Check the verse number."
            }
            return "\(book.name) \(chapter):\(verse)–\(end) isn't fully in \(translation). Check the verse numbers."
        }
        return nil
    }

    static func loadVerseText(
        storedTranslation: String,
        fallbackTranslation: String = "KJV",
        read: (String) -> String?
    ) -> VerseText {
        func clean(_ raw: String?) -> String? {
            guard let raw else { return nil }
            let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            return trimmed.isEmpty ? nil : trimmed
        }
        if let text = clean(read(storedTranslation)) {
            return .ready(text: text, translation: storedTranslation, fallbackFrom: nil)
        }
        if storedTranslation != fallbackTranslation,
           let text = clean(read(fallbackTranslation)) {
            return .ready(text: text, translation: fallbackTranslation, fallbackFrom: storedTranslation)
        }
        return .missing
    }

    static func practiceTarget(
        saved: [MemoryVerse],
        due: [MemoryVerse],
        chosenKey: String?
    ) -> MemoryVerse? {
        if let chosenKey, let chosen = saved.first(where: { $0.key == chosenKey }) { return chosen }
        if let first = due.first { return first }
        return saved.first
    }
}
