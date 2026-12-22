# Emmaus for iOS (preview scaffold)

First iOS build of Emmaus, sharing the Mac app's core (models, SQLite store,
user store, milestones, guided paths, themes) with a native SwiftUI UI.

## What works in this build

- **Reader** with BSB, KJV (Strong's), HEB and GRK from the bundled `bible.db`.
  Book picker, chapter navigation, previous/next chapter, themes, text size,
  line spacing, serif, red letters, Strong's underlines, verse numbers.
- **Word study**: tap any word in KJV to see lemma, transliteration, gloss,
  definition, KJV usage, word family and occurrences. Words in the selected
  verse are listed for pick-and-lookup too.
- **Verse actions**: highlight colours, bookmark, note, cross-references.
- **Cross-references** open the passage and add it to the active thread.
- **Commentary** for the selected verse (the bundled public-domain works).
- **Notes** saved to the same `user.db` schema as the Mac and Android apps.
- **Journey**: one merged living garden-path banner (fourteen day lanterns,
  plants sprouting beside lit lanterns, extra blooms from the year's reading
  days, gentle flicker/blink, reduced-motion static state), reading rhythm
  stats, marks shelf with progress, mark detail. The old Road/Garden toggle is
  gone; the stored `journeyView` setting is left unused for compatibility.
- **Follow**: persistent threads (rename, delete, new thread) and six guided
  paths with checkoffs that open each stop in the reader.
- **Milestone celebrations**: the same quiet overlay when a mark is earned.

## What is not in this scaffold yet

- No App Store icon set beyond the 1024 icon, no launch screen artwork.
- No Library/Search/settings for Packs downloading (only the four bundled
  translations), no onboarding, no TTS, no verse card sharing, no sermon desk.
- `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` are set in `project.yml`
  (1.1.3 / 11) to match the current Mac release.

## Build

Requires Xcode with the iOS SDK (Xcode 27.2 here) and
[xcodegen](https://github.com/yonaskolb/XcodeGen) (`brew install xcodegen`).

```bash
cd ios
xcodegen generate
xcodebuild -project Emmaus.xcodeproj -scheme Emmaus \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath build CODE_SIGNING_ALLOWED=NO build
```

To run in a simulator, install a simulator runtime once
(`sudo xcodebuild -downloadPlatform iOS`), open `Emmaus.xcodeproj` in Xcode or
`xcrun simctl boot "iPhone 17"` and install the built `Emmaus.app`.

For a device build or TestFlight, set a development team in `project.yml`
(`DEVELOPMENT_TEAM`) and use an Apple ID / Apple Developer Program account.

## Layout

- `Emmaus/EmmausIOSApp.swift` — app entry
- `Emmaus/IOSAppModel.swift` — reading, threads, paths and milestone state
- `Emmaus/IOSComponents.swift` — shared small views and flow layout
- `Emmaus/Views/` — `RootView`, `ReaderScreen`, `StudySheet`,
  `BookPickerSheet`, `AppearanceSheet`, `JourneyScreen`, `FollowScreen`
- Shared files are referenced from `../Sources/Emmaus/` in `project.yml`;
  there are no copies of the core logic here. This includes the generated
  localization table `../Sources/Emmaus/Generated/L10nGenerated.swift` and the
  `../Sources/Emmaus/L10n.swift` runtime (see `tools/localization/README.md`).
  The SwiftUI views are not localized yet; run `xcodegen generate` after
  pulling to pick up the new files.
- `../Resources/bible.db` is bundled as the app's library (204 MB compact core
  rebuilt for packs-v2, matching the v1.1.3 release).
