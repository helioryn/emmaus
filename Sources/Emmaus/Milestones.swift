import Foundation

enum MilestoneCategory: String, CaseIterable {
    case rhythm, scripture, study, paths

    var label: String {
        switch self {
        case .rhythm: return "Rhythm"
        case .scripture: return "Scripture"
        case .study: return "Study"
        case .paths: return "Paths"
        }
    }
}

/// One encouragement mark, earned from local personal data only.
struct Milestone: Identifiable {
    let id: String
    let title: String
    let detail: String
    let category: MilestoneCategory
    let target: Int
    let metric: (MilestoneSnapshot) -> Int
}

/// Everything a milestone can ask about, computed locally from user.db.
struct MilestoneSnapshot {
    var daysRead = 0
    var currentStreak = 0
    var bestStreak = 0
    var fullWeek = false
    var steadyWeeks = 0
    var comeback = false
    var booksFinished = 0
    var bothTestaments = false
    var gospelsFinished = 0
    var newTestament = false
    var oldTestament = false
    var psalmsAndProverbs = false
    var translationsUsed = 0
    var packsInstalled = 0
    var notes = 0
    var highlights = 0
    var bookmarks = 0
    var wordStudies = 0
    var parsingSearches = 0
    var threads = 0
    var sermons = 0
    var plansStarted = 0
    var pathsCompleted = 0
}

struct MilestoneProgress: Identifiable {
    let milestone: Milestone
    let current: Int
    let earned: Bool

    var id: String { milestone.id }
    var target: Int { milestone.target }
    var fraction: Double { target <= 0 ? 1 : min(1, max(0, Double(current) / Double(target))) }
    var remaining: Int { max(0, target - current) }
}

/// Rhythm statistics derived from the stored `yyyy-MM-dd` activity days.
enum ActivityRhythm {
    struct Stats {
        var bestStreak: Int
        var fullWeek: Bool
        var steadyWeeks: Int
        var comeback: Bool
    }

    static func parse(_ days: Set<String>) -> [Date] {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone.current
        return days.compactMap { key -> Date? in
            let parts = key.split(separator: "-").compactMap { Int($0) }
            guard parts.count == 3 else { return nil }
            return calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2]))
        }
        .reduce(into: [Date]()) { result, date in
            if !result.contains(date) { result.append(date) }
        }
        .sorted()
    }

    static func weekStart(_ date: Date, calendar: Calendar = Calendar.current) -> Date {
        let weekday = calendar.component(.weekday, from: date) // Sunday = 1
        let daysSinceMonday = (weekday + 5) % 7
        return calendar.date(byAdding: .day, value: -daysSinceMonday, to: calendar.startOfDay(for: date))
            ?? calendar.startOfDay(for: date)
    }

    static func bestStreak(_ dates: [Date]) -> Int {
        guard let first = dates.first else { return 0 }
        let calendar = Calendar.current
        var best = 1
        var run = 1
        var previous = first
        for date in dates.dropFirst() {
            if let next = calendar.date(byAdding: .day, value: 1, to: previous),
               calendar.isDate(next, inSameDayAs: date) {
                run += 1
                best = max(best, run)
            } else {
                run = 1
            }
            previous = date
        }
        return best
    }

    static func stats(_ days: Set<String>) -> Stats {
        let dates = parse(days)
        let calendar = Calendar.current
        var weeks: [Date: Int] = [:]
        for date in dates {
            let start = weekStart(date, calendar: calendar)
            weeks[start, default: 0] += 1
        }
        let fullWeek = weeks.values.contains { $0 >= 7 }
        let steadyWeeks = weeks.values.filter { $0 >= 3 }.count
        var comeback = false
        for i in 1..<max(dates.count, 1) where i < dates.count {
            let gap = calendar.dateComponents([.day], from: dates[i - 1], to: dates[i]).day ?? 0
            if gap >= 15 { comeback = true; break }
        }
        return Stats(bestStreak: bestStreak(dates), fullWeek: fullWeek,
                     steadyWeeks: steadyWeeks, comeback: comeback)
    }
}

/// Book-level progress derived from the chapters stored in reading history.
enum ScriptureProgress {
    private static let gospels: Set<Int> = [40, 41, 42, 43]

    private static func finished(_ book: Book, _ read: [Int: Set<Int>]) -> Bool {
        book.chapters > 0 && (read[book.id]?.count ?? 0) >= book.chapters
    }

