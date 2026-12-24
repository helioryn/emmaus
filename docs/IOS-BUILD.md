# iOS build (Emmaus)

Foundation slice: verify a clean Simulator build of the iOS app.

## Prerequisites

- macOS with Xcode 27.2 (iOS SDK, build 27B52) — `xcodebuild -version`.
- [xcodegen](https://github.com/yonaskolb/XcodeGen): `brew install xcodegen`.
- The bundled library `Resources/bible.db` (gitignored, ~277 MB / 264 MiB for v1.2.1). For local builds, symlink/copy from the canonical checkout or download via the project's resource step. The worktree build used `Resources/bible.db`.

## Build (Simulator, unsigned)

```bash
cd ios
xcodegen generate
xcodebuild -project Emmaus.xcodeproj -scheme Emmaus \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath build CODE_SIGNING_ALLOWED=NO build
```

Expected: `** BUILD SUCCEEDED **`. No signing, no device, no App Store action.

## Run in Simulator

Install an iOS Simulator runtime once (`sudo xcodebuild -downloadPlatform iOS`), then boot `xcrun simctl boot "iPhone 17"` and install the built `Emmaus.app` from `ios/build/Build/Products/Debug-iphonesimulator/`, or open `Emmaus.xcodeproj` in Xcode and Run.

## Known gaps

- `Resources/bible.db` is gitignored; CI must fetch/symlink it before `xcodegen generate`.
- No unit/UI test targets yet.
- No App Store icon set beyond the 1024 icon; no launch screen artwork.
- `DEVELOPMENT_TEAM` unset; device/TestFlight builds require owner approval and signing setup.
- SwiftUI views are not localized yet (shared core localization table is wired).
- No Library/Search or packs download, onboarding, TTS, verse-card sharing, or sermon desk on iOS.
