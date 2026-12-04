# Emmaus — technical audit

**Scope:** repository `helioryn/emmaus` at commit `aa8d0e8` (1.4.0 builds), 1 December 2026.
**Method:** source inspection, database queries against `Resources/bible.db`, build
and test runs, simulator/emulator checks. Documentation was treated as claims to
verify, not evidence.

## Verified state

| | macOS | Android |
|---|---|---|
| Stack | Swift 5 / SwiftUI / SQLite3 | Kotlin / Jetpack Compose / SQLite |
| Source | 28 Swift files, ~8,900 lines | 26 Kotlin files, ~5,700 lines |
| Version | 1.4.0 (build 9) | 1.4.0 (versionCode 11) |
| Artifact | 164 MB DMG (ad-hoc), 461 MB app | 141 MB full APK, 63 MB core APK |
| Signing | ad-hoc; **not notarized** | testing key for APK, upload key for AAB |
| Distribution | source / local DMG only | GitHub Releases; **not on Play** |

Database: 1,195,483 verses, 41 offline translations + 3 API-only, 344,799
cross-references, 53,883 commentary entries, 406,235 interlinear words, 66 books.
`Resources/bible.db` is 460 MB. A verified split produces a 190 MB core and 38
packs of 3.7–21.9 MB.

Tests at the last full run: **38 JVM unit tests**, **7 instrumented Android tests**,
Android lint **0 errors**, CI green on both jobs. The Swift XCTest suite (64 cases
including skips) runs in CI; it cannot run on a Command Line Tools-only Mac, so a
framework-free `tools/smoke.sh` covers search and pack routing locally. Onboarding
was added after the last test run; Android was exercised manually end to end,
macOS only compiled.

## Architecture

- **Shared idea, separate code.** No shared runtime. Both apps read the same SQLite
  schema: `verses`, FTS4 `search`, `interlinear`, `strongs`, `occurrences`,
  `cross_refs`, `commentaries`, `dictionary`, `topics`, `morph`, `books`,
  `translations`, `meta`.
- **Personal data.** macOS `user.db` (WAL) in Application Support; Android
  `user.json` with atomic rename. Notes, highlights, bookmarks, plans, history.
- **Packs.** One SQLite file per translation with the same `verses`/`search` schema
  plus `meta(schema=1, translation)`. Both apps attach/open only installed packs and
  route all translation-specific reads and searches. The hosted catalog verifies
  SHA-256; manual import validates structure only.
- **Updates.** Android through Play/GitHub; macOS has **no updater** and no release
  channel yet.

## Confirmed defects and risks

Severity: **S1** data loss/security/release blocker, **S2** incorrect behaviour,
**S3** robustness/polish.

### Fixed during this audit

1. **S1 — Transactions could interleave and fail silently (macOS).**
   `Database.transaction` issued `BEGIN IMMEDIATE` via a per-statement lock, ran the
   body with each statement taking the lock separately, ignored BEGIN/COMMIT results,
   and `rethrows` hid commit errors. Another thread could write inside the
   transaction, and a failed commit looked successful. The method is now `throws`,
   uses a recursive lock held across BEGIN…COMMIT, checks both, and rolls back on
   error. One call site (`cacheCloudChapter`) now handles failures. *Residual: no
   concurrency test exercises this; it is reasoned and compiled, not stress-tested.*
2. **S1 — Reads treated errors as empty results (macOS).**
   `Database.rows` returned `[]` on prepare failure and stopped silently on a step
   error; `bind` results were ignored. Reads now record `lastError`, report step
   errors, and check binds. Search still returns an empty list to the UI; the error
   is available on the connection but **not yet surfaced in the search screen**.
3. **S1 — User data writes were best-effort (macOS).**
   Notes, highlights, bookmarks, settings and plan days used `try?` and updated
   in-memory state regardless. Writes now go through `persist`, which reports
   failures; settings, notes, highlights, bookmarks and plan days update only after
   a successful write, and a banner shows the error. Some paths (history,
   search history) still update memory after a failed write — **partial fix**.