    static func booksFinished(_ read: [Int: Set<Int>], books: [Book]) -> Int {
        books.filter { finished($0, read) }.count
    }

    static func gospelsFinished(_ read: [Int: Set<Int>], books: [Book]) -> Int {
        books.filter { gospels.contains($0.id) && finished($0, read) }.count
    }

    static func newTestamentFinished(_ read: [Int: Set<Int>], books: [Book]) -> Bool {
        let nt = books.filter { $0.testament == "NT" }
        return !nt.isEmpty && nt.allSatisfy { finished($0, read) }
    }

    static func oldTestamentFinished(_ read: [Int: Set<Int>], books: [Book]) -> Bool {
        let ot = books.filter { $0.testament == "OT" }
        return !ot.isEmpty && ot.allSatisfy { finished($0, read) }
    }

    static func psalmsAndProverbs(_ read: [Int: Set<Int>]) -> Bool {
        !(read[19]?.isEmpty ?? true) && !(read[20]?.isEmpty ?? true)
    }

    static func readBothTestaments(_ read: [Int: Set<Int>], books: [Book]) -> Bool {
        let testaments = Dictionary(uniqueKeysWithValues: books.map { ($0.id, $0.testament) })
        let hasOT = read.keys.contains { testaments[$0] == "OT" }
        let hasNT = read.keys.contains { testaments[$0] == "NT" }
        return hasOT && hasNT
    }
}

