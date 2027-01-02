# Emmaus 1.3.0 fix pass — developer handoff (2026-12-31)

Source branch: `emmaus-1.3.0-fixes` (fast-forwarded into local `main`).
It has not been pushed, tagged, or released.
Release is owner-gated: no tag/publish/public 1.3.0 claim without the
owner's explicit go naming the exact action.

## Standing rules

- Never signed by any app store, now or foreseeable future. No store
  signing/distribution, notarization, TestFlight, or Play testing as goals.
  Owner-key Android APK signing and Sparkle EdDSA update signing stay.
- No iOS version (owner preference; `ios/` scaffold deleted in this pass).
- Builds must install on macOS/Android/Linux/Windows. Without store
  signing: macOS Gatekeeper "Open Anyway" once, Windows SmartScreen
  "Run anyway" once, Android sideload, Linux clean.
- GitHub is storage/check-ins only. No Actions/Copilot/Pages. Local CI is
  Forge-0: `sh scripts/forge ci --quick`, `sh scripts/forge gate checkin`.
- Emmaus covenant: free, offline, no accounts/ads/telemetry/paywall,
  no AI rewriting scripture. Donations optional, unlock nothing, no nags.

## Verified vs unverified (honest)

- VERIFIED here (Linux VM): `forge ci --quick` PASS (localization +
  py-tools). Localization exporter + `--check` PASS, 1,719 keys × 5 locales.
- VERIFIED data: chapter-guide pipeline run end-to-end. Importer output:
  chapter_guides 6,100 rows (what_happens 1,155 chapters, outline 3,675
  rows/1,073 chapters, questions 1,270/260 NT chapters), book_guides 90
  (christ 66/66 books, timeline 24), guide_sources 5, digest
  `b28c805a…` matching docs. `tools/verify_release_db.py` PASS on the
  rebuilt library. `sync_assets.sh` copies it + writes `bible.version`
  stamp and verifies.
- VERIFIED data: 11 Indian Revised Version translations added to
  `tools/import_free_bibles.py` (CC BY-SA 4.0, Bridge Connectivity
  Solutions, checked on eBible details pages) and imported into a test DB:
  42 → 53 translations, each ~31,000 verses.
- NOT VERIFIED: Android compile/unit tests/APK. Gradle plugin resolution
  fails on this VM: `Plugin [id: 'com.android.application', version:
  '9.5.3'] was not found` (proxy; daemon needs
  `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true` to start at all).
  No APK exists. All new Kotlin is compile-unverified; unit tests were
  written but not run. First job on a build machine: fix compile errors.
- NOT VERIFIED: macOS Swift compile (Linux VM). Mac changes are
  compile-unverified. Desktop Kotlin likewise.

## Critical release blocker found

The currently downloadable `v1.3.0/bible.db` asset (213,872,640 bytes,
sha256 `f523e924…`) has NO chapter_guides/book_guides/guide_sources
tables — that is why chapter guides showed nothing. Desktop's pinned
library (277,270,528 bytes, `cc7b37ea…`) does not match the asset, so
desktop first-run download fails closed. Before any release: rebuild the
library (import_bible + import_free_bibles + commentaries + chapter
guides), run `tools/verify_release_db.py`, publish asset + SHA256SUMS,
update the desktop pin in `DesktopLibrary.kt` in the same change.

## Follow-up in this checkout

- Fast-forwarded the imported fix branch into local `main`; it has not been
  pushed, tagged, or released. Removed the GitHub Actions workflow files to
  match the local-only Forge policy above.
- Rebuilt the library from the documented upstream inputs. The full database
  has 53 translations, 1,569,969 verses, 84,813 commentary rows, 6,100 chapter
  guide rows, 90 book-guide rows, and 5 guide sources. The rebuilt core is
  277,274,624 bytes with SHA-256
  `5afb5404fdd1c1ebf2b5a1d8980c9d0b36e4da737811f84f278f15b81e127041`.
  Pack splitting and the release-database guard pass. The Turkish VPL check
  matches all 31,059 text rows exactly. Android's bundled database and stamp
  now match the rebuilt core.
- Pointed desktop's library URL at the existing `packs-v3` asset, which matches
  the current 277,270,528-byte SHA-256 pin. The old `v1.3.0/bible.db` asset is
  still missing guide tables. The newly rebuilt 53-translation library and
  packs have not been published, so do not change the desktop pin until the
  owner approves that publication.
- Android SDK is now installed locally. Android unit tests (285 tests), debug
  APK assembly, and `lintDebug` pass with zero lint errors. Android lint still
  reports 931 warnings, primarily unused cross-platform/generated resources and
  plural fallback warnings.
- Desktop Kotlin compilation and all 351 desktop tests pass. The local Forge
  check-in gate also passes. Swift/XCTest could not run here because this
  Linux machine has no Swift toolchain or Xcode.
- Added `tools/verify_android_apk.sh` to restore the owner-run APK signer gate
  after removing hosted workflows. It accepted a matching signer digest and
  rejected a mismatch. Gradle release passwords now come only from environment
  variables rather than `-P` arguments.
- OSV's advisory API returned no matches across all 222 resolved Android and
  desktop Maven runtime dependency coordinates.
- GitHub release metadata confirms `v1.3.0/bible.db` is 213,872,640 bytes and
  `packs-v3/bible.db` is 277,270,528 bytes. No release assets were changed.

## What was done per owner item

1. **Position memory** — removed deliberate resume suppression on
   Android/desktop/macOS; exact index+offset restore via new
   `ReadingPosition` resolver; programmatic landings no longer overwrite
   the saved mark; Android swipe left/right chapter navigation (RTL
   mirrored), each chapter restores its exact position. UX choice to
   confirm: reading forward into a previously read chapter lands at the
   saved mid-chapter mark, not the top. macOS remains verse-top
   granularity (SwiftUI scrollTo has no px offset).
