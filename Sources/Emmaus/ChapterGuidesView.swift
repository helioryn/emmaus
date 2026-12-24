import SwiftUI

/// Chapter guides: pick a book and chapter to see the public-domain guide —
/// Matthew Henry's chapter introduction and outline, per-chapter study
/// questions with a "Show passage" reveal, top cross-reference connections,
/// and the book timeline and "Christ in this book" note (Scofield 1917,
/// Hodgkin 1909).
///
/// Every section is the authors' own text stored in the shared `bible.db`
/// (`chapter_guides`, `book_guides`, `guide_sources`); sections with no source
/// coverage are omitted, and chapters with no rows at all show an honest empty
/// state. Attributions stay verbatim in English as legal notices.
struct ChapterGuidesView: View {
    @EnvironmentObject var app: AppState

    @State private var book: Int
    @State private var chapter: Int
    @State private var revealed: Set<Int> = []
    @State private var chapterRows: [GuideRow] = []
    @State private var bookRows: [BookGuideRow] = []
    @State private var connections: [GuideConnection] = []
    @State private var sources: [String: GuideSource] = [:]
    @State private var chapterData: ChapterData?
    @State private var loadedKey: String?

    init(initialBook: Int, initialChapter: Int) {
        _book = State(initialValue: initialBook)
        _chapter = State(initialValue: max(1, initialChapter))
    }

    private var t: Theme { app.theme }
    private var books: [Book] { app.bible.books }

    private var selectedBook: Book? {
        books.first { $0.id == book } ?? books.first
    }

    private var chapterCount: Int {
        max(1, selectedBook?.chapters ?? 1)
    }

    private var activeChapter: Int {
        min(max(chapter, 1), chapterCount)
    }

    private var loadKey: String {
        "\(book)-\(activeChapter)-\(app.translationCode)"
    }

    private var chapterKey: String {
        "\(book)-\(activeChapter)"
    }

