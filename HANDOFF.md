# Handoff — Emmaus (new agent session)

**Latest session handoff:** [docs/handoff/HANDOFF-2026-12-09.md](docs/handoff/HANDOFF-2026-12-09.md)

**Date:** 5 December 2026
**Licence:** PolyForm Noncommercial 1.0.0 from 1.0.0 onward (not open source;
commercial use needs a paid licence, `COMMERCIAL.md`). Versions up to 1.7.x were
GPL-3.0 — see `LICENSE-HISTORY.md`.
**Version:** 1.0.6 (build 7); the latest published release is v1.0.6. The
repository history was reset:
the old GPL history is archived, the new repository starts at a single 1.0.0
commit.
**Repository:** https://github.com/helioryn/emmaus (public; old GPL history is
frozen at `helioryn/emmaus-archive`)
**Working branch:** `main`. The old `feature/study-depth` work is included; the
local GPL branches remain only in the pre-reset bundle.
**Main:** `1.0.6` plus release/handoff commits; tags `v1.0.0`–`v1.0.6`. **Installed on
this Mac:** the old 1.7.6 app is in the Trash. `/Applications/Emmaus.app` and
`dist/Emmaus.app` are 1.0.6 (build 7), core library, ad-hoc signed.
**Downloads:** `v1.0.6` release has `Emmaus-1.0.6.dmg` (83 MB DMG / 240 MB app,
unsigned beta), `Emmaus-1.0.6.apk` (76 MB, signed), and Linux packages:
`emmaus_1.0.6_amd64.deb` (66 MB), `emmaus_1.0.6_x86_64.rpm` (66 MB),
`Emmaus-1.0.6-x86_64.AppImage` (73 MB), `emmaus_1.0.6_amd64.tar.gz` (75 MB).
Website: <https://helioryn.com/emmaus>.
**Releasing:** a release is not done until the website and the Sparkle feed carry
it. Runbook [`docs/WEBSITE-RELEASE.md`](docs/WEBSITE-RELEASE.md); checklist
[`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md) → Website. Notarization
is deferred by choice.

**Licensing and repo reset (4 Dec 2026):** the app is moving to PolyForm
Noncommercial 1.0.0 and a fresh 1.0.0 repository. Read
[`docs/handoff/HANDOFF-2026-12-04.md`](docs/handoff/HANDOFF-2026-12-04.md)
before changing the licence, version numbers, or repository visibility.

This replaces the older handoff. Everything it describes — the sermon desk,
study depth, Android parity slices (parsing, plans, trails, gloss reader, one
search box), note tags/backlinks, the removal of API.Bible, the core+packs
install, and the Support card — is in the public 1.0.0 history.

---

## 1. What this is

A free, offline study Bible for macOS (SwiftUI) and Android (Kotlin/Compose),
sharing one generated SQLite library. No account, ads, telemetry or paywall.
PolyForm Noncommercial 1.0.0 code (not open source); data keeps its own licences. Donations are optional and never unlock anything. Product direction is in
`docs/PRODUCT_STRATEGY.md`. Donations are now unblocked because API.Bible was
removed; the in-app Support card keeps its URL in one constant until a page exists.

Dataset: 41 translation records, 1.19M verses across the full library, 344,799
cross-references, 53,883 commentary entries, 24,204 Strong's entries, 406k
occurrence/morphology rows, interlinear Hebrew/Greek. **The shipping install
bundles four texts** (KJV, BSB, HEB, GRK) and the study library in a 227 MB DB;
the other 37 translations are one-click packs built from `Resources/bible-full.db`
and published as the `packs-v1` GitHub release.

---

## 2. What these branches add

### Sermons (`feature/sermons`, included in this branch)

A local sermon desk, reachable from **Library → Sermons** and Home.

- Five... **seven** templates: Expository, Textual, Topical, Narrative, Advent,
  Easter, Funeral. Each scaffolds its own outline and prompts (prompts are
  placeholders, never inserted text).
- Editor shaped around pastoral practice (research: Robinson's big idea;
  Chapell's Fallen Condition Focus and Christ connection; inductive
  observe/interpret/apply; Simeon Trust's them/then → us/now):
  - **Study:** context, observe, interpret.
  - **Shape:** big idea, fallen condition, Christ connection, outline points with
    heading/reference/notes/**transition**.
  - **Proclamation:** introduction, illustration, application, for-this-hearer,
    response, conclusion, prayer, study notes.
- Passage card: type `John 15:1-11`, load the text, then add cross-references or a
  commentary excerpt to the notes in one click.
- Word count and speaking time (130 wpm), preview sheet, Markdown export.
- Stored in a new `sermons` table in the **personal** `user.db` (not the library).
  Seven study columns are added to pre-existing tables on open (`ALTER TABLE`),
  with a migration test.
- Files: `Sources/Emmaus/Sermons.swift`, `SermonsView.swift`,
  `GrowingTextEditor.swift`, `DictionaryDetailView.swift`; storage in
  `UserStore.swift`; entry in `AppState`/`LibraryView`/`HomeView`.

### Study depth (macOS)

- **One-panel answer:** the Study tab now opens with the verse's words, the
  selected word's parsing, a commentary excerpt and two other translations,
  before cross-references and the trail (`StudyPanel.glanceSection`).
- **Language depth:** `Morphology.swift` decodes Greek codes from the library's
  `morph` expansions and Hebrew STEPBible codes (`Vqp3ms`, `Ncfsa`, prefixes) into
  plain English. The Word tab shows the selected word's parsing **in this verse**.
- **Parsing search:** Word Study → **Parsing…**; pick tense, voice, mood, whole
  Bible or current book; queries the `occurrences` table (`MorphSearchView.swift`,
  `BibleStore.morphologicalOccurrences`).
- **Cross-reference trails:** following a cross-ref records the path; numbered
  chips in the Study tab, **Save to note**, Clear (`AppState.trail`).
- **Gloss reader:** Settings → Reading → *Interlinear glosses in the reader*;
  shows glosses under every verse (`BibleStore.chapterGlosses`, `ReaderView`).
- **Notes:** tags (new `note_tags` table; editing in the Notes tab; Notebook tag
  bar) and **backlinks** — "Mentioned in your notes" finds notes that cite the
  current passage (`UserStore.notesMentioning`).
- **One search box:** verses (8 shown, Show all), your notes, commentary and
  dictionary in one result view (`BibleStore.searchCommentary`, `SearchView`).

### Android (parity slices, verified on the emulator)

- `data/Morphology.kt` — pure Kotlin Greek/Hebrew parsing, 16 JVM tests.
- Word tab shows the selected word's parsing in this verse.
- Notebook search filters notes by text/reference, highlights/bookmarks by
  reference.
- **Build a plan**: scope + days, persisted as `customPlan.*`, appears as
  "Your plan", custom progress; reminders resolve it.
- **Trails**: following a cross reference records the path; numbered chips in
  the Study tab, **Save to note**, Clear (`data/Trail.kt` + tests,
  `StudySheet.TrailSection`). Session-only, matching the Mac.
- **Gloss reader**: Settings → Reading → *Interlinear glosses* shows a
  word-by-word gloss under each verse (`BibleDb.chapterGlosses`,
  `ReaderScreen.VerseRow`).
- **One search box**: verses, your own notes, commentary and dictionary in one
  result view (`UserStore.notesMatching`, `BibleDb.searchCommentary`,
  `SearchScreen.InlineHit`). Tapping a note opens its Notes tab; a dictionary
  hit opens the full entry.
- **Parsing search**: Word study → **Parsing…** picks tense, voice, mood, whole
  Bible or the current book, and queries the `occurrences` table
  (`Morphology.GreekFilter`, `BibleDb.morphologicalOccurrences`,
  `MorphSearchScreen`). Results show the reference, plain-English parsing and
  the form; tapping one opens the verse.
- **Note tags and backlinks**: Notes tab has tag chips and an add field;
  the Notebook tag bar filters notes; "Mentioned in your notes" lists other
  notes that cite this passage (`UserStore.tags/addTag/removeTag`,
  `notesMentioning`, `data/NoteSearch.kt`). Tags are stored in `user.json`,
  included in export/import, and survive a deleted note body like the Mac's
  separate table.

**Android parity (1.0.2):** sermons (list, seven templates, Study/Shape/
Proclamation editor, passage card with cross-reference/commentary insertion,
outline points, word count/speaking time, preview, Markdown export), a
searchable dictionary, Nave's topics, and the macOS reading settings (serif,
verse numbers, line spacing). The Android Library now matches the Mac's:
Sermons, Word study, Dictionary, Topics, Reading plans, Translations.

**Remaining platform differences:** macOS has the command palette, focus mode,
reference jump and Sparkle updates; Android has in-app updates and the custom
plan builder. Those are interface choices, not missing study tools.

**Panel text size (1.0.3):** A−/A+ controls in the study sheet header, plus a
Study text size row in Settings, scale the panel text 85–150% on macOS and
Android. macOS also has ⌘−/⌘= shortcuts. The scale is persisted.

### Across both platforms

- **API.Bible removed.** No online translations, keys, 30-day cache or
  `rest.api.bible` requests. The three `source='api'` translation rows were
  deleted from the library and from the importer seeds. Docs, privacy policy and
  data-safety answers were updated.
- **Core + packs install.** `Resources/bible.db` is now the 227 MB core (KJV,
  BSB, HEB, GRK plus all study tables and metadata for all 41 translations);
  `Resources/bible-full.db` is the 454 MB full library kept for tests and pack
  builds. Both apps list all translations and mark the rest "not installed";
  Library → Translations & packs downloads the `packs-v1` release (SHA-256
  checked). Reader empty states point there.
- **Size.** macOS `dist/Emmaus.app`: 453 MB → **240 MB**. Android release APK:
  **76 MB** (debug 94 MB after a clean build), down from a 177 MB debug APK.
  The old 177 MB debug APK was mostly orphaned zip entries: clean before
  measuring.
- **Support card.** Settings → Support Emmaus explains the free/no-tracking
  promise and links to the project; a Donate button appears only when
  `Support.DONATION_URL` (Android `data/Support.kt`, macOS `Support.swift`) is
  set. No popups, nags or gates.
- **Licence reset.** 1.0.0 is PolyForm Noncommercial 1.0.0, with `NOTICE`,
  `COMMERCIAL.md`, `CLA.md` and `LICENSE-HISTORY.md`. The old GPL history is
  archived at `helioryn/emmaus-archive` (public, frozen) and in
  `../emmaus-pre-1.0.bundle` (verified, 29 refs). The new
  `helioryn/emmaus` is **private** and holds a single 1.0.0 commit; make it
  public only after the licence files are reviewed.
- **Release and packs.** `v1.0.0` is published with `Emmaus-1.0.0.dmg`,
  `Emmaus-1.0.0.apk` and `SHA256SUMS.txt`; the `packs-v1` release (40 assets,
  460 MB) was re-uploaded to the same repo. Both releases are public, and
  `https://helioryn.com/emmaus` links to them.
- **Update feed.** Android checks `releases/latest` and now sees `v1.0.0`.
  macOS points at `https://helioryn.com/appcast.xml`; the site serves an empty
  feed, so Sparkle reports "up to date". Add the DMG item with `sign_update`
  once the keychain prompt can be approved.
- **Faster reads.** Read-only connections now set `cache_size` and `mmap_size`
  (and `query_only` on macOS) for the library and packs.
- **Security hardening (1.0.1).** Sparkle now requires a signed feed
  (`SURequireSignedFeed`). Pack manifests are validated (code, file name,
  64-hex SHA-256) and a missing checksum fails closed on Android and macOS.
  Read-only SQLite, no credentials, parameterized queries, HTTPS-only
  networking, APK signature/version checks, and the website's enforced CSP,
  pinned Actions, and `npm audit` gate are documented in `SECURITY.md`.

---

## 3. Verified vs not

Run on this machine after the last change:

- **110 Swift tests** (Xcode 27.2), 0 failures (the 4 API parsing tests were
  removed with the client).
- **114 Android JVM tests** (includes 16 morphology, 6 parsing filter, 11 plan,
  6 trail, 5 note search, 13 tags/backlinks, 7 sermons, 2 updater), 0 failures;
  a clean `:app:assembleRelease` succeeds, and `:app:lintDebug` is clean.
- **13 Android instrumented tests** on the API 36 emulator, 0 failures.
- Snapshots checked: sermon editor (Study/Shape/Proclamation groups, growing
  fields), the composed Study panel with word chips/commentary/translations,
  the unified search result sections.
- Android on the emulator (screenshots checked): created a plan through
  **Build a plan** — "Your plan" appears first, active, Day 1 Genes 1–14; the
  Notebook search field is present; trails start from a verse, append when a
  cross reference is followed, navigate from the chips, save into the note
  (`Trail` + bullets) and clear; **Interlinear glosses** puts the John 1
  word-by-word gloss under each verse; one search for "Trail" returns
  Verses / Your notes / Commentary / Dictionary sections, and "beginning"
  fills all four; parsing search with Aorist + Passive + Participle + "Only
  John" returns the 3 occurrences in John and opens John 5:13 on the verse.
- **Verified on the Android emulator** after a clean install of the 1.0.1
  release APK: the translation menu lists 41 with the four bundled texts
  unmarked and the rest "not installed"; switching to WEB shows the download
  explanation; Library → Translations & packs loads the hosted catalog;
  downloading WEB (16.8 MB, SHA-256 checked) marks it installed; John 1 then
  reads from the pack; a search for "beginning" returns 88 WEB verses with
  highlights.
- **Verified on the emulator (9 Dec)**: added a `grace` tag in the Notes tab,
  saw it as a chip, filtered the Notebook by it (1 match), wrote a note on
  John 1:1 that cites Genesis 1:1, and opened Genesis 1:1 to see it under
  "Mentioned in your notes"; tapping the backlink opened John 1:1 with the
  verse selected.
- **Verified on the emulator (9 Dec, 1.0.2)**: created an Expository sermon,
  typed the title, loaded John 15:1-11, inserted cross-references and Geneva
  commentary into Study notes, previewed the outline, exported a Markdown file
  (1.6 KB) to Downloads, and confirmed it survived a process restart. The
  Dictionary and Topics screens load and open their detail views.
- **Not verified:** the core+packs flow on macOS (same code path, but not
  clicked through); Android parsing in the Word tab on a tagged translation;
  the new Android reading settings by hand (compiled and unit-tested);
  macOS tags/backlinks/gloss-reader and the parsing-search sheet by hand;
  share menus/PDF typography as before.

---

## 4. Build, test, install

```bash
# macOS app (core library; EMMAUS_DB_SOURCE=Resources/bible-full.db for the full one)
bash build_app.sh
bash tools/test_swift.sh        # needs full Xcode; prefers bible-full.db
bash tools/smoke.sh             # framework-free, includes search + personal data

# macOS DMG (ad-hoc; not notarized)
EMMAUS_VERSION=1.0.6 EMMAUS_BUILD=7 bash tools/release_macos.sh

# After the DMG is on the GitHub release: sign and publish the update feed
bash tools/publish_appcast.sh 1.0.6

# Android (clean before measuring: incremental packaging leaves orphaned entries)
cd android
./gradlew clean :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest   # needs a running emulator
./gradlew :app:lintDebug
./gradlew :app:assembleRelease             # 76 MB with the core library
```

Databases: `Resources/bible.db` is the 227 MB core that ships; the untracked
`Resources/bible-full.db` is the 454 MB full library used by tests and
`tools/build_packs.py` (which writes `dist/packs/` for the `packs-v1` release).
`./sync_assets.sh` copies the core into the Android assets.

`dist/Emmaus.app` and the published DMG are 1.0.6 (build 7) from the core build.
The scripts default to 1.0.6 / build 7 now; override with
`EMMAUS_VERSION`/`EMMAUS_BUILD` only for a deliberate bump.

Snapshot hooks (dev only): `SELAH_SNAPSHOT_SECTION`, `_BOOK`, `_CHAPTER`,
`_VERSE`, `_TRANSLATION`, `_QUERY`, `_THEME`, `_CARD`, `_CARD_BG`, `_JUMP`,
`_PARALLEL`, `_ONBOARDING`, `_ONBOARDING_STEP`, `_DELAY`, `_PATH`.

---

## 5. Gotchas learned the hard way

- **Never edit `user.db` with the `sqlite3` CLI while the app is running** — the
  app's connection can overwrite your rows. Quit, `PRAGMA wal_checkpoint(TRUNCATE)`,
  write, checkpoint again. Or write through `UserStore` in a small harness.
- **`Release`/version:** `AGENTS.md` requires a patch bump per build and never
  reusing a `versionCode`. Branches have not bumped the defaults; do it on merge.
- **Sermon migration:** `ensureSermonColumns()` runs after `CREATE TABLE`; it adds
  the seven study columns to an existing table. There is a test for it.
- **Sparkle** is not a SwiftPM dependency (`tools/ensure_sparkle.sh`); the test
  runner needs Sparkle on the rpath; `UNUserNotificationCenter` must not be
  created outside an `.app` bundle (already guarded).
- **macOS DMGs are ad-hoc**: Gatekeeper blocks them elsewhere; not a public
  channel until notarization.
- **Android test runs uninstall the app** afterwards on the emulator; reinstall
  for manual checks.
- **Lexicon ranking** is relevance-based now (gloss/usage before definitions,
  inflections stemmed, lower Strong's number breaks ties). Don't reintroduce
  `ORDER BY id`.
- **APK inflation:** incremental `assembleDebug` after swapping `assets/bible.db`
  left ~1,320 orphaned zip entries and a 177 MB APK for a 94 MB build. Always
  `clean` before comparing sizes or shipping.
- **Tests need the full library:** `swift test` and `openLibraryDatabase()`
  prefer `Resources/bible-full.db` when present; the app bundle always uses its
  own bundled core.
- **Packs carry their own FTS:** each pack has `verses` and `search` tables for
  its translation, so `storeFor()` search works after install. The core lists
  metadata for all 41 translations; pack DBs have only `meta` + text tables.
- **Sparkle:** manual Check for Updates works again. `SURequireSignedFeed` requires
  `SUVerifyUpdateBeforeExtraction`; without the companion key (1.0.1–1.0.3) the
  updater failed to start. The hosted `public/appcast.xml` in `helioryn-web` is
  now signed and carries the 1.0.6 item, so an up-to-date app shows the "You're
  up to date!" alert. Never hand-edit that file: after the DMG is on a GitHub
  release, run `bash tools/publish_appcast.sh X.Y.Z`. It regenerates the signed
  feed with the Keychain key and pushes it to `helioryn-web`. Automatic checks
  are still off (`SUEnableAutomaticChecks` false).
- **Linux preview:** `desktop/` is a Compose Multiplatform JVM app sharing the
  Android models, morphology, plans and search parser. It reads the same
  `bible.db`, and covers reader, study panel, search, dictionary and topics.
  `desktop/README.md` has run/package instructions; CI builds a `.deb`.
- **Donation URL:** `Support.DONATION_URL` / `Support.donationURL` is deliberately
  empty. Set it once a GitHub Sponsors/Liberapay/Ko-fi page exists; the card
  otherwise points at the repo and says the page is not open yet.

---

## 6. Next work, in order

1. **Verify core+packs end to end** on both platforms: fresh install shows four
   bundled texts, Library → Translations & packs downloads a pack (e.g. WEB),
   it appears in the menu, a chapter reads, search works, remove works. This is
   the main unverified part of the size change.
2. **Set up the donation page** (GitHub Sponsors/Liberapay/Ko-fi), put the URL in
   `android/.../data/Support.kt` and `Sources/Emmaus/Support.swift`, and update
   `HANDOFF.md`/store listings. The Support card is already in Settings.
3. **Android sermons** (the last large parity gap): model, templates, editor,
   JSON storage, Markdown export. Everything else is ported.
4. **Passage-range notes** (macOS then Android): notes attached to a range, not a
   single verse; a `range_notes` table and a Notebook entry.
5. **Merge and release.** `feature/sermons` is an ancestor of
   `feature/study-depth`; merging `feature/study-depth` brings both. Review the
   branch build on the Mac first, bump versions (Android `versionCode`/name,
   `build_app.sh`, `release_macos.sh`), then merge to `main` and let CI run.
6. **Release blockers:** macOS notarization (P0.3), Play closed testing, Android
   storage write-first ordering, onboarding click-through, diagnostics export.
   (The API.Bible donation question is resolved by removing the integration.)

---

## 7. Secrets (do not commit)

- `.env` at repo root still holds the old API.Bible key; it is now unused and
  gitignored. The app stores no credentials and makes no API.Bible requests, so
  it can be deleted from the machine when convenient.
- `android/emmaus-testing.jks` (sideload APK) and `android/emmaus-upload.jks` +
  `keystore.properties` (Play AAB). Back these up.
- Sparkle private key: login keychain, account `ed25519`; public key in
  `Info.plist`. Back it up offline — losing it breaks macOS updates.
- Not configured: Apple Developer Program, Google Play Console.

---

## 8. Working conventions

- Do not rewrite pushed commits or force-push `main`; use branches.
- Keep the promise: no ads, telemetry, accounts, or paid gates; no generated
  scripture/commentary presented as source. Donations are optional and never
  unlock anything. Automation = assembling the shipped library and the pastor's
  own words.
- Report observed results, not assumptions; distinguish compiled from verified.
- Keep data attributions and the versioning rule intact.
