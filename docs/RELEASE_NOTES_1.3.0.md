# Emmaus v1.3.0 — Complete Feature List (draft for owner review)

> Draft for owner review. v1.3.0 has not been published.
> Supersedes the v1.2.1 prep. Final wording/edits are owner-controlled before publish.

## Platforms

- **macOS 14+** — native SwiftUI app (universal arm64 + x86_64), Sparkle updates
- **Android 8+** — Kotlin + Jetpack Compose, sideload APK
- **Linux (preview)** — Compose Multiplatform: .deb, .rpm, AppImage, tarball
- **Windows (preview)** — Compose Multiplatform MSI (unsigned)

All share one idea in native toolkits: no Electron, no web view, no shared runtime.
No account, no ads, no subscription, no telemetry. Free and offline-first.

## The library

- **53 offline translations, 1.57 million verses** (public domain / openly licensed)
- 4 ship with the install (KJV w/ Strong's, BSB, Hebrew WLC, Greek NT); 49 are free one-click packs
- Adds Indian Revised Versions in Assamese, Bengali, Gujarati, Hindi, Kannada, Malayalam, Marathi, Oriya, Punjabi, Tamil and Telugu
- All translations searchable once installed
- Languages: English (13), original languages (6), Chinese (simplified + traditional), Spanish, French, German, Portuguese, Italian, Russian, Ukrainian, Serbian, Czech, Romanian, Dutch, Korean, Japanese, Vietnamese, Thai, Burmese, Persian, Turkish, Esperanto, Hawaiian, Haitian Creole

## Reading

- Reader with verse-level selection, red-letter words of Christ
- Full-text search — phrase, prefix, and reference
- ⌘K / jump to any reference instantly
- Translation compare — read a verse in every installed version at once
- **Resume reading position** — pick up where you left off (chapter + scroll/verse) across app restarts and navigation (Android, desktop, macOS)
- Reading plans — Bible in a year, NT in 90 days, Gospels in 60, Psalms & Proverbs in 31, Paul in 30, Wisdom in 30
- Streaks and progress across every plan
- Pronunciation / text-to-speech for Hebrew, Greek, Latin, Arabic
- Red-letter words of Christ, verse share-card PNG export

## Study

- **Interlinear** — Hebrew and Greek word by word, with morphology
- **Word study** — Strong's, BDB-style Hebrew, Abbott-Smith/LSJ Greek
- **Every occurrence** — concordance for each Strong's number
- **344,000 cross-references** ranked by votes
- **Commentary** — Matthew Henry, Jamieson-Fausset-Brown, Geneva, John Gill, John Lightfoot, Scofield, Tyndale Open Study Notes
- **Reference** — Easton, Smith, Hitchcock, Nave's Topical Bible
- **Chapter guides** with public-domain sources (slice C)
- **Study desk v1** — reader + study panel together
- **Sermon notes mode** with verse chips
- **Memory practice** + reading log/progress
- **Journey v2** — Galilee shore-trail hero, taller card, reading-progress camera, 14-second animated walk to the boats with captions and Play/Pause/Skip/Replay controls, once-a-day autoplay, and reduced-motion support on Android, macOS, Windows and Linux

## Capture

- **Verse notes** — written in place, kept locally
- **Five highlight colours** and bookmarks
- **Markdown export** of everything you've written
- **Notes/handout exports** plus JSON backup/import
- **Sermon desk** with Markdown/PDF export
- **Handout PDF** export

## Search

- Full-text search across installed translations with scopes
- Search parity across platforms
- Natural-language-ish reference jump

## Internationalization

- Localization foundation — shared exporters, desktop locale runtime
- First-wave locale tables + welcome tour / first-run desktop migration
- Localized reading plans, sermons, library errors, reader
- Localized memory practice and share-card filenames/errors
- Localized Search, ReferenceJump/Pack prompts, verse actions, note editor
- Localized Notebook, packs, Dictionary/Topics, handout PDF labels + update helpers

## Platforms & craft

- New Emmaus book-path app icon on every platform
- Universal macOS build (arm64 + x86_64), Sparkle updates
- Android: beta sideload, signed APK
- Linux: .deb/.rpm/AppImage/tarball + 249 MiB core library
- Windows: MSI (unsigned preview), no bundled bible.db
- i18n complete first wave
- Security hardening: pack path escapes, update fail-closed, bible.db pin, trusted_schema
- CI: local Forge-0 checks; no GitHub Actions
- Windows build follow-ups (version guard, CI script check, honest update/read-aloud state)

## Journey / progress

- Journey scenes v2 (Galilee shore-trail) on all platforms
- Milestones, reading streaks
- Memory practice

## New in 1.3.0 (since 1.1.3/1.2.x)

- Journey v2 on all platforms (Galilee shore-trail, progress camera)
- Resume reading position (verse/scroll-level) on all platforms
- Chapter guides + Study desk v1
- Sermon notes mode with verse chips
- Memory practice + reading log/progress
- Commentary expansion: John Gill, John Lightfoot
- i18n first wave (localization foundation + locale tables + welcome tour)
- Security hardening (pack paths, updates, signing, trusted_schema)
- Windows/Linux preview improvements (search, study panel, notes, exports, TTS on Linux)
- Universal macOS build
- Resume-reading polish (save on navigate, next/prev starts at top)

## Still in preview / known limits

- Linux & Windows are previews (unsigned, manual update check, no auto-install)
- Windows: no read-aloud/TTS yet, no in-app update install
- Android: beta sideload only, never store-distributed
- No iOS version, and none planned
- macOS DMG is unsigned beta (not notarized or store-signed, by policy)
