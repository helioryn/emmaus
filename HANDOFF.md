# Handoff — Emmaus (new agent session)

**Latest session handoff:** [docs/handoff/HANDOFF-2026-12-15.md](docs/handoff/HANDOFF-2026-12-15.md)

**Date:** 15 December 2026
**Licence:** PolyForm Noncommercial 1.0.0 from 1.0.0 onward (not open source;
commercial use needs a paid licence, `COMMERCIAL.md`). Versions up to 1.7.x were
GPL-3.0 — see `LICENSE-HISTORY.md`.
**Version:** 1.0.6 (build 7); the latest published release is v1.0.6. The
repository history was reset at 1.0.0: the old GPL history is archived and the
new repository starts at a single 1.0.0 commit.
**Repository:** https://github.com/helioryn/emmaus (public; old GPL history is
frozen at `helioryn/emmaus-archive`)
**Working branch:** `main` (clean). Feature branches are cleaned up; the old
history is preserved in `../emmaus-pre-1.0.bundle` and
`../emmaus-pre-cleanup.bundle`.
**Main:** `1.0.6` plus release/handoff commits; tags `v1.0.0`–`v1.0.6` and
`packs-v1`.
**Installed on this Mac:** `/Applications/Emmaus.app` and `dist/Emmaus.app` are
1.0.6 (build 7), core library, ad-hoc signed. The old 1.7.6 app and older 1.0.x
builds are in the Trash.
**Downloads:** `v1.0.6` has `Emmaus-1.0.6.dmg` (83 MB DMG / 240 MB app, unsigned
beta), `Emmaus-1.0.6.apk` (76 MB, signed), and Linux packages:
`emmaus_1.0.6_amd64.deb` (66 MB), `emmaus_1.0.6_x86_64.rpm` (66 MB),
`Emmaus-1.0.6-x86_64.AppImage` (73 MB), `emmaus_1.0.6_amd64.tar.gz` (75 MB),
`bible.db` (227 MB), `SHA256SUMS-1.0.6.txt`. Website:
<https://helioryn.com/emmaus> is on 1.0.6.
**Releasing:** a release is not done until the website and the Sparkle feed carry
it. Runbook [`docs/WEBSITE-RELEASE.md`](docs/WEBSITE-RELEASE.md); checklist
[`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md). Notarization is
deferred by choice.

**Licensing and repo reset (4 Dec 2026):** read
[`docs/handoff/HANDOFF-2026-12-04.md`](docs/handoff/HANDOFF-2026-12-04.md)
before changing the licence, version numbers, or repository visibility.

---

## 1. What this is

A free, offline study Bible for macOS (SwiftUI), Android (Kotlin/Compose), and a
Linux preview (Compose Multiplatform), sharing one generated SQLite library. No
account, ads, telemetry or paywall. PolyForm Noncommercial 1.0.0 code (not open
source); data keeps its own licences. Donations are optional and never unlock
anything. Product direction is in `docs/PRODUCT_STRATEGY.md`; the in-app Support
card keeps its URL in one constant until a donation page exists.

Dataset: 41 translation records, 1.19M verses across the full library, 344,799
cross-references, 53,883 commentary entries, 24,204 Strong's entries, 406k
occurrence/morphology rows, interlinear Hebrew/Greek. **The shipping install
bundles four texts** (KJV, BSB, HEB, GRK) and the study library in a 227 MB DB;
the other 37 translations are one-click packs built from `Resources/bible-full.db`
and published as the `packs-v1` GitHub release.

---

## 2. Current release line (1.0.4–1.0.6)

### 1.0.4 — reader history and reading activity

- **Back/Forward passage history.** macOS exposes the existing `AppState.history`
  stack in the reader header (and ⌘[ / ⌘]); Android gets `PassageHistory`
  (`android/.../data/PassageHistory.kt`) with the same controls. Search hits,
  notes, cross-references, plan days and Trail taps all push history; going back
  then opening something new drops forward entries. History is capped at 100.
- **Jump Back In** (macOS Home): recent chapters as one-tap chips.
- **Reading Rhythm card** (both platforms): days read this year with a progress
  bar, a 14-day strip, streak, days read, chapters and app opens. Everything is
  computed locally from `activity_days` / `history` in `user.db` / `user.json`;
  no telemetry. macOS also counts app opens (once per launch).

### 1.0.5 — single-image verse sharing

- `VerseCardShare.share` was passing `[image, url]` to `NSSharingServicePicker`,
  so destinations such as Messages attached the same card twice. It now passes
  only the PNG URL, named for the reference (e.g. `Emmaus John 3-16.png`).
- The card remains one verse with one gradient background.

### 1.0.6 — Linux packages

- `desktop/package_linux.sh` builds and names four packages:
  - `emmaus_X.Y.Z_amd64.deb` — Debian/Ubuntu/Mint/Pop
  - `emmaus_X.Y.Z_x86_64.rpm` — Fedora/RHEL/openSUSE
  - `Emmaus-X.Y.Z-x86_64.AppImage` — portable
  - `emmaus_X.Y.Z_amd64.tar.gz` — unpacked app image for any other distro
- **Compose's `TargetFormat.AppImage` is not an AppImage file**; it is
  jpackage's app-image directory. `desktop/build.gradle.kts` uses only
  `Dmg`/`Deb`/`Rpm`; the script builds the real AppImage from the
  `createDistributable` directory with pinned `appimagetool` 1.9.1
  (SHA-256 `ed4ce84f…`).
- CI's `Linux desktop build` job installs `rpm`, `squashfs-tools` and FUSE, runs
  `package_linux.sh`, and uploads all four. The release workflow does the same
  and attaches them.
- The packages do not contain `bible.db`; the Linux library is the separate
  `bible.db` release asset (place at `/usr/share/emmaus/bible.db` or pass
  `--db=`).

### Release automation and the website

- **Tag-driven release.** `.github/workflows/release.yml` on a `vX.Y.Z` tag:
  preflight checks that `android/app/build.gradle.kts` (`versionName`,
  `versionCode`), `build_app.sh` (`APP_VERSION`, `APP_BUILD`),
  `tools/release_macos.sh` (`VERSION`) and `desktop/build.gradle.kts`
  (`version`) all match, and `versionCode` moved forward. It fetches `bible.db`
  from the previous release (`db_tag` overrides) and builds the DMG, signed APK,
  and four Linux packages, publishes the release, then calls
  `.github/workflows/notify-website.yml`.
- **Website.** The site lives at `../Project-Harpoon-Website`
  (`helioryn/helioryn-web`), separate from this repo; never keep a clone inside
  this repo. Its `emmaus-release-dispatch.yml` (repository_dispatch
  `emmaus-release`, plus a daily fallback and manual dispatch) runs
  `npm run update:emmaus -- vX.Y.Z`, checks the release, and opens a
  `release/emmaus-X.Y.Z` PR. Merge it promptly — the site deploy gate
  (`check:emmaus`) compares the site with the latest release and blocks
  unrelated deploys until the version bump lands.
- **What the site owns:** `lib/emmaus.ts` (version and all download entries:
  macOS, Android, translation packs, four Linux formats, Linux library),
  `scripts/update-emmaus-release.mjs` (rewrites every label), `scripts/check-emmaus-release.mjs`
  (verifies versions, assets, sizes, appcast and app project versions),
  `app/emmaus/page.tsx` (renders the four Linux formats; it indexes
  `downloads[0..2]` for mac/Android/packs, `downloads[3..6]` for Linux and
  `downloads[7]` for the library — keep that layout when adding entries),
  `content/changelog/emmaus-X.Y.Z.mdx`, `lib/releases.json` (production ledger),
  `public/appcast.xml`.
- **Manual site steps per release:** merge the PR; create the changelog entry
  with `npm run release -- note emmaus X.Y.Z …`, add its body, mark production
  with `npm run release -- mark emmaus X.Y.Z …`; run `npm run check:emmaus` and
  `npm run check:releases`. The Sparkle feed is published **after** the site PR
  merges with `bash tools/publish_appcast.sh X.Y.Z` (uses the keychain `ed25519`
  key and the local `gh` login with write access to `helioryn-web`).
- **Secrets:** `EMMAUS_TESTING_KEYSTORE_BASE64`, `EMMAUS_KEYSTORE_PASSWORD`,
  `EMMAUS_KEY_ALIAS`, `EMMAUS_KEY_PASSWORD` and `WEBSITE_DISPATCH_TOKEN` are set
  in this repo. `WEBSITE_DISPATCH_TOKEN` is currently the local `gh` OAuth token;
  replace it with a fine-grained `helioryn-web` PAT if it expires.
- **1.0.6 release note:** GitHub's `macos-latest` runner queue cancelled the DMG
  job four times (no runner assigned; `macos-14` is not supported by this
  repository's runner configuration). The release was completed manually from a
  local DMG plus the CI APK/Linux artifacts, then the site notify was dispatched
  by hand. The fallback is documented in `docs/WEBSITE-RELEASE.md` under
  troubleshooting.

---

## 3. Feature history (1.0.0–1.0.3)

### Sermons (macOS; Android parity in 1.0.2)

A local sermon desk, reachable from **Library → Sermons** and Home. Seven
templates: Expository, Textual, Topical, Narrative, Advent, Easter, Funeral.
Each scaffolds its own outline and prompts (placeholders, never inserted text).
Editor shaped around pastoral practice: **Study** (context, observe, interpret),
**Shape** (big idea, fallen condition, Christ connection, outline points with
heading/reference/notes/transition), **Proclamation** (introduction, illustration,
application, for-this-hearer, response, conclusion, prayer, study notes).
Passage card: type `John 15:1-11`, load the text, add cross-references or a
commentary excerpt in one click. Word count and speaking time (130 wpm), preview,
Markdown export. Stored in a `sermons` table in the personal `user.db`; seven
study columns are added to pre-existing tables on open (`ALTER TABLE`) with a
migration test. Files: `Sources/Emmaus/Sermons.swift`, `SermonsView.swift`,
`GrowingTextEditor.swift`, `DictionaryDetailView.swift`; Android in
`data/Sermons.kt`, `ui/SermonsScreen.kt`.

### Study depth (macOS)

- **One-panel answer** in the Study tab: the verse's words, selected word's
  parsing, a commentary excerpt and two other translations before
  cross-references and the trail (`StudyPanel.glanceSection`).
- **Language depth:** `Morphology.swift` decodes Greek codes from the library's
  `morph` expansions and Hebrew STEPBible codes into plain English; the Word tab
  shows the selected word's parsing in this verse.
- **Parsing search:** Word Study → **Parsing…**; tense/voice/mood and scope
  query `occurrences` (`MorphSearchView.swift`,
  `BibleStore.morphologicalOccurrences`).
- **Cross-reference trails:** following a cross-ref records the path; numbered
  chips in Study, **Save to note**, Clear (`AppState.trail`).
- **Gloss reader:** Settings → Reading → *Interlinear glosses in the reader*
  (`BibleStore.chapterGlosses`, `ReaderView`).
- **Notes:** tags (`note_tags` table) and **backlinks** — "Mentioned in your
  notes" (`UserStore.notesMentioning`).
- **One search box:** verses (8 shown, Show all), your notes, commentary and
  dictionary in one result view (`BibleStore.searchCommentary`, `SearchView`).

### Android parity slices (1.0.0–1.0.3, verified on the emulator)

- `data/Morphology.kt` — pure Kotlin Greek/Hebrew parsing, 16 JVM tests; Word tab
  shows parsing in this verse.
- Notebook search filters notes by text/reference, highlights/bookmarks by
  reference.
- **Build a plan**: scope + days, persisted as `customPlan.*`, appears as
  "Your plan", custom progress; reminders resolve it.
- **Trails**: `data/Trail.kt` + tests, `StudySheet.TrailSection`; session-only.
- **Gloss reader**: Settings → Reading → *Interlinear glosses*
  (`BibleDb.chapterGlosses`, `ReaderScreen.VerseRow`).
- **One search box**: verses, notes, commentary, dictionary
  (`UserStore.notesMatching`, `BibleDb.searchCommentary`, `SearchScreen.InlineHit`).
- **Parsing search**: Word study → **Parsing…**; `Morphology.GreekFilter`,
  `BibleDb.morphologicalOccurrences`, `MorphSearchScreen`.
- **Note tags and backlinks**: tag chips, Notebook filter, "Mentioned in your
  notes" (`UserStore.tags/addTag/removeTag`, `notesMentioning`,
  `data/NoteSearch.kt`); stored in `user.json`, in export/import, and survive a
  deleted note body.
- **1.0.2:** Android sermons, searchable dictionary, Nave's topics, and macOS
  reading settings (serif, verse numbers, line spacing). The Android Library now
  matches the Mac: Sermons, Word study, Dictionary, Topics, Reading plans,
  Translations.
- **Remaining platform differences:** macOS has the command palette, focus mode,
  reference jump and Sparkle updates; Android has in-app updates and the custom
  plan builder. Those are interface choices, not missing study tools.
- **Panel text size (1.0.3):** A−/A+ in the study sheet header, Study text size
  in Settings, scale 85–150% on macOS and Android; macOS also ⌘−/⌘=; persisted.

### Across both platforms

- **API.Bible removed.** No online translations, keys, 30-day cache or
  `rest.api.bible` requests. The three `source='api'` translation rows were
  deleted from the library and importer seeds. Docs, privacy policy and
  data-safety answers were updated.
- **Core + packs install.** `Resources/bible.db` is the 227 MB core (KJV, BSB,
  HEB, GRK plus all study tables and metadata for all 41 translations);
  `Resources/bible-full.db` is the 454 MB full library kept for tests and pack
  builds. Both apps list all translations and mark the rest "not installed";
  Library → Translations & packs downloads the `packs-v1` release (SHA-256
  checked). Reader empty states point there.
- **Size.** macOS `dist/Emmaus.app`: 453 MB → 240 MB. Android release APK: 76 MB
  (debug 94 MB after a clean build), down from a 177 MB debug APK. The old
  177 MB debug APK was mostly orphaned zip entries: clean before measuring.
- **Support card.** Settings → Support Emmaus explains the free/no-tracking
  promise and links to the project; a Donate button appears only when
  `Support.DONATION_URL` (Android `data/Support.kt`, macOS `Support.swift`) is
  set. No popups, nags or gates.
- **Security hardening (1.0.1).** Sparkle requires a signed feed
  (`SURequireSignedFeed` + the companion `SUVerifyUpdateBeforeExtraction`, added
  in 1.0.4) and a signed appcast. Pack manifests are validated (code, file name,
  64-hex SHA-256) and a missing checksum fails closed. Read-only SQLite, no
  credentials, parameterized queries, HTTPS-only networking, APK
  signature/version checks, and the website's enforced CSP, pinned Actions and
  `npm audit` gate are documented in `SECURITY.md`.
- **Faster reads.** Read-only connections set `cache_size` and `mmap_size` (and
  `query_only` on macOS) for the library and packs.
- **Licence reset.** 1.0.0 is PolyForm Noncommercial 1.0.0 with `NOTICE`,
  `COMMERCIAL.md`, `CLA.md` and `LICENSE-HISTORY.md`. The old GPL history is
  archived at `helioryn/emmaus-archive` and in `../emmaus-pre-1.0.bundle`
  (verified, 29 refs); `helioryn/emmaus` is public.

---

## 4. Verified vs not

Last checked 14–15 December 2026:

- **Swift: 114 tests, 0 failures** (Xcode 27.2; `tools/test_swift.sh`). macOS
  `build_app.sh --no-db` succeeds locally.
- **Android: 121 JVM tests**, 0 failures; CI Android build, unit tests and
  release APK pass on v1.0.6. 13 instrumented tests passed on the API 36
  emulator (last run 9 Dec, before the 1.0.3 panel-scale change).
- **Linux:** CI built and type/checksum-verified all four 1.0.6 packages from the
  tag: `.deb` 66 MB, `.rpm` 66 MB, AppImage 73 MB, tarball 75 MB. They were not
  launched on a real Fedora/openSUSE/Arch desktop.
- **Website:** `npm run check:emmaus` and `npm run check:releases` pass on 1.0.6;
  `/emmaus` shows all four Linux downloads; all eight download URLs return 200;
  production ledger is 1.0.6; appcast is 1.0.6.
- **Sparkle:** the live signed appcast carries 1.0.6 (build 7); manual Check for
  Updates works. 1.0.6's macOS DMG job was cancelled in the GitHub runner queue,
  so the release was published manually from the local DMG plus CI APK/Linux
  artifacts (see `docs/WEBSITE-RELEASE.md`).
- **1.0.5 share fix** was confirmed working by the owner ("things look fine"),
  but the share sheet itself is not automated in tests.
- **Earlier emulator checks (9 Dec, 1.0.1/1.0.2):** translation packs, tags and
  backlinks, sermon create/edit/preview/export/restart, dictionary/topics, panel
  zoom. Details in `docs/handoff/HANDOFF-2026-12-09.md`.

**Not verified:** core+packs end to end on macOS and Android; RPM/AppImage
runtime on real distros; Android parsing in the Word tab on a tagged translation;
Android reading settings by hand; macOS tags/backlinks/gloss-reader and the
parsing sheet by hand; macOS notarization (deferred); Play closed testing (not
started); share-sheet destinations by automation.

---

## 5. Build, test, install

```bash
# macOS app (core library; EMMAUS_DB_SOURCE=Resources/bible-full.db for the full one)
bash build_app.sh
bash tools/test_swift.sh        # needs full Xcode; prefers bible-full.db
bash tools/smoke.sh             # framework-free, includes search + personal data

# macOS DMG (ad-hoc; not notarized)
EMMAUS_VERSION=1.0.6 EMMAUS_BUILD=7 bash tools/release_macos.sh

# Android (clean before measuring: incremental packaging leaves orphaned entries)
cd android
./gradlew clean :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest   # needs a running emulator
./gradlew :app:lintDebug
./gradlew :app:assembleRelease             # 76 MB with the core library
./gradlew :app:bundleRelease -PplayUpload  # Play AAB with the upload key

# Linux (on Linux; needs JDK 21, rpm/rpmbuild, dpkg, FUSE, squashfs-tools)
cd desktop
bash package_linux.sh 1.0.6     # writes deb/rpm/AppImage/tar.gz to ../dist
./gradlew run                   # from the repo; uses ../Resources/bible.db

# Release: tag → workflow builds/publishes → site PR → changelog/mark → appcast
git tag v1.0.6 && git push origin v1.0.6
gh workflow run release.yml -f tag=v1.0.6 -f dry_run=false
bash tools/publish_appcast.sh 1.0.6   # AFTER the site PR merges

# Website (separate repo)
cd ../Project-Harpoon-Website
npm run check:emmaus
npm run check:releases
npm run update:emmaus -- v1.0.6
npm run release -- note emmaus 1.0.7 --summary "…" --change "…"
npm run release -- mark emmaus 1.0.7 --note "…"
```

Databases: `Resources/bible.db` is the 227 MB core that ships; the untracked
`Resources/bible-full.db` is the 454 MB full library used by tests and
`tools/build_packs.py` (writes `dist/packs/` for `packs-v1`). `./sync_assets.sh`
copies the core into Android's assets.

`dist/Emmaus.app` and the installed `/Applications/Emmaus.app` are 1.0.6 (build
7) from the core build. The scripts default to 1.0.6 / build 7; override with
`EMMAUS_VERSION`/`EMMAUS_BUILD` only for a deliberate bump. `dist/` keeps the
1.0.4–1.0.6 artifacts; older ones were moved to the Trash.

Snapshot hooks (dev only): `SELAH_SNAPSHOT_SECTION`, `_BOOK`, `_CHAPTER`,
`_VERSE`, `_TRANSLATION`, `_QUERY`, `_THEME`, `_CARD`, `_CARD_BG`, `_JUMP`,
`_PARALLEL`, `_ONBOARDING`, `_ONBOARDING_STEP`, `_DELAY`, `_PATH`.

---

## 6. Gotchas learned the hard way

- **Never edit `user.db` with the `sqlite3` CLI while the app is running** — the
  app's connection can overwrite your rows. Quit, `PRAGMA wal_checkpoint(TRUNCATE)`,
  write, checkpoint again. Or write through `UserStore` in a small harness.
- **Versioning:** bump all four together or release preflight refuses:
  `android/app/build.gradle.kts` (`versionCode` +1 never reused, `versionName`),
  `build_app.sh` (`APP_VERSION`, `APP_BUILD`), `tools/release_macos.sh`
  (`EMMAUS_VERSION` default), `desktop/build.gradle.kts` (`version` and
  `packageVersion`). Never rebuild/re-upload a version number.
- **Release workflow:** `gh release create` in the publish job needs
  `--repo "$GITHUB_REPOSITORY"` (the job has no checkout; fixed in 547d8c0).
  `macos-latest` jobs can sit in the queue and be cancelled after 15 minutes
  with no runner; `macos-14` is not supported here. Fall back to a local DMG +
  CI APK/Linux artifacts, publish manually, and dispatch `emmaus-release`.
  The site deploy gate blocks unrelated site pushes until the version-bump PR
  merges; merge it promptly.
- **Sparkle:** not a SwiftPM dependency (`tools/ensure_sparkle.sh`). The test
  runner needs Sparkle on the rpath; `UNUserNotificationCenter` must not be
  created outside an `.app` bundle. `SURequireSignedFeed` requires
  `SUVerifyUpdateBeforeExtraction`; without the companion key (1.0.1–1.0.3) the
  updater failed to start. The hosted `public/appcast.xml` is signed and carries
  1.0.6; **never hand-edit it** — run `tools/publish_appcast.sh X.Y.Z` after the
  site PR merges. Automatic checks remain off (`SUEnableAutomaticChecks` false);
  manual Check for Updates works and shows the standard "You're up to date!"
  alert when current. Sparkle's appcast signature is verified by the key in the
  login keychain (`ed25519`).
- **Linux packaging:** Compose's `TargetFormat.AppImage` is only jpackage's
  app-image directory; build the real AppImage with the pinned `appimagetool`
  in `package_linux.sh`. `rpm`, `squashfs-tools` and FUSE are needed in CI.
  RPM/AppImage have been built/validated but not run on a real Fedora/Arch
  desktop; `.deb` and tarball were exercised earlier. AppImage needs FUSE or
  `--appimage-extract-and-run`.
- **Website contract:** asset names are a contract — `Emmaus-X.Y.Z.dmg`,
  `Emmaus-X.Y.Z.apk`, `emmaus_X.Y.Z_amd64.deb`, `emmaus_X.Y.Z_x86_64.rpm`,
  `Emmaus-X.Y.Z-x86_64.AppImage`, `emmaus_X.Y.Z_amd64.tar.gz`, `bible.db`,
  `SHA256SUMS-X.Y.Z.txt`. `lib/emmaus.ts` has mac/Android at indices 0–1, packs
  at 2, the four Linux formats at 3–6 and the library at 7; `app/emmaus/page.tsx`
  assumes that layout. The site updater rewrites every download by label.
- **Play checklist is stale:** `docs/play/release-checklist.md` still says
  versionCode 3 / 1.1.0; current is 7 / 1.0.6. Play Console is not configured;
  personal accounts need 12 testers for 14 continuous days.
- **macOS DMGs are ad-hoc** and public as a beta; notarization is deferred by
  choice (Gatekeeper needs right-click → Open on another Mac). Do not block a
  release on it.
- **Android test runs uninstall the app** afterwards on the emulator; reinstall
  for manual checks.
- **APK inflation:** incremental `assembleDebug` after swapping
  `assets/bible.db` left ~1,320 orphaned zip entries and a 177 MB APK for a
  94 MB build. Always `clean` before comparing sizes or shipping.
- **Tests need the full library:** `swift test` and `openLibraryDatabase()`
  prefer `Resources/bible-full.db` when present; the app bundle always uses its
  own bundled core.
- **Packs carry their own FTS:** each pack has `verses` and `search` tables for
  its translation, so `storeFor()` search works after install. The core lists
  metadata for all 41 translations; pack DBs have only `meta` + text tables.
- **Lexicon ranking** is relevance-based (gloss/usage before definitions,
  inflections stemmed, lower Strong's number breaks ties). Don't reintroduce
  `ORDER BY id`.
- **Sermon migration:** `ensureSermonColumns()` runs after `CREATE TABLE`; it
  adds the seven study columns to an existing table. There is a test for it.
- **Donation URL:** `Support.DONATION_URL` / `Support.donationURL` is
  deliberately empty. Set it once a GitHub Sponsors/Liberapay/Ko-fi page exists.
- **Local leftovers:** `Resources/bible.db.before-free-bibles` (278 MB),
  `scratch/` and `.build/` are ignored local files; safe to remove when space is
  needed. Old-history backups are `../emmaus-pre-1.0.bundle` and
  `../emmaus-pre-cleanup.bundle`.

---

## 7. Next work, in order

1. **Play closed testing (long-pole distribution).** Create the $25 Play Console
   account, build the AAB with `./gradlew :app:bundleRelease -PplayUpload`,
   update the stale checklist, and recruit 12 testers (15–20 for attrition) to
   keep it installed for 14 continuous days. An organization account avoids the
   personal-account tester gate at the cost of forming an entity.
2. **Verify the Linux packages on real distros.** Install the `.rpm` on
   Fedora/openSUSE and run the AppImage on one more distro; check `bible.db`
   placement and launch. Verify the `.deb` on Ubuntu.
3. **Verify core+packs end to end** on macOS and Android: fresh install shows
   four bundled texts, Library → Translations & packs downloads a pack (e.g.
   WEB), it appears in the menu, a chapter reads, search works, remove works.
4. **Dependabot backlog (9 open PRs).** Actions bumps (#1–#4) are low risk;
   Gradle wrapper 9.9.3 (#7), Compose BOM 2026.12 (#5), Kotlin Compose 2.5.0
   (#10), `org.json` 20260814 (#8) and `work-runtime-ktx` 2.12.0 (#6) need clean
   builds and tests.
5. **Donation page** (GitHub Sponsors/Liberapay/Ko-fi), put the URL in
   `android/.../data/Support.kt` and `Sources/Emmaus/Support.swift`, update
   `HANDOFF.md`/store listings. The Support card already exists in Settings.
6. **Passage-range notes** (macOS then Android): notes attached to a range, not a
   single verse; a `range_notes` table and a Notebook entry.
7. **Linux parity:** plans, sermons, notes, packs and TTS in `desktop/`. Flatpak
   and Snap are not built (they need runtimes/store accounts); AppImage and
   tarball cover those distros for now.
8. **Remaining release blockers:** Android storage write-first ordering,
   onboarding click-through, diagnostics export. (macOS notarization is deferred;
   API.Bible is removed.)

---

## 8. Secrets (do not commit)

- `.env` at repo root still holds the old API.Bible key; it is unused and
  gitignored. The app stores no credentials and makes no API.Bible requests, so
  it can be deleted from the machine when convenient.
- `android/emmaus-testing.jks` (sideload APK) and `android/emmaus-upload.jks` +
  `keystore.properties` (Play AAB). Back these up.
- Sparkle private key: login keychain, account `ed25519`; public key in
  `Info.plist`. Back it up offline — losing it breaks macOS updates.
- `WEBSITE_DISPATCH_TOKEN` repository secret: currently the local `gh` OAuth
  token; replace with a fine-grained `helioryn-web` PAT when it expires. The
  appcast publisher also uses the local `gh` login with write access to
  `helioryn-web` and the keychain key above.
- Old-history bundles: `../emmaus-pre-1.0.bundle` and
  `../emmaus-pre-cleanup.bundle` (verified, 39 refs).
- Not configured: Apple Developer Program, Google Play Console.

---

## 9. Working conventions

- Do not rewrite pushed commits or force-push `main`; use branches. One agent per
  checkout; use a `git worktree` if another session may be using a repo.
- A release is not done until the website and the Sparkle feed carry it. Follow
  `docs/WEBSITE-RELEASE.md`: merge the site PR, add the changelog and production
  mark, then publish the appcast. The site is a separate repo at
  `../Project-Harpoon-Website`; never clone it inside this repo.
- Keep the promise: no ads, telemetry, accounts, or paid gates; no generated
  scripture/commentary presented as source. Donations are optional and never
  unlock anything. Automation = assembling the shipped library and the pastor's
  own words.
- Report observed results, not assumptions; distinguish compiled from verified.
- Keep data attributions and the versioning rule intact.