enum Milestones {
    static let all: [Milestone] = [
        // Rhythm
        Milestone(id: "first_light", title: "First Light",
                  detail: "You opened the Word. A beginning worth marking.",
                  category: .rhythm, target: 1) { $0.daysRead },
        Milestone(id: "week_road", title: "A Week on the Road",
                  detail: "Seven days of reading — a rhythm is forming.",
                  category: .rhythm, target: 7) { $0.daysRead },
        Milestone(id: "month_manna", title: "A Month of Manna",
                  detail: "Thirty days in the Word.",
                  category: .rhythm, target: 30) { $0.daysRead },
        Milestone(id: "hundred_days", title: "A Hundred Days",
                  detail: "A hundred days of showing up.",
                  category: .rhythm, target: 100) { $0.daysRead },
        Milestone(id: "year_word", title: "A Year in the Word",
                  detail: "365 days of reading.",
                  category: .rhythm, target: 365) { $0.daysRead },
        Milestone(id: "full_week", title: "A Full Week",
                  detail: "You read every day this week.",
                  category: .rhythm, target: 1) { $0.fullWeek ? 1 : 0 },
        Milestone(id: "steady_pace", title: "A Steady Pace",
                  detail: "Twelve weeks with three or more reading days.",
                  category: .rhythm, target: 12) { $0.steadyWeeks },
        Milestone(id: "comeback", title: "Welcome Back",
                  detail: "You returned to the Word — that is worth celebrating.",
                  category: .rhythm, target: 1) { $0.comeback ? 1 : 0 },
        Milestone(id: "seven_in_row", title: "Seven in a Row",
                  detail: "Seven consecutive days of reading.",
                  category: .rhythm, target: 7) { $0.bestStreak },
        Milestone(id: "thirty_in_row", title: "Thirty in a Row",
                  detail: "Thirty consecutive days of reading.",
                  category: .rhythm, target: 30) { $0.bestStreak },

        // Scripture
        Milestone(id: "first_book", title: "A Book Finished",
                  detail: "You read through a whole book.",
                  category: .scripture, target: 1) { $0.booksFinished },
        Milestone(id: "five_books", title: "Five Books",
                  detail: "Five books read through.",
                  category: .scripture, target: 5) { $0.booksFinished },
        Milestone(id: "ten_books", title: "Ten Books",
                  detail: "Ten books read through.",
                  category: .scripture, target: 10) { $0.booksFinished },
        Milestone(id: "both_testaments", title: "Both Testaments",
                  detail: "You have read from Old and New.",
                  category: .scripture, target: 1) { $0.bothTestaments ? 1 : 0 },
        Milestone(id: "four_witnesses", title: "Four Witnesses",
                  detail: "Matthew, Mark, Luke and John — all four Gospels read.",
                  category: .scripture, target: 4) { $0.gospelsFinished },
        Milestone(id: "new_testament", title: "The New Testament",
                  detail: "Every New Testament chapter read.",
                  category: .scripture, target: 1) { $0.newTestament ? 1 : 0 },
        Milestone(id: "old_testament", title: "The Old Testament",
                  detail: "Every Old Testament chapter read.",
                  category: .scripture, target: 1) { $0.oldTestament ? 1 : 0 },
        Milestone(id: "songs_wisdom", title: "Songs and Wisdom",
                  detail: "You have spent time in Psalms and Proverbs.",
                  category: .scripture, target: 1) { $0.psalmsAndProverbs ? 1 : 0 },
        Milestone(id: "many_voices", title: "Many Voices",
                  detail: "You have read from three translations.",
                  category: .scripture, target: 3) { $0.translationsUsed },
        Milestone(id: "library_grows", title: "The Library Grows",
                  detail: "You added a new translation pack.",
                  category: .scripture, target: 1) { $0.packsInstalled },

        // Study
        Milestone(id: "first_note", title: "First Note",
                  detail: "A thought worth keeping.",
                  category: .study, target: 1) { $0.notes },
        Milestone(id: "scribe_10", title: "Scribe",
                  detail: "Ten notes in your notebook.",
                  category: .study, target: 10) { $0.notes },
        Milestone(id: "scribe_50", title: "Faithful Scribe",
                  detail: "Fifty notes in your notebook.",
                  category: .study, target: 50) { $0.notes },
        Milestone(id: "first_highlight", title: "First Highlight",
                  detail: "A verse marked for remembering.",
                  category: .study, target: 1) { $0.highlights },
        Milestone(id: "highlight_25", title: "A Marked Bible",
                  detail: "25 highlighted verses.",
                  category: .study, target: 25) { $0.highlights },
        Milestone(id: "first_bookmark", title: "First Bookmark",
                  detail: "A place to return to.",
                  category: .study, target: 1) { $0.bookmarks },
        Milestone(id: "bookmark_10", title: "Ten Bookmarks",
                  detail: "Ten places you are keeping.",
                  category: .study, target: 10) { $0.bookmarks },
        Milestone(id: "first_word_study", title: "Digging Deeper",
                  detail: "You looked at a word in its original language.",
                  category: .study, target: 1) { $0.wordStudies },
        Milestone(id: "first_parsing", title: "Words in Detail",
                  detail: "You tried a parsing search.",
                  category: .study, target: 1) { $0.parsingSearches },
        Milestone(id: "first_thread", title: "Following the Thread",
                  detail: "You saved your first thread.",
                  category: .study, target: 1) { $0.threads },
        Milestone(id: "five_threads", title: "Thread-Follower",
                  detail: "Five threads saved.",
                  category: .study, target: 5) { $0.threads },
        Milestone(id: "first_sermon", title: "The Preacher's Desk",
                  detail: "You started a sermon.",
                  category: .study, target: 1) { $0.sermons },
        Milestone(id: "three_sermons", title: "Outlines to Spare",
                  detail: "Three sermons prepared.",
                  category: .study, target: 3) { $0.sermons },
        Milestone(id: "first_plan", title: "A Plan Begun",
                  detail: "You started a reading plan.",
                  category: .study, target: 1) { $0.plansStarted },
        Milestone(id: "three_plans", title: "Three Plans",
                  detail: "Three reading plans started.",
                  category: .study, target: 3) { $0.plansStarted },

        // Paths
        Milestone(id: "first_path", title: "Path Walker",
                  detail: "You completed a guided path.",
                  category: .paths, target: 1) { $0.pathsCompleted },
        Milestone(id: "three_paths", title: "Three Paths",
                  detail: "Three guided paths completed.",
                  category: .paths, target: 3) { $0.pathsCompleted },
    ]

    static func byID(_ id: String) -> Milestone? { all.first { $0.id == id } }

    static func progress(for snapshot: MilestoneSnapshot, earned: Set<String> = []) -> [MilestoneProgress] {
        all.map { milestone in
            let raw = max(0, milestone.metric(snapshot))
            return MilestoneProgress(milestone: milestone, current: min(raw, milestone.target),
                                     earned: earned.contains(milestone.id) || raw >= milestone.target)
        }
    }

    static func eligible(_ snapshot: MilestoneSnapshot) -> [Milestone] {
        all.filter { $0.metric(snapshot) >= $0.target }
    }
}
