import SwiftUI

/// A quiet strip of verse actions that appears only while a verse is selected.
/// The share menu carries the destinations macOS itself no longer offers.
struct VerseActionsBar: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    @EnvironmentObject var speech: SpeechService
    @State private var showRangeHighlight = false
    @State private var rangeEnd = 1

    var body: some View {
        let t = app.theme
        HStack(spacing: 0) {
            icon("text.book.closed", "Study") { app.showInspector = true }
            icon("square.and.pencil", "Add note") { app.requestNoteFocus() }
            highlightMenu(t)
            shareMenu(t)
            icon("doc.on.doc", "Copy") { app.copyVerseText() }
            icon(speech.isSpeaking ? "stop.circle" : "speaker.wave.2",
                 speech.isSpeaking ? "Stop reading" : "Read aloud") { app.toggleSpeech() }
            bookmarkButton(t)
            memoriseButton(t)
        }
        .padding(.horizontal, 6)
        .padding(.vertical, 4)
        .background(
            Capsule()
                .fill(t.card)
                .overlay(Capsule().strokeBorder(t.border.opacity(0.8), lineWidth: 0.7))
                .shadow(color: .black.opacity(0.10), radius: 10, y: 3)
        )
        .padding(18)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Verse actions")
        .popover(isPresented: $showRangeHighlight) {
            rangeHighlightPicker
        }
    }

    private func icon(_ name: String, _ label: String, action: @escaping () -> Void) -> some View {
        let t = app.theme
        return Button(action: action) {
            actionLabel(name, label, color: t.ink.opacity(0.85))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
        .help(label)
    }

    private func actionLabel(_ symbol: String, _ label: String, color: Color) -> some View {
        VStack(spacing: 3) {
            Image(systemName: symbol).font(.system(size: 12, weight: .medium))
            Text(label).font(.system(size: 8, weight: .medium))
                .lineLimit(1).minimumScaleFactor(0.75)
        }
        .foregroundColor(color)
        .frame(width: 57, height: 37)
        .contentShape(Rectangle())
    }

    private func highlightMenu(_ t: Theme) -> some View {
        Menu {
            ForEach(0..<Palette.highlightNames.count, id: \.self) { i in
                Button {
                    app.setHighlight(i)
                } label: {
                    Label(Palette.highlightNames[i], systemImage: "circle.fill")
                }
            }
            Divider()
            Button("Remove Highlight") { app.setHighlight(nil) }
            if let start = app.selectedVerse,
               let last = app.chapterData?.verses.last?.number,
               last > start {
                Divider()
                Button("Highlight a range…") {
                    rangeEnd = start
                    showRangeHighlight = true
                }
            }
        } label: {
            actionLabel("highlighter", "Highlight", color: t.ink.opacity(0.85))
        }
        .menuStyle(.borderlessButton)
        .menuIndicator(.hidden)
        .fixedSize()
        .accessibilityLabel("Highlight")
        .help("Highlight")
    }

    private var rangeHighlightPicker: some View {
        let t = app.theme
        let start = app.selectedVerse ?? 1
        let last = max(start, app.chapterData?.verses.last?.number ?? start)
        return VStack(alignment: .leading, spacing: 12) {
            Text("Highlight verses \(start)–\(rangeEnd)")
                .font(.headline)
                .foregroundColor(t.ink)
            Stepper("Through verse \(rangeEnd)", value: $rangeEnd, in: start...last)
            HStack(spacing: 9) {
                ForEach(0..<Palette.highlightNames.count, id: \.self) { color in
                    Button {
                        user.setHighlightRange(book: app.bookId, chapter: app.chapter,
                                               first: start, last: rangeEnd, color: color)
                        showRangeHighlight = false
                    } label: {
                        Circle().fill(Palette.color(color, dark: t.isDark)).frame(width: 28, height: 28)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Highlight \(Palette.highlightNames[color])")
                    .help(Palette.highlightNames[color])
                }
            }
            Button("Remove highlights") {
                user.setHighlightRange(book: app.bookId, chapter: app.chapter,
                                       first: start, last: rangeEnd, color: nil)
                showRangeHighlight = false
            }
        }
        .padding(18)
        .frame(width: 280)
    }

    /// The system share sheet has no X or Instagram entry, so the menu names the
    /// destinations directly: system sheet, clipboard, X composer, and a saved file.
    private func shareMenu(_ t: Theme) -> some View {
        Menu {
            Button("Share…") { app.shareVerseCard() }
            Button("Copy Image") { app.copyVerseCardImage() }
            Divider()
            Button("Post to X") { app.postVerseToX() }
            Button("Save Image…") { app.saveVerseCard() }
            Divider()
            Button("Copy Text") { app.copyVerseText() }
        } label: {
            actionLabel("square.and.arrow.up", "Share", color: t.ink.opacity(0.85))
        }
        .menuStyle(.borderlessButton)
        .menuIndicator(.hidden)
        .fixedSize()
        .accessibilityLabel("Share")
        .help("Share")
    }

    private func memoriseButton(_ t: Theme) -> some View {
        let verse = app.selectedVerse ?? 0
        let saved = user.isMemoryVerse(book: app.bookId, chapter: app.chapter, verse: verse)
        return Button {
            guard verse >= 1 else { return }
            app.toggleMemory(book: app.bookId, chapter: app.chapter, verse: verse)
        } label: {
            actionLabel(saved ? "graduationcap.fill" : "graduationcap", "Memorise",
                        color: saved ? t.accent : t.ink.opacity(0.85))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(saved ? "Remove from memory practice" : "Memorise")
        .help(saved ? "Remove from memory practice" : "Memorise")
    }

    private func bookmarkButton(_ t: Theme) -> some View {
        let verse = app.selectedVerse ?? 0
        let marked = user.isBookmarked(book: app.bookId, chapter: app.chapter, verse: verse)
        return Button {
            app.toggleBookmark()
        } label: {
            actionLabel(marked ? "bookmark.fill" : "bookmark", "Bookmark",
                        color: marked ? t.accent : t.ink.opacity(0.85))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(marked ? "Remove bookmark" : "Bookmark")
        .help(marked ? "Remove bookmark" : "Bookmark")
    }
}
