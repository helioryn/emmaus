import Foundation
import SwiftUI
import AppKit

enum AppSection: String, CaseIterable, Identifiable {
    case home, journey, follow, memory, read, study, chapterGuides, search, library, wordStudy, dictionary, topics, plans, packs, notebook, sermons, sermonNotes, featureGuide, settings

    /// Destinations reached from the Library hub. The sidebar highlights Library for these.
    static let libraryTools: [AppSection] = [.journey, .follow, .study, .chapterGuides, .sermons, .wordStudy, .dictionary, .topics, .plans, .packs]
    var id: String { rawValue }
    var title: String {
        switch self {
        case .home: return "Home"
        case .journey: return "Journey"
        case .follow: return "Follow"
        case .memory: return "Memory"
        case .read: return "Read"
        case .study: return "Study desk"
        case .chapterGuides: return "Chapter guides"
        case .search: return "Search"
        case .library: return "Library"
        case .sermons: return "Sermons"
        case .sermonNotes: return "Sermon notes"
        case .featureGuide: return "Feature guide"
        case .wordStudy: return "Word Study"
        case .dictionary: return "Dictionary"
        case .topics: return "Topics"
        case .plans: return "Reading Plans"
        case .packs: return "Translations"
        case .notebook: return "Notes"
        case .settings: return "Settings"
        }
    }
    var icon: String {
        switch self {
        case .home: return "house"
        case .journey: return "point.topleft.down.to.point.bottomright.curvepath"
        case .follow: return "arrow.triangle.branch"
        case .memory: return "graduationcap"
        case .read: return "book"
        case .study: return "book.pages"
        case .chapterGuides: return "map"
        case .search: return "magnifyingglass"
        case .library: return "books.vertical"
        case .sermons: return "text.book.closed"
        case .sermonNotes: return "note.text"
        case .featureGuide: return "questionmark.circle"
        case .wordStudy: return "character.book.closed"
        case .dictionary: return "text.book.closed"
        case .topics: return "list.bullet.rectangle"
        case .plans: return "calendar"
        case .packs: return "shippingbox"
        case .notebook: return "square.and.pencil"
        case .settings: return "gearshape"
        }
    }
}

enum InspectorTab: String, CaseIterable, Identifiable {
    case study, word, interlinear, compare, commentary, notes
    var id: String { rawValue }
    var title: String {
        switch self {
        case .study: return "Study"
        case .word: return "Word"
        case .interlinear: return "Original"
        case .compare: return "Compare"
        case .commentary: return "Commentary"
        case .notes: return "Notes"
        }
    }
    var icon: String {
        switch self {
        case .study: return "text.magnifyingglass"
        case .word: return "character.book.closed"
        case .interlinear: return "textformat.abc.dottedunderline"
        case .compare: return "rectangle.split.3x1"
        case .commentary: return "book.pages"
        case .notes: return "note.text"
        }
    }
}

struct TheologianLink: Identifiable {
    var id: String { name }
    var name: String
    var subtitle: String
    var url: URL
}

@MainActor
final class AppState: ObservableObject {
    let bible: BibleStore
    let user: UserStore
    let speech: SpeechService
    let updater = Updater()

    @Published var section: AppSection = .read
    /// Where the Study desk should open; replaced by `openStudyDesk`.
    @Published var studyRequest = StudyRequest(book: 43, chapter: 1, verse: 1)
    @Published var showBookOverview = false
    @Published var translationCode: String = "BSB"
    @Published var bookId: Int = 43
    @Published var chapter: Int = 1
    @Published var chapterData: ChapterData?
    @Published var selectedVerse: Int?
    @Published var selectedStrongs: String?
    @Published var inspectorTab: InspectorTab = .study
    @Published var notebookTab = "Notes"
    @Published var showInspector = true
    @Published var isLoading = false

    @Published var themeName: AppTheme = .parchment
    @Published var fontSize: Double = 19
    @Published var showOnboarding = false
    /// Original language first, or the English gloss first.
    @Published var glossFirst = false
    /// Interlinear glosses under every verse while reading.
    @Published var glossReader = false
    @Published var chapterGlosses: [Int: [String]] = [:]
    @Published var showReferenceJump = false
    @Published var lineSpacing: Double = 8
    @Published var serif: Bool = true
    @Published var showStrongs: Bool = true
    @Published var showRedLetter: Bool = true
    @Published var showVerseNumbers: Bool = true
    /// Text scale for the study panel and other side panels.
    @Published var panelScale: CGFloat = 1
    /// Read-aloud pace multiplier; 1.0 is the pace before this setting existed.
    @Published var readingSpeed: Double = ReadingSpeed.standard

    @Published var showCommandPalette = false
    @Published var focusMode = false
    @Published var toast: String?

    @Published var history: [Location] = []
    @Published var historyIndex: Int = 0

