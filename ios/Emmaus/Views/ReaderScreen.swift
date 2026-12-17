import SwiftUI

struct WordRun: Identifiable {
    var id: Int
    var text: String
    var strongs: [String] = []
    var morph: [String] = []
    var red = false
    var italic = false
    var heading = false
    var isVerseNumber = false
}

struct ReaderScreen: View {
    @EnvironmentObject var app: IOSAppModel
    @EnvironmentObject var user: UserStore

    @State private var showBooks = false
    @State private var showAppearance = false

    var body: some View {
        let t = app.theme
        VStack(spacing: 0) {
            header
            ScrollView {
                let verses = app.chapterData?.verses ?? []
                LazyVStack(alignment: .leading, spacing: 2) {
                    ForEach(verses) { verse in
                        VerseRow(verse: verse)
                    }
                    Spacer().frame(height: app.selectedVerse == nil ? 20 : 96)
                }
                .padding(.horizontal, 10)
                .padding(.top, 4)
            }
        }
        .background(t.bg.ignoresSafeArea())
        .overlay(alignment: .bottom) {
            if app.selectedVerse != nil {
                VerseActionBarIOS()
                    .padding(.horizontal, 12)
                    .padding(.bottom, 10)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .animation(.easeOut(duration: 0.16), value: app.selectedVerse)
        .sheet(isPresented: $showBooks) {
            BookPickerSheet()
        }
        .sheet(isPresented: $showAppearance) {
            AppearanceSheet()
        }
        .sheet(isPresented: $app.studyOpen) {
            StudySheet()
                .presentationDetents([.medium, .large])
                .presentationDragIndicator(.visible)
        }
    }

    private var header: some View {
        let t = app.theme
        return VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center, spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(app.chapterTitle)
                        .font(Typography.reading(size: 30, serif: true, weight: .semibold))
                        .foregroundColor(t.ink)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                    Text(app.activeTranslation.name)
                        .font(.system(size: 11.5))
                        .foregroundColor(t.secondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 4)
                Menu {
                    ForEach(app.installedTranslations) { tr in
                        Button {
                            app.setTranslation(tr.code)
                        } label: {
                            Text("\(tr.code) — \(tr.name)")
                        }
                    }
                } label: {
                    Text(app.activeTranslation.code)
                        .font(.system(size: 11.5, weight: .semibold))
                        .foregroundColor(t.accent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 7)
                        .background(Capsule().fill(t.accent.opacity(0.1)))
                }
                CircleIconButton(systemName: "books.vertical", theme: t) { showBooks = true }
                CircleIconButton(systemName: "textformat.size", theme: t) { showAppearance = true }
            }
            HStack(spacing: 8) {
                Button { app.previousChapter() } label: {
                    Label("Previous chapter", systemImage: "chevron.left")
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundColor(t.accent)
                        .labelStyle(.iconOnly)
                        .frame(width: 30, height: 24)
                        .background(RoundedRectangle(cornerRadius: 7).fill(t.bg2))
                }
                .buttonStyle(.plain)
                Button { app.nextChapter() } label: {
                    Label("Next chapter", systemImage: "chevron.right")
                        .font(.system(size: 11.5, weight: .medium))
                        .foregroundColor(t.accent)
                        .labelStyle(.iconOnly)
                        .frame(width: 30, height: 24)
                        .background(RoundedRectangle(cornerRadius: 7).fill(t.bg2))
                }
                .buttonStyle(.plain)
                Text("\(app.activeBook?.testament == "OT" ? "Old Testament" : "New Testament") · \(app.bookId) of 66")
                    .font(.system(size: 10))
                    .foregroundColor(t.secondary.opacity(0.8))
                Spacer()
            }
        }
        .padding(.horizontal, 18)
        .padding(.top, 6)
        .padding(.bottom, 8)
    }
}

// MARK: - Verses

struct VerseRow: View {
    let verse: Verse
    @EnvironmentObject var app: IOSAppModel
    @EnvironmentObject var user: UserStore

    private var t: Theme { app.theme }
    private var isSelected: Bool { app.selectedVerse == verse.number }
    private var highlight: Int? { user.highlight(book: app.bookId, chapter: app.chapter, verse: verse.number) }

