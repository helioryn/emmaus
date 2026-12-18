import Foundation
import SwiftUI

enum StudyTab: String, CaseIterable, Identifiable {
    case word = "Word"
    case crossRefs = "Refs"
    case commentary = "Commentary"
    case notes = "Notes"

    var id: String { rawValue }
}

/// State for the iOS app. Wraps the same `BibleStore`, `UserStore`, milestone
/// engine and guided-path data the macOS app uses.
final class IOSAppModel: ObservableObject {
    let bible: BibleStore
    let user: UserStore

    @Published var translationCode: String = "BSB"
    @Published var bookId: Int = 43
    @Published var chapter: Int = 1
    @Published var chapterData: ChapterData?
    @Published var selectedVerse: Int?
    @Published var selectedStrongs: String?

    @Published var studyOpen = false
    @Published var studyTab: StudyTab = .word

    @Published var themeName: AppTheme = .parchment
    @Published var fontSize: Double = 19
    @Published var lineSpacing: Double = 8
    @Published var serif = true
    @Published var showStrongs = true
    @Published var showRedLetter = true
    @Published var showVerseNumbers = true

    @Published var celebrationQueue: [Milestone] = []
    @Published var trail: [Location] = []
    @Published var toast: String?

    private var isRefreshingMilestones = false

    init() {
        let env = ProcessInfo.processInfo.environment
        let dbURL: URL
        if let override = env["EMMAUS_DB"], !override.isEmpty {
            dbURL = URL(fileURLWithPath: override)
        } else if let bundled = Bundle.main.url(forResource: "bible", withExtension: "db") {
            dbURL = bundled
        } else {
            dbURL = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
                .appendingPathComponent("Resources/bible.db")
        }
        let db: Database
        do {
            db = try Database(path: dbURL.path, readonly: true)
        } catch {
            fatalError("Emmaus could not open its Bible library at \(dbURL.path): \(error)")
        }
        let packsURL = env["EMMAUS_PACKS"].flatMap { $0.isEmpty ? nil : URL(fileURLWithPath: $0) }
            ?? AppPaths.packsDirectory
        let bible = BibleStore(db: db, packs: PackStore(directory: packsURL))
        let user = UserStore()
        self.bible = bible
        self.user = user

        user.recordAppOpen()
        themeName = AppTheme(rawValue: user.string("theme", "parchment")) ?? .parchment
        fontSize = user.double("fontSize", 19)
        lineSpacing = user.double("lineSpacing", 8)
        serif = user.bool("serif", true)
        showStrongs = user.bool("showStrongs", true)
        showRedLetter = user.bool("showRedLetter", true)
        showVerseNumbers = user.bool("showVerseNumbers", true)

        let savedCode = user.string("translation", "BSB")
        translationCode = bible.translation(savedCode) != nil
            ? savedCode
            : (bible.translations.first?.code ?? "KJV")
        let savedBook = user.int("book", 43)
        let savedChapter = user.int("chapter", 1)
        bookId = max(1, min(66, savedBook == 0 ? 43 : savedBook))
        chapter = max(1, savedChapter == 0 ? 1 : savedChapter)
        trail = user.activeThread?.stops ?? []

        loadChapter(resetSelection: true)
        user.onChange = { [weak self] in self?.refreshMilestones() }
        refreshMilestones()

        // Snapshot / QA hooks (same idea as the Mac app's env hooks).
        if let code = env["EMMAUS_IOS_TRANSLATION"], bible.translation(code) != nil, code != translationCode {
            translationCode = code
            loadChapter(resetSelection: true)
        }
        let snapBook = env["EMMAUS_IOS_BOOK"].flatMap { Int($0) }
        let snapChapter = env["EMMAUS_IOS_CHAPTER"].flatMap { Int($0) }
        let snapVerse = env["EMMAUS_IOS_VERSE"].flatMap { Int($0) }
        if snapBook != nil || snapChapter != nil || snapVerse != nil {
            open(book: snapBook ?? bookId, chapter: snapChapter ?? chapter, verse: snapVerse)
        }
        if let strongs = env["EMMAUS_IOS_STRONGS"], !strongs.isEmpty {
            selectWord(strongs: strongs, verse: selectedVerse ?? 1)
        }
        if let study = env["EMMAUS_IOS_STUDY"] {
            switch study.lowercased() {
            case "word": openStudy(.word)
            case "refs", "crossrefs": openStudy(.crossRefs)
            case "commentary": openStudy(.commentary)
            case "notes": openStudy(.notes)
            default: break
            }
        }
    }

    // MARK: - Reading

    var theme: Theme { themeName.theme }
    var activeBook: Book? { bible.book(bookId) }
    var chapterTitle: String { "\(activeBook?.name ?? "") \(chapter)" }