    @Published var searchQuery: String = ""
    @Published var searchTranslation: String = "BSB"
    /// Second translation shown beside the first. Empty means off.
    @Published private(set) var parallelCode: String = ""
    /// Verse number -> text of `parallelCode` for the chapter on screen.
    @Published private(set) var parallelVerses: [Int: String] = [:]
    @Published var searchScope: SearchScope = .all
    @Published var searchResults: [SearchHit] = []
    /// The spelling-corrected query that produced [searchResults], if any.
    @Published var searchCorrectedQuery: String?
    /// Set when the last search failed in the database, as opposed to finding nothing.
    @Published var searchError: String?
    @Published var noteHits: [Note] = []
    @Published var commentaryHits: [CommentaryEntry] = []
    @Published var dictionaryHits: [DictionaryEntry] = []
    @Published var hasSearched = false
    @Published var isSearching = false
    /// Guards against an older query landing after a newer one.
    private var searchToken = 0

    @Published var wordStudyQuery: String = ""
    @Published var wordStudyResults: [StrongsEntry] = []
    /// Set when the lexicon search failed in the database, as opposed to finding nothing.
    @Published var wordStudyError: String?

    @Published var noteFocusRequest: Int = 0

    init(bible: BibleStore? = nil, user: UserStore? = nil) {
        if let bible {
            self.bible = bible
        } else {
            let env = ProcessInfo.processInfo.environment
            let dbURL: URL
            if let override = env["EMMAUS_DB"], !override.isEmpty {
                dbURL = URL(fileURLWithPath: override)
            } else if let bundled = Bundle.main.url(forResource: "bible", withExtension: "db") {
                dbURL = bundled
            } else {
                // swift test and CLI tools have no app bundle: prefer the full
                // local library so tests cover every translation, then the
                // shipping core.
                let root = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
                let full = root.appendingPathComponent("Resources/bible-full.db")
                dbURL = FileManager.default.fileExists(atPath: full.path)
                    ? full
                    : root.appendingPathComponent("Resources/bible.db")
            }
            guard let db = try? Database(path: dbURL.path, readonly: true) else {
                fatalError("Emmaus could not open its Bible library at \(dbURL.path)")
            }
            let packsURL = env["EMMAUS_PACKS"].flatMap { $0.isEmpty ? nil : URL(fileURLWithPath: $0) }
                ?? AppPaths.packsDirectory
            self.bible = BibleStore(db: db, packs: PackStore(directory: packsURL))
        }
        self.user = user ?? UserStore()
        self.user.recordAppOpen()
        speech = SpeechService()

        loadSettings()
        if self.bible.translation(translationCode) == nil {
            translationCode = self.bible.translations.first?.code ?? "KJV"
        }
        let current = Location(book: bookId, chapter: chapter, verse: selectedVerse)
        history = [current]
        historyIndex = 0
        trail = self.user.activeThread?.stops ?? []
        loadChapter(keepSelection: true)
        self.user.onChange = { [weak self] in self?.refreshMilestones() }
        refreshMilestones()
        syncReminders()
        showOnboarding = !self.user.bool("onboarded", false)

        if ProcessInfo.processInfo.environment["EMMAUS_CHECK_UPDATES"] == "1" {
            DispatchQueue.main.asyncAfter(deadline: .now() + 2) { [weak self] in
                self?.updater.checkForUpdates()
            }
        }
    }

    /// Current reminder preferences plus the plan they refer to.
    func reminderSettings() -> ReminderSettings {
        let activeId = user.string("activePlan", "bible-year")
        let definition = PlanLibrary.definitions.first { $0.id == activeId }
            ?? PlanLibrary.definitions.first!
        let completed = user.completedDays.filter { $0.hasPrefix("\(definition.id)#") }.count
        return ReminderSettings(
            planOn: user.bool("reminders", false),
            verseOn: user.bool("verseOfDay", false),
            hour: user.int("reminderHour", 8),
            minute: user.int("reminderMinute", 0),
            planName: definition.name,
            planLength: definition.days,
            completedDays: completed
        )
    }

    /// Re-schedules the two weeks of notifications from current plan progress.
    func syncReminders() {
        ReminderService.shared.reschedule(reminderSettings())
    }

    // MARK: - Derived

    var activeTranslation: Translation {
        bible.translation(translationCode) ?? bible.translations.first!
    }

    var activeBook: Book? { bible.book(bookId) }

    var theme: Theme { themeName.theme }

    var chapterTitle: String { "\(activeBook?.name ?? "") \(chapter)" }

    var selectedVerseText: String? {
        guard let v = selectedVerse else { return nil }
        return chapterData?.verses.first { $0.number == v }?.text
    }

    var currentKey: VerseKey? {
        guard let v = selectedVerse else { return nil }
        return VerseKey(book: bookId, chapter: chapter, verse: v)
    }

    var canGoBack: Bool { historyIndex > 0 }
    var canGoForward: Bool { historyIndex < history.count - 1 }

    var localTranslations: [Translation] { bible.translations }

    // MARK: - Settings