    var body: some View {
        VStack(spacing: 0) {
            SectionHeaderBar(
                title: "Chapter guides",
                subtitle: "Understand this chapter: what happens, study questions, connections, a timeline and Christ in this book — all from public-domain writers.",
                theme: t
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    pickerCard
                    if loadedKey == loadKey {
                        content
                    } else {
                        card {
                            Text("Opening the chapter guide…")
                                .font(.system(size: 12.5))
                                .foregroundColor(t.secondary)
                        }
                    }
                }
                .frame(maxWidth: 900, alignment: .leading)
                .padding(.horizontal, 24)
                .padding(.vertical, 18)
                .frame(maxWidth: .infinity)
            }
        }
        .background(t.bg)
        .onAppear { load() }
        .onChange(of: loadKey) { _, _ in load() }
        .onChange(of: chapterKey) { _, _ in revealed.removeAll() }
    }

    // MARK: - Loading

    private func load() {
        let currentBook = selectedBook?.id ?? book
        let currentChapter = activeChapter
        chapterRows = app.bible.chapterGuides(book: currentBook, chapter: currentChapter)
        bookRows = app.bible.bookGuides(book: currentBook)
        connections = app.bible.chapterConnections(book: currentBook, chapter: currentChapter)
        sources = app.bible.guideSources()
        chapterData = app.bible.chapter(
            translation: app.translationCode,
            book: currentBook,
            chapter: currentChapter
        )
        loadedKey = loadKey
    }

    // MARK: - Pickers

    private var pickerCard: some View {
        card {
            HStack(spacing: 12) {
                Menu {
                    ForEach(books) { item in
                        Button(item.name) {
                            book = item.id
                            chapter = 1
                            revealed.removeAll()
                        }
                    }
                } label: {
                    pickerLabel(label: "Book", value: selectedBook?.name ?? "")
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .accessibilityLabel("Choose a Bible book: \(selectedBook?.name ?? "")")

                Menu {
                    ForEach(1...chapterCount, id: \.self) { number in
                        Button("\(number)") {
                            chapter = number
                            revealed.removeAll()
                        }
                    }
                } label: {
                    pickerLabel(label: "Chapter", value: "\(activeChapter)")
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
                .accessibilityLabel("Choose a chapter of \(selectedBook?.name ?? ""): \(activeChapter)")

                Spacer()
            }
        }
    }

    private func pickerLabel(label: String, value: String) -> some View {
        HStack(spacing: 8) {
            Text(label)
                .font(.system(size: 10, weight: .semibold))
                .foregroundColor(t.secondary)
            Text(value)
                .font(.system(size: 12.5, weight: .semibold))
                .foregroundColor(t.ink)
            Image(systemName: "chevron.down")
                .font(.system(size: 8, weight: .bold))
                .foregroundColor(t.secondary)
        }
        .padding(.horizontal, 14)
        .frame(minHeight: ChapterGuides.minTargetHeight)
        .background(RoundedRectangle(cornerRadius: 10).fill(t.bg2))
        .contentShape(Rectangle())
    }

    // MARK: - Content

    @ViewBuilder
    private var content: some View {
        let sections = ChapterGuides.chapterSections(chapterRows)
        let whatHappens = sections[ChapterGuides.whatHappens] ?? []
        let outline = sections[ChapterGuides.outline] ?? []
        let questions = sections[ChapterGuides.question] ?? []
        let christ = bookRows.filter { $0.section == ChapterGuides.christ }
        let timeline = bookRows.filter { $0.section == ChapterGuides.timeline }
        let currentBook = selectedBook?.id ?? book

        if !ChapterGuides.hasGuideContent(chapterRows: chapterRows, bookRows: bookRows) {
            card {
                Text("No guide yet for this chapter")
                    .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                    .foregroundColor(t.ink)
                    .accessibilityAddTraits(.isHeader)
                Text("The public-domain sources in this library do not cover \(ChapterGuides.passageLabel(books: books, book: currentBook, chapter: activeChapter, range: nil)) yet. Try another chapter, or read it in the reader.")
                    .font(.system(size: 12.5))
                    .foregroundColor(t.secondary)
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
            }
        } else {
            if !whatHappens.isEmpty {
                sectionCard("What happens") {
                    ForEach(Array(whatHappens.enumerated()), id: \.offset) { _, row in
                        Text(row.body)
                            .font(Typography.reading(size: 15, serif: true))
                            .foregroundColor(t.ink)
                            .lineSpacing(5)
                            .fixedSize(horizontal: false, vertical: true)
                            .textSelection(.enabled)
                    }
                }
            }

            if !outline.isEmpty {
                sectionCard("Outline") {
                    ForEach(Array(outline.enumerated()), id: \.offset) { _, row in
                        outlineRow(row)
                    }
                }
            }

            if !connections.isEmpty {
                sectionCard("Connections") {
                    ForEach(Array(connections.enumerated()), id: \.offset) { _, connection in
                        connectionRow(connection)
                    }
                }
            }

            if !questions.isEmpty {
                sectionCard("Questions") {
                    ForEach(Array(questions.enumerated()), id: \.offset) { index, row in
                        questionRow(index: index, row: row, currentBook: currentBook)
                    }
                }
            }

            if !timeline.isEmpty {
                sectionCard("Timeline") {
                    ForEach(Array(timeline.enumerated()), id: \.offset) { _, row in
                        Text(row.body)
                            .font(Typography.reading(size: 14, serif: true))
                            .foregroundColor(t.ink)
                            .lineSpacing(5)
                            .fixedSize(horizontal: false, vertical: true)
                            .textSelection(.enabled)
                    }
                }
            }

            if !christ.isEmpty {
                sectionCard("Christ in this book") {
                    ForEach(Array(christ.enumerated()), id: \.offset) { _, row in
                        ForEach(Array(ChapterGuides.paragraphs(row.body).enumerated()), id: \.offset) { _, paragraph in
                            Text(paragraph)
                                .font(Typography.reading(size: 14, serif: true))
                                .foregroundColor(t.ink)
                                .lineSpacing(5)
                                .fixedSize(horizontal: false, vertical: true)
                                .textSelection(.enabled)
                        }
                    }
                }
            }

            let used = chapterRows.map { $0.source } + bookRows.map { $0.source }
            let attributions = ChapterGuides.attributionsFor(
                sources: sources,
                usedSourceIDs: used,
                hasConnections: !connections.isEmpty
            )
            if !attributions.isEmpty {
                sectionCard("Sources and licences") {
                    ForEach(Array(attributions.enumerated()), id: \.offset) { _, line in
                        Text(line)
                            .font(.system(size: 10.5))
                            .foregroundColor(t.secondary)
                            .lineSpacing(3)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
        }
    }

    private func outlineRow(_ row: GuideRow) -> some View {
        let detail = (row.detail ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let prefix = ChapterGuides.outlinePrefix(row.detail)
        return HStack(alignment: .firstTextBaseline, spacing: 8) {
            if !prefix.isEmpty {
                Text(prefix)
                    .font(Typography.reading(size: 14, serif: true, weight: .semibold))
                    .foregroundColor(t.accent)
            }
            Text(row.body)
                .font(Typography.reading(size: 14, serif: true))
                .foregroundColor(t.ink)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Outline point \(detail): \(row.body)")
    }

    private func connectionRow(_ connection: GuideConnection) -> some View {
        let low = min(connection.verseStart, connection.verseEnd)
        let high = max(connection.verseStart, connection.verseEnd)
        let range = low...max(low, high)
        let label = ChapterGuides.passageLabel(
            books: books,
            book: connection.book,
            chapter: connection.chapter,
            range: range
        )
        return Button {
            app.open(book: connection.book, chapter: connection.chapter, verse: range.lowerBound)
        } label: {
            HStack(spacing: 8) {
                Text(label)
                    .font(.system(size: 12.5, weight: .medium))
                    .foregroundColor(t.accent)
                Spacer(minLength: 4)
                Image(systemName: "arrow.right")
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundColor(t.secondary)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .frame(minHeight: ChapterGuides.minTargetHeight)
            .background(RoundedRectangle(cornerRadius: 10).fill(t.bg2.opacity(0.45)))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Open \(label) in the reader")
    }

    private func questionRow(index: Int, row: GuideRow, currentBook: Int) -> some View {
        let number = ChapterGuides.questionNumber(index: index)
        let open = revealed.contains(row.position)
        let parsed = ChapterGuides.parseRange(row.detail)
        let maxVerse = chapterData?.verses.last?.number ?? 0
        let range = ChapterGuides.resolveRange(parsed, maxVerse: maxVerse)
        let reference = ChapterGuides.passageLabel(
            books: books,
            book: currentBook,
            chapter: activeChapter,
            range: range
        )
        let translationShort = app.bible.translation(app.translationCode)?.short ?? app.translationCode
        let canReveal = chapterData != nil && range != nil
        return VStack(alignment: .leading, spacing: 6) {
            Text("Question \(number)")
                .font(.system(size: 10, weight: .semibold))
                .foregroundColor(t.accent)
            Text(row.body)
                .font(Typography.reading(size: 15, serif: true))
                .foregroundColor(t.ink)
                .lineSpacing(4)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityLabel("Question \(number): \(row.body)")
            Button {
                if open {
                    revealed.remove(row.position)
                } else {
                    revealed.insert(row.position)
                }
            } label: {
                Text(open ? "Hide passage" : "Show passage")
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundColor(canReveal ? (open ? t.ink : (t.isDark ? t.bg : Color.white)) : t.secondary.opacity(0.55))
                    .padding(.horizontal, 14)
                    .frame(minHeight: ChapterGuides.minTargetHeight)
                    .background(
                        Capsule().fill(canReveal ? (open ? t.bg2 : t.accent) : t.bg2)
                    )
                    .contentShape(Capsule())
            }
            .buttonStyle(.plain)
            .disabled(!canReveal)
            .accessibilityLabel(open ? "Hide the passage for: \(row.body)" : "Show the passage for: \(row.body)")
            .accessibilityValue(open ? "Shown" : "Hidden")

            if open {
                if chapterData == nil {
                    Text("The passage text isn't available in \(translationShort).")
                        .font(.system(size: 10.5))
                        .foregroundColor(t.secondary)
                } else if range == nil {
                    Text("Loading the passage…")
                        .font(.system(size: 10.5))
                        .foregroundColor(t.secondary)
                } else if let range {
                    Text("Passage to read: \(reference)")
                        .font(.system(size: 10.5))
                        .foregroundColor(t.secondary)
                    let verses = (chapterData?.verses ?? []).filter { range.contains($0.number) }
                    if verses.isEmpty {
                        Text("The passage text isn't available in \(translationShort).")
                            .font(.system(size: 10.5))
                            .foregroundColor(t.secondary)
                    } else {
                        VStack(alignment: .leading, spacing: 6) {
                            ForEach(verses) { verse in
                                HStack(alignment: .firstTextBaseline, spacing: 8) {
                                    Text("\(verse.number)")
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundColor(t.accent)
                                        .frame(minWidth: 22, alignment: .leading)
                                    Text(verse.text)
                                        .font(Typography.reading(size: 14, serif: true))
                                        .foregroundColor(t.ink)
                                        .lineSpacing(4)
                                        .fixedSize(horizontal: false, vertical: true)
                                }
                            }
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 12).fill(t.bg2.opacity(0.55)))
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    // MARK: - Cards

    private func card<Content: View>(
        spacing: CGFloat = 12,
        @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: spacing) { content() }
            .frame(maxWidth: .infinity, alignment: .leading)
            .cardSurface(t, padding: 20)
    }

    private func sectionCard<Content: View>(
        _ title: String,
        @ViewBuilder content: () -> Content
    ) -> some View {
        card {
            Text(title)
                .font(.system(size: 10.5, weight: .semibold))
                .tracking(1.4)
                .foregroundColor(t.accent)
                .accessibilityLabel("\(title) section")
                .accessibilityAddTraits(.isHeader)
            content()
        }
    }
}