    var body: some View {
        let font = app.fontSize
        FlowLayout(spacing: 0, lineSpacing: max(3, app.lineSpacing * 0.55)) {
            ForEach(runs) { run in
                WordChip(
                    run: run,
                    theme: t,
                    fontSize: font,
                    serif: app.serif,
                    showStrongs: app.showStrongs,
                    showRedLetter: app.showRedLetter,
                    selected: isSelected && run.strongs.first != nil && run.strongs.first == app.selectedStrongs,
                    onTap: {
                        if run.isVerseNumber || run.strongs.isEmpty {
                            app.selectVerse(verse.number)
                        } else if let id = run.strongs.first {
                            app.selectWord(strongs: id, verse: verse.number)
                        }
                    }
                )
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 10)
        .padding(.vertical, 7)
        .background(
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(background)
        )
        .overlay(alignment: .leading) {
            if isSelected {
                RoundedRectangle(cornerRadius: 2)
                    .fill(t.accent)
                    .frame(width: 2.5)
                    .padding(.vertical, 7)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture { app.selectVerse(verse.number) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Verse \(verse.number)")
        .accessibilityValue(verse.text)
        .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
        .accessibilityAction { app.selectVerse(verse.number) }
    }

    private var background: Color {
        if isSelected { return t.selection }
        if let h = highlight {
            return Palette.color(h, dark: t.isDark).opacity(t.isDark ? 0.65 : 0.85)
        }
        return .clear
    }

    private var runs: [WordRun] {
        var out: [WordRun] = []
        var idx = 0
        func append(text: String, strongs: [String], morph: [String], red: Bool, italic: Bool, heading: Bool, number: Bool = false) {
            guard !text.isEmpty else { return }
            let hasWord = text.rangeOfCharacter(from: .alphanumerics) != nil
            if !number, !hasWord, let last = out.last, !last.isVerseNumber {
                out[out.count - 1].text += text
                return
            }
            out.append(WordRun(id: idx, text: text, strongs: strongs, morph: morph, red: red, italic: italic, heading: heading, isVerseNumber: number))
            idx += 1
        }
        if app.showVerseNumbers {
            append(text: "\(verse.number)\u{00A0}\u{00A0}", strongs: [], morph: [], red: false, italic: false, heading: false, number: true)
        }
        let tokens = verse.tokens ?? [Token(t: verse.text)]
        var priorHeading = false
        for token in tokens {
            for (word, hadSpace) in TextUtil.splitWords(token.t) {
                var text = word
                if hadSpace { text += "\u{00A0}" }
                if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    if !out.isEmpty { out[out.count - 1].text += text }
                    continue
                }
                if priorHeading && !token.isHeading && !text.hasPrefix(" ") && !text.hasPrefix("\u{00A0}") {
                    text = "\u{00A0}" + text
                }
                append(text: text,
                       strongs: token.strongs,
                       morph: token.morph,
                       red: token.isRed,
                       italic: token.isItalic || token.isHeading,
                       heading: token.isHeading)
            }
            priorHeading = token.isHeading
        }
        return out
    }
}

struct WordChip: View {
    let run: WordRun
    let theme: Theme
    let fontSize: CGFloat
    let serif: Bool
    let showStrongs: Bool
    let showRedLetter: Bool
    let selected: Bool
    let onTap: () -> Void

    var body: some View {
        Text(run.text)
            .font(Typography.reading(
                size: run.isVerseNumber ? fontSize * 0.60 : (run.heading ? fontSize * 0.98 : fontSize),
                serif: serif,
                weight: run.isVerseNumber ? .semibold : (run.heading ? .semibold : .regular),
                italic: run.italic
            ))
            .foregroundColor(color)
            .baselineOffset(run.isVerseNumber ? fontSize * 0.36 : 0)
            .underline(underline, color: theme.accent.opacity(0.38))
            .padding(.vertical, run.isVerseNumber ? 0 : 1.2)
            .padding(.horizontal, run.isVerseNumber ? 2 : 0.5)
            .background(
                RoundedRectangle(cornerRadius: 3)
                    .fill(selected ? theme.accent.opacity(0.16) : .clear)
            )
            .contentShape(Rectangle())
            .onTapGesture(perform: onTap)
    }

    private var color: Color {
        if run.isVerseNumber { return theme.accent.opacity(0.8) }
        if run.red && showRedLetter { return theme.red }
        return theme.ink
    }

    private var underline: Bool {
        showStrongs && !run.strongs.isEmpty && !run.isVerseNumber
    }
}

// MARK: - Verse action bar

struct VerseActionBarIOS: View {
    @EnvironmentObject var app: IOSAppModel
    @EnvironmentObject var user: UserStore

    var body: some View {
        let t = app.theme
        let verse = app.selectedVerse ?? 1
        HStack(spacing: 4) {
            Menu {
                ForEach(0..<5, id: \.self) { i in
                    Button {
                        app.setHighlight(i)
                    } label: {
                        Label(Palette.highlightNames[i], systemImage: "circle.fill")
                    }
                }
                Divider()
                Button("Remove highlight") { app.setHighlight(nil) }
            } label: {
                barLabel("highlighter", active: user.highlight(book: app.bookId, chapter: app.chapter, verse: verse) != nil, theme: t)
            }
            Button {
                app.toggleBookmark()
            } label: {
                barLabel("bookmark", active: user.isBookmarked(book: app.bookId, chapter: app.chapter, verse: verse), theme: t)
            }
            .buttonStyle(.plain)
            Button {
                app.openStudy(.notes)
            } label: {
                barLabel("note.text", active: user.note(book: app.bookId, chapter: app.chapter, verse: verse) != nil, theme: t)
            }
            .buttonStyle(.plain)
            Button {
                app.openStudy(.crossRefs)
            } label: {
                barLabel("text.magnifyingglass", active: false, theme: t)
            }
            .buttonStyle(.plain)
            Spacer(minLength: 4)
            Button {
                app.followSelectedVerse()
            } label: {
                HStack(spacing: 5) {
                    Image(systemName: "arrow.triangle.branch")
                        .font(.system(size: 12, weight: .semibold))
                    Text("Follow")
                        .font(.system(size: 12, weight: .semibold))
                }
                .foregroundColor(t.isDark ? t.bg : .white)
                .padding(.horizontal, 11)
                .padding(.vertical, 8)
                .background(Capsule().fill(t.accent))
            }
            .buttonStyle(.plain)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 7)
        .background(
            Capsule()
                .fill(t.card)
                .overlay(Capsule().strokeBorder(t.border.opacity(0.8), lineWidth: 0.7))
                .shadow(color: .black.opacity(0.16), radius: 14, y: 5)
        )
    }

    private func barLabel(_ systemName: String, active: Bool, theme: Theme) -> some View {
        Image(systemName: systemName)
            .font(.system(size: 14, weight: .medium))
            .foregroundColor(active ? theme.accent : theme.ink.opacity(0.78))
            .frame(width: 34, height: 34)
            .background(Circle().fill(active ? theme.accent.opacity(0.12) : .clear))
            .contentShape(Rectangle())
    }
}