    private func loadSettings() {
        themeName = AppTheme(rawValue: user.string("theme", "parchment")) ?? .parchment
        fontSize = user.double("fontSize", 19)
        lineSpacing = user.double("lineSpacing", 8)
        serif = user.bool("serif", true)
        showStrongs = user.bool("showStrongs", true)
        showRedLetter = user.bool("redLetter", true)
        showVerseNumbers = user.bool("verseNumbers", true)
        panelScale = min(1.5, max(0.85, user.double("panelScale", 1)))
        showInspector = user.bool("showInspector", true)
        translationCode = user.string("translation", "BSB")
        bookId = user.int("book", 43)
        chapter = user.int("chapter", 1)
        selectedVerse = user.int("selectedVerse", 0) > 0 ? user.int("selectedVerse", 0) : nil
        searchTranslation = user.string("searchTranslation", "BSB")
        parallelCode = user.string("parallel", "")
        glossFirst = user.bool("glossFirst", false)
        glossReader = user.bool("glossReader", false)
        readingSpeed = ReadingSpeed.fromSetting(user.string("readingSpeed"))
        speech.speedMultiplier = readingSpeed
    }

    func saveSettings() {
        user.setSetting("theme", themeName.rawValue)
        user.setSetting("fontSize", fontSize)
        user.setSetting("lineSpacing", lineSpacing)
        user.setSetting("serif", serif)
        user.setSetting("showStrongs", showStrongs)
        user.setSetting("redLetter", showRedLetter)
        user.setSetting("verseNumbers", showVerseNumbers)
        user.setSetting("showInspector", showInspector)
        user.setSetting("glossFirst", glossFirst)
        user.setSetting("glossReader", glossReader)
        user.setSetting("searchTranslation", searchTranslation)
        user.setSetting("panelScale", Double(panelScale))
        user.setSetting("readingSpeed", ReadingSpeed.storageValue(readingSpeed))
        speech.speedMultiplier = readingSpeed
    }

    private func savePosition() {
        user.setSetting("translation", translationCode)
        user.setSetting("book", bookId)
        user.setSetting("chapter", chapter)
        user.setSetting("selectedVerse", selectedVerse ?? 0)
    }

    // MARK: - Chapter loading

    func loadChapter(keepSelection: Bool = false) {
        if !keepSelection { selectedVerse = nil }
        let tr = activeTranslation
        chapterData = bible.chapter(translation: tr.code, book: bookId, chapter: chapter)
        isLoading = false
        user.recordHistory(book: bookId, chapter: chapter)
        user.recordTranslationUse(tr.code)
        savePosition()
        refreshParallel()
        refreshGlosses()
    }

    func setParallel(_ code: String) {
        parallelCode = code
        user.setSetting("parallel", code)
        refreshParallel()
    }

    /// Shows a parallel translation without saving it. Used by the snapshot tool only.
    func previewParallel(_ code: String) {
        parallelCode = code
        refreshParallel()
    }

    /// Reads the parallel translation for the chapter on screen. Remote translations are skipped.
    private func refreshParallel() {
        guard !parallelCode.isEmpty, parallelCode != activeTranslation.code,
              let tr = bible.translation(parallelCode),
              let data = bible.chapter(translation: tr.code, book: bookId, chapter: chapter) else {
            parallelVerses = [:]
            return
        }
        parallelVerses = Dictionary(uniqueKeysWithValues: data.verses.map { ($0.number, $0.text) })
    }

    // MARK: - Navigation

    func openBookOverview(book: Int? = nil) {
        if let book {
            bookId = max(1, min(66, book))
        }
        showBookOverview = true
        section = .read
        selectedVerse = nil
        selectedStrongs = nil
        user.setSetting("book", bookId)
    }

    /// Where a chapter was left, so reopening lands there instead of at verse 1.
    private var positionSavedAt = Date.distantPast

    func savedVerse(book: Int, chapter: Int) -> Int? {
        let value = user.string("pos.\(book).\(chapter)")
        return value.isEmpty ? nil : Int(value)
    }

    func noteTopVerse(_ verse: Int) {
        guard let data = chapterData, verse > 0 else { return }
        let now = Date()
        guard now.timeIntervalSince(positionSavedAt) > 1.5 else { return }
        positionSavedAt = now
        user.setSetting("pos.\(data.book).\(data.chapter)", verse)
    }