    var activeTranslation: Translation {
        if let tr = bible.translation(translationCode) { return tr }
        if let first = bible.translations.first { return first }
        return Translation(code: "KJV", name: "King James Version", short: "KJV", language: "English",
                           langCode: "en", year: "1769", license: "", attribution: "",
                           hasStrongs: true, hasRed: true, hasInterlinear: false, sort: 0, direction: "ltr")
    }

    var installedTranslations: [Translation] {
        let installed = bible.translations.filter { bible.isInstalled($0.code) }
        return installed.isEmpty ? bible.translations : installed
    }

    func loadChapter(resetSelection: Bool = true) {
        if resetSelection {
            selectedVerse = nil
            selectedStrongs = nil
        }
        chapterData = bible.chapter(translation: activeTranslation.code, book: bookId, chapter: chapter)
        user.recordHistory(book: bookId, chapter: chapter)
        user.recordTranslationUse(activeTranslation.code)
        user.setSetting("book", bookId)
        user.setSetting("chapter", chapter)
    }

    func open(book: Int, chapter: Int, verse: Int? = nil) {
        let newBook = max(1, min(66, book))
        let lastChapter = bible.book(newBook)?.chapters ?? 150
        let newChapter = max(1, min(lastChapter, chapter))
        // Drop a verse that does not exist in the translation before it reaches
        // selection or the saved position (e.g. "John 3:99").
        let resolvedVerse: Int? = ReferenceParser.validated(
            (book: newBook, chapter: newChapter, verse: verse)
        ) { b, c, v in
            bible.hasVerse(translation: activeTranslation.code, book: b, chapter: c, verse: v)
        }.verse
        let shown = chapterData
        let changed = newBook != bookId || newChapter != self.chapter
            || shown?.book != newBook || shown?.chapter != newChapter
            || shown?.translation != activeTranslation.code
        bookId = newBook
        self.chapter = newChapter
        if changed {
            selectedVerse = nil
            selectedStrongs = nil
            loadChapter(resetSelection: false)
        }
        if let resolvedVerse {
            selectedVerse = resolvedVerse
            selectedStrongs = nil
            user.setSetting("pos.\(newBook).\(newChapter)", resolvedVerse)
        } else if verse != nil {
            selectedVerse = nil
            selectedStrongs = nil
        }
    }

    func open(_ location: Location) {
        open(book: location.book, chapter: location.chapter, verse: location.verse)
    }

    func previousChapter() {
        if chapter > 1 {
            open(book: bookId, chapter: chapter - 1)
        } else if let prev = bible.books.filter({ $0.id < bookId }).max(by: { $0.id < $1.id }) {
            open(book: prev.id, chapter: prev.chapters)
        }
    }

    func nextChapter() {
        let last = activeBook?.chapters ?? 1
        if chapter < last {
            open(book: bookId, chapter: chapter + 1)
        } else if let next = bible.books.filter({ $0.id > bookId }).min(by: { $0.id < $1.id }) {
            open(book: next.id, chapter: 1)
        }
    }

    func selectVerse(_ verse: Int) {
        selectedVerse = verse
        selectedStrongs = nil
        user.setSetting("pos.\(bookId).\(chapter)", verse)
    }

    func selectWord(strongs: String, verse: Int) {
        selectedVerse = verse
        selectedStrongs = strongs
        studyTab = .word
        studyOpen = true
        user.bumpEvent("wordStudy")
        user.setSetting("pos.\(bookId).\(chapter)", verse)
    }

    func openStudy(_ tab: StudyTab) {
        studyTab = tab
        studyOpen = true
    }

    // MARK: - Appearance

    func setTheme(_ theme: AppTheme) {
        themeName = theme
        user.setSetting("theme", theme.rawValue)
    }

    func updateFontSize(_ value: Double) {
        fontSize = value
        user.setSetting("fontSize", value)
    }

    func updateLineSpacing(_ value: Double) {
        lineSpacing = value
        user.setSetting("lineSpacing", value)
    }

    func setSerif(_ on: Bool) { serif = on; user.setSetting("serif", on) }
    func setShowStrongs(_ on: Bool) { showStrongs = on; user.setSetting("showStrongs", on) }
    func setShowRedLetter(_ on: Bool) { showRedLetter = on; user.setSetting("showRedLetter", on) }
    func setShowVerseNumbers(_ on: Bool) { showVerseNumbers = on; user.setSetting("showVerseNumbers", on) }

    func setTranslation(_ code: String) {
        guard bible.translation(code) != nil else { return }
        translationCode = code
        user.setSetting("translation", code)
        loadChapter(resetSelection: true)
    }

    // MARK: - Marks and notes

    func toggleBookmark() {
        guard let v = selectedVerse else { return }
        user.toggleBookmark(book: bookId, chapter: chapter, verse: v)
        toast = user.isBookmarked(book: bookId, chapter: chapter, verse: v) ? "Bookmarked" : "Bookmark removed"
    }