4. **S0 — Android pack import could never succeed for renamed files.** Fixed before
   this audit: validation required filename == code while files were staged under
   another name. Covered by a device test.
5. **S1 — Android first-run copy had no space check, progress or recovery.** Fixed:
   free-space check, temp file + rename, validation, one retry, progress UI.
6. **S0 — Notification test button did nothing before permission was granted.**
   Fixed with a pending action after the grant.
7. **S2 — Desktop “Browse packs” opened GitHub.** Fixed; both platforms browse
   in-app. Desktop Home now has a real Browse books picker.
8. **S3 — About showed 1.1.0.** Now reads the bundle version.
9. **S2 — Packs tab offered downloads for bundled translations.** Fixed with a
   Bundled state.
10. **S3 — Android adaptive icon missing.** Added; legacy mipmaps kept.

### Open defects

| # | Sev | Area | Finding | Impact |
|---|---|---|---|---|
| 1 | S1 | Android DB | ~~No database versioning or migration.~~ **Implemented and merged:** version in `meta.schema`, ordered transactional migrations, future-version rejection. See `ANDROID_DATABASE_MIGRATIONS.md`. | Users can no longer be stranded on an old schema; a newer schema fails loudly instead of being overwritten. |
| 2 | S1 | Android storage | `UserStore.save/load/import` still swallow exceptions (`catch (_: Exception)`) and expose no error. Atomic file write prevents truncation, but a failed write is invisible. | Notes/settings can fail silently; only restart reveals it. |
| 3 | S1 | macOS release | No Developer ID certificate, no notarization, arm64-only build. Gatekeeper rejects the DMG on other Macs; Intel Macs cannot run it. | Blocks public download. |
| 4 | S1 | Android release | No Play release. Play closed testing (12 testers / 14 days) has not started; listing/privacy/data-safety not submitted. | Blocks Play distribution. |
| 5 | S1 | Licensing | “Emmaus” trademark clearance not done. (The API.Bible licensing question is resolved: the integration was removed and only freely licensed texts ship.) | Could force a rename. |
| 6 | S2 | Search | FTS covers 8 of 41 translations; the rest use a literal scan (20–80 ms) and pointed scripts use a 300 ms cold folded scan. Errors are not surfaced in the search UI. | Works, but no ranking for most translations and failures look like “no results”. |
| 7 | S2 | Packs | Manual import checks structure, not SHA-256. A corrupted file with valid metadata is accepted. | Confusing failures later; catalog downloads do verify. |
| 8 | S2 | Pack lifecycle | Removing a pack closes its database while searches may be in flight; reload opens all pack files to inspect metadata. | Rare crash risk; startup cost grows with pack count. |
| 9 | S2 | Onboarding | macOS onboarding is built but not visually verified; Android was manually verified. No automated test. | First impression may break unnoticed. |
| 10 | S3 | Reliability | No crash reporting or diagnostics (by policy). A crash on a user’s device is invisible to the maintainer. | Slow debugging, no signal. |
| 11 | S3 | Accessibility | 25 `accessibilityLabel`s on macOS, 46 `contentDescription`s on Android. No VoiceOver/TalkBack session has been run; macOS uses fixed font sizes (no Dynamic Type). | Incomplete accessibility claim. |
| 12 | S3 | Tests | No UI/navigation tests on either platform; no device tests in CI. Reader, search, plans and onboarding are manually checked. | Regressions likely over time. |
| 13 | S2 | Updates | Android sideload updates (1.5.0) and macOS Sparkle 2 updates implemented. macOS feed is signed and live, but the app is ad-hoc signed: **notarization still blocks public Mac installs**. | Update plumbing done; Mac distribution still gated. |

## Feature verification

**Working and verified in source/runtime**

- Reader, chapter navigation, book overview, command palette (⌘K), history.
- 41 offline translations incl. Hebrew (WLC), Greek (GNT/TR/BYZ), Latin, Arabic,
  Chinese, and 30+ eBible texts.
