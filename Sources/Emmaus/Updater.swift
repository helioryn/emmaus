import Sparkle

/// Sparkle starts only after the reader explicitly asks to check for an update.
/// Keeping it stopped during app startup avoids presenting a startup alert in
/// tests and leaves the offline reader quiet during normal use.
@MainActor
final class Updater: ObservableObject {
    private var controller: SPUStandardUpdaterController?

    func checkForUpdates() {
        // SwiftPM tests and developer runs are not packaged app bundles and do
        // not carry the feed URL or EdDSA key required by Sparkle.
        guard Bundle.main.bundleURL.pathExtension == "app",
              let feed = Bundle.main.object(forInfoDictionaryKey: "SUFeedURL") as? String,
              !feed.isEmpty,
              let publicKey = Bundle.main.object(forInfoDictionaryKey: "SUPublicEDKey") as? String,
              !publicKey.isEmpty else { return }

        let updater = controller ?? SPUStandardUpdaterController(
            startingUpdater: false,
            updaterDelegate: nil,
            userDriverDelegate: nil
        )
        controller = updater
        updater.startUpdater()
        updater.checkForUpdates(nil)
    }
}