    func open(book: Int, chapter: Int, verse: Int? = nil, push: Bool = true) {
        showBookOverview = false
        let newBook = max(1, min(66, book))
        let bookMeta = bible.book(newBook)
        let newChapter = max(1, min(bookMeta?.chapters ?? 150, chapter))
        // Drop a verse that does not exist in the translation before it reaches
        // selection, position or history (e.g. "John 3:99").
        let resolvedVerse: Int? = ReferenceParser.validated(
            (book: newBook, chapter: newChapter, verse: verse)
        ) { b, c, v in
            bible.hasVerse(translation: translationCode, book: b, chapter: c, verse: v)
        }.verse
        // Compare against what is actually on screen, not just the state vars: the book
        // sidebar moves bookId without loading a chapter, so book 45 / chapter 1 can be
        // "selected" while the reader still shows book 32 / chapter 1.
        let shown = chapterData
        let changed = newBook != bookId
            || newChapter != self.chapter
            || shown?.book != newBook
            || shown?.chapter != newChapter
            || shown?.translation != translationCode
        bookId = newBook
        self.chapter = newChapter
        section = .read
        if changed {
            loadChapter(keepSelection: true)
        }
        if let resolvedVerse {
            selectedVerse = resolvedVerse
            user.setSetting("pos.\(newBook).\(newChapter)", resolvedVerse)
            if !showInspector { showInspector = true }
        } else if verse != nil {
            selectedVerse = nil
        }
        if push { pushHistory(Location(book: newBook, chapter: newChapter, verse: resolvedVerse)) }
        savePosition()
    }

    func open(_ location: Location, push: Bool = true) {
        open(book: location.book, chapter: location.chapter, verse: location.verse, push: push)
    }

    /// Opens the Study desk at a passage (optionally pinned to one work).
    func openStudyDesk(book: Int? = nil, chapter: Int? = nil, verse: Int? = nil, work: String? = nil) {
        let targetBook = max(1, min(66, book ?? bookId))
        let maxChapter = bible.book(targetBook)?.chapters ?? 150
        let targetChapter = max(1, min(maxChapter, chapter ?? self.chapter))
        let targetVerse = max(1, verse ?? selectedVerse ?? 1)
        studyRequest = StudyRequest(
            book: targetBook,
            chapter: targetChapter,
            verse: targetVerse,
            work: work
        )
        showBookOverview = false
        section = .study
    }

    func open(reference: String) {
        if let r = ReferenceParser.parse(reference) {
            open(book: r.book, chapter: r.chapter, verse: r.verse)
        } else {
            searchQuery = reference
            section = .search
            runSearch()
        }
    }

    /// Set by next/previous so a chapter change starts at the top.

    func adjustPanelScale(_ delta: CGFloat) {
        panelScale = min(1.5, max(0.85, panelScale + delta))
        user.setSetting("panelScale", Double(panelScale))
    }

    func setGlossReader(_ on: Bool) {
        glossReader = on
        user.setSetting("glossReader", on)
        refreshGlosses()
    }

    private func refreshGlosses() {
        guard glossReader, let data = chapterData else {
            chapterGlosses = [:]
            return
        }
        chapterGlosses = bible.chapterGlosses(book: data.book, chapter: data.chapter)
    }

    func nextChapter() {
        let total = activeBook?.chapters ?? 1
        if chapter < total {
            open(book: bookId, chapter: chapter + 1)
        } else if bookId < 66 {
            open(book: bookId + 1, chapter: 1)
        }
    }

    func previousChapter() {
        if chapter > 1 {
            open(book: bookId, chapter: chapter - 1)
        } else if bookId > 1 {
            let prev = bible.book(bookId - 1)
            open(book: bookId - 1, chapter: prev?.chapters ?? 1)
        }
    }

    private func pushHistory(_ loc: Location) {
        if historyIndex < history.count - 1 {
            history.removeSubrange((historyIndex + 1)...)
        }
        if history.last != loc {
            history.append(loc)
            if history.count > 100 { history.removeFirst(history.count - 100) }
            historyIndex = history.count - 1
        }
    }

    func goBack() {
        guard canGoBack else { return }
        historyIndex -= 1
        let loc = history[historyIndex]
        open(loc, push: false)
    }

    func goForward() {
        guard canGoForward else { return }
        historyIndex += 1
        let loc = history[historyIndex]
        open(loc, push: false)
    }

    func changeTranslation(_ code: String) {
        guard bible.translation(code) != nil else { return }
        translationCode = code
        selectedStrongs = nil
        user.setSetting("translation", code)
        loadChapter(keepSelection: true)
    }

    /// Full text of a dictionary entry, shown in a sheet when the preview is clipped.
    @Published var dictionaryDetail: DictionaryEntry?

    /// Clears the selected verse, so its tint and action strip go away.
    func clearSelection() {
        selectedVerse = nil
    }

    func selectVerse(_ v: Int) {
        clearWordLookup()
        selectedVerse = v
        savePosition()
    }

    func selectWord(_ token: Token, verse: Int) {
        selectedVerse = verse
        if let s = token.strongs.first {
            selectedStrongs = s
            inspectorTab = .word
            showInspector = true
            user.bumpEvent("wordStudy")
        } else {
            inspectorTab = .study
            showInspector = true
        }
        savePosition()
    }

    /// A word lookup for translations without Strong's tags: the word itself,
    /// dictionary entries, and where else it occurs in this translation.
    @Published var wordTextQuery: String?
    @Published var wordTextHits: [SearchHit] = []
    @Published var wordTextDictionary: [DictionaryEntry] = []

    /// The chain of passages the reader has followed, newest last.
    @Published var trail: [Location] = []

