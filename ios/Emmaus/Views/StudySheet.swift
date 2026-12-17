import SwiftUI

struct StudySheet: View {
    @EnvironmentObject var app: IOSAppModel
    @EnvironmentObject var user: UserStore
    @Environment(\.dismiss) private var dismiss

    @State private var noteText = ""
    @State private var loadedNoteVerse: Int?

    private var t: Theme { app.theme }
    private var verse: Int { app.selectedVerse ?? 1 }
    private var reference: String { ReferenceParser.label(book: app.bookId, chapter: app.chapter, verse: app.selectedVerse) }

    var body: some View {
        ZStack {
            t.bg.ignoresSafeArea()
            VStack(spacing: 0) {
                HStack(alignment: .firstTextBaseline) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(app.selectedVerse == nil ? app.chapterTitle : reference)
                            .font(Typography.reading(size: 22, serif: true, weight: .semibold))
                            .foregroundColor(t.ink)
                        Text(app.activeTranslation.name)
                            .font(.system(size: 11))
                            .foregroundColor(t.secondary)
                    }
                    Spacer()
                    Button("Done") { dismiss() }
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(t.accent)
                }
                .padding(.horizontal, 18)
                .padding(.top, 16)
                .padding(.bottom, 10)

                Picker("Study", selection: $app.studyTab) {
                    ForEach(StudyTab.allCases) { tab in
                        Text(tab.rawValue).tag(tab)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 18)
                .padding(.bottom, 10)

                switch app.studyTab {
                case .word: wordTab
                case .crossRefs: crossRefsTab
                case .commentary: commentaryTab
                case .notes: notesTab
                }
            }
        }
        .preferredColorScheme(t.isDark ? .dark : .light)
        .onAppear { loadNote(for: app.selectedVerse) }
        .onChange(of: app.selectedVerse) { _, newValue in loadNote(for: newValue) }
    }

    private func loadNote(for verseNumber: Int?) {
        guard let verseNumber, loadedNoteVerse != verseNumber || noteText.isEmpty else { return }
        loadedNoteVerse = verseNumber
        noteText = app.noteBody(verse: verseNumber)
    }

    // MARK: - Word

    @ViewBuilder
    private var wordTab: some View {
        if let id = app.selectedStrongs, let entry = app.bible.strongs(id: id) {
            wordEntry(entry)
        } else {
            verseWords
        }
    }

    private var verseWords: some View {
        let tokens = (app.chapterData?.verses.first(where: { $0.number == app.selectedVerse })?.tokens ?? [])
        var seen = Set<String>()
        var words: [(text: String, id: String)] = []
        for token in tokens {
            guard let id = token.strongs.first, !token.t.isEmpty else { continue }
            let trimmed = token.t.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, !id.isEmpty, seen.insert(id).inserted else { continue }
            words.append((trimmed, id))
        }
        return ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("Tap a word in the text, or pick a word from this verse to see the original language.")
                    .font(.system(size: 13))
                    .foregroundColor(t.secondary)
                    .lineSpacing(3)
                if !words.isEmpty {
                    SectionLabel(text: "Words in this verse", theme: t)
                    FlowLayout(spacing: 6, lineSpacing: 6) {
                        ForEach(Array(words.enumerated()), id: \.offset) { _, word in
                            Button {
                                app.selectedStrongs = word.id
                            } label: {
                                HStack(spacing: 5) {
                                    Text(word.text)
                                        .font(Typography.reading(size: 14, serif: true))
                                        .foregroundColor(t.ink)
                                    Text(word.id)
                                        .font(.system(size: 10, weight: .semibold))
                                        .foregroundColor(t.accent)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 7)
                                .background(Capsule().fill(t.card))
                                .overlay(Capsule().strokeBorder(t.border.opacity(0.8), lineWidth: 0.7))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                } else if app.selectedVerse == nil {
                    Text("Select a verse first.")
                        .font(.system(size: 12))
                        .foregroundColor(t.secondary)
                }
            }
            .padding(.horizontal, 18)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func wordEntry(_ entry: StrongsEntry) -> some View {
        let family = app.bible.wordFamily(of: entry)
        let occ = app.bible.occurrences(strongs: entry.id, limit: 40)
        return ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    Text(entry.lemma)
                        .font(Typography.reading(size: 28, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    if !entry.translit.isEmpty {
                        Text(entry.translit)
                            .font(.system(size: 14, design: .serif))
                            .italic()
                            .foregroundColor(t.secondary)
                    }
                    Spacer()
                    Text("\(entry.id) · \(entry.languageName)")
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundColor(t.accent)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Capsule().fill(t.accent.opacity(0.1)))
                }
                if !entry.pronounce.isEmpty {
                    Text(entry.pronounce)
                        .font(.system(size: 11.5))
                        .foregroundColor(t.secondary)
                }
                if !entry.gloss.isEmpty && entry.gloss != entry.definition {
                    Text(entry.gloss)
                        .font(Typography.reading(size: 15, serif: true, weight: .medium))
                        .foregroundColor(t.ink)
                }
                if !entry.definition.isEmpty {
                    Text(entry.definition)
                        .font(.system(size: 13))
                        .foregroundColor(t.ink.opacity(0.9))
                        .lineSpacing(3)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if !entry.kjvUsage.isEmpty {
                    VStack(alignment: .leading, spacing: 4) {
                        SectionLabel(text: "KJV usage", theme: t)
                        Text(entry.kjvUsage)
                            .font(.system(size: 12))
                            .foregroundColor(t.secondary)
                            .lineSpacing(2)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                let relatives: [StrongsEntry] = (family.parent.map { [$0] } ?? []) + family.children
                if !relatives.isEmpty {
                    VStack(alignment: .leading, spacing: 6) {
                        SectionLabel(text: "Word family", theme: t)
                        FlowLayout(spacing: 6, lineSpacing: 6) {
                            ForEach(relatives) { relative in
                                Button {
                                    app.selectedStrongs = relative.id
                                } label: {
                                    Text("\(relative.id) \(relative.translit.isEmpty ? relative.lemma : relative.translit)")
                                        .font(.system(size: 11, weight: .medium))
                                        .foregroundColor(t.ink)
                                        .padding(.horizontal, 9)
                                        .padding(.vertical, 5)
                                        .background(Capsule().fill(t.card))
                                        .overlay(Capsule().strokeBorder(t.border.opacity(0.8), lineWidth: 0.7))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                if !occ.isEmpty {
                    VStack(alignment: .leading, spacing: 4) {
                        SectionLabel(text: "Occurrences (\(app.bible.occurrenceCount(strongs: entry.id)))", theme: t)
                        VStack(spacing: 0) {
                            ForEach(occ) { item in
                                Button {
                                    app.open(book: item.book, chapter: item.chapter, verse: item.verse)
                                    app.studyOpen = false
                                } label: {
                                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                                        Text(ReferenceParser.label(book: item.book, chapter: item.chapter, verse: item.verse))
                                            .font(.system(size: 11.5, weight: .semibold))
                                            .foregroundColor(t.accent)
                                            .frame(width: 96, alignment: .leading)
                                        Text(item.form)
                                            .font(Typography.reading(size: 13.5, serif: true))
                                            .foregroundColor(t.ink)
                                        Spacer()
                                        if !item.morph.isEmpty {
                                            Text(item.morph)
                                                .font(.system(size: 9.5, design: .monospaced))
                                                .foregroundColor(t.secondary.opacity(0.8))
                                                .lineLimit(1)
                                        }
                                    }
                                    .padding(.vertical, 7)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)
                                Divider().overlay(t.border.opacity(0.4))
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 18)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    // MARK: - Cross references

    private var crossRefsTab: some View {
        let refs = app.selectedVerse == nil ? [] : app.bible.crossReferences(book: app.bookId, chapter: app.chapter, verse: verse)
        return ScrollView {
            if app.selectedVerse == nil {
                emptyNote("Select a verse to see its cross-references.")
            } else if refs.isEmpty {
                emptyNote("No cross-references for this verse.")
            } else {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Tap a reference to open it and add it to your thread.")
                        .font(.system(size: 11.5))
                        .foregroundColor(t.secondary)
                    ForEach(refs) { ref in
                        Button {
                            app.follow(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart)
                            app.open(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart)
                            app.studyOpen = false
                        } label: {
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(refLabel(ref))
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(t.accent)
                                    Spacer()
                                    Image(systemName: "arrow.triangle.branch")
                                        .font(.system(size: 11, weight: .medium))
                                        .foregroundColor(t.secondary.opacity(0.7))
                                }
                                Text(ref.preview)
                                    .font(Typography.reading(size: 13.5, serif: true))
                                    .foregroundColor(t.ink.opacity(0.9))
                                    .lineSpacing(2)
                                    .multilineTextAlignment(.leading)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(
                                RoundedRectangle(cornerRadius: 11, style: .continuous)
                                    .fill(t.card)
                                    .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 24)
            }
        }
    }

    private func refLabel(_ ref: CrossRef) -> String {
        let start = ReferenceParser.label(book: ref.toBook, chapter: ref.toChapter, verse: ref.toVerseStart)
        if ref.toVerseEnd > ref.toVerseStart {
            return "\(start)–\(ref.toVerseEnd)"
        }
        return start
    }

    // MARK: - Commentary

    private var commentaryTab: some View {
        let entries = app.selectedVerse == nil ? [] : app.bible.commentary(book: app.bookId, chapter: app.chapter, verse: verse)
        return ScrollView {
            if app.selectedVerse == nil {
                emptyNote("Select a verse to read commentary.")
            } else if entries.isEmpty {
                emptyNote("No commentary for this verse.")
            } else {
                VStack(alignment: .leading, spacing: 14) {
                    ForEach(entries) { entry in
                        VStack(alignment: .leading, spacing: 5) {
                            SectionLabel(text: entry.work, theme: t)
                            Text(entry.body)
                                .font(Typography.reading(size: 14, serif: true))
                                .foregroundColor(t.ink.opacity(0.92))
                                .lineSpacing(4)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .padding(13)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            RoundedRectangle(cornerRadius: 11, style: .continuous)
                                .fill(t.card)
                                .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).strokeBorder(t.border.opacity(0.7), lineWidth: 0.6))
                        )
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 24)
            }
        }
    }

    // MARK: - Notes

    private var notesTab: some View {
        ScrollView {
            if app.selectedVerse == nil {
                emptyNote("Select a verse to read or write a note.")
            } else {
                VStack(alignment: .leading, spacing: 10) {
                    SectionLabel(text: "Note on \(reference)", theme: t)
                    TextEditor(text: $noteText)
                        .font(Typography.reading(size: 15, serif: true))
                        .foregroundColor(t.ink)
                        .scrollContentBackground(.hidden)
                        .padding(8)
                        .frame(minHeight: 130)
                        .background(
                            RoundedRectangle(cornerRadius: 11, style: .continuous)
                                .fill(t.card)
                                .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).strokeBorder(t.border.opacity(0.8), lineWidth: 0.7))
                        )
                    Button {
                        app.saveNote(verse: verse, body: noteText)
                        dismiss()
                    } label: {
                        Text("Save note")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(t.isDark ? t.bg : .white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(RoundedRectangle(cornerRadius: 10, style: .continuous).fill(t.accent))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 24)
            }
        }
    }

    private func emptyNote(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 13))
            .foregroundColor(t.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 18)
            .padding(.top, 8)
    }
}
