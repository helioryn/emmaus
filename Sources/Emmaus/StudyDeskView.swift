import SwiftUI

/// Study desk v1: the bundled commentary library grouped by era, a reading
/// pane with previous/next notes, a chapter overview, jump-by-reference and
/// search inside commentary. Lives beside the reader and reads the same
/// `commentaries` table; its recently-read list is kept in user settings.
///
/// The logic behind grouping, work selection, neighbours, recent works and
/// snippets is in `StudyDesk` and `BibleStore`; this file is layout.
struct StudyDeskView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    let initial: StudyRequest

    @State private var book: Int
    @State private var chapter: Int
    @State private var verse: Int
    @State private var workID: String?

    @State private var availableWorks: [String]?
    @State private var workCounts: [String: Int] = [:]
    @State private var recent: [RecentCommentary] = []

    @State private var entries: [CommentaryEntry] = []
    @State private var chapterEntries: [CommentaryEntry] = []
    @State private var neighbors = CommentaryNeighbors(previous: nil, next: nil)
    @State private var verseWorks: [String] = []
    @State private var verseText: String = ""
    @State private var dataLoaded = false

    @State private var refInput = ""
    @State private var searchInput = ""
    @State private var searchThisWorkOnly = false
    @State private var searchResults: [CommentaryEntry]?
    @State private var searchedQuery = ""
    @State private var searchedThisWorkOnly = false
    @State private var searchBusy = false
    @State private var showOverview = false

    init(initial: StudyRequest) {
        self.initial = initial
        _book = State(initialValue: initial.book)
        _chapter = State(initialValue: initial.chapter)
        _verse = State(initialValue: max(1, initial.verse))
        _workID = State(initialValue: initial.work)
    }

    private var t: Theme { app.theme }
    private var books: [Book] { app.bible.books }

    private var parsedRef: (book: Int, chapter: Int, verse: Int?)? {
        ReferenceParser.parse(refInput)
    }

    private var referenceLabel: String {
        StudyDesk.referenceLabel(books: books, book: book, chapter: chapter, verse: verse)
    }

    private var chapterLabel: String {
        StudyDesk.chapterLabel(books: books, book: book, chapter: chapter)
    }

    private var translationShort: String {
        app.bible.translation(app.translationCode)?.short ?? app.translationCode
    }

    private var reloadKey: String {
        "\(workID ?? "")-\(book)-\(chapter)-\(verse)-\(app.translationCode)"
    }

    private var currentWork: CommentaryWork? {
        workID.map { StudyDesk.work($0) }
    }

    var body: some View {
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Study desk",
                subtitle: "Commentaries beside the text. Choose a work, follow the notes, or search inside the library.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    searchRow
                    libraryContent
                }
                .frame(maxWidth: 1120, alignment: .leading)
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
        .onAppear { loadWorks() }
        .task(id: reloadKey) { reload() }
        .onChange(of: reloadKey) { _, _ in showOverview = false }
    }

    // MARK: - Jump and search

    private var searchRow: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                TextField("Jump to John 3:16", text: $refInput)
                    .textFieldStyle(.plain)
                    .font(Typography.reading(size: 13, serif: false))
                    .foregroundColor(t.ink)
                    .padding(.horizontal, 11)
                    .frame(width: 230)
                    .frame(minHeight: 44)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                    .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.9), lineWidth: 0.7))
                    .onSubmit { jumpToReference() }
                    .accessibilityLabel("Jump to a Bible reference")
                deskButton(
                    "Go",
                    accessibility: parsedRef.map { "Jump to \(ReferenceParser.label(book: $0.book, chapter: $0.chapter, verse: $0.verse))" } ?? "Jump to reference",
                    primary: true,
                    enabled: parsedRef != nil
                ) { jumpToReference() }
            }
            HStack(spacing: 8) {
                TextField("Find in commentaries", text: $searchInput)
                    .textFieldStyle(.plain)
                    .font(Typography.reading(size: 13, serif: false))
                    .foregroundColor(t.ink)
                    .padding(.horizontal, 11)
                    .frame(width: 250)
                    .frame(minHeight: 44)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                    .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.9), lineWidth: 0.7))
                    .onSubmit { runSearch() }
                    .accessibilityLabel("Search inside commentaries")
                scopeChip("This work", selected: searchThisWorkOnly, accessibility: "Search only in the selected commentary work") {
                    searchThisWorkOnly = true
                }
                scopeChip("All works", selected: !searchThisWorkOnly, accessibility: "Search in every commentary work") {
                    searchThisWorkOnly = false
                }
                deskButton(
                    searchBusy ? "Searching…" : "Search",
                    accessibility: "Search commentaries",
                    primary: true,
                    enabled: !searchBusy && !searchInput.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                ) { runSearch() }
            }
        }
    }

    private func scopeChip(
        _ label: String,
        selected: Bool,
        accessibility: String,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11.5, weight: selected ? .semibold : .medium))
                .foregroundColor(selected ? t.accent : t.ink.opacity(0.9))
                .padding(.horizontal, 14)
                .frame(minHeight: 44)
                .background(Capsule().fill(selected ? t.selection : t.bg2))
                .overlay(Capsule().strokeBorder(selected ? t.accent.opacity(0.5) : t.border, lineWidth: 0.7))
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(accessibility)
        .accessibilityValue(selected ? "Selected" : "")
    }

    private func deskButton(
        _ label: String,
        accessibility: String,
        primary: Bool = false,
        enabled: Bool = true,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 11.5, weight: primary ? .semibold : .medium))
                .foregroundColor(
                    !enabled ? t.secondary.opacity(0.55)
                        : (primary ? (t.isDark ? t.bg : Color.white) : t.ink.opacity(0.9))
                )
                .padding(.horizontal, 14)
                .frame(minHeight: StudyDesk.minTargetHeight)
                .background(Capsule().fill(primary && enabled ? t.accent : t.bg2))
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
        .accessibilityLabel(accessibility)
    }

    // MARK: - Library and reading panes

    @ViewBuilder
    private var libraryContent: some View {
        if availableWorks == nil {
            card {
                Text("Opening the commentary library…")
                    .font(.system(size: 12.5))
                    .foregroundColor(t.secondary)
            }
        } else if let works = availableWorks, let currentWork = currentWork, !works.isEmpty {
            HStack(alignment: .top, spacing: 18) {
                libraryPane(works)
                    .frame(width: 300, alignment: .leading)
                readingPane(currentWork)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            card {
                Text("Commentary library")
                    .font(.system(size: 10.5, weight: .semibold))
                    .tracking(1.1)
                    .foregroundColor(t.secondary)
                Text("No commentaries in this library")
                    .font(Typography.reading(size: 20, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .accessibilityAddTraits(.isHeader)
                Text("This Bible library does not include any commentary text. Open another library or rebuild it with the commentary data.")
                    .font(.system(size: 12.5))
                    .foregroundColor(t.secondary)
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private func libraryPane(_ works: [String]) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            if !recent.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    SectionLabel(text: "Recently read", theme: t)
                    ForEach(Array(recent.enumerated()), id: \.offset) { _, item in
                        recentRow(item)
                    }
                }
            }
            ForEach(StudyDesk.groupedWorks(works)) { group in
                VStack(alignment: .leading, spacing: 6) {
                    SectionLabel(text: group.era.label, theme: t)
                    ForEach(group.works) { info in
                        workRow(info)
                    }
                }
            }
        }
    }

    private func recentRow(_ item: RecentCommentary) -> some View {
        let title = StudyDesk.workName(item.work)
        let subtitle = StudyDesk.referenceLabel(books: books, book: item.book, chapter: item.chapter, verse: item.verse)
        return Button {
            openWorkAt(item.work, targetBook: item.book, targetChapter: item.chapter, targetVerse: item.verse)
        } label: {
            VStack(alignment: .leading, spacing: 1) {
                Text(title)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(t.ink)
                Text(subtitle)
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 12)
            .frame(minHeight: 44)
            .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
            .overlay(RoundedRectangle(cornerRadius: 8).strokeBorder(t.border.opacity(0.7), lineWidth: 0.7))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Open \(StudyDesk.recentLabel(books: books, item: item)) in the Study desk")
    }

    private func workRow(_ info: CommentaryWork) -> some View {
        let selected = info.id == workID
        let count = workCounts[info.id]
        var a11y = "\(info.title), \(info.author), \(info.dates). \(info.about)"
        if let count { a11y += ", \(count) notes" }
        return Button {
            if info.id != workID {
                workID = info.id
                searchResults = nil
            }
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(info.title)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(selected ? t.accent : t.ink)
                Text("\(info.author) · \(info.dates)")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                Text(info.about)
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                if let count {
                    Text("\(count) notes · \(info.license)")
                        .font(.system(size: 9.5))
                        .foregroundColor(t.secondary.opacity(0.85))
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .frame(minHeight: 44)
            .background(RoundedRectangle(cornerRadius: 8).fill(selected ? t.selection : t.card))
            .overlay(
                RoundedRectangle(cornerRadius: 8)
                    .strokeBorder(selected ? t.accent.opacity(0.45) : t.border, lineWidth: 0.7)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(a11y)
        .accessibilityValue(selected ? "Selected" : "")
    }

    @ViewBuilder
    private func readingPane(_ currentWork: CommentaryWork) -> some View {
        if let results = searchResults {
            let scopeLabel = searchedThisWorkOnly
                ? "in \(StudyDesk.workName(workID ?? ""))"
                : "in all works"
            searchResultsPane(query: searchedQuery, scopeLabel: scopeLabel, results: results)
        } else {
            VStack(alignment: .leading, spacing: 14) {
                headerCard(currentWork)
                referenceCard
                noteCard(currentWork)
                overviewCard(currentWork)
                Text("\(currentWork.attribution) \(currentWork.sourceUrl)".trimmingCharacters(in: .whitespacesAndNewlines))
                    .font(.system(size: 10.5))
                    .italic()
                    .foregroundColor(t.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 4)
            }
        }
    }

    private func headerCard(_ currentWork: CommentaryWork) -> some View {
        card {
            HStack(alignment: .top, spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(currentWork.title)
                        .font(Typography.reading(size: 19, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("\(currentWork.author) · \(currentWork.dates) · \(currentWork.license)")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                    Text(currentWork.about)
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 8)
                deskButton("Open in reader", accessibility: "Open \(referenceLabel) in the reader") {
                    app.open(book: book, chapter: chapter, verse: verse)
                }
            }
            HStack(spacing: 8) {
                deskButton(
                    neighbors.previous.map { "← \($0.label(books: books))" } ?? "← Previous",
                    accessibility: neighbors.previous.map { "Previous note at \($0.label(books: books))" }
                        ?? "No previous note in this work",
                    enabled: neighbors.previous != nil
                ) { openNeighbor(neighbors.previous) }
                deskButton(
                    neighbors.next.map { "\($0.label(books: books)) →" } ?? "Next →",
                    accessibility: neighbors.next.map { "Next note at \($0.label(books: books))" }
                        ?? "No next note in this work",
                    enabled: neighbors.next != nil
                ) { openNeighbor(neighbors.next) }
            }
        }
    }

    private var referenceCard: some View {
        card {
            HStack(alignment: .lastTextBaseline, spacing: 8) {
                Text(referenceLabel)
                    .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .accessibilityAddTraits(.isHeader)
                Text(translationShort)
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                Spacer()
            }
            if !verseText.isEmpty {
                Text(verseText)
                    .font(Typography.reading(size: 13.5, serif: true))
                    .foregroundColor(t.ink.opacity(0.82))
                    .lineSpacing(4)
                    .fixedSize(horizontal: false, vertical: true)
                    .textSelection(.enabled)
            }
            let others = StudyDesk.sortWorks(verseWorks.filter { $0 != workID })
            if !others.isEmpty {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Also at this verse")
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(t.secondary)
                    FlowLayout(spacing: 8, lineSpacing: 8) {
                        ForEach(others, id: \.self) { other in
                            Button {
                                openWorkAt(other, targetBook: book, targetChapter: chapter, targetVerse: verse)
                            } label: {
                                Text(StudyDesk.workName(other))
                                    .font(.system(size: 11.5, weight: .medium))
                                    .foregroundColor(t.accent)
                                    .padding(.horizontal, 14)
                                    .frame(minHeight: 44)
                                    .background(Capsule().fill(t.accent.opacity(0.08)))
                                    .contentShape(Capsule())
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("Show \(StudyDesk.workName(other)) at \(referenceLabel)")
                        }
                    }
                }
            }
        }
    }

    @ViewBuilder
    private func noteCard(_ currentWork: CommentaryWork) -> some View {
        if !dataLoaded {
            card {
                Text("Loading the note…")
                    .font(.system(size: 12.5))
                    .foregroundColor(t.secondary)
            }
        } else if entries.isEmpty {
            card {
                Text("No note here")
                    .font(.system(size: 10.5, weight: .semibold))
                    .tracking(1.1)
                    .foregroundColor(t.secondary)
                Text("\(currentWork.shortName) has no note on \(referenceLabel).")
                    .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityAddTraits(.isHeader)
                Text(
                    neighbors.next != nil || neighbors.previous != nil
                        ? "Use Previous or Next to reach the nearest note, or choose another work at this verse."
                        : "This work has no notes in this part of the Bible. Choose another work from the library."
                )
                .font(.system(size: 12.5))
                .foregroundColor(t.secondary)
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
                if let next = neighbors.next {
                    deskButton(
                        "Next note · \(next.label(books: books))",
                        accessibility: "Go to the next note at \(next.label(books: books))",
                        primary: true
                    ) { openNeighbor(next) }
                } else if let previous = neighbors.previous {
                    deskButton(
                        "Previous note · \(previous.label(books: books))",
                        accessibility: "Go to the previous note at \(previous.label(books: books))",
                        primary: true
                    ) { openNeighbor(previous) }
                }
            }
        } else {
            card {
                ForEach(Array(entries.enumerated()), id: \.offset) { index, entry in
                    if index > 0 {
                        Spacer(minLength: 2)
                    }
                    Text(StudyDesk.rangeLabel(entry))
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(t.accent)
                    Text(entry.body)
                        .font(Typography.reading(size: 14, serif: true))
                        .foregroundColor(t.ink.opacity(0.92))
                        .lineSpacing(4)
                        .fixedSize(horizontal: false, vertical: true)
                        .textSelection(.enabled)
                }
            }
        }
    }

    private func overviewCard(_ currentWork: CommentaryWork) -> some View {
        card {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Chapter overview")
                        .font(.system(size: 10.5, weight: .semibold))
                        .tracking(1.1)
                        .foregroundColor(t.secondary)
                    Text("\(chapterLabel) · \(chapterEntries.count) \(chapterEntries.count == 1 ? "note" : "notes")")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                deskButton(
                    showOverview ? "Hide overview" : "Show overview",
                    accessibility: showOverview
                        ? "Hide the chapter overview for \(chapterLabel)"
                        : "Show the chapter overview for \(chapterLabel)"
                ) { showOverview.toggle() }
            }
            if showOverview {
                if chapterEntries.isEmpty {
                    Text("\(currentWork.shortName) has no notes in \(chapterLabel).")
                        .font(.system(size: 12.5))
                        .foregroundColor(t.secondary)
                } else {
                    ForEach(Array(chapterEntries.enumerated()), id: \.offset) { _, entry in
                        overviewRow(entry, currentWork: currentWork)
                    }
                }
            }
        }
    }

    private func overviewRow(_ entry: CommentaryEntry, currentWork: CommentaryWork) -> some View {
        let label = StudyDesk.rangeLabel(entry)
        let selected = entry.verseStart == verse
        return Button {
            verse = entry.verseStart
            showOverview = false
        } label: {
            VStack(alignment: .leading, spacing: 3) {
                Text(StudyDesk.referenceLabel(books: books, book: entry.book, chapter: entry.chapter, verse: entry.verseStart))
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(t.accent)
                Text(StudyDesk.plainSnippet(entry.body, limit: 150))
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                    .lineLimit(2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .frame(minHeight: 44)
            .background(RoundedRectangle(cornerRadius: 8).fill(selected ? t.selection : t.bg2.opacity(0.55)))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Open \(currentWork.shortName) at \(chapterLabel):\(label)")
        .accessibilityValue(selected ? "Selected" : "")
    }

    private func searchResultsPane(query: String, scopeLabel: String, results: [CommentaryEntry]) -> some View {
        card {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Search results")
                        .font(Typography.reading(size: 19, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                        .accessibilityAddTraits(.isHeader)
                    Text("“\(query)” \(scopeLabel) · \(results.count) \(results.count == 1 ? "match" : "matches")")
                        .font(.system(size: 10))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                deskButton("Back to reading", accessibility: "Back to the reading pane") {
                    searchResults = nil
                    searchedQuery = ""
                }
            }
            if results.isEmpty {
                Text("No matches")
                    .font(Typography.reading(size: 18, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                Text("None of the bundled commentaries mention “\(query)”. Try fewer words, or search all works instead of just this one.")
                    .font(.system(size: 12.5))
                    .foregroundColor(t.secondary)
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                ForEach(Array(results.enumerated()), id: \.offset) { _, entry in
                    searchResultRow(entry)
                }
            }
        }
    }

    private func searchResultRow(_ entry: CommentaryEntry) -> some View {
        let work = StudyDesk.work(entry.work)
        let label = StudyDesk.referenceLabel(books: books, book: entry.book, chapter: entry.chapter, verse: entry.verseStart)
        return Button {
            openWorkAt(entry.work, targetBook: entry.book, targetChapter: entry.chapter, targetVerse: entry.verseStart)
        } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(work.shortName)
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundColor(t.accent)
                Text(label)
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary)
                Text(StudyDesk.plainSnippet(entry.body, limit: 220))
                    .font(Typography.reading(size: 13, serif: true))
                    .foregroundColor(t.ink.opacity(0.9))
                    .lineLimit(3)
                    .padding(.top, 2)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .frame(minHeight: 44)
            .background(RoundedRectangle(cornerRadius: 8).fill(t.bg2.opacity(0.55)))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Open \(work.shortName) at \(label)")
    }

    private func card<Content: View>(
        spacing: CGFloat = 10,
        @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: spacing) { content() }
            .frame(maxWidth: .infinity, alignment: .leading)
            .cardSurface(t, padding: 18)
    }

    // MARK: - Actions and loading

    private func loadWorks() {
        let works = app.bible.commentaryWorks()
        workCounts = app.bible.commentaryWorkCounts()
        recent = StudyDesk.parseRecent(user.string(StudyDesk.recentSetting))
        let current = workID ?? initial.work
        if let requested = current, works.contains(requested) {
            workID = requested
        } else {
            let covering = app.bible.commentary(book: book, chapter: chapter, verse: verse).map { $0.work }
            workID = StudyDesk.pickInitialWork(available: works, covering: covering, requested: current)
        }
        availableWorks = works
    }

    private func reload() {
        guard let currentWork = workID else { return }
        dataLoaded = false
        entries = app.bible.commentaryForWork(currentWork, book: book, chapter: chapter, verse: verse)
        chapterEntries = app.bible.commentaryChapterForWork(currentWork, book: book, chapter: chapter)
        neighbors = app.bible.commentaryNeighbors(currentWork, book: book, chapter: chapter, verse: verse)
        verseWorks = app.bible.commentary(book: book, chapter: chapter, verse: verse).map { $0.work }.uniqued()
        verseText = app.bible.verseText(translation: app.translationCode, book: book, chapter: chapter, verse: verse) ?? ""
        dataLoaded = true
        let updated = StudyDesk.addRecent(recent, work: currentWork, book: book, chapter: chapter, verse: verse)
        if updated != recent {
            recent = updated
            user.setSetting(StudyDesk.recentSetting, StudyDesk.encodeRecent(updated))
        }
    }

    private func jumpToReference() {
        guard let ref = parsedRef else { return }
        book = ref.book
        chapter = ref.chapter
        verse = ref.verse ?? 1
        searchResults = nil
    }

    private func runSearch() {
        let query = searchInput.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else {
            searchResults = nil
            searchedQuery = ""
            return
        }
        let thisWorkOnly = searchThisWorkOnly && workID != nil
        let scopeWork = thisWorkOnly ? workID : nil
        searchBusy = true
        searchedQuery = query
        searchedThisWorkOnly = thisWorkOnly
        let bible = app.bible
        DispatchQueue.global(qos: .userInitiated).async {
            let found = bible.searchCommentary(query, limit: 40, work: scopeWork)
            DispatchQueue.main.async {
                searchResults = found
                searchBusy = false
            }
        }
    }

    private func openWorkAt(_ id: String, targetBook: Int, targetChapter: Int, targetVerse: Int) {
        workID = id
        book = targetBook
        chapter = targetChapter
        verse = targetVerse
        searchResults = nil
    }

    private func openNeighbor(_ ref: CommentaryRangeRef?) {
        guard let ref else { return }
        book = ref.book
        chapter = ref.chapter
        verse = ref.verseStart
    }
}
