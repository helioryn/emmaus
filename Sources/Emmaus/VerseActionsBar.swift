import SwiftUI

/// A quiet strip of verse actions that appears only while a verse is selected.
/// The share menu carries the destinations macOS itself no longer offers.
struct VerseActionsBar: View {
    @EnvironmentObject var app: AppState
    @EnvironmentObject var user: UserStore
    @EnvironmentObject var speech: SpeechService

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
    }

    private func icon(_ name: String, _ label: String, action: @escaping () -> Void) -> some View {
        let t = app.theme
        return Button(action: action) {
            Image(systemName: name)
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(t.ink.opacity(0.85))
                .frame(width: 30, height: 26)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
        .help(label)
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
        } label: {
            Image(systemName: "highlighter")
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(t.ink.opacity(0.85))
                .frame(width: 30, height: 26)
                .contentShape(Rectangle())
        }
        .menuStyle(.borderlessButton)
        .menuIndicator(.hidden)
        .fixedSize()
        .accessibilityLabel("Highlight")
        .help("Highlight")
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
            Image(systemName: "square.and.arrow.up")
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(t.ink.opacity(0.85))
                .frame(width: 30, height: 26)
                .contentShape(Rectangle())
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
            Image(systemName: saved ? "graduationcap.fill" : "graduationcap")
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(saved ? t.accent : t.ink.opacity(0.85))
                .frame(width: 30, height: 26)
                .contentShape(Rectangle())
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
            Image(systemName: marked ? "bookmark.fill" : "bookmark")
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(marked ? t.accent : t.ink.opacity(0.85))
                .frame(width: 30, height: 26)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(marked ? "Remove bookmark" : "Bookmark")
        .help(marked ? "Remove bookmark" : "Bookmark")
    }
}
