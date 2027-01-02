import SwiftUI
import AppKit

struct StudyPanel: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    @EnvironmentObject var speech: SpeechService

    @State private var crossRefs: [CrossRef] = []
    @State private var commentary: [CommentaryEntry] = []
    @State private var interlinear: [InterlinearWord] = []
    @State private var verseWords: [StrongsEntry] = []
    @State private var noteText = ""
    @State private var noteLoaded = false
    @State private var selectedWork = ""
    @State private var showAllOccurrences = false
    @State private var glanceTranslations: [(String, String, String)] = []
    @State private var tagInput = ""
    @FocusState private var noteFocused: Bool

    private var refKey: String {
        "\(app.bookId)-\(app.chapter)-\(app.selectedVerse ?? 0)-\(app.selectedStrongs ?? "")-\(app.translationCode)"
    }

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            header
            if app.selectedVerse != nil {
                tabBar
                Divider().overlay(t.border.opacity(0.6))
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        switch app.inspectorTab {
                        case .study: studyTab
                        case .word: wordTab
                        case .interlinear: interlinearTab
                        case .compare: compareTab
                        case .commentary: commentaryTab
                        case .notes: notesTab
                        }
                    }
                    .padding(16)
                }
            } else {
                EmptyState(icon: "cursorarrow.click.2", title: "Select a verse",
                           message: "Click any verse number or word to open cross-references, commentary, the original language, and your notes.",
                           theme: t)
            }
        }
        .frame(width: 376)
        .background(t.panel)
        .environment(\.panelScale, app.panelScale)
        .task(id: refKey) { reload() }
        .onChange(of: app.inspectorTab) { _, tab in
            if tab == .notes { loadNote() }
        }
        .onChange(of: app.noteFocusRequest) { _, _ in
            app.inspectorTab = .notes
            loadNote()
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { noteFocused = true }
        }
    }

    // MARK: - Header

    private var header: some View {
        let t = app.theme
        let ref = ReferenceParser.label(book: app.bookId, chapter: app.chapter, verse: app.selectedVerse)
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                SectionLabel(text: "Study", theme: t)
                Spacer()
                if app.selectedVerse != nil {
                    Button("A−") { app.adjustPanelScale(-0.1) }
                        .buttonStyle(.plain)
                        .panelFont(10)
                        .foregroundColor(t.secondary)
                        .help("Smaller panel text")
                    Button("A+") { app.adjustPanelScale(0.1) }
                        .buttonStyle(.plain)
                        .panelFont(11, weight: .semibold)
                        .foregroundColor(t.accent)
                        .help("Larger panel text")
                    Button {
                        app.toggleBookmark()
                    } label: {
                        Image(systemName: isBookmarked ? "bookmark.fill" : "bookmark")
                            .panelFont(12)
                            .foregroundColor(isBookmarked ? t.accent : t.secondary)
                    }
                    .buttonStyle(.plain)
                    .help("Bookmark")
                    .accessibilityLabel(isBookmarked ? "Remove bookmark" : "Add bookmark")
                    Button {
                        app.requestNoteFocus()
                    } label: {
                        Image(systemName: user.note(book: app.bookId, chapter: app.chapter, verse: app.selectedVerse ?? 0) == nil ? "note.text" : "note.text.badge.plus")
                            .panelFont(12)
                            .foregroundColor(t.secondary)
                    }
                    .buttonStyle(.plain)
                    .help("Add note")
                    .accessibilityLabel("Add note")
                }
                Button {
                    app.showInspector = false
                } label: {
                    Image(systemName: "xmark")
                        .panelFont(11, weight: .semibold)
                        .foregroundColor(t.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Close study panel")
            }
            Text(ref)
                .panelFont(23, weight: .semibold, design: .serif)
                .foregroundColor(t.ink)
            if let text = app.selectedVerseText {
                Text(text)
                    .panelFont(13, design: .serif)
                    .foregroundColor(t.secondary)
                    .lineSpacing(3)
                    .lineLimit(4)
                    .textSelection(.enabled)
            }
        }
        .padding(.horizontal, 18)
        .padding(.top, 14)
        .padding(.bottom, 10)
    }

    private var isBookmarked: Bool {
        guard let v = app.selectedVerse else { return false }
        return user.isBookmarked(book: app.bookId, chapter: app.chapter, verse: v)
    }

    // MARK: - Tabs

    private var tabBar: some View {
        let t = app.theme
        return HStack(spacing: 0) {
            ForEach(InspectorTab.allCases) { tab in
                Button {
                    app.inspectorTab = tab
                    if tab == .notes { loadNote() }
                } label: {
                    VStack(spacing: 5) {
                        Image(systemName: tab.icon)
                            .panelFont(11.5, weight: .medium)
                        Text(tab.title)
                            .panelFont(9.5, weight: .medium)
                    }
                    .foregroundColor(app.inspectorTab == tab ? t.accent : t.secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 7)
                    .overlay(alignment: .bottom) {
                        if app.inspectorTab == tab {
                            Rectangle().fill(t.accent).frame(height: 1.5)
                        }
                    }
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 6)
    }

    // MARK: - Study tab

    private var studyTab: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 16) {
            glanceSection(t)
            trailSection(t)
            if !crossRefs.isEmpty {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        SectionLabel(text: "Cross References", theme: t)
                        Spacer()
                        Text("\(crossRefs.count)")
                            .panelFont(10, weight: .medium)
                            .foregroundColor(t.secondary)
                    }
                    VStack(spacing: 0) {
                        ForEach(Array(crossRefs.prefix(18))) { ref in
                            CrossRefRow(ref: ref, theme: t) {
                                app.follow(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart)
                                app.open(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart)
                            }
                        }
                    }
                    .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
                }
            }

            if !commentary.isEmpty {
                Button {
                    app.inspectorTab = .commentary
                } label: {
                    HStack(spacing: 10) {
                        Image(systemName: "book.pages")
                            .panelFont(13)
                            .foregroundColor(t.accent)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Commentary")
                                .panelFont(11.5, weight: .semibold)
                                .foregroundColor(t.ink)
                            Text(commentary.map { BibleStore.commentaryNames[$0.work] ?? $0.work }.uniqued().joined(separator: " · "))
                                .panelFont(9.5)
                                .foregroundColor(t.secondary)
                                .lineLimit(1)
                        }
                        Spacer()
                        Image(systemName: "arrow.right")
                            .panelFont(9)
                            .foregroundColor(t.secondary)
                    }
                    .padding(11)
                    .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
                }
                .buttonStyle(.plain)
            }

            VStack(alignment: .leading, spacing: 8) {
                SectionLabel(text: "Theologians", theme: t)
                VStack(spacing: 0) {
                    ForEach(app.theologianLinks()) { link in
                        Button {
                            app.openInBrowser(link.url)
                        } label: {
                            HStack(spacing: 10) {
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(link.name)
                                        .panelFont(12, weight: .medium)
                                        .foregroundColor(t.ink)
                                    Text(link.subtitle)
                                        .panelFont(10)
                                        .foregroundColor(t.secondary)
                                }
                                Spacer()
                                Image(systemName: "arrow.up.right")
                                    .panelFont(9.5)
                                    .foregroundColor(t.secondary)
                            }
                            .padding(.horizontal, 11)
                            .padding(.vertical, 8)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        if link.id != "Bible Hub" {
                            Divider().overlay(t.border.opacity(0.5)).padding(.leading, 11)
                        }
                    }
                }
                .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
                Text("Opens the passage in your browser. MacArthur's study notes are copyrighted and are not bundled.")
                    .panelFont(9.5)
                    .foregroundColor(t.secondary.opacity(0.8))
            }
        }
    }

    private var commentarySection: some View {
        let t = app.theme
        let works = Array(Set(commentary.map { $0.work })).sorted()
        let current = works.contains(selectedWork) ? selectedWork : preferredWork(works)
        let entries = commentary.filter { $0.work == current }
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                SectionLabel(text: "Commentary", theme: t)
                Spacer()
                Menu {
                    ForEach(works, id: \.self) { w in
                        Button(BibleStore.commentaryNames[w] ?? w) {
                            selectedWork = w
                        }
                    }
                } label: {
                    Text(BibleStore.commentaryNames[current] ?? current)
                        .panelFont(10, weight: .medium)
                        .foregroundColor(t.accent)
                }
                .menuStyle(.borderlessButton)
                .fixedSize()
            }
            studyDeskLink(theme: t)
            VStack(alignment: .leading, spacing: 12) {
                ForEach(entries) { e in
                    VStack(alignment: .leading, spacing: 5) {
                        Text(ReferenceParser.label(book: e.book, chapter: e.chapter, verse: e.verseStart))
                            .panelFont(9.5, weight: .semibold)
                            .foregroundColor(t.accent)
                        Text(e.body)
                            .panelFont(12.5, design: .serif)
                            .foregroundColor(t.ink.opacity(0.92))
                            .lineSpacing(3.5)
                            .textSelection(.enabled)
                    }
                }
            }
            .padding(12)
            .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
        }
    }

    // MARK: - Word tab

    private func tagSection(_ t: Theme, verse: Int) -> some View {
        let key = VerseKey(book: app.bookId, chapter: app.chapter, verse: verse)
        let tags = user.tags(for: key)
        return VStack(alignment: .leading, spacing: 7) {
            SectionLabel(text: "Tags", theme: t)
            if !tags.isEmpty {
                FlowLayout(spacing: 5, lineSpacing: 5) {
                    ForEach(tags, id: \.self) { tag in
                        HStack(spacing: 4) {
                            Text(tag)
                                .panelFont(9.5)
                                .foregroundColor(t.ink.opacity(0.9))
                            Button {
                                user.removeTag(tag, book: app.bookId, chapter: app.chapter, verse: verse)
                            } label: {
                                Image(systemName: "xmark")
                                    .panelFont(6.5, weight: .bold)
                                    .foregroundColor(t.secondary)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(Capsule().fill(t.card))
                    }
                }
            }
            HStack(spacing: 6) {
                TextField("Add a tag", text: $tagInput)
                    .textFieldStyle(.plain)
                    .panelFont(10.5)
                    .onSubmit { commitTag(verse: verse) }
                Button("Add") { commitTag(verse: verse) }
                    .buttonStyle(.plain)
                    .panelFont(10, weight: .medium)
                    .foregroundColor(t.accent)
                    .disabled(tagInput.trimmingCharacters(in: .whitespaces).isEmpty)
            }
        }
    }

    private func commitTag(verse: Int) {
        user.addTag(tagInput, book: app.bookId, chapter: app.chapter, verse: verse)
        tagInput = ""
    }

    private func backlinkSection(_ t: Theme, verse: Int) -> some View {
        let key = VerseKey(book: app.bookId, chapter: app.chapter, verse: verse)
        let label = ReferenceParser.label(book: app.bookId, chapter: app.chapter, verse: verse)
        let mentions = user.notesMentioning(label, excluding: key)
        return Group {
            if !mentions.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    SectionLabel(text: "Mentioned in your notes", theme: t)
                    ForEach(mentions) { note in
                        Button {
                            app.open(book: note.book, chapter: note.chapter, verse: note.verse)
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(ReferenceParser.label(book: note.book, chapter: note.chapter, verse: note.verse))
                                    .panelFont(9, weight: .semibold)
                                    .foregroundColor(t.accent)
                                Text(note.body.replacingOccurrences(of: "\n", with: " "))
                                    .panelFont(10.5)
                                    .foregroundColor(t.secondary)
                                    .lineLimit(2)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            .padding(8)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    /// The one-panel answer: the verse's words, a commentary excerpt and other
    /// translations, before the reader asks a second question.
    @ViewBuilder
    private func glanceSection(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            if let code = app.selectedMorph(),
               let plain = Morphology.plainEnglish(code, bible: app.bible) {
                VStack(alignment: .leading, spacing: 2) {
                    SectionLabel(text: "This word", theme: t)
                    Text(plain)
                        .panelFont(12, design: .serif)
                        .foregroundColor(t.ink.opacity(0.9))
                }
            }
            if !verseWords.isEmpty {
                SectionLabel(text: "Words in this verse", theme: t)
                FlowLayout(spacing: 5, lineSpacing: 5) {
                    ForEach(verseWords.prefix(10)) { word in
                        Button {
                            app.lookupStrongs(word.id)
                            app.inspectorTab = .word
                        } label: {
                            HStack(spacing: 3) {
                                Text(word.id)
                                    .panelFont(8.5, weight: .bold)
                                    .foregroundColor(t.accent)
                                Text(word.gloss.isEmpty ? word.translit : String(word.gloss.prefix(18)))
                                    .panelFont(10)
                                    .foregroundColor(t.ink.opacity(0.9))
                            }
                            .padding(.horizontal, 7)
                            .padding(.vertical, 3)
                            .background(Capsule().fill(t.card))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            if let first = commentary.first {
                Button {
                    app.inspectorTab = .commentary
                } label: {
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text(BibleStore.commentaryNames[first.work] ?? first.work)
                                .panelFont(9.5, weight: .semibold)
                                .foregroundColor(t.accent)
                            Text("·")
                                .foregroundColor(t.secondary.opacity(0.5))
                            Text(ReferenceParser.label(book: first.book, chapter: first.chapter, verse: first.verseStart))
                                .panelFont(9)
                                .foregroundColor(t.secondary)
                        }
                        Text(first.body.replacingOccurrences(of: "\n", with: " "))
                            .panelFont(11.5, design: .serif)
                            .foregroundColor(t.ink.opacity(0.85))
                            .lineLimit(4)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            if !glanceTranslations.isEmpty {
                VStack(alignment: .leading, spacing: 6) {
                    ForEach(glanceTranslations, id: \.0) { item in
                        HStack(alignment: .top, spacing: 7) {
                            Text(item.1)
                                .panelFont(9, weight: .semibold)
                                .foregroundColor(t.accent)
                                .frame(width: 34, alignment: .leading)
                            Text(item.2)
                                .panelFont(11, design: .serif)
                                .foregroundColor(t.secondary)
                                .lineLimit(2)
                        }
                    }
                }
            }
        }
        .padding(10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 10).fill(t.bg2.opacity(0.45)))
    }

    private var wordTab: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 14) {
            if let query = app.wordTextQuery {
                textLookup(query, t)
            } else if let id = app.selectedStrongs, let entry = app.bible.strongs(id: id) {
                wordEntry(entry)
                if !verseWords.isEmpty {
                    VStack(alignment: .leading, spacing: 7) {
                        SectionLabel(text: "Words in this verse", theme: t)
                        FlowLayout(spacing: 6, lineSpacing: 6) {
                            ForEach(verseWords) { w in
                                Button {
                                    app.lookupStrongs(w.id)
                                } label: {
                                    HStack(spacing: 3) {
                                        Text(w.id)
                                            .panelFont(10.5, weight: .semibold)
                                        if !w.gloss.isEmpty {
                                            Text(w.gloss.prefix(22))
                                                .panelFont(10)
                                        }
                                    }
                                    .foregroundColor(w.id == id ? t.card : t.accent)
                                    .padding(.horizontal, 7)
                                    .padding(.vertical, 4)
                                    .background(Capsule().fill(w.id == id ? t.accent : t.accent.opacity(0.09)))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
            } else if verseWords.isEmpty {
                EmptyState(icon: "character.book.closed", title: "No Strong's data",
                           message: "This translation is not tagged. Switch to KJV to tap words and study the original language.", theme: t)
                    .frame(height: 220)
            } else {
                VStack(alignment: .leading, spacing: 7) {
                    SectionLabel(text: "Words in this verse", theme: t)
                    ForEach(verseWords) { w in
                        Button {
                            app.lookupStrongs(w.id)
                        } label: {
                            HStack(alignment: .firstTextBaseline, spacing: 8) {
                                Text(w.id)
                                    .panelFont(10, weight: .bold)
                                    .foregroundColor(t.accent)
                                    .frame(width: 44, alignment: .leading)
                                Text(w.lemma)
                                    .font(w.isHebrew ? .system(size: 18) : .system(size: 15))
                                    .foregroundColor(t.ink)
                                Text(w.translit)
                                    .panelFont(11, design: .serif)
                                    .foregroundColor(t.secondary)
                                Spacer()
                                Text(w.gloss)
                                    .panelFont(10.5)
                                    .foregroundColor(t.secondary)
                                    .lineLimit(1)
                            }
                            .padding(.vertical, 5)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(11)
                .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
            }
        }
    }

    /// Works for every translation, tagged or not: the word, its dictionary
    /// entries, and where else it appears in the text being read.
    private func textLookup(_ query: String, _ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Look up “\(query)”")
                .panelFont(21, weight: .semibold, design: .serif)
                .foregroundColor(t.ink)
            Text("\(app.wordTextHits.count) verse\(app.wordTextHits.count == 1 ? "" : "s") in \(app.activeTranslation.short)")
                .panelFont(10)
                .foregroundColor(t.secondary)

            let matching = app.wordTextDictionary.filter { $0.headword.localizedCaseInsensitiveContains(query) }
            let dictionary = matching.isEmpty ? Array(app.wordTextDictionary.prefix(2)) : matching
            if !dictionary.isEmpty {
                SectionLabel(text: "Dictionary", theme: t)
                ForEach(dictionary.prefix(3)) { entry in
                    Button {
                        app.dictionaryDetail = entry
                    } label: {
                        VStack(alignment: .leading, spacing: 3) {
                            HStack(alignment: .firstTextBaseline) {
                                Text(entry.headword)
                                    .panelFont(12, weight: .semibold)
                                    .foregroundColor(t.ink)
                                Spacer()
                                Text(entry.source)
                                    .panelFont(8.5)
                                    .foregroundColor(t.secondary)
                            }
                            Text(entry.body)
                                .panelFont(10.5)
                                .foregroundColor(t.secondary)
                                .lineLimit(3)
                                .multilineTextAlignment(.leading)
                            Text("Read the full entry")
                                .panelFont(9.5, weight: .medium)
                                .foregroundColor(t.accent)
                        }
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }

            if !app.wordTextHits.isEmpty {
                SectionLabel(text: "Occurrences", theme: t)
                ForEach(app.wordTextHits.prefix(12)) { hit in
                    Button {
                        app.open(book: hit.book, chapter: hit.chapter, verse: hit.verse)
                    } label: {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(ReferenceParser.label(book: hit.book, chapter: hit.chapter, verse: hit.verse))
                                .panelFont(10, weight: .semibold)
                                .foregroundColor(t.accent)
                            Text(hit.snippet.replacingOccurrences(of: "⟦", with: "").replacingOccurrences(of: "⟧", with: ""))
                                .panelFont(10.5)
                                .foregroundColor(t.ink.opacity(0.85))
                                .lineLimit(2)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.vertical, 3)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }

            if !app.activeTranslation.hasStrongs {
                Text("This translation is not tagged with Strong's numbers. Open KJV to study the original words.")
                    .panelFont(9.5)
                    .foregroundColor(t.secondary)
                Button("Open KJV") { app.changeTranslation("KJV") }
                    .buttonStyle(SoftButtonStyle(theme: t))
            }
        }
    }

    /// The thread of passages followed from this one, saved automatically.
    @ViewBuilder
    private func trailSection(_ t: Theme) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                SectionLabel(text: "Thread", theme: t)
                Spacer()
                if !app.trail.isEmpty {
                    Button("Save to note") { app.saveTrailToNotes() }
                        .buttonStyle(.plain)
                        .panelFont(10)
                        .foregroundColor(t.accent)
                    Button("Clear") { app.clearTrail() }
                        .buttonStyle(.plain)
                        .panelFont(10)
                        .foregroundColor(t.secondary)
                }
            }
            if app.trail.isEmpty {
                Button {
                    app.addCurrentToTrail()
                } label: {
                    Text("Follow from this verse")
                        .panelFont(10.5)
                        .foregroundColor(t.accent)
                }
                .buttonStyle(.plain)
            } else {
                FlowLayout(spacing: 5, lineSpacing: 5) {
                    ForEach(Array(app.trail.enumerated()), id: \.offset) { index, location in
                        YourTrailChip(index: index + 1, location: location, theme: t) {
                            app.open(book: location.book, chapter: location.chapter,
                                     verse: location.verse)
                        }
                    }
                }
            }
        }
        .padding(10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
    }

    private func wordEntry(_ e: StrongsEntry) -> some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 8) {
                        Text(e.id)
                            .panelFont(10.5, weight: .bold)
                            .foregroundColor(t.accent)
                        Text(e.languageName)
                            .panelFont(9.5, weight: .medium)
                            .foregroundColor(t.secondary)
                    }
                    Text(e.lemma)
                        .panelFont(e.isHebrew ? 34 : 28)
                        .foregroundColor(t.ink)
                        .environment(\.layoutDirection, e.isHebrew ? .rightToLeft : .leftToRight)
                    HStack(spacing: 8) {
                        Text(e.translit)
                            .panelFont(16, design: .serif, italic: true)
                            .foregroundColor(t.secondary)
                        if !e.pronounce.isEmpty {
                            Text("· \(e.pronounce)")
                                .panelFont(11)
                                .foregroundColor(t.secondary.opacity(0.8))
                        }
                    }
                }
                Spacer()
                VStack(spacing: 5) {
                    Button {
                        speech.speakWord(e.lemma, language: e.languageCode)
                    } label: {
                        Label("Say", systemImage: "speaker.wave.2.fill")
                            .panelFont(10.5, weight: .medium)
                            .foregroundColor(t.card)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 5)
                            .background(Capsule().fill(t.accent))
                    }
                    .buttonStyle(.plain)
                    Button {
                        speech.speakWord(e.lemma, language: e.languageCode)
                    } label: {
                        Text("slow").panelFont(9.5).foregroundColor(t.secondary)
                    }
                    .buttonStyle(.plain)
                    .help("Slow playback")
                }
            }

            if let code = app.selectedMorph(),
               let plain = Morphology.plainEnglish(code, bible: app.bible) {
                VStack(alignment: .leading, spacing: 3) {
                    SectionLabel(text: "Here in this verse", theme: t)
                    Text(plain)
                        .panelFont(12.5, design: .serif)
                        .foregroundColor(t.ink.opacity(0.9))
                    Text(code)
                        .panelFont(9)
                        .foregroundColor(t.secondary.opacity(0.7))
                }
                .padding(9)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: 8).fill(t.bg2.opacity(0.5)))
            }

            if !e.gloss.isEmpty {
                Text(e.gloss)
                    .panelFont(12, weight: .medium)
                    .foregroundColor(t.ink)
            }
            if !e.definition.isEmpty {
                Text(e.definition)
                    .panelFont(12.5, design: .serif)
                    .foregroundColor(t.ink.opacity(0.9))
                    .lineSpacing(3.2)
                    .textSelection(.enabled)
            }
            if !e.derivation.isEmpty {
                Text(e.derivation)
                    .panelFont(11)
                    .foregroundColor(t.secondary)
                    .textSelection(.enabled)
            }
            if !e.kjvUsage.isEmpty {
                VStack(alignment: .leading, spacing: 3) {
                    SectionLabel(text: "KJV usage", theme: t)
                    Text(e.kjvUsage)
                        .panelFont(11.5)
                        .foregroundColor(t.secondary)
                        .textSelection(.enabled)
                }
            }
            if !e.morph.isEmpty {
                VStack(alignment: .leading, spacing: 3) {
                    SectionLabel(text: "Morphology", theme: t)
                    HStack(spacing: 6) {
                        Pill(text: e.morph, theme: t)
                        if let exp = app.bible.morphExpansion(e.morph) {
                            Text(exp)
                                .panelFont(10.5)
                                .foregroundColor(t.secondary)
                        }
                    }
                }
            }

            let family = app.bible.strongsFamily(id: e.id).filter { $0.id != e.id }
            if !family.isEmpty {
                DisclosureGroup("Related senses (\(family.count))") {
                    VStack(alignment: .leading, spacing: 6) {
                        ForEach(family) { f in
                            Button {
                                app.lookupStrongs(f.id)
                            } label: {
                                HStack(alignment: .top, spacing: 6) {
                                    Text(f.id).panelFont(9.5, weight: .semibold).foregroundColor(t.accent)
                                    Text(f.gloss.isEmpty ? String(f.definition.prefix(120)) : f.gloss)
                                        .panelFont(11)
                                        .foregroundColor(t.secondary)
                                        .multilineTextAlignment(.leading)
                                }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.top, 5)
                }
                .panelFont(11, weight: .medium)
                .foregroundColor(t.ink)
            }

            occurrencesSection(e)
        }
        .padding(14)
        .background(RoundedRectangle(cornerRadius: 12).fill(t.card))
    }

    private func occurrencesSection(_ e: StrongsEntry) -> some View {
        let t = app.theme
        let occ = app.bible.occurrences(strongs: e.id, limit: showAllOccurrences ? 500 : 40)
        return VStack(alignment: .leading, spacing: 6) {
            HStack {
                SectionLabel(text: "Concordance", theme: t)
                Spacer()
                Text("\(app.bible.occurrenceCount(strongs: e.id)) occurrences")
                    .panelFont(9.5)
                    .foregroundColor(t.secondary)
            }
            VStack(spacing: 0) {
                ForEach(occ) { o in
                    Button {
                        app.open(book: o.book, chapter: o.chapter, verse: o.verse)
                    } label: {
                        HStack(spacing: 8) {
                            Text(ReferenceParser.label(book: o.book, chapter: o.chapter, verse: o.verse))
                                .panelFont(10.5, weight: .medium)
                                .foregroundColor(t.accent)
                                .frame(width: 104, alignment: .leading)
                            Text(o.form)
                                .panelFont(11.5, design: .serif, italic: true)
                                .foregroundColor(t.ink.opacity(0.85))
                                .lineLimit(1)
                            Spacer()
                        }
                        .padding(.vertical, 4)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }
            }
            if !showAllOccurrences && app.bible.occurrenceCount(strongs: e.id) > 40 {
                Button("Show all occurrences") { showAllOccurrences = true }
                    .panelFont(10.5, weight: .medium)
                    .foregroundColor(t.accent)
                    .buttonStyle(.plain)
            }
        }
    }

    // MARK: - Interlinear

    private var interlinearTab: some View {
        let t = app.theme
        let isHebrew = interlinear.first?.isHebrew ?? false
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionLabel(text: isHebrew ? "Hebrew Interlinear" : "Greek Interlinear", theme: t)
                Spacer()
                Toggle("Gloss first", isOn: $app.glossFirst)
                    .toggleStyle(EmmausToggleStyle(theme: t))
                    .panelFont(10)
                    .fixedSize()
                if !interlinear.isEmpty {
                    Button {
                        let text = interlinear.map { $0.text }.joined(separator: " ")
                        speech.speakWord(text, language: isHebrew ? "he" : "grc")
                    } label: {
                        Image(systemName: "speaker.wave.2").panelFont(11)
                    }
                    .buttonStyle(.plain)
                    .foregroundColor(t.accent)
                    .accessibilityLabel("Read interlinear aloud")
                }
            }
            if interlinear.isEmpty {
                EmptyState(icon: "textformat.abc.dottedunderline", title: "No interlinear text",
                           message: "Original-language word data is available for every Hebrew and Greek verse in the library.", theme: t)
                    .frame(height: 220)
            } else {
                VStack(spacing: 0) {
                    ForEach(interlinear) { w in
                        HStack(alignment: .top, spacing: 7) {
                            Button {
                                speech.speakWord(w.text, language: w.lang)
                            } label: {
                                Image(systemName: "speaker.wave.1")
                                    .panelFont(9)
                                    .foregroundColor(t.secondary.opacity(0.7))
                                    .frame(width: 16, height: 20)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("Read \(w.text) aloud")
                            if app.glossFirst {
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(w.gloss.isEmpty ? w.translit : w.gloss)
                                        .panelFont(13, design: .serif)
                                        .foregroundColor(t.ink)
                                    HStack(spacing: 5) {
                                        Text(w.text)
                                            .panelFont(isHebrew ? 14 : 12.5)
                                            .foregroundColor(t.secondary)
                                            .environment(\.layoutDirection, isHebrew ? .rightToLeft : .leftToRight)
                                        Text(w.translit)
                                            .panelFont(10.5, design: .serif, italic: true)
                                            .foregroundColor(t.accent.opacity(0.75))
                                    }
                                }
                            } else {
                                Text(w.text)
                                    .panelFont(isHebrew ? 19 : 16)
                                    .foregroundColor(t.ink)
                                    .environment(\.layoutDirection, isHebrew ? .rightToLeft : .leftToRight)
                                    .frame(minWidth: 78, alignment: .leading)
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(w.translit)
                                        .panelFont(11.5, design: .serif, italic: true)
                                        .foregroundColor(t.accent.opacity(0.85))
                                    Text(w.gloss)
                                        .panelFont(10.5)
                                        .foregroundColor(t.secondary)
                                }
                            }
                            Spacer(minLength: 2)
                            VStack(alignment: .trailing, spacing: 2) {
                                if !w.strongs.isEmpty {
                                    Button(w.strongs) { app.lookupStrongs(w.strongs) }
                                        .buttonStyle(.plain)
                                        .panelFont(9, weight: .semibold)
                                        .foregroundColor(t.accent)
                                }
                                Text(Morph.short(w.morph))
                                    .panelFont(8.5, design: .monospaced)
                                    .foregroundColor(t.secondary.opacity(0.7))
                            }
                        }
                        .padding(.vertical, 5)
                        if w.id != interlinear.last?.id {
                            Divider().overlay(t.border.opacity(0.45))
                        }
                    }
                }
                .padding(.horizontal, 9)
                .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
                Text("Tap a speaker to hear the word. Hebrew uses a modern Israeli voice; Greek uses a modern Greek voice.")
                    .panelFont(9.5)
                    .foregroundColor(t.secondary.opacity(0.8))
            }
        }
    }

    // MARK: - Compare

    private var compareTab: some View {
        let t = app.theme
        let verse = app.selectedVerse ?? 1
        let locals = app.localTranslations.filter { !$0.hasInterlinear && !["HEB","GRC","TR","BYZ"].contains($0.code) }
        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                SectionLabel(text: "Compare Translations", theme: t)
                Spacer()
            }
            ForEach(locals) { tr in
                if let text = app.bible.verseText(translation: tr.code, book: app.bookId, chapter: app.chapter, verse: verse) {
                    compareRow(tr: tr, text: text)
                }
            }
        }
    }

    private func compareRow(tr: Translation, text: String) -> some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 6) {
                Pill(text: tr.short, theme: t)
                Text(tr.name)
                    .panelFont(9.5)
                    .foregroundColor(t.secondary)
                    .lineLimit(1)
                Spacer()
                Button {
                    speech.speakWord(text, language: tr.langCode)
                } label: {
                    Image(systemName: "speaker.wave.1").panelFont(9.5)
                }
                .buttonStyle(.plain)
                .foregroundColor(t.secondary)
                .accessibilityLabel("Read this verse in \(tr.short) aloud")
            }
            Text(text)
                .panelFont(12.5, design: .serif)
                .foregroundColor(t.ink.opacity(0.92))
                .lineSpacing(2.5)
        }
        .padding(10)
        .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
    }

    // MARK: - Commentary

    /// Link from the reader's Study panel into the Study desk at this verse.
    private func studyDeskLink(theme t: Theme) -> some View {
        let verse = app.selectedVerse ?? 1
        let reference = ReferenceParser.label(book: app.bookId, chapter: app.chapter, verse: verse)
        return Button {
            app.openStudyDesk(book: app.bookId, chapter: app.chapter, verse: verse)
        } label: {
            HStack(spacing: 8) {
                Image(systemName: "book.pages")
                    .panelFont(11.5)
                    .foregroundColor(t.accent)
                Text("Study desk")
                    .panelFont(11.5, weight: .medium)
                    .foregroundColor(t.ink)
                Spacer()
                Image(systemName: "arrow.right")
                    .panelFont(9)
                    .foregroundColor(t.secondary)
            }
            .padding(.horizontal, 10)
            .frame(minHeight: 44)
            .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .help("Open the Study desk at \(reference)")
        .accessibilityLabel("Open Study desk at \(reference)")
    }

    private var commentaryTab: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 14) {
            if commentary.isEmpty {
                studyDeskLink(theme: t)
                EmptyState(icon: "book.pages", title: "No commentary here",
                           message: "This verse is not covered by the installed commentary modules.", theme: t)
                    .frame(height: 220)
            } else {
                commentarySection
                Text("Matthew Henry, Jamieson–Fausset–Brown, Geneva, John Gill, John Lightfoot, Adam Clarke, Keil & Delitzsch, Barnes, and Scofield are public domain; Tyndale Open Study Notes are CC BY-SA 4.0. MacArthur's study notes are copyrighted and are linked, not bundled.")
                    .panelFont(9.5)
                    .foregroundColor(t.secondary.opacity(0.75))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    // MARK: - Notes

    private var notesTab: some View {
        let t = app.theme
        let verse = app.selectedVerse ?? 1
        let existing = user.note(book: app.bookId, chapter: app.chapter, verse: verse)
        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                SectionLabel(text: "Your Note", theme: t)
                Spacer()
                if existing != nil {
                    Button("Delete") {
                        if let n = existing {
                            user.deleteNote(n)
                            noteText = ""
                        }
                    }
                    .panelFont(10, weight: .medium)
                    .buttonStyle(.plain)
                    .foregroundColor(t.red.opacity(0.8))
                }
            }
            TextEditor(text: $noteText)
                .panelFont(13, design: .serif)
                .scrollContentBackground(.hidden)
                .padding(8)
                .frame(minHeight: 150)
                .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                .overlay(RoundedRectangle(cornerRadius: 9).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
                .focused($noteFocused)
                .onChange(of: noteText) { _, newValue in
                    guard noteLoaded else { return }
                    user.saveNote(book: app.bookId, chapter: app.chapter, verse: verse, body: newValue)
                }
            Text("Saved automatically on this Mac.")
                .panelFont(9.5)
                .foregroundColor(t.secondary.opacity(0.8))

            tagSection(t, verse: verse)
            backlinkSection(t, verse: verse)

            SectionLabel(text: "Highlight", theme: t)
            HStack(spacing: 8) {
                ForEach(0..<5, id: \.self) { i in
                    Button {
                        user.setHighlight(book: app.bookId, chapter: app.chapter, verse: verse, color: i)
                    } label: {
                        Circle()
                            .fill(Palette.color(i, dark: t.isDark))
                            .frame(width: 22, height: 22)
                            .overlay(
                                Circle().strokeBorder(user.highlight(book: app.bookId, chapter: app.chapter, verse: verse) == i ? t.accent : .clear, lineWidth: 2)
                            )
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Highlight \(Palette.highlightNames[i])")
                    .accessibilityAddTraits(user.highlight(book: app.bookId, chapter: app.chapter, verse: verse) == i ? [.isSelected] : [])
                }
                Button {
                    user.setHighlight(book: app.bookId, chapter: app.chapter, verse: verse, color: nil)
                } label: {
                    Image(systemName: "xmark")
                        .panelFont(8, weight: .bold)
                        .foregroundColor(t.secondary)
                        .frame(width: 22, height: 22)
                        .background(Circle().fill(t.card))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Remove highlight")
            }

            Divider().overlay(t.border)

            Toggle(isOn: Binding(
                get: { user.isBookmarked(book: app.bookId, chapter: app.chapter, verse: verse) },
                set: { _ in app.toggleBookmark() }
            )) {
                Label("Bookmark this verse", systemImage: "bookmark")
                    .panelFont(11.5)
            }
            .toggleStyle(EmmausToggleStyle(theme: t))

            Button {
                app.section = .notebook
            } label: {
                HStack {
                    Image(systemName: "square.and.pencil")
                    Text("Open Notebook")
                    Spacer()
                    Image(systemName: "arrow.right")
                }
                .panelFont(11.5, weight: .medium)
                .foregroundColor(t.accent)
                .padding(10)
                .background(RoundedRectangle(cornerRadius: 8).fill(t.accent.opacity(0.08)))
            }
            .buttonStyle(.plain)
        }
    }

    // MARK: - Data loading

    private func reload() {
        guard let v = app.selectedVerse else {
            crossRefs = []; commentary = []; interlinear = []; verseWords = []
            return
        }
        crossRefs = app.bible.crossReferences(book: app.bookId, chapter: app.chapter, verse: v, limit: 30)
        commentary = app.bible.commentary(book: app.bookId, chapter: app.chapter, verse: v)
        if !commentary.isEmpty {
            let works = Array(Set(commentary.map { $0.work })).sorted()
            if !works.contains(selectedWork) { selectedWork = preferredWork(works) }
        }
        interlinear = app.bible.interlinear(book: app.bookId, chapter: app.chapter, verse: v)
        if let chapter = app.chapterData, let verse = chapter.verses.first(where: { $0.number == v }) {
            var ids: [String] = []
            var seen = Set<String>()
            for token in verse.tokens ?? [] {
                for s in token.strongs where seen.insert(s).inserted { ids.append(s) }
            }
            verseWords = ids.compactMap { app.bible.strongs(id: $0) }
        } else {
            verseWords = []
        }
        if let id = app.selectedStrongs, app.bible.strongs(id: id) != nil {
            // keep the selection
        } else if app.inspectorTab == .word {
            app.selectedStrongs = verseWords.first?.id
        }
        loadNote()
        glanceTranslations = []
        for code in ["BSB", "KJV", "ASV", "WEB"] where code != app.translationCode {
            guard app.bible.isInstalled(code) else { continue }
            if let text = app.bible.verseText(translation: code, book: app.bookId, chapter: app.chapter, verse: v) {
                glanceTranslations.append((code, app.bible.translation(code)?.short ?? code, text))
            }
            if glanceTranslations.count == 2 { break }
        }
    }

    private func preferredWork(_ works: [String]) -> String {
        for w in ["tyndale", "matthew-henry", "jamieson-fausset-brown", "geneva", "scofield", "john-gill", "lightfoot"] {
            if works.contains(w) { return w }
        }
        return works.first ?? ""
    }

    private func loadNote() {
        guard let v = app.selectedVerse else { noteText = ""; noteLoaded = true; return }
        noteLoaded = false
        noteText = user.note(book: app.bookId, chapter: app.chapter, verse: v)?.body ?? ""
        noteLoaded = true
    }


}

struct CrossRefRow: View {
    var ref: CrossRef
    var theme: Theme
    var action: () -> Void
    @State private var hovering = false

    var body: some View {
        Button(action: action) {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 5) {
                        Text(ReferenceParser.label(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart))
                            .panelFont(10.5, weight: .semibold)
                            .foregroundColor(theme.accent)
                        if ref.votes > 0 {
                            Text("\(ref.votes)")
                                .panelFont(8.5, weight: .medium)
                                .foregroundColor(theme.secondary.opacity(0.6))
                        }
                    }
                    if !ref.preview.isEmpty {
                        Text(ref.preview)
                            .panelFont(10.5, design: .serif)
                            .foregroundColor(theme.secondary)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }
                }
                Spacer(minLength: 4)
                Image(systemName: "arrow.up.right")
                    .panelFont(8)
                    .foregroundColor(theme.secondary.opacity(0.35))
                    .padding(.top, 2)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(hovering ? theme.accent.opacity(0.06) : .clear)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .onHover { hovering = $0 }
    }
}

private struct YourTrailChip: View {
    let index: Int
    let location: Location
    let theme: Theme
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Text("\(index)")
                    .panelFont(8.5, weight: .bold)
                    .foregroundColor(theme.accent)
                Text(ReferenceParser.label(book: location.book, chapter: location.chapter,
                                            verse: location.verse ?? 1))
                    .panelFont(10)
                    .foregroundColor(theme.ink.opacity(0.9))
            }
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(Capsule().fill(theme.bg2))
        }
        .buttonStyle(.plain)
    }
}
