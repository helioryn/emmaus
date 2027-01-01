import SwiftUI
import AppKit
import UniformTypeIdentifiers

struct NotebookView: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore

    enum Tab: String, CaseIterable { case notes = "Notes", highlights = "Highlights", bookmarks = "Bookmarks" }

    @State private var tab: Tab = .notes
    @State private var selectedNote: Note?
    @State private var editorText = ""
    @State private var loadingNote = false
    @State private var query = ""
    @State private var selectedTag: String?
    @State private var undoNote: Note?

    private var needle: String {
        query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
    }

    private func referenceLabel(book: Int, chapter: Int, verse: Int) -> String {
        "\(app.bible.book(book)?.name ?? "") \(chapter):\(verse)"
    }

    private func matches(text: String, book: Int, chapter: Int, verse: Int) -> Bool {
        guard !needle.isEmpty else { return true }
        return text.lowercased().contains(needle)
            || referenceLabel(book: book, chapter: chapter, verse: verse).lowercased().contains(needle)
    }

    private var filteredNotes: [Note] {
        user.allNotes.filter { note in
            guard matches(text: note.body, book: note.book, chapter: note.chapter, verse: note.verse) else { return false }
            guard let selectedTag else { return true }
            let key = VerseKey(book: note.book, chapter: note.chapter, verse: note.verse)
            return user.tags(for: key).contains(selectedTag)
        }
    }

    private var filteredHighlights: [VerseKey] {
        user.highlights.keys
            .filter { matches(text: "", book: $0.book, chapter: $0.chapter, verse: $0.verse) }
            .sorted(by: { ($0.book, $0.chapter, $0.verse) < ($1.book, $1.chapter, $1.verse) })
    }

    private var filteredBookmarks: [VerseKey] {
        user.allBookmarks
            .filter { matches(text: "", book: $0.book, chapter: $0.chapter, verse: $0.verse) }
            .sorted(by: { ($0.book, $0.chapter, $0.verse) < ($1.book, $1.chapter, $1.verse) })
    }

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            header
            searchRow
            if tab == .notes && !user.allTags.isEmpty { tagBar }
            switch tab {
            case .notes: notesView
            case .highlights: highlightsView
            case .bookmarks: bookmarksView
            }
        }
        .background(t.bg)
        .onAppear {
            tab = Tab(rawValue: app.notebookTab) ?? .notes
            if selectedNote == nil { selectedNote = user.allNotes.first }
            loadEditor()
        }
        .onChange(of: user.notes) { _, _ in
            if let s = selectedNote, let updated = user.notes[VerseKey(book: s.book, chapter: s.chapter, verse: s.verse)] {
                selectedNote = updated
                if !loadingNote { editorText = updated.body }
            }
        }
        .overlay(alignment: .bottom) {
            if let note = undoNote {
                HStack(spacing: 14) {
                    Text("Note deleted")
                        .font(.system(size: 11, weight: .medium))
                    Button("Undo") {
                        user.restoreNote(note)
                        selectedNote = user.note(book: note.book, chapter: note.chapter, verse: note.verse)
                        loadEditor()
                        undoNote = nil
                    }
                    .buttonStyle(.plain)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(t.accent)
                    Button {
                        undoNote = nil
                    } label: {
                        Image(systemName: "xmark")
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Dismiss")
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(RoundedRectangle(cornerRadius: 10).fill(t.panel))
                .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(t.border, lineWidth: 0.7))
                .shadow(color: .black.opacity(0.16), radius: 12, y: 5)
                .padding(.bottom, 16)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .task(id: undoNote?.id) {
            guard undoNote != nil else { return }
            try? await Task.sleep(for: .seconds(6))
            if !Task.isCancelled { undoNote = nil }
        }
    }

    private var header: some View {
        let t = app.theme
        return VStack(spacing: 0) {
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("Notebook")
                        .font(Typography.reading(size: 26, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("\(user.notes.count) notes · \(user.highlights.count) highlights · \(user.bookmarks.count) bookmarks")
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                HStack(spacing: 2) {
                    ForEach(Tab.allCases, id: \.self) { item in
                        Button {
                            tab = item
                            app.notebookTab = item.rawValue
                        } label: {
                            Text(item.rawValue)
                                .font(.system(size: 10.5, weight: tab == item ? .semibold : .regular))
                                .foregroundColor(tab == item ? t.card : t.secondary)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(Capsule().fill(tab == item ? t.accent : .clear))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(3)
                .background(Capsule().fill(t.card))
                Button {
                    exportMarkdown()
                } label: {
                    Label("Export", systemImage: "square.and.arrow.up")
                }
                .buttonStyle(SoftButtonStyle(theme: t))
            }
            .padding(.horizontal, 26)
            .padding(.top, 14)
            .padding(.bottom, 12)
            Divider().overlay(t.border.opacity(0.6))
        }
    }

    // MARK: notes

    @ViewBuilder
    private var searchRow: some View {
        let t = app.theme
        return HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 10))
                .foregroundColor(t.secondary)
            TextField("Search notes, highlights and bookmarks", text: $query)
                .textFieldStyle(.plain)
                .font(.system(size: 11.5))
                .foregroundColor(t.ink)
            if !needle.isEmpty {
                Text("\(filteredNotes.count + filteredHighlights.count + filteredBookmarks.count)")
                    .font(.system(size: 9.5))
                    .foregroundColor(t.secondary)
                Button("Clear") { query = "" }
                    .buttonStyle(.plain)
                    .font(.system(size: 9.5))
                    .foregroundColor(t.accent)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 7)
        .background(RoundedRectangle(cornerRadius: 8).fill(t.card))
        .padding(.horizontal, 24)
        .padding(.bottom, 8)
    }

    private var tagBar: some View {
        let t = app.theme
        return ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 5) {
                tagChip("All", tag: nil, theme: t)
                ForEach(user.allTags, id: \.self) { tag in
                    tagChip(tag, tag: tag, theme: t)
                }
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 8)
        }
    }

    private func tagChip(_ label: String, tag: String?, theme t: Theme) -> some View {
        let active = selectedTag == tag
        return Button {
            selectedTag = tag
        } label: {
            Text(label)
                .font(.system(size: 9.5, weight: active ? .semibold : .regular))
                .foregroundColor(active ? t.card : t.secondary)
                .padding(.horizontal, 9)
                .padding(.vertical, 4)
                .background(Capsule().fill(active ? t.accent : t.card))
        }
        .buttonStyle(.plain)
    }

    @ViewBuilder
    private var notesView: some View {
        let t = app.theme
        let sermonLinks = SermonNotes.backlinks(user.sermonNotes)
        if user.notes.isEmpty {
            EmptyState(icon: "note.text", title: "No notes yet",
                       message: "Select a verse, open the Study panel, and write what you see. Your notes stay on this Mac.",
                       theme: t)
        } else if filteredNotes.isEmpty {
            EmptyState(icon: "magnifyingglass", title: "No matching notes",
                       message: "No note contains “\(query)”.", theme: t)
        } else {
            HStack(spacing: 0) {
                ScrollView {
                    LazyVStack(spacing: 2) {
                        ForEach(filteredNotes) { note in
                            let active = selectedNote?.id == note.id
                            Button {
                                selectedNote = note
                                loadEditor()
                            } label: {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(ReferenceParser.label(book: note.book, chapter: note.chapter, verse: note.verse))
                                        .font(.system(size: 10.5, weight: .semibold))
                                        .foregroundColor(t.accent)
                                    Text(note.body)
                                        .font(Typography.reading(size: 11.5, serif: true))
                                        .foregroundColor(t.secondary)
                                        .lineLimit(2)
                                        .multilineTextAlignment(.leading)
                                    let titles = sermonLinks["\(note.book)-\(note.chapter)-\(note.verse)"] ?? []
                                    if !titles.isEmpty {
                                        Text("Also in sermon notes: \(titles.joined(separator: ", "))")
                                            .font(.system(size: 9.5))
                                            .foregroundColor(t.accent)
                                            .lineLimit(1)
                                    }
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(RoundedRectangle(cornerRadius: 7).fill(active ? t.accent.opacity(0.12) : .clear))
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(8)
                }
                .frame(width: 310)
                Rectangle().fill(t.border.opacity(0.6)).frame(width: 1)

                if let note = selectedNote {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(ReferenceParser.label(book: note.book, chapter: note.chapter, verse: note.verse))
                                    .font(Typography.reading(size: 21, serif: true, weight: .semibold))
                                    .foregroundColor(t.ink)
                                if let v = app.bible.verseText(translation: app.translationCode, book: note.book, chapter: note.chapter, verse: note.verse) {
                                    Text(v)
                                        .font(Typography.reading(size: 12, serif: true, italic: true))
                                        .foregroundColor(t.secondary)
                                        .lineLimit(2)
                                }
                                let titles = sermonLinks["\(note.book)-\(note.chapter)-\(note.verse)"] ?? []
                                if !titles.isEmpty {
                                    Text("Also in sermon notes: \(titles.joined(separator: ", "))")
                                        .font(.system(size: 9.5))
                                        .foregroundColor(t.accent)
                                }
                            }
                            Spacer()
                            Button("Open verse") {
                                app.open(book: note.book, chapter: note.chapter, verse: note.verse)
                            }
                            .buttonStyle(SoftButtonStyle(theme: t))
                            Button {
                                user.deleteNote(note)
                                undoNote = note
                                selectedNote = user.allNotes.first
                                loadEditor()
                            } label: {
                                Image(systemName: "trash")
                                    .font(.system(size: 11))
                                    .foregroundColor(t.secondary)
                            }
                            .buttonStyle(.plain)
                            .help("Delete note")
                            .accessibilityLabel("Delete note")
                        }
                        TextEditor(text: $editorText)
                            .font(Typography.reading(size: 14, serif: true))
                            .scrollContentBackground(.hidden)
                            .padding(10)
                            .background(RoundedRectangle(cornerRadius: 10).fill(t.card))
                            .overlay(RoundedRectangle(cornerRadius: 10).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
                            .onChange(of: editorText) { _, newValue in
                                guard !loadingNote else { return }
                                user.saveNote(book: note.book, chapter: note.chapter, verse: note.verse, body: newValue)
                            }
                        HStack {
                            Text("Edited \(note.updated.formatted(date: .abbreviated, time: .shortened))")
                                .font(.system(size: 9.5))
                                .foregroundColor(t.secondary.opacity(0.7))
                            Spacer()
                            Text("Saved automatically")
                                .font(.system(size: 9.5))
                                .foregroundColor(t.secondary.opacity(0.7))
                        }
                    }
                    .padding(20)
                } else {
                    EmptyState(icon: "note.text", title: "Select a note", message: "Choose a note to edit.", theme: t)
                }
            }
        }
    }

    @ViewBuilder
    private var highlightsView: some View {
        let t = app.theme
        if user.highlights.isEmpty {
            EmptyState(icon: "highlighter", title: "No highlights",
                       message: "Select a verse, then use the Highlight menu to mark it in one of five colors.", theme: t)
        } else {
            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(filteredHighlights, id: \.self) { key in
                        let color = user.highlights[key] ?? 0
                        Button {
                            app.open(book: key.book, chapter: key.chapter, verse: key.verse)
                        } label: {
                            HStack(alignment: .top, spacing: 12) {
                                RoundedRectangle(cornerRadius: 2)
                                    .fill(Palette.color(color, dark: t.isDark))
                                    .frame(width: 4)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(ReferenceParser.label(book: key.book, chapter: key.chapter, verse: key.verse))
                                        .font(.system(size: 10.5, weight: .semibold))
                                        .foregroundColor(t.accent)
                                    Text(app.bible.verseText(translation: app.translationCode, book: key.book, chapter: key.chapter, verse: key.verse) ?? "")
                                        .font(Typography.reading(size: 12.5, serif: true))
                                        .foregroundColor(t.ink.opacity(0.9))
                                        .lineLimit(3)
                                        .multilineTextAlignment(.leading)
                                }
                                Spacer()
                            }
                            .padding(12)
                            .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 20)
                    }
                }
                .padding(.vertical, 12)
            }
        }
    }

    @ViewBuilder
    private var bookmarksView: some View {
        let t = app.theme
        if user.bookmarks.isEmpty {
            EmptyState(icon: "bookmark", title: "No bookmarks",
                       message: "Bookmark a verse with ⌘D while reading and it will appear here.", theme: t)
        } else {
            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(filteredBookmarks, id: \.self) { key in
                        Button {
                            app.open(book: key.book, chapter: key.chapter, verse: key.verse)
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: "bookmark.fill")
                                    .font(.system(size: 10))
                                    .foregroundColor(t.accent)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(ReferenceParser.label(book: key.book, chapter: key.chapter, verse: key.verse))
                                        .font(.system(size: 10.5, weight: .semibold))
                                        .foregroundColor(t.accent)
                                    Text(app.bible.verseText(translation: app.translationCode, book: key.book, chapter: key.chapter, verse: key.verse) ?? "")
                                        .font(Typography.reading(size: 12.5, serif: true))
                                        .foregroundColor(t.ink.opacity(0.9))
                                        .lineLimit(2)
                                        .multilineTextAlignment(.leading)
                                }
                                Spacer()
                                Image(systemName: "arrow.up.right")
                                    .font(.system(size: 8))
                                    .foregroundColor(t.secondary.opacity(0.4))
                            }
                            .padding(12)
                            .background(RoundedRectangle(cornerRadius: 9).fill(t.card))
                        }
                        .buttonStyle(.plain)
                        .padding(.horizontal, 20)
                    }
                }
                .padding(.vertical, 12)
            }
        }
    }

    private func loadEditor() {
        loadingNote = true
        editorText = selectedNote?.body ?? ""
        loadingNote = false
    }

    private func exportMarkdown() {
        let markdown = user.exportMarkdown { app.bible.book($0)?.name ?? "Book \($0)" }
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "Emmaus Notes.md"
        panel.allowedContentTypes = [.plainText]
        if panel.runModal() == .OK, let url = panel.url {
            try? markdown.write(to: url, atomically: true, encoding: .utf8)
            app.toastMessage("Notes exported")
        }
    }
}