    /// Marks waiting to be celebrated, oldest first.
    @Published var celebrationQueue: [Milestone] = []
    private var isRefreshingMilestones = false

    func addCurrentToTrail() {
        guard let verse = selectedVerse else { return }
        follow(book: bookId, chapter: chapter, verse: verse)
    }

    func follow(book: Int, chapter: Int, verse: Int?) {
        let location = Location(book: book, chapter: chapter, verse: verse)
        guard trail.last != location else { return }
        trail.append(location)
        user.followLocation(location)
    }

    func clearTrail() {
        trail.removeAll()
        user.clearActiveThread()
    }

    /// Leaves the current thread saved and starts ready for a new one.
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

    var trailMarkdown: String {
        trail.map { location in
            "• " + ReferenceParser.label(book: location.book, chapter: location.chapter,
                                         verse: location.verse ?? 1)
        }.joined(separator: "\n")
    }

    func saveTrailToNotes() {
        guard !trail.isEmpty, let data = chapterData else { return }
        let verse = selectedVerse ?? 1
        let existing = user.note(book: data.book, chapter: data.chapter, verse: verse)?.body ?? ""
        let addition = "\n\nThread\n" + trailMarkdown
        user.saveNote(book: data.book, chapter: data.chapter, verse: verse,
                      body: existing + addition)
        toastMessage("Thread saved to this verse's note")
    }

    // MARK: - Guided paths

    func togglePathStop(_ pathId: String, _ stop: Int) {
        user.togglePathStop(pathId, stop)
    }

