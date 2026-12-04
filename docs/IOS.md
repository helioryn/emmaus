# iOS: scope and plan

Status: **not started.** There is no iOS target, and this machine has only the
Command Line Tools, so an iOS build cannot be produced here. Everything below is
the plan, not a report of work.

## Why iOS, and why after packs

- The Mac and Android apps share an idea and a database, not a runtime. An iOS
  app is the largest reach increase left.
- Shipping a 460 MB download to the App Store is a poor first impression and
  competes with the cellular limit. On-demand packs (`docs/PACKS.md`) should land
  first so the iOS build can start from a ~190 MB core instead.

## Architecture

Extract the Foundation-only layer into a Swift package that all three apps share:

```
Sources/EmmausCore/
  Models.swift        Translation, Book, Verse, tokens, references
  Database.swift      SQLite wrapper
  BibleStore.swift    chapter, search, lexicon, commentary, interlinear
  SearchQuery.swift   FTS expression building, folding, literal terms
  Plans.swift         plan definitions and distribution
  PackStore.swift     manifest, attach, install, verify (new)
```

The macOS app then depends on the package; the views stay in the app target.
The iOS target is a new SwiftUI app over the same core.

What is already portable: `Models`, `Database`, `BibleStore`, `SearchQuery`,
`Plans` import only Foundation. `AppState`, `UserStore`, `SpeechService` and all
views touch AppKit/AVFoundation and need per-platform implementations.

## Scope of a first iOS release

In:

- Reader with translation switching, chapter navigation, red letters and
  Strong's underlines
- Study panel: cross-references, commentary, word study, interlinear, compare
- Search with scopes and the original-language folding
- Notes, highlights, bookmarks, reading plans, streaks
- Packs: install/remove translations
- VoiceOver and Dynamic Type from the start

Out (initially):

- macOS/Android sync (explicitly out of scope for now)
- Text-to-speech beyond the system voices
- iPad-specific multi-column work (iPhone first, then iPad)

## Steps

1. **Create `EmmausCore`** and move the six files; make the types `public`.
   `swift test` gains the package as its target, so the desktop keeps its tests.
2. **Create the iOS target** in Xcode (needs full Xcode): SwiftUI app, SQLite
   linking, `Info.plist` with `UIFileSharingEnabled` off, documents for export.
3. **Port `UserStore`** to the same schema (`user.db` in Application Support) so
   exports and the data model match Android.
4. **Port the reader and study panel** view by view, reusing the layout tokens
   from `Theme.swift`.
5. **Packs** via the shared `PackStore`, downloading from the same manifest.
6. **TestFlight**, then App Store review. Needs the Apple Developer account that
   notarization already requires.

## Estimate

- Core extraction + package tests: 2–3 days
- Reader + study + search MVP: 1–2 weeks
- Notes, plans, packs: 1 week
- Accessibility, TestFlight, review fixes: 1 week

## Decisions to make first

- **Minimum iOS version.** 17+ gives modern SwiftUI and avoids several
  compatibility paths; 16+ covers older devices.
- **Name and icon.** The Mac and Android apps use `Emmaus`; the App Store name
  must be available and the bundle id decided (`com.btaylor.emmaus` is taken by
  the Mac app).
- **Packs before or alongside the MVP.** Starting without packs means a large
  first download and rework later.
