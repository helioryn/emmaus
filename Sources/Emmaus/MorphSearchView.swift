import SwiftUI

/// "Every aorist passive participle in Romans." The occurrences table stores a
/// morphology code per word, so this is a local query, not a search engine.
struct MorphSearchView: View {
    @EnvironmentObject var app: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var tense = ""
    @State private var voice = ""
    @State private var mood = ""
    @State private var scopeToBook = false
    @State private var results: [Occurrence] = []
    @State private var searched = false

    var body: some View {
        let t = app.theme
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("Parsing search")
                        .font(Typography.reading(size: 24, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                    Text("Find every word with a given Greek tense, voice or mood.")
                        .font(.system(size: 11))
                        .foregroundColor(t.secondary)
                }
                Spacer()
                Button("Done") { dismiss() }
                    .buttonStyle(.plain)
                    .font(.system(size: 11.5))
                    .foregroundColor(t.secondary)
                    .keyboardShortcut(.escape, modifiers: [])
            }
            .padding(20)

            Divider().overlay(t.border.opacity(0.7))

            HStack(spacing: 10) {
                picker(Morphology.tenses, $tense, t)
                picker(Morphology.voices, $voice, t)
                picker(Morphology.moods, $mood, t)
                Toggle("Only \(app.activeTranslation.short) \(app.chapterTitle.prefix(2))…", isOn: $scopeToBook)
                    .toggleStyle(EmmausToggleStyle(theme: t))
                    .font(.system(size: 10.5))
                    .fixedSize()
                Spacer()
                Button("Search") { run() }
                    .buttonStyle(PrimaryButtonStyle(theme: t))
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)

            if searched && results.isEmpty {
                EmptyState(icon: "character.book.closed", title: "Nothing matched",
                           message: "Try widening the tense or voice, or search the whole Bible.", theme: t)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 2) {
                        ForEach(results) { occurrence in
                            Button {
                                app.open(book: occurrence.book, chapter: occurrence.chapter,
                                         verse: occurrence.verse)
                                dismiss()
                            } label: {
                                HStack(alignment: .top, spacing: 10) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(ReferenceParser.label(book: occurrence.book,
                                                                   chapter: occurrence.chapter,
                                                                   verse: occurrence.verse))
                                            .font(.system(size: 10, weight: .semibold))
                                            .foregroundColor(t.accent)
                                        Text(Morphology.plainEnglish(occurrence.morph, bible: app.bible) ?? occurrence.morph)
                                            .font(.system(size: 11))
                                            .foregroundColor(t.secondary)
                                    }
                                    Spacer()
                                    Text(occurrence.form)
                                        .font(Typography.reading(size: 14, serif: true))
                                        .foregroundColor(t.ink)
                                }
                                .padding(.horizontal, 20)
                                .padding(.vertical, 6)
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.vertical, 6)
                }
            }
        }
        .frame(width: 640, height: 560)
        .background(t.bg)
        .onAppear {
            app.user.bumpEvent("parsingSearch")
            if !searched { run() }
        }
    }

    private func picker(_ options: [(String, String)], _ value: Binding<String>, _ t: Theme) -> some View {
        Picker("", selection: value) {
            ForEach(options, id: \.0) { option in
                Text(option.1).tag(option.0)
            }
        }
        .labelsHidden()
        .frame(width: 132)
    }

    private func run() {
        let filter = Morphology.GreekFilter(tense: tense, voice: voice, mood: mood,
                                            book: scopeToBook ? app.bookId : nil)
        results = app.bible.morphologicalOccurrences(
            pattern: filter.sqlPattern(),
            book: filter.book
        )
        searched = true
    }
}