    func setHighlight(_ color: Int?) {
        guard let v = selectedVerse else { return }
        user.setHighlight(book: bookId, chapter: chapter, verse: v, color: color)
    }

    func noteBody(verse: Int) -> String {
        user.note(book: bookId, chapter: chapter, verse: verse)?.body ?? ""
    }

    func saveNote(verse: Int, body: String) {
        user.saveNote(book: bookId, chapter: chapter, verse: verse, body: body)
        toast = body.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "Note removed" : "Note saved"
    }

    // MARK: - Threads

    func follow(book: Int, chapter: Int, verse: Int? = nil) {
        let location = Location(book: book, chapter: chapter, verse: verse)
        guard trail.last != location else { return }
        trail.append(location)
        user.followLocation(location)
    }

    func followSelectedVerse() {
        guard let v = selectedVerse else { return }
        follow(book: bookId, chapter: chapter, verse: v)
        toast = "Saved to your thread"
    }

    func newThread() {
        trail.removeAll()
        user.endActiveThread()
    }

    func openThread(_ id: String) {
        user.activateThread(id)
        trail = user.activeThread?.stops ?? []
    }

    func renameThread(_ id: String, title: String) {
        user.renameThread(id, title: title)
    }

    func deleteThread(_ id: String) {
        user.deleteThread(id)
        trail = user.activeThread?.stops ?? []
    }

    // MARK: - Guided paths

    func togglePathStop(_ pathId: String, _ stop: Int) {
        user.togglePathStop(pathId, stop)
    }

    func openPathStop(_ path: GuidedPath, _ index: Int) {
        guard path.stops.indices.contains(index) else { return }
        let stop = path.stops[index]
        user.setPathStop(path.id, index, done: true)
        open(book: stop.book, chapter: stop.chapter, verse: stop.verse)
    }

    // MARK: - Milestones

    func milestoneSnapshot() -> MilestoneSnapshot {
        let rhythm = ActivityRhythm.stats(user.activityDays)
        var read: [Int: Set<Int>] = [:]
        for book in bible.books {
            let chapters = user.readChapters(book: book.id)
            if !chapters.isEmpty { read[book.id] = chapters }
        }
        let plans = Set(user.completedDays.compactMap { $0.split(separator: "#").first.map(String.init) })
        var snapshot = MilestoneSnapshot()
        snapshot.daysRead = user.readingDaysTotal
        snapshot.currentStreak = user.streak
        snapshot.bestStreak = rhythm.bestStreak
        snapshot.fullWeek = rhythm.fullWeek
        snapshot.steadyWeeks = rhythm.steadyWeeks
        snapshot.comeback = rhythm.comeback
        snapshot.booksFinished = ScriptureProgress.booksFinished(read, books: bible.books)
        snapshot.bothTestaments = ScriptureProgress.readBothTestaments(read, books: bible.books)
        snapshot.gospelsFinished = ScriptureProgress.gospelsFinished(read, books: bible.books)
        snapshot.newTestament = ScriptureProgress.newTestamentFinished(read, books: bible.books)
        snapshot.oldTestament = ScriptureProgress.oldTestamentFinished(read, books: bible.books)
        snapshot.psalmsAndProverbs = ScriptureProgress.psalmsAndProverbs(read)
        snapshot.translationsUsed = user.usedTranslations.count
        snapshot.packsInstalled = bible.packs?.count ?? 0
        snapshot.notes = user.notes.count
        snapshot.highlights = user.highlights.count
        snapshot.bookmarks = user.bookmarks.count
        snapshot.wordStudies = user.eventCount("wordStudy")
        snapshot.parsingSearches = user.eventCount("parsingSearch")
        snapshot.threads = user.threads.filter { !$0.stops.isEmpty }.count
        snapshot.sermons = user.sermons.count
        snapshot.plansStarted = plans.count
        snapshot.pathsCompleted = user.completedPathCount()
        return snapshot
    }

    func refreshMilestones() {
        guard !isRefreshingMilestones else { return }
        isRefreshingMilestones = true
        defer { isRefreshingMilestones = false }
        let newly = user.syncMilestones(milestoneSnapshot())
        let pending = newly + user.unseenMilestones()
        guard !pending.isEmpty else { return }
        var existing = Set(celebrationQueue.map { $0.id })
        for milestone in pending where !existing.contains(milestone.id) {
            celebrationQueue.append(milestone)
            existing.insert(milestone.id)
        }
    }

    func dismissCelebration() {
        guard let first = celebrationQueue.first else { return }
        user.markMilestoneSeen(first.id)
        celebrationQueue.removeFirst()
    }

    func milestoneProgress() -> [MilestoneProgress] {
        Milestones.progress(for: milestoneSnapshot(), earned: user.earnedMilestones)
    }
}
