import AppKit
import SwiftUI

/// What the app should do when macOS asks it to reopen (Dock icon click, or
/// opening Emmaus again while it is still running).
enum WindowReopenAction: Equatable {
    /// The main window still exists (on screen or minimised): bring it back to the front.
    case bringForward
    /// No main window survives: ask SwiftUI to open the main scene again.
    case reopenMainWindow
}

/// Pure decision behind reopen handling, kept separate so it can be tested.
enum WindowReopenPolicy {
    static func action(
        hasVisibleWindows: Bool,
        hasMainWindow: Bool,
        isVisible: Bool,
        isMinimized: Bool
    ) -> WindowReopenAction {
        if hasVisibleWindows { return .bringForward }
        if hasMainWindow && (isVisible || isMinimized) { return .bringForward }
        return .reopenMainWindow
    }
}

/// Keeps the single Emmaus window recoverable after the red close button or ⌘W.
///
/// Closing the last window leaves a macOS app running in the Dock; that is
/// standard Mac behaviour. Clicking the Dock icon again sends
/// `applicationShouldHandleReopen(_:hasVisibleWindows:)` to the app delegate.
/// When no window is on screen this asks SwiftUI's single `Window` scene to
/// open again — the scene reuses the existing window if it is still around and
/// recreates it if it was closed.
@MainActor
final class WindowDirector {
    static let shared = WindowDirector()
    /// Scene id of the main window in `EmmausApp`.
    static let mainWindowID = "main"

    private weak var mainWindow: NSWindow?
    private var openWindow: OpenWindowAction?

    private init() {}

    /// Remembers the SwiftUI-hosted main window (called by `WindowAccessor`).
    func register(window: NSWindow) {
        mainWindow = window
    }

    /// Remembers SwiftUI's `openWindow` action so AppKit callbacks can reopen the scene.
    func register(openWindow action: OpenWindowAction) {
        openWindow = action
    }

    var hasVisibleMainWindow: Bool {
        if let mainWindow {
            return mainWindow.isVisible && !mainWindow.isMiniaturized
        }
        return NSApp.windows.contains { window in
            window.isVisible && window.canBecomeMain && !(window is NSPanel)
        }
    }

    /// Called from `applicationShouldHandleReopen(_:hasVisibleWindows:)`.
    func handleReopen(hasVisibleWindows: Bool) {
        let window = mainWindow
        switch WindowReopenPolicy.action(
            hasVisibleWindows: hasVisibleWindows,
            hasMainWindow: window != nil,
            isVisible: window?.isVisible ?? false,
            isMinimized: window?.isMiniaturized ?? false
        ) {
        case .bringForward:
            if let window {
                bringToFront(window)
            } else {
                showMainWindow()
            }
        case .reopenMainWindow:
            showMainWindow()
        }
    }

    /// Called when the app becomes active again with no window on screen. Some
    /// activation routes (Dock click on recent macOS, relaunch from Finder) do
    /// not deliver a reopen callback.
    func showMainWindowIfClosed() {
        guard !hasVisibleMainWindow else { return }
        showMainWindow()
    }

    /// Brings the main window back, recreating it if it was closed.
    func showMainWindow() {
        if let window = mainWindow, window.isVisible || window.isMiniaturized {
            bringToFront(window)
        }
        if let openWindow {
            // Idempotent for a single `Window` scene: brings the window forward
            // when it exists, creates it when it was closed.
            openWindow(id: Self.mainWindowID)
        } else if let window = mainWindow {
            bringToFront(window)
        }
        NSApp.activate()
    }

    private func bringToFront(_ window: NSWindow) {
        if window.isMiniaturized { window.deminiaturize(nil) }
        window.makeKeyAndOrderFront(nil)
        NSApp.activate()
    }
}

/// AppKit hooks for window lifecycle. Kept small: SwiftUI still owns the scene.
@MainActor
final class AppDelegate: NSObject, NSApplicationDelegate {
    private var didFinishLaunching = false

    /// Closing the last window keeps Emmaus in the Dock, as Mac users expect;
    /// clicking the icon reopens the window instead of needing a full restart.
    func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
        false
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        didFinishLaunching = true
    }

    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
        WindowDirector.shared.handleReopen(hasVisibleWindows: flag)
        return true
    }

    func applicationDidBecomeActive(_ notification: Notification) {
        guard didFinishLaunching else { return }
        // Let AppKit finish activation and SwiftUI finish any window work first.
        DispatchQueue.main.async {
            WindowDirector.shared.showMainWindowIfClosed()
        }
    }
}
