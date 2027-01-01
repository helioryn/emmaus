# Emmaus 1.3.0 fix pass — developer handoff (2026-12-31)

Branch: `fix/1.3.0-complete` (not merged, not tagged, not released).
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

- VERIFIED on the Mac host (2026-12-31): full Forge-0 pipeline PASS —
  localization, Python tooling, Android unit tests + debug APK, desktop tests,
  universal macOS app build + Swift tests. `sh scripts/forge ci --full
  --no-cache --jobs 2` reports 0 failed stages.
- VERIFIED macOS UI: installed app opens Genesis 1 with verse text and study
  tools, the Plans screen lists all 14 schedule/thematic plans and shows the
  daily focus + prompt, no updater alert appears at launch, and clicking the
  window close control exits the app. App binary contains both `arm64` and
  `x86_64`; its bundled database matches the Git LFS source hash and passes
  SQLite `quick_check`.
- VERIFIED Android: `:app:testDebugUnitTest` and `:app:assembleDebug` PASS.
  Debug APK: `android/app/build/outputs/apk/debug/app-debug.apk`.
- VALIDATION DOWNLOADS: current owner-test builds are in
  `downloads/validation/`: universal macOS ZIP and Android debug APK, each
  with the Bible library bundled. Both large files use Git LFS; see the
  folder README for fetch/install notes. These are branch artifacts, not a
  release.
- VERIFIED desktop: all 353 unit tests PASS. Fat JAR contains `bible.db`.
  Packaging validates the database signature and rejects unresolved Git LFS
  pointers.
- NOT VERIFIED on physical Android hardware: no Android device/emulator was
  connected, so the Journey animation still needs a device visual review.
- WINDOWS: intentionally not built or tested on this Mac. The owner will run
  `desktop/package_windows.ps1` on the Windows build host; steps are in
  `desktop/README.md`. The MSI now bundles the Git LFS Bible database.
- NOT RELEASED: no tag, pack upload, MSI upload, DMG release, or public 1.3.0
  claim has been made. These remain owner-authorized release steps.

## Critical release blocker found

The currently downloadable `v1.3.0/bible.db` asset (213,872,640 bytes,
sha256 `f523e924…`) has NO chapter_guides/book_guides/guide_sources
tables — that is why chapter guides showed nothing. Desktop's pinned
library (277,270,528 bytes, `cc7b37ea…`) does not match the asset, so
desktop first-run download fails closed. Before any release: rebuild the
library (import_bible + import_free_bibles + commentaries + chapter
guides), run `tools/verify_release_db.py`, publish asset + SHA256SUMS,
update the desktop pin in `DesktopLibrary.kt` in the same change.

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
   Library → Saved entry. Home study stats now open their matching reader,
   saved tab, or sermons screen. Note deletion has a six-second Undo on
   macOS, Android, and desktop. Edited times are visible in each platform's
   saved-notes view, with newest notes first. Multi-verse highlight selection
   is still outstanding.
4. **Verse vs word** — tap verse opens study panel, never auto-selects a
   word (both first-word defaults removed); long-press word selects that
   exact occurrence (surface, all Strong's IDs with chooser, occurrence
   morphology) via `WordRuns`; exact Strong's lookup (no LIKE guess);
   study order: save actions, words in verse, cross refs, commentary,
   trail, theologians; Study Desk typed result before library; global
   search reference opens panel. macOS: click verse / long-press word.
   Desktop now maps clicks on token-aligned words to exact Strong's entries
   and shows their definitions in the study panel.
5. **Journey movie** — 14s animated walk on Android, macOS and Compose
   desktop (Windows/Linux): log-zoom camera dolly up the path, bend left to
   the boats, lanterns light as camera passes, walk bob, caption "Jesus calls
   his first disciples / Matthew 4:18–22", Play/Pause/Skip/Replay/Back,
   autoplays once per day, and reduced-motion opens on the boats still.
   Physical-device visual review remains.
6. **More free Bibles** — +11 IRV (Hindi, Bengali, Tamil, Telugu,
   Malayalam, Kannada, Marathi, Gujarati, Punjabi, Oriya, Assamese),
   42 → 53 catalogue. Pack rebuild/publish still owner/release step.
   Turkish: TUR already in catalogue/DB; GitHub issue #20 appears stale.
7. **International first-run** — Android onboarding detects device
   language (`FirstRunLanguage`), offers matching translation pack,
   download only on tap, becomes default after install; Chinese script
   handling; English/no-match = no offer. macOS now offers a matching
   uninstalled pack from onboarding, downloads only on tap, and sets it as
   default after install. Desktop now offers a matching uninstalled
   translation at the end of its first-run tour and opens the pack browser;
   downloading still requires the user's tap.
8. **Plans** — 8 thematic/application plans (anxiety, forgiveness,
   money, marriage/family, work, grief, prayer, following Jesus), each
   day focus + original application prompt; custom plan name support.
   macOS and desktop now list all eight thematic plans and show each day's focus
   and prompt. Not done: multiple custom plans and a custom thematic builder.
9. **Glass themes** — new Glass Night + Dawn Glass palettes, ambient
   gradients, `glassCard()` frosted surfaces (translucency + hairline
   border + depth; no backdrop blur, for contrast/battery), calm themes
   kept. macOS and desktop now include both palettes; desktop uses translucent
   surfaces without backdrop blur.
10. **Donate** — PayPal https://paypal.me/nordicnomad73 wired into
    existing quiet Support surfaces (Android dialog with QR
    `drawable-nodpi/paypal_qr.png`, desktop via shared Support.kt, macOS
    Support.swift). Malformed README/SPONSORS hrefs fixed.
11. **Catch up** — bounded selector (`CatchUp.kt`, shared with desktop):
    stalled in-progress books only (≥14 days untouched, not finished),
    next unread chapter, max 5 rows, most recently stalled first, reason
   shown per row, hidden when empty. Unit tests written. macOS now shows
   the same bounded selector on Home.
12. **Voice** — architecture + licence verification in
    `docs/VOICE-PACKS.md`; `audio/VoicePack.kt` interface/manifest/
    curated voices. Native Kokoro/sherpa-onnx engine NOT implemented;
    exact remaining steps in the doc. No model binaries committed.
13. **Labels + tutorial** — Android verse action icons now carry visible
   labels (desktop already labelled chips); localized 14-section Feature guide
   is available from Settings on Android, desktop, and macOS. The wider
   app-wide icon audit remains.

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

## Still outstanding

- Multi-verse highlight selection.
- Multiple saved custom plans and a custom thematic-plan builder.
- Optional on-device neural voice engine and downloadable voice pack; the
  system voice remains the working offline fallback. Model/runtime packaging
  and hosting are not complete.
- Wider app icon audit.
- Physical Android Journey review and Windows MSI build/test. The owner will
  validate Android and macOS downloads from this branch and run Windows on the
  Windows host.
- Rebuild and publish the release Bible database and translation packs; the
  currently public database is stale. Update the website after the platform
  builds have passed owner validation.
- Main-branch merge and public release remain separate owner actions.