- Interlinear, Strong's entries, morphology, concordance, cross-references,
  five commentary sets, dictionary, topics.
- Notes, highlights, bookmarks, Markdown/JSON export, reading plans, streaks,
  search with scopes and original-language folding, TTS.
- Core install: KJV, BSB, Hebrew WLC and Greek New Testament plus the full study
  library; the other 37 translations are one-click packs.
- Packs: split, catalog, hash-verified download, install/remove, routing; packs
  carry their own verse and search tables, so search works offline.
- Reminders: daily plan/verse notifications, on-device scheduling; Android verified,
  macOS scheduling built but notification delivery not observed.
- Onboarding: welcome, theme, text size, library, reminders, plan, done; replay from
  Settings. Android verified; macOS compiled.
- Android in-app updates: version check against GitHub, download, signature check.
  Dialog verified; full download/install not completed on the emulator.

**Partial or platform-specific**

- Search: FTS only for 8 translations; fallback works.
- Tablet: Android two-pane at ≥840dp; no macOS change needed.
- Accessibility: labels added; no full pass.
- macOS packs/reminders/onboarding are new in 1.4.0 and not publicly released.

**Documented but missing**

- iOS, sync, notarized macOS build, Play listing, automatic updates.
- On-demand packs are the default install; a full single-file library remains
  available for testing and offline bundles.

## Security and privacy review

- **Network:** HTTPS only; Android cleartext disabled; pack catalog pins the release
  URL and verifies SHA-256 before a pack is opened. No licensed-translation service
  is contacted.
- **No credentials:** the app stores no API key or account token.
- **Local data:** notes are plaintext SQLite/JSON in app-private storage. Root or
  physical extraction can read them. This is consistent with the privacy page but
  should be stated.
- **Input:** SQL is parameterized; pack files are data-only and schema-validated;
  no code loading, no WebView.
- **Backups:** Android backups disabled; macOS data is included in Time Machine —
  desirable, but worth documenting.
- **No telemetry or crash uploader**, by design.

## Licensing and legal

- Code PolyForm Noncommercial 1.0.0 (not open source); commercial use needs a paid licence; name/icon not licensed with code.
- Bundled texts are public domain or openly licensed (BSB CC0, eBible texts, WLC,
  STEPBible CC BY 4.0, Open Scriptures CC BY-SA, openbible.info CC BY, commentary
  sets public domain/CC BY-SA). `DATA-LICENSES.md` is detailed and the About card
  carries notices.
- **No licensed content service:** API.Bible was removed. Every text in the core
  and the packs is public domain or openly licensed; donations are not entangled
  with a non-commercial content licence.
- **Trademark:** “Emmaus” is used by ministries and a college. Search before store
  submission; a distinctive subtitle and icon help but are not clearance.
- Redistribution of the APK/DMG must include source access and the data notices;
  the repository provides both.

*This is an engineering review, not legal advice.*

## Test coverage

| Area | Coverage |
|---|---|
| Search query parsing/folding | 17 unit tests |
| Plans math | 8 unit tests |
| Export (JSON sanitising, Markdown) | 6 unit tests |
| Reminder scheduling helpers | 3 unit tests |
| Reference/API verse parsing | 4 unit tests |
| Library/pack routing | 7 instrumented Android tests + smoke harness |
| Navigation, reader, UI, onboarding | **none automated** |
| Performance | ad-hoc measurements only (FTS 6 ms, literal 20–80 ms, folded 300 ms cold) |

## Recommendations

P0: fix Android DB versioning, surface Android write errors, notarize macOS, start
Play testing, confirm licensing/trademark.
P1: accessibility pass, UI tests, search error surface, pack hash on manual import,
macOS update channel, onboarding verification.
P2: default to core+packs, iOS, encrypted opt-in sync, widgets/deep links.
P3: donations/sponsorships/institutional services — after release, never in-app ads.

See `docs/RELEASE_ROADMAP.md` for sequencing and `docs/RELEASE_CHECKLIST.md` for the
actual release gates.