    /// Opening a stop marks it done; the reader lands on the passage.
    func openPathStop(_ path: GuidedPath, _ stopIndex: Int) {
        guard path.stops.indices.contains(stopIndex) else { return }
        let stop = path.stops[stopIndex]
        user.setPathStop(path.id, stopIndex, done: true)
        open(Location(book: stop.book, chapter: stop.chapter, verse: stop.verse))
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
        snapshot.packsInstalled = installedPackCount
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

    /// Re-checks milestones; queues any newly earned ones for celebration.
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

    /// The morphology code of the selected word in this verse, if the translation has it.
    func selectedMorph() -> String? {
        guard let verse = selectedVerse, let id = selectedStrongs, let data = chapterData else { return nil }
        for chapterVerse in data.verses where chapterVerse.number == verse {
            for token in chapterVerse.tokens ?? [] where token.strongs.contains(id) {
                if let code = token.morph.first, !code.isEmpty { return code }
            }
        }
        return nil
    }

    func lookupWord(_ raw: String) {
        let cleaned = raw.trimmingCharacters(in: CharacterSet.punctuationCharacters.union(.whitespacesAndNewlines))
        guard !cleaned.isEmpty else { return }
        wordTextQuery = cleaned
        selectedStrongs = nil
        wordTextHits = bible.search(cleaned, translation: translationCode, limit: 40)
        wordTextDictionary = bible.dictionarySearch(cleaned, limit: 6)
        inspectorTab = .word
        showInspector = true
    }

    func clearWordLookup() {
        wordTextQuery = nil
        wordTextHits = []
        wordTextDictionary = []
    }

    func lookupStrongs(_ id: String) {
        clearWordLookup()
        selectedStrongs = id
        inspectorTab = .word
        showInspector = true
    }

    func requestNoteFocus() {
        guard let v = selectedVerse else { return }
        selectedVerse = v
        inspectorTab = .notes
        showInspector = true
        noteFocusRequest += 1
    }

    func toggleBookmark() {
        guard let v = selectedVerse else { return }
        user.toggleBookmark(book: bookId, chapter: chapter, verse: v)
        toast = user.isBookmarked(book: bookId, chapter: chapter, verse: v) ? "Bookmarked" : "Bookmark removed"
    }


    /// Saves or removes a verse from memory practice, with a short toast.
    @discardableResult
    func toggleMemory(book: Int, chapter: Int, verse: Int) -> Bool {
        guard verse >= 1 else { return false }
        let added = user.toggleMemoryVerse(book: book, chapter: chapter, verse: verse, translation: translationCode)
        let label = ReferenceParser.label(book: book, chapter: chapter, verse: verse)
        toastMessage(added
                     ? "Saved \(label) (\(translationCode)) for memory practice."
                     : "Removed \(label) from memory practice.")
        return added
    }
    func setHighlight(_ color: Int?) {
        guard let v = selectedVerse else { return }
        user.setHighlight(book: bookId, chapter: chapter, verse: v, color: color)
    }

    func copyVerse() -> String {
        guard let v = selectedVerse, let text = selectedVerseText else { return "" }
        return "\(chapterTitle):\(v) · \(activeTranslation.name)\n\(text)"
    }

    // MARK: - Search

    /// Drops the last result set without touching the query text.
    private func clearSearchOutcome() {
        searchResults = []
        searchCorrectedQuery = nil
        noteHits = []
        commentaryHits = []
        dictionaryHits = []
        searchError = nil
        hasSearched = false
    }

    func runSearch() {
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        searchToken += 1
        searchError = nil
        guard !q.isEmpty else {
            clearSearchOutcome()
            isSearching = false
            return
        }
        if let ref = ReferenceParser.parse(q), q.rangeOfCharacter(from: .decimalDigits) != nil {
            // A reference opens the reader instead of listing hits. Reset the
            // Search screen (including the query text) so returning to it starts
            // fresh instead of showing stale hits or re-running the reference.
            isSearching = false
            searchQuery = ""
            clearSearchOutcome()
            open(book: ref.book, chapter: ref.chapter, verse: ref.verse)
            return
        }
        if q.uppercased().range(of: #"^[HG]\s*0*\d{1,5}[A-Z]?$"#, options: .regularExpression) != nil {
            isSearching = false
            searchQuery = ""
            clearSearchOutcome()
            wordStudyQuery = q
            section = .wordStudy
            runWordStudy()
            return
        }
        // Original-language fallbacks fold a whole translation, which is too
        // slow to do on the main thread.
        let token = searchToken
        let translation = searchTranslation
        let scope = searchScope
        let bible = self.bible
        isSearching = true
        hasSearched = true
        user.addSearchHistory(q)
        DispatchQueue.global(qos: .userInitiated).async {
            let outcome = bible.searchReportingErrors(q, translation: translation, scope: scope)
            DispatchQueue.main.async {
                guard self.searchToken == token else { return }
                self.searchResults = outcome.hits
                self.searchCorrectedQuery = outcome.correctedQuery
                self.searchError = outcome.error
                self.noteHits = Array(self.user.allNotes.filter {
                    $0.body.localizedCaseInsensitiveContains(q)
                }.prefix(12))
                self.commentaryHits = self.bible.searchCommentary(q)
                self.dictionaryHits = Array(self.bible.dictionarySearch(q, limit: 8))
                self.isSearching = false
                self.hasSearched = true
            }
        }
    }

    /// A card to preview in the snapshot tool only.
    @Published var cardPreview: VerseCardSpec?

    /// The card for the selected verse.
    func makeVerseCardSpec() -> VerseCardSpec? {
        guard let verse = selectedVerse, let text = selectedVerseText else { return nil }
        let tr = activeTranslation
        return VerseCardSpec(
            verseText: text.trimmingCharacters(in: .whitespacesAndNewlines),
            reference: "\(chapterTitle):\(verse)",
            translationName: tr.name,
            attribution: VerseCardSpec.creditLine(license: tr.license, attribution: tr.attribution),
            background: Int.random(in: 0..<VerseCardSpec.paletteCount)
        )
    }

    /// Copies the card image, which social sites accept by pasting into their composer.
    @discardableResult
    func copyVerseCardImage() -> Bool {
        guard let spec = makeVerseCardSpec(), let image = VerseCardShare.image(spec) else {
            copyVerseText()
            return false
        }
        let pb = NSPasteboard.general
        pb.clearContents()
        pb.writeObjects([image])
        toastMessage("Card copied — paste it into your post.")
        return true
    }

    func copyVerseText() {
        guard !copyVerse().isEmpty else { return }
        let pb = NSPasteboard.general
        pb.clearContents()
        pb.setString(copyVerse(), forType: .string)
        toastMessage("Verse copied")
    }

    /// Opens X's composer with the reference, leaving the card on the clipboard to paste.
    func postVerseToX() {
        let tr = activeTranslation
        guard let verse = selectedVerse else { return }
        let copied = copyVerseCardImage()
        // The post carries the reference, the Bible used, and the verse itself.
        let text = "\(chapterTitle):\(verse) · \(tr.name)\n\(selectedVerseText ?? "")"
        var components = URLComponents(string: "https://x.com/intent/post")
        components?.queryItems = [URLQueryItem(name: "text", value: text)]
        if let url = components?.url { NSWorkspace.shared.open(url) }
        toastMessage(copied ? "Card copied — paste it into the post." : "This translation shares as text.")
    }

    /// Saves the card as a PNG.
    func saveVerseCard() {
        guard let spec = makeVerseCardSpec(), let image = VerseCardShare.image(spec) else {
            toastMessage("This translation can be shared as text only.")
            return
        }
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "\(spec.reference) Emmaus.png"
        panel.allowedContentTypes = [.png]
        guard panel.runModal() == .OK, let url = panel.url else { return }
        guard let tiff = image.tiffRepresentation,
              let rep = NSBitmapImageRep(data: tiff),
              let png = rep.representation(using: .png, properties: [:]) else { return }
        do {
            try png.write(to: url)
            toastMessage("Card saved")
        } catch {
            toastMessage("Could not save the card")
        }
    }

    /// System share sheet (AirDrop, Messages, Mail, ...). X is not offered by macOS.
    @discardableResult
    func shareVerseCard() -> Bool {
        guard let spec = makeVerseCardSpec() else {
            copyVerseText()
            toastMessage("This translation can be shared as text only.")
            return false
        }
        let ok = VerseCardShare.share(spec)
        if !ok { toastMessage("Could not prepare the card.") }
        return ok
    }

    /// The voice chosen for a language, or nil for the best installed one.
    func voiceID(for language: String) -> String? {
        let value = user.string("voice.\(language.prefix(2))")
        return value.isEmpty ? nil : value
    }

    func setVoice(_ id: String?, for language: String) {
        // An empty value means Automatic; voiceID(for:) treats it as unset.
        user.setSetting("voice.\(language.prefix(2))", id ?? "")
    }

    func setReadingSpeed(_ multiplier: Double) {
        let next = ReadingSpeed.clamped(multiplier)
        guard next != readingSpeed else { return }
        readingSpeed = next
        speech.speedMultiplier = readingSpeed
        user.setSetting("readingSpeed", ReadingSpeed.storageValue(readingSpeed))
    }

    func availableVoices(for language: String) -> [VoiceDescriptor] {
        SpeechService.descriptors(for: language)
    }

    /// The chapter on screen as the content every handout format is built from.
    func handoutContent(exportedOn: Date = Date()) -> HandoutContent? {
        guard let data = chapterData else { return nil }
        let notes = Dictionary(uniqueKeysWithValues: user.notes.values
            .filter { $0.book == data.book && $0.chapter == data.chapter }
            .map { ($0.verse, $0.body) })
        let translation = bible.translation(data.translation)
        let credit = [translation?.license, translation?.attribution]
            .compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
            .joined(separator: ". ")
        return HandoutContent(
            reference: "\(bible.book(data.book)?.name ?? "Book \(data.book)") \(data.chapter)",
            translationName: translation?.name ?? data.translation,
            credit: credit,
            verses: data.verses.map { (number: $0.number, text: $0.text) },
            notes: notes,
            exportedOn: exportedOn
        )
    }

    /// Drops an in-flight query, so its results cannot land after the field is cleared.
    func cancelSearch() {
        searchToken += 1
        isSearching = false
    }

    /// Resets the Search screen: clears the query, any result set and an in-flight query.
    func clearSearch() {
        searchQuery = ""
        clearSearchOutcome()
        cancelSearch()
    }

    // MARK: - Translation packs

    var installedPackCount: Int { bible.packs?.count ?? 0 }

    @Published var packCatalog: [RemotePack] = []
    @Published var packCatalogLoading = false
    @Published var packCatalogError: String?
    @Published var downloadingPacks: Set<String> = []

    func loadPackCatalog(force: Bool = false) {
        if packCatalogLoading { return }
        if !packCatalog.isEmpty && !force { return }
        packCatalogLoading = true
        packCatalogError = nil
        Task {
            do {
                let packs = try await PackCatalog.fetch()
                packCatalog = packs
            } catch {
                packCatalogError = error.localizedDescription
            }
            packCatalogLoading = false
        }
    }

    func downloadPack(_ pack: RemotePack, setAsDefault: Bool = false) {
        guard !downloadingPacks.contains(pack.code), let packs = bible.packs else { return }
        downloadingPacks.insert(pack.code)
        Task {
            do {
                let file = try await PackCatalog.download(pack)
                defer { try? FileManager.default.removeItem(at: file) }
                _ = try await Task.detached(priority: .userInitiated) {
                    try packs.install(from: file, expectedCode: pack.code)
                }.value
                bible.reloadPacks()
                if setAsDefault { changeTranslation(pack.code) }
                objectWillChange.send()
                refreshMilestones()
                toastMessage("Installed \(pack.code).")
                if bible.isInstalled(translationCode) { loadChapter(keepSelection: true) }
            } catch {
                toastMessage("Could not install \(pack.code): \(error.localizedDescription)")
            }
            downloadingPacks.remove(pack.code)
        }
    }

    func importPacks(_ urls: [URL]) {
        guard let packs = bible.packs, !urls.isEmpty else { return }
        toastMessage("Importing \(urls.count) pack\(urls.count == 1 ? "" : "s")…")
        DispatchQueue.global(qos: .userInitiated).async {
            var imported: [String] = []
            var failure: String?
            for url in urls {
                do {
                    imported.append(try packs.install(from: url))
                } catch {
                    failure = "\(url.lastPathComponent): \(error.localizedDescription)"
                }
            }
            DispatchQueue.main.async {
                self.bible.reloadPacks()
                self.objectWillChange.send()
                self.refreshMilestones()
                if let failure {
                    self.toastMessage("Imported \(imported.count). \(failure)")
                } else {
                    self.toastMessage("Imported \(imported.count) translation\(imported.count == 1 ? "" : "s").")
                }
            }
        }
    }

    func removePack(_ code: String) {
        guard let packs = bible.packs else { return }
        try? packs.remove(code)
        bible.reloadPacks()
        objectWillChange.send()
        toastMessage("Removed the \(code) pack.")
    }

    func reloadPacks() {
        bible.reloadPacks()
        objectWillChange.send()
    }

    func openPacksFolder() {
        guard let packs = bible.packs else { return }
        try? FileManager.default.createDirectory(at: packs.directory, withIntermediateDirectories: true)
        NSWorkspace.shared.open(packs.directory)
    }

    func runWordStudy() {
        let q = wordStudyQuery.trimmingCharacters(in: .whitespacesAndNewlines)
        wordStudyError = nil
        guard !q.isEmpty else { wordStudyResults = []; return }
        let upper = q.uppercased()
        if upper.range(of: #"^[HG]\s*0*\d{1,5}[A-Z]?$"#, options: .regularExpression) != nil {
            let id = upper.replacingOccurrences(of: " ", with: "")
            if let e = bible.strongs(id: id) {
                wordStudyResults = [e]
                selectedStrongs = e.id
                return
            }
        }
        let outcome = bible.searchStrongsReportingErrors(q)
        wordStudyResults = outcome.entries
        wordStudyError = outcome.error
    }

    // MARK: - Bible tools

    func theologianLinks() -> [TheologianLink] {
        let q = (ReferenceParser.label(book: bookId, chapter: chapter, verse: selectedVerse)).addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ""
        func url(_ s: String) -> URL { URL(string: s) ?? URL(string: "https://biblehub.com")! }
        let slug = (activeBook?.name ?? "").lowercased()
        let book = slug == "song of solomon" ? "songs" : slug.replacingOccurrences(of: " ", with: "_")
        let passage = selectedVerse.map { "\(chapter)-\($0)" } ?? "\(chapter)"
        return [
            TheologianLink(name: "Desiring God", subtitle: "John Piper sermons & articles", url: url("https://www.desiringgod.org/search/results?q=\(q)")),
            TheologianLink(name: "Ligonier", subtitle: "R.C. Sproul teaching", url: url("https://search.ligonier.org/?query=\(q)")),
            TheologianLink(name: "Bible Hub", subtitle: "Parallel commentaries & lexicons", url: url("https://biblehub.com/\(book)/\(passage).htm")),
        ]
    }

    func openInBrowser(_ url: URL) {
        NSWorkspace.shared.open(url)
    }

    func toastMessage(_ message: String) {
        toast = message
        Task {
            try? await Task.sleep(nanoseconds: 2_200_000_000)
            if toast == message { toast = nil }
        }
    }

    // MARK: - Speech

    func toggleSpeech() {
        if speech.isSpeaking {
            speech.stop()
            return
        }
        guard let verses = chapterData?.verses else { return }
        speech.speakChapter(
            verses.map { ($0.number, $0.text) },
            language: activeTranslation.langCode,
            preferredVoiceID: voiceID(for: activeTranslation.langCode)
        )
    }

    func speakVerse() {
        guard let v = selectedVerse, let text = selectedVerseText else { return }
        speech.speakWord(
            text,
            language: activeTranslation.langCode,
            preferredVoiceID: voiceID(for: activeTranslation.langCode)
        )
        _ = v
    }

    // MARK: - Daily verse

    static let dailyReferences: [(Int, Int, Int)] = [
        (43, 3, 16), (45, 8, 28), (19, 23, 1), (23, 40, 31), (24, 29, 11),
        (40, 11, 28), (50, 4, 13), (48, 2, 8), (49, 2, 8), (58, 11, 1),
        (20, 3, 5), (19, 46, 1), (19, 27, 1), (19, 91, 1), (19, 121, 1),
        (23, 53, 5), (26, 36, 26), (43, 14, 6), (43, 15, 5), (44, 1, 8),
        (45, 12, 1), (46, 13, 4), (47, 5, 17), (48, 5, 22), (50, 4, 6),
        (51, 3, 23), (52, 5, 16), (53, 2, 16), (55, 1, 7), (58, 4, 12),
        (59, 1, 5), (60, 5, 7), (62, 1, 9), (62, 4, 18), (63, 1, 7),
        (65, 1, 24), (66, 21, 4), (42, 6, 31), (41, 10, 45), (40, 6, 33),
        (19, 34, 8), (19, 37, 4), (19, 119, 105), (23, 41, 10), (24, 33, 3),
    ]

    var dailyVerse: (Location, String) {
        let day = Calendar.current.ordinality(of: .day, in: .year, for: Date()) ?? 1
        let ref = Self.dailyReferences[day % Self.dailyReferences.count]
        let loc = Location(book: ref.0, chapter: ref.1, verse: ref.2)
        let text = bible.verseText(translation: "KJV", book: ref.0, chapter: ref.1, verse: ref.2) ?? ""
        return (loc, text)
    }

    // MARK: - Styling helpers

    var readingFontSize: CGFloat { CGFloat(fontSize) }
    var readingLineSpacing: CGFloat { CGFloat(lineSpacing) }

    func setTheme(_ t: AppTheme) {
        themeName = t
        saveSettings()
    }

    func restartOnboarding() {
        user.setSetting("onboarded", false)
        showOnboarding = true
    }
}
