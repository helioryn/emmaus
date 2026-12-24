import SwiftUI
import AppKit

@main
struct EmmausApp: App {
    @NSApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @StateObject private var app = AppState()

    init() {
        if let url = Bundle.main.url(forResource: "AppIcon", withExtension: "icns"),
           let image = NSImage(contentsOf: url) {
            NSApplication.shared.applicationIconImage = image
        }
    }

    var body: some Scene {
        // A single `Window` scene (not `WindowGroup`): Emmaus has one window,
        // and SwiftUI can reopen this scene by id after the window is closed.
        Window("Emmaus", id: WindowDirector.mainWindowID) {
            MainWindowRoot(app: app)
        }
        .windowStyle(.hiddenTitleBar)
        .defaultSize(width: 1320, height: 880)
        .commands {
            AppCommands(app: app)
        }
    }
}

private struct MainWindowRoot: View {
    @ObservedObject var app: AppState
    @Environment(\.openWindow) private var openWindow

    var body: some View {
        RootView()
            .environmentObject(app)
            .environmentObject(app.user)
            .environmentObject(app.speech)
            .frame(minWidth: 1000, minHeight: 660)
            .onAppear { WindowDirector.shared.register(openWindow: openWindow) }
    }
}

struct AppCommands: Commands {
    @ObservedObject var app: AppState

    var body: some Commands {
        CommandGroup(replacing: .newItem) {}
        CommandGroup(after: .appInfo) {
            Divider()
            Button("Check for Updates…") { app.updater.checkForUpdates() }
            Divider()
            Button("Go to Reference…") { app.showCommandPalette = true }
                .keyboardShortcut("k", modifiers: .command)
            Button("Search the Bible") { app.section = .search }
                .keyboardShortcut("f", modifiers: .command)
        }

        CommandMenu("Navigate") {
            Button("Next Chapter") { app.nextChapter() }
                .keyboardShortcut(.rightArrow, modifiers: .command)
                .disabled(app.section != .read)
            Button("Previous Chapter") { app.previousChapter() }
                .keyboardShortcut(.leftArrow, modifiers: .command)
                .disabled(app.section != .read)
            Divider()
            Button("Back") { app.goBack() }
                .keyboardShortcut("[", modifiers: .command)
                .disabled(!app.canGoBack)
            Button("Forward") { app.goForward() }
                .keyboardShortcut("]", modifiers: .command)
                .disabled(!app.canGoForward)
            Divider()
            Button("Home") { app.section = .home }
                .keyboardShortcut("h", modifiers: [.command, .shift])
            Button("Read") { app.section = .read }
                .keyboardShortcut("r", modifiers: [.command, .shift])
            Divider()
            Button("Study Desk") { app.openStudyDesk() }
            Button("Chapter Guides") { app.section = .chapterGuides }
        }

        CommandMenu("Reading") {
            Button(app.speech.isSpeaking ? "Stop Reading" : "Read Chapter Aloud") { app.toggleSpeech() }
                .keyboardShortcut("r", modifiers: [.command, .option])
            Button("Read Selected Verse") { app.speakVerse() }
                .disabled(app.selectedVerse == nil)
            Divider()
            Button("Bookmark Verse") { app.toggleBookmark() }
                .keyboardShortcut("d", modifiers: .command)
                .disabled(app.selectedVerse == nil)
            Button("Add Note…") { app.requestNoteFocus() }
                .keyboardShortcut("n", modifiers: [.command, .option])
                .disabled(app.selectedVerse == nil)
            Divider()
            Button("Copy Verse") {
                let pb = NSPasteboard.general
                pb.clearContents()
                pb.setString(app.copyVerse(), forType: .string)
                app.toastMessage("Verse copied")
            }
            .keyboardShortcut("c", modifiers: [.command, .shift])
            .disabled(app.selectedVerse == nil)
            Button("Share Verse as Image…") { app.shareVerseCard() }
                .keyboardShortcut("s", modifiers: [.command, .shift])
                .disabled(app.selectedVerse == nil)
            Divider()
            Button("Export Chapter Handout as PDF…") { exportHandout() }
                .keyboardShortcut("e", modifiers: [.command, .shift])
                .disabled(app.chapterData == nil)
            Button("Export Chapter Handout as Markdown…") { exportMarkdownHandout() }
                .disabled(app.chapterData == nil)
        }

        CommandMenu("View") {
            Button(app.showInspector ? "Hide Study Panel" : "Show Study Panel") {
                app.showInspector.toggle()
                app.saveSettings()
            }
            .keyboardShortcut("i", modifiers: .command)
            Button(app.focusMode ? "Exit Focus Mode" : "Focus Mode") {
                withAnimation { app.focusMode.toggle() }
            }
            .keyboardShortcut(".", modifiers: .command)
            Divider()
            Button("Larger Text") {
                app.fontSize = min(28, app.fontSize + 1)
                app.saveSettings()
            }
            .keyboardShortcut("=", modifiers: .command)
            Button("Smaller Text") {
                app.fontSize = max(15, app.fontSize - 1)
                app.saveSettings()
            }
            .keyboardShortcut("-", modifiers: .command)
            Divider()
            Menu("Theme") {
                ForEach(AppTheme.allCases) { th in
                    Button(th.name) { app.setTheme(th) }
                }
            }
        }
    }

    private func exportHandout() {
        guard let content = app.handoutContent() else { return }
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "\(app.chapterTitle) Handout.pdf"
        panel.allowedContentTypes = [.pdf]
        guard panel.runModal() == .OK, let url = panel.url else { return }
        if Handout.writePDF(content, to: url) {
            app.toastMessage("Handout exported")
        } else {
            app.toastMessage("Could not export the handout")
        }
    }

    private func exportMarkdownHandout() {
        guard let content = app.handoutContent() else { return }
        let panel = NSSavePanel()
        panel.nameFieldStringValue = "\(app.chapterTitle) Handout.md"
        panel.allowedContentTypes = [.plainText]
        guard panel.runModal() == .OK, let url = panel.url else { return }
        do {
            try content.markdown().write(to: url, atomically: true, encoding: .utf8)
            app.toastMessage("Handout exported")
        } catch {
            app.toastMessage("Could not export the handout")
        }
    }
}