2. **Chapter guides** — root cause above (stale/missing tables, silent
   error swallowing). Fixes: Android library refresh via `bible.version`
   SHA stamp (`LibraryStamp`), desktop skips pre-guides libraries to
   first-run download, honest "library too old" empty state, Connections
   render even without guide rows, reader "Chapter guide" chip, importer
   coverage minimums, build_packs/verify guide-count guards, sync_assets
   stamp + verify. Pipeline counts verified (above).
3. **Obviousness** — labelled Bookmark/Highlight/Note chips in study
   panel and verse bar, named 34–40dp colour swatches with selected ring,
   margin bookmark/note icons, highlight stays visible when selected,
   TalkBack saved-state, Saved tab (renamed from Notes) with counts,
   colour filter, verse-text search, book grouping, remove actions,
   Library → Saved entry. Not done: home stat deep-links, note
   delete undo, timestamps/recency, multi-verse highlight.
4. **Verse vs word** — tap verse opens study panel, never auto-selects a
   word (both first-word defaults removed); long-press word selects that
   exact occurrence (surface, all Strong's IDs with chooser, occurrence
   morphology) via `WordRuns`; exact Strong's lookup (no LIKE guess);
   study order: save actions, words in verse, cross refs, commentary,
   trail, theologians; Study Desk typed result before library; global
   search reference opens panel. macOS: click verse / long-press word.
   Desktop deliberate word selection still missing.
5. **Journey movie** — Android 14s animated walk: log-zoom camera dolly
   up the path, bend left to the boats, lanterns light as camera passes,
   walk bob, caption "Jesus calls his first disciples / Matthew 4:18–22"
   (owner to approve copy), Play/Pause/Skip/Replay/Back, autoplays once
   per day, reduced-motion jumps to boats still. Desktop/macOS mirror
   not done. Needs visual tuning on device.
6. **More free Bibles** — +11 IRV (Hindi, Bengali, Tamil, Telugu,
   Malayalam, Kannada, Marathi, Gujarati, Punjabi, Oriya, Assamese),
   42 → 53 catalogue. Pack rebuild/publish still owner/release step.
   Turkish: TUR already in catalogue/DB; GitHub issue #20 appears stale.
7. **International first-run** — Android onboarding detects device
   language (`FirstRunLanguage`), offers matching translation pack,
   download only on tap, becomes default after install; Chinese script
   handling; English/no-match = no offer. macOS/desktop parity not done.
8. **Plans** — 8 thematic/application plans (anxiety, forgiveness,
   money, marriage/family, work, grief, prayer, following Jesus), each
   day focus + original application prompt; custom plan name support.
   Not done: multiple custom plans, custom thematic builder, mac/desktop
   thematic UI (data is shared with desktop).
9. **Glass themes** — new Glass Night + Dawn Glass palettes, ambient
   gradients, `glassCard()` frosted surfaces (translucency + hairline
   border + depth; no backdrop blur, for contrast/battery), calm themes
   kept. mac/desktop theme parity not done.
10. **Donate** — PayPal https://paypal.me/nordicnomad73 wired into
    existing quiet Support surfaces (Android dialog with QR
    `drawable-nodpi/paypal_qr.png`, desktop via shared Support.kt, macOS
    Support.swift). Malformed README/SPONSORS hrefs fixed.
11. **Catch up** — bounded selector (`CatchUp.kt`, shared with desktop):
    stalled in-progress books only (≥14 days untouched, not finished),
    next unread chapter, max 5 rows, most recently stalled first, reason
    shown per row, hidden when empty. Unit tests written. macOS has no
    Catch up section (parity gap, or intentional).
12. **Voice** — architecture + licence verification in
    `docs/VOICE-PACKS.md`; `audio/VoicePack.kt` interface/manifest/
    curated voices. Native Kokoro/sherpa-onnx engine NOT implemented;
    exact remaining steps in the doc. No model binaries committed.
13. **Labels + tutorial** — Android verse action icons now carry visible
    labels (desktop already labelled chips); new localized Feature guide
    screen (14 sections) from Settings. App-wide icon audit beyond verse
    bar not completed; mac/desktop guide parity not done.

## Build commands (build machine)

```sh
# Android (needs JDK 21 + Android SDK; library asset first)
bash sync_assets.sh            # Resources/bible.db -> assets + stamp + verify
cd android && ./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# macOS (on a Mac; unsigned/unnotarized by design)
bash build_app.sh              # dist/Emmaus.app with bundled library
bash tools/release_macos.sh    # ad-hoc DMG; ignore notarization options
# First open: right-click > Open, or Privacy & Security > Open Anyway.

# Desktop (Linux/Windows)
cd desktop && ./gradlew test run

# Local CI / gate
sh scripts/forge ci --quick
sh scripts/forge gate checkin
```

## Open owner decisions

- Remove store code paths (`playUpload` Gradle flag,
  `tools/make-upload-key.sh`, optional notarization in
  `tools/release_macos.sh`) or leave dormant?
- Position memory: forward into previously read chapter lands mid-chapter.
- Word gesture: long-press (implemented) vs tap-verse-then-tap-word.
- Journey autoplay once/day + caption copy.
- Library refresh on update (one-time re-copy; user data preserved).
- Thematic plan catalogue/tone; voice-pack subset; glass palette taste.
- Turkish issue #20 close-out; publish rebuilt bible.db + packs (53).
- Merge `emmaus-1.3.0-fixes` to main when satisfied; release separately.
