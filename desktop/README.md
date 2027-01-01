# Emmaus desktop (Linux and Windows preview)

A Compose Multiplatform desktop build that shares the Android models, morphology,
plans, sermons, search parser and the same SQLite library. Linux packages have
shipped as a preview since 1.1.x; Windows is an early preview whose unsigned MSI
(`Emmaus-<version>.msi`) is published with releases from v1.1.3 (see
[Build Windows packages (preview)](#build-windows-packages-preview)).

## Run from the repository

```bash
cd desktop
./gradlew run
```

It looks for the library in this order:

1. `--db=/path/to/bible.db` (or `EMMAUS_DB`)
2. A file remembered from **Choose file…** on the first-run screen
3. `bible.db` in the app resources directory (packaged builds)
4. The app-data directory: `~/.local/share/Emmaus/bible.db` on Linux,
   `%LOCALAPPDATA%\Emmaus\bible.db` on Windows, or
   `~/Library/Application Support/Emmaus/bible.db` on macOS (where the first-run
   Download saves)
5. `~/.local/share/emmaus/bible.db` (Linux only: older lowercase workaround path)
6. `/usr/share/emmaus/bible.db` (Linux only)
7. `Resources/bible.db`, `../Resources/bible.db`, or the Android asset

The rebuilt `Resources/bible.db` is the 249 MiB compact core for v1.3.0. The
`packs-v3` release carries this library, its manifest and the 49 translation
packs. The installed
`emmaus` command and the desktop launcher accept `--db=` too:

```bash
emmaus --db=/path/to/bible.db
EMMAUS_DB=/path/to/bible.db emmaus
```

## First run: the Bible library

Packaged desktop builds include the repository's Git LFS `Resources/bible.db`
at the application resource root, so Scripture is available offline on first
launch. Install Git LFS before cloning and run `git lfs pull`; packaging fails
if the database is missing or the worktree only contains an LFS pointer. When
no library is found in a development run, Emmaus opens a first-run screen
instead of failing: it explains that the app needs the Bible library
(`bible.db`, 249 MiB for v1.3.0; earlier releases were 204–227 MB), offers
**Download** from the official versioned release
(`https://github.com/helioryn/emmaus/releases/download/v1.3.0/bible.db`,
verified against the pinned SHA-256 in `DesktopLibrary.BIBLE_DB_SHA256`) with
progress and error states, and offers **Choose file…** for an existing
`bible.db`. A downloaded library is saved to the app-data directory
(`~/.local/share/Emmaus/bible.db` on Linux, `%LOCALAPPDATA%\Emmaus\bible.db` on
Windows); a chosen file is remembered in `library-path` beside it. If the
download fails, the screen shows the URL and the save path so it can be fetched
in a browser. The desktop launcher uses the same flow. When `bible.db` is rebuilt
and published, update the URL and SHA-256 pin together — see
`../docs/PACKS.md` (Release checklist).

## Localization

Desktop UI strings come from the shared `../localization/<locale>.json` tables
via the generated `DesktopStringsGenerated.kt` (compile-checked
`DesktopStringKeys` constants + English table) and bundled
`src/main/resources/i18n/<locale>.json` resources, loaded by `DesktopStrings.kt`.
Regenerate after changing a table:

```bash
python3 ../tools/localization/export_strings.py --platform desktop
python3 ../tools/localization/export_strings.py --check
```

Settings → Language offers System default, English, Español, Português
(Brasil), Français and Deutsch and applies immediately. The first-wave tables
cover every `en.json` key as AI drafts pending native review; missing keys
still fall back to English per key for future partial locales. Locale-aware
number, MB, percent and date formatting follows the selected language. For
pseudo-locale QA (overflow checks):

```bash
EMMAUS_LOCALE=en-XA ./gradlew run
```

See `../tools/localization/README.md` for the schema, placeholder/plural
rules, how to add a locale, RTL readiness and the list of screens still
hardcoded in English (Reader, Search, Notebook, plans, sermons, memory, packs,
etc.) — the welcome tour, first-run screen, Home, Journey/Follow, Notebook,
Dictionary/Topics, Translations & packs, Search, verse actions/note editor,
reading log, memory practice, reading plans, sermons, reader, speech, update,
share-card, export/backup and handout PDF labels are migrated.

## Build Linux packages

On Linux, with JDK 21 and `rpm`/`rpmbuild`, `dpkg`, `cpio`, and FUSE (`libfuse2`
or `libfuse2t64`) installed:

```bash
cd desktop
bash package_linux.sh 1.3.0
```

It writes these to `../dist` (or `EMMAUS_DIST`):

- `emmaus_1.3.0_amd64.deb` — Debian, Ubuntu, Mint, Pop!_OS
- `emmaus_1.3.0_x86_64.rpm` — Fedora, RHEL, openSUSE
- `Emmaus-1.3.0-x86_64.AppImage` — portable, no install
- `emmaus_1.3.0_amd64.tar.gz` — the unpacked app image, for any other distro

The underlying Gradle tasks are `packageDeb`, `packageRpm` and
`createDistributable`. The script repacks the `.deb` and `.rpm` so they install
`/usr/bin/emmaus` (a symlink to `/opt/emmaus/bin/Emmaus`) and a standard
`/usr/share/applications/emmaus.desktop` launcher, and so the `.deb` dependency
accepts both `libjpeg62-turbo` (Debian) and `libjpeg62` (Ubuntu); the bundled
runtime includes `java.sql` and `java.net.http`, so no system Java is needed.
The launcher carries `Categories=Education;Literature;X-EmmausBible;`, and the
packages also install `/usr/share/desktop-directories/emmaus-bible.directory`
and `/etc/xdg/menus/applications-merged/emmaus-bible.menu`. XFCE's applications
menu merges that file through `<DefaultMergeDirs/>`, which adds a top-level
**Emmaus Bible** submenu containing **Emmaus** and drops the duplicate entry from
Education; the vendor menu file (`/etc/xdg/menus/xfce-applications.menu`) is not
replaced, and uninstalling removes the submenu files. GNOME Shell lists Emmaus in
its app grid and KDE uses the Education category as before. After installing
over an existing copy, restart the panel (`xfce4-panel -r`) or log out and back
in if the menu still shows the previous layout.
It builds the AppImage from the app image with `appimagetool` 1.9.1
(downloaded and checksum-verified). Every desktop distribution bundles the repository's Git LFS `Resources/bible.db`,
so the core Bible is available offline on first launch. Run `git lfs pull` before
packaging; Gradle fails if the file is absent or still an LFS pointer. For a
source development run, the first-run flow can download the library or use
`--db=` to select one. An AppImage needs FUSE; without it, run it with
`--appimage-extract-and-run`.

## Build Windows packages (preview)

On Windows 10/11 x64 with JDK 21 (Temurin) and WiX Toolset 3.14 on `PATH`
(`candle.exe` and `light.exe`; the `WIX` environment variable is used by
jpackage if set), from `desktop`:

```powershell
.\package_windows.ps1            # version from build.gradle.kts
.\package_windows.ps1 1.2.0      # explicit version (must match build.gradle.kts)
```

The script reads the version from `build.gradle.kts`; `git lfs pull` must have populated `../Resources/bible.db` before packaging. The MSI embeds that database for offline first launch. An explicit `-Version` that does not match it fails before Gradle runs, so the copied MSI can never be
misnamed. It then runs `gradlew.bat test packageMsi --no-daemon --stacktrace`, copies
`build\compose\binaries\main\msi\Emmaus-<version>.msi` to
`..\dist\Emmaus-<version>.msi` (or `$env:EMMAUS_DIST`) and prints the path,
size and SHA-256. The underlying Gradle tasks are `packageMsi` (and `test`);
`createDistributable` builds the unpacked app image. Do not run `packageMsi` on
Linux or macOS. Build Windows packages locally on Windows with JDK 21 and WiX
3.14.1. After owner approval, upload `Emmaus-<version>.msi` with the other
release assets and include it in `SHA256SUMS-<version>.txt`.

The MSI is a per-machine install (UAC) that installs to `C:\Program Files\Emmaus`
with an **Emmaus** Start menu group, a desktop shortcut and a stable upgrade
UUID, so a newer MSI upgrades the previous install. It is deliberately not
jpackage's per-user install, which would target `%LOCALAPPDATA%\Emmaus` — the
same folder the app uses for user data.

What the Windows preview is:

- The same Compose Desktop app and shared models/library as Linux, with Windows
  paths: app data (settings, notes, `user.json`, packs, downloaded library) is
  stored in `%LOCALAPPDATA%\Emmaus` (falling back to
  `%USERPROFILE%\AppData\Local\Emmaus` if `LOCALAPPDATA` is unset); the Linux
  `~/.local/share/Emmaus` path and lowercase fallback are unchanged on Linux.
- Links, folders, exports, share cards and file dialogs use Java AWT/Java2D
  (with `rundll32`/`explorer.exe` fallbacks if AWT desktop integration is
  unavailable).
- `bible.db` is bundled from the Git LFS repository object and copied into
  `%LOCALAPPDATA%\Emmaus` on first launch. Run `git lfs pull` before building;
  Gradle rejects a missing database or LFS pointer. `--db=` and `EMMAUS_DB` can
  still select another library.
- **Read aloud / TTS is not available in the Windows preview yet.** There are no
  Linux speech-engine install hints on Windows; Settings shows that read-aloud
  is not available yet (the reading-speed setting is kept), and its card
  subtitle says so instead of promising offline speech. No cloud voice is used.
- **No in-app update install:** the update check still reads the latest GitHub
  release. On Windows it offers the release page and, when the release carries
  `Emmaus-<version>.msi`, a **Download Windows MSI** link — never the Linux
  package; a release without an MSI links only the release page. Windows has no
  in-app update install yet; new MSIs are installed by hand.
- **Published preview:** the early, unsigned `Emmaus-<version>.msi` is attached
  to releases from v1.1.3 (the website lists it as an unsigned preview). Windows
  SmartScreen may warn on install; choose **More info → Run anyway**. The MSI
  installs and launches on Windows 10/11 in an early smoke test; expect early
  rough edges.
- **Desktop features in the Windows preview:** the Windows MSI runs the same
  Compose desktop codebase as Linux and includes reading plans (no OS
  reminders), the sermon desk, Markdown/PDF notes and handout exports, JSON
  backup/import, share cards and Settings.

## What works in this preview

The feature notes below describe the Linux preview; the Windows preview runs
the same app with the Windows paths and the TTS difference noted above.

- Reader with book/chapter/translation navigation and back/forward passage
  history
- Study panel: cross-references, commentary, interlinear with morphology
  parsing
- Study desk: the commentary library grouped by era with author, dates and a
  one-line description; reading pane with verse text, Previous/Next note
  across gaps, chapter overview and other works at the verse; jump by
  reference, search inside one work or all works, and recently read works
  (44dp controls, focus rings and accessible names)
- Chapter guides: **Chapter guides** in the sidebar (and Navigate menu) picks a
  book and chapter and shows What happens and Outline (Matthew Henry's chapter
  introduction and own points), Questions from Kidder's 1850 question book
  with a 44dp **Show passage** reveal of the printed verse range, Connections
  from the bundled cross-references, Timeline (Scofield's 1917 date lines) and
  Christ in this book (Hodgkin's 1909 survey), plus verbatim source
  attributions. All rows are public-domain text in `bible.db`
  (`chapter_guides`, `book_guides`, `guide_sources`); see
  `docs/chapter-guides-sources.md`. Sections without a verified source
  (Trip-ups, Thought) are omitted rather than invented.
- One-box search across all installed translations or one chosen translation,
  with All / Old Testament / New Testament / current-book scopes, relevance
  ranking within the fetched window (400 rows or the requested page size,
  whichever is larger; deeper pages re-run the query with a larger window),
  "Show all" and "Load more" past 200 results, commentary, dictionary and
  Strong's sections (multi-term AND with escaped LIKE wildcards), recent
  searches, and live cancellation. Original-language search folds accents and
  points, unioning folded matches with FTS and literal hits.
- Go to reference from Home, the reader toolbar and the search box
  (`John 3:16`, `Ps 23`, `Jude 3`, `1 Cor 13:4-7`, `Gen. 1:1`); single-chapter
  books accept verse-only references, out-of-range verses fall back to the
  chapter instead of being pushed to history, and uninstalled packs prompt to
  install or switch to an installed translation
- Dictionary (Easton, Smith, Hitchcock)
- Topics (Nave's)
- Notes, highlights and bookmarks: select a verse for its action bar (note
  editor with tags, five-colour highlight or remove, bookmark toggle, copy
  verse). The **Notebook** in the sidebar lists notes, highlights and bookmarks
  with search by text or reference, tag filters, backlinks ("Mentioned in your
  notes"), jump-to-verse, edit and delete, and counts. Personal study data,
  reading-plan progress and sermons are stored on this device only in
  `user.json` in the app-data directory (`~/.local/share/Emmaus` on Linux,
  `%LOCALAPPDATA%\Emmaus` on Windows), using the same note/highlight/bookmark,
  `planDays` (`planId:day`) and `sermons` JSON shapes as Android (including
  Android's full sermon field names), with atomic writes and a kept copy if the
  file is unreadable. Unknown top-level keys and unknown keys inside `planDays`
  written by other versions (for example `events`) are kept verbatim when the
  file is rewritten; malformed sermon entries are skipped safely rather than
  failing the load, and a storage banner reports unreadable files (with OK) and
  failed saves (with Retry).
- Red letters and verse share cards: the reader colours the words of Christ in
  the theme red from each verse's parsed tokens (`DesktopRedLetter`), only when
  the stored text matches the tokens exactly and without changing the verse
  text. **Settings → Appearance** and the reader's appearance menu have a
  **Red letters** switch (on by default, stored as the shared `redLetter`
  setting). **Share card** in the verse action bar previews a 1200×1500 card
  rendered headlessly with Java2D from the shared `VerseCardSpec` (four
  backgrounds matching Android, verse text that shrinks to fit without
  truncating, reference, translation name, credit and wordmark), with
  **Background** to cycle palettes and **Save card…** to write the PNG locally;
  after saving, **Open folder** shows the file. Working titles are sanitised
  like the other exports (`Emmaus Verse - John 3 16.png` by default).
- Journey: **one merged living scene** (the old Road/Garden toggle is gone;
  the `journeyView` setting is left stored but unused). A tall, display-sized
  Galilee shore-trail card (`src/main/resources/journey-scene-v2.webp`,
  1920×1440 WebP, about 650 KB) fills the card width edge to edge; the card
  height is `clamp(width × 0.45, 280, 520)dp` (495dp at the default 1100dp
  content width), and the pure height helper also accepts an optional 55%
  window-height cap. Fourteen lanterns follow the oil lamps along the trail
  from foreground to background (oldest day → today), twelve on lamps painted
  into the art on both sides of the path and two interpolated between
  bracketing anchors. Each lantern is lit when that day was read: lit lanterns
  carry a warm flickering glow, today's lantern breathes with a slower blink,
  and a small plant (daisy, poppy, lavender sprig or leaf shoot), scaled to
  the lantern's apparent size, sprouts beside each lit lantern; days read this
  year add up to 20 tiny extra blooms along the lower trail, with drifting dust
  motes, a soft vignette and a small hover parallax. A subtle progress camera
  eases from the full-width view (zoom 1.0) to a 1.15× crop panned toward the
  boats and the path's end as `readingDaysThisYear / 60` grows; the painting
  and every overlay share one viewport mapping, so glows, plants and blooms
  stay on the painted lamps at any card aspect. Reduced motion (GNOME
  animations off, macOS Reduce Motion, `EMMAUS_REDUCE_MOTION`, or a stored
  `reduceMotion` setting) renders the finished scene statically at the
  end-state framing (no flicker, blink, growth sway or parallax), and the
  card exposes an accessible summary such as "Shore trail with 14 lanterns, 4
  lit for days you opened the Word; small flowers grow beside each lit
  lantern." The Journey screen also lists earned
  and in-progress milestones;
  an earned mark's detail dialog offers **Share card** to preview and save a
  1200×1500 PNG in Android's `MarkCard` style (palette 0, title that shrinks
  to fit, wrapped detail, formatted date and wordmark) with the same preview,
  save and **Open folder** flow.
- Reading plans: six built-in plans from the shared `Plans.kt` model (The Bible
  in a Year, New Testament in 90 Days, Gospels in 60 Days, Psalms & Proverbs in
  31 Days, Paul in 30 Days, Wisdom Literature in 30 Days) plus a custom plan
  builder with a name and one or more days of passages or reference ranges
  (such as `Genesis 1-3` or `John 3:16-18`), validation, edit and delete. Start,
  stop, resume, switch and restart (restart clears that plan's progress), mark a
  day complete or undo it, and see progress and a completed state. Home's
  **Today's Reading** card shows the active plan's current day and passages,
  with Continue reading, Mark complete and passage links that open the reader;
  it invites you to choose a plan when none is active and shows a completed
  state when the plan is finished. Progress uses Android's `planDays` keys and
  `settings.activePlan`; custom plans write `customPlan.scope` /
  `customPlan.days` (Android/macOS compatible) plus `customPlan.name` /
  `customPlan.entries` for named daily passages. OS reminders are not built yet,
  so no reminder controls are shown.
- Sermons: **Sermons** in the sidebar opens a local sermon desk on the shared
  `Sermons.kt` model. Create a sermon from one of seven templates (Expository,
  Topical, Narrative, Textual, Easter, Advent, Funeral), edit title, series,
  date, passage, status (draft/ready/preached), the Study, Shape and
  Proclamation fields (context, observe, interpret, big idea, fallen condition,
  Christ connection, introduction, illustration, application, for this hearer,
  response, conclusion, prayer and study notes), and a structured outline with
  headings, references, notes, transitions, add/remove/reorder and a live word
  count and speaking-time estimate (130 words per minute, one-minute floor).
  Sermons autosave and can be saved, duplicated and deleted; the saved list
  shows reference, date, status, template and length, and the empty state
  offers the template picker. **Export Markdown** writes the same deterministic
  handout as Android/macOS through the native save dialog, validates the path
  with clear inline messages and offers to open the exported folder. Sermons
  stay in `user.json` under Android's `sermons` key. Passage loading and
  cross-reference/commentary inserts are not built yet, so those controls are
  not shown.
- Memory practice and reading log: **Memory** in the sidebar (`Ctrl+9`, and a
  Home quick action) opens a local memory desk built on the pure
  `DesktopMemory.kt` model. Save verses by reference (`John 3:16`,
  `Psalm 23:1`; the starter `Philippians 4:6–7` is saved as one short range)
  from the Memory screen or with **Memorise** in the reader's verse action bar,
  choosing any installed translation for new verses. Five optional starter
  references (Psalm 23:1, John 3:16, Romans 8:28, Philippians 4:6–7,
  Isaiah 41:10) read their text from your installed library, so no translation
  text is hardcoded. Reviews use a gentle three-button schedule (Again / Good /
  Easy): new verses are due the day they are saved, Again keeps a verse due
  later today with no penalty, Good goes 1 day → 3 days → doubles and Easy goes
  4 days → ×2.5 with a 4-day floor so it is always at least as generous as Good
  (capped at 365 days); references are checked against the chosen translation
  before saving (an out-of-range verse is rejected with a message), and a saved
  verse whose text later goes missing shows an honest note (or a KJV fallback
  labelled as such) with a Remove action so a bad reference cannot jam the due
  queue; the screen shows due today, reviewed
  today, review streak and saved count. Practice shows a first-letter prompt
  (first letter of each word, the rest blanked, punctuation kept) with reveal
  steps **First letters → Peek words** (sentence-opening words shown) **→ Full
  verse**, plus an optional "type from memory" self-check that ignores case and
  punctuation and never scores. **Journey** gains a **Reading log** card that
  opens the full reading log and **Bible read so far** screen: day-by-day
  entries (chapters opened in Emmaus going forward, hand-added chapters for
  reading done elsewhere, and earlier chapters dated by their last-opened
  `history` timestamp and labelled "from earlier reading"), month/year totals
  (days and chapters read, current and best streak from `ActivityRhythm`), a
  66-book fill-in grid showing chapters read out of each book's total with an
  overall percentage, and **Add reading…** (date + reference parsed by the
  shared reference parser, with validation and duplicate protection; a
  hand-added date also counts as a reading day for rhythm and streaks, and
  removing that entry drops the day again when nothing else remains on that
  date). Saved
  memory verses, review days and the reading log live in `user.json` under
  `memoryVerses`, `memoryReviewDays` and `readingLog` (validated shapes,
  malformed entries skipped safely) and travel in JSON backup/import with
  counts in the import summary and preview; unknown keys are still preserved.
- Exports and backup: **Notebook → Export Markdown** writes all notes,
  highlights and bookmarks (or **Export** on one note row for just that note)
  through the shared `NoteExport.kt` builder, preserving tags, backlinks
  ("Mentioned in") and highlight colours; the native save dialog validates the
  path with clear inline messages and offers to open the exported folder.
  The reader's **Export…** menu writes the current chapter handout as Markdown
  or PDF using the shared `Handout.kt` content: the chapter text, your notes on
  it and the translation credit. PDFs are A4 with word wrapping, line-based
  pagination and "Page x of y" footers, written headlessly by Apache PDFBox
  2.0.37 (Apache-2.0, about 4.4 MB of jars). Latin text uses Helvetica, while
  Greek, Hebrew, Cyrillic, Arabic/Persian and Turkish characters are drawn with
  an embedded subset of the bundled DejaVu Sans font (759,720-byte font file,
  about 382 KB compressed in the app jar; Bitstream Vera and Arev Fonts
  licences, including Tavmjong Bah's 2006 Arev copyright); RTL runs are
  visually reordered and genuine Bidi_Mirrored brackets/symbols (including
  common math relations) are mirrored with Java Bidi, while curly quotes are not
  Bidi_Mirrored and are left as-is, so common RTL text renders and extracts in
  logical order. If the bundled font is missing, export still succeeds with `?`
  replacements. Unsupported combining marks (Mn/Me) are dropped instead of
  becoming `?`: this covers Hebrew cantillation marks (U+0591–U+05AE) and the
  upper/lower dots (U+05C4/U+05C5), while niqqud (U+05B0–U+05BD) and marks
  DejaVu Sans contains stay. Unsupported base/standalone characters become `?`
  and are named in a printed note with distinct code-point counts; scripts
  DejaVu Sans does not cover (such as CJK, Thai, Myanmar, Indic and emoji) are
  detected and named there too. In Arabic/Persian text, alif wasla (U+0671)
  folds to alif (U+0627) and Persian heh with yeh above (U+06C0) folds to heh
  (U+0647); with those mappings the shipped HEB, ARB and PES text has no
  remaining uncovered base characters, and extraction returns the folded forms.
  Arabic/Persian letters embed and extract correctly but PDFBox does not apply
  complex joining/shaping. Combining marks are embedded as separate glyphs, and
  PDFBox's extractor can reorder marks on an isolated Hebrew letter with niqqud
  inside an otherwise LTR line (for example `A בְּ B`); full Hebrew words in RTL
  runs or LTR-embedded Hebrew without that isolated-mark edge case extract in
  logical order.
  **Settings → Data & storage** has
  **Export backup…** and **Import backup…** for one JSON file containing notes,
  highlights, bookmarks, reading plans, sermons, settings and history with the
  same JSON keys as Android/macOS `user.json`. Import validates the file,
  shows counts and asks for explicit confirmation, keeps a sibling
  `user.json.pre-import-*` safety copy serialised from the current in-memory
  state (including edits whose save failed), and replaces the data atomically;
  invalid files leave existing data untouched. Unknown top-level keys from
  either file are kept verbatim, and secret-shaped settings are left out of
  exports. **Open data folder** opens the personal-data directory.
- Translation packs: **Translations & packs** in the sidebar lists the 49 extra
  translations (sizes from the `packs-v3` manifest), downloads them with
  SHA-256 verification and progress/cancel (or **Import file…** for a local
  `<CODE>.db`), lists installed packs with **Remove**, and routes reading,
  search and credits to the pack database. Uninstalled translations are marked
  "not installed" in the reader's translation menu; packs are stored in
  `packs/` inside the app-data directory (`~/.local/share/Emmaus/packs` on
  Linux, `%LOCALAPPDATA%\Emmaus\packs` on Windows).
- Settings, About & Support and Home cards: theme (Parchment, Daylight, Sepia,
  Night), reader defaults, default translation, data/library/packs locations,
  generated app version, licence/data attribution, Support links, Verse for
  today, Jump Back In, Today's Reading and quick actions. Theme, reading
  appearance, translation, reading position, panel scale, search scope, red
  letters, reading speed and reading-plan progress persist in
  `~/.local/share/Emmaus/user.json` (the legacy `journeyView` key is still
  preserved when present).
- Read-aloud (TTS) and reading speed: the reader toolbar and the verse action
  bar offer **Read aloud** / **Stop reading**. Read-aloud is offline and only
  starts on a user action (never auto-plays). It uses an installed local
  command-line speech engine, preferring Speech Dispatcher (`spd-say`), then
  `espeak-ng`, then `espeak`; detection probes `PATH` when you press the
  action or **Retry** in Settings. If none is installed, the app shows a plain
  message with install hints (for Debian/Ubuntu: `sudo apt install
  speech-dispatcher` or `sudo apt install espeak-ng`) and a **Retry** action
  instead of a dead button; engine failures show an error message instead of
  crashing. The Linux packages do not bundle or depend on a speech engine, and
  no cloud/network voice is used.
  Reading speed uses the shared pure `ReadingSpeed.kt` from Android (the same
  values as macOS): default **0.75×**, range **0.6×–1.3×** in 0.05× steps, with
  the presets **Slower · 0.60×**, **Default · 0.75×**, **Original speed ·
  1.00×** and **Faster · 1.25×**. The reader toolbar shows the current speed
  with the preset menu; **Settings → Read aloud** has the slider, presets and
  engine status. The choice persists under the Android/macOS-compatible
  `settings.readingSpeed` key (for example `"0.75"`). Speed maps through
  `ReadingSpeed.chapterRate(multiplier)` (0.95 × multiplier): `espeak-ng` /
  `espeak` use `round(175 wpm × chapterRate)` (about 125 wpm at the default,
  matching macOS/Android's slower default; 1.0× is about 166 wpm), and
  `spd-say` uses `round((chapterRate − 1) × 100)` for its −100…+100 `-r` rate.
  The speed applies to read-aloud (chapter and verse). Verse text is sent as
  plain text: HTML/XML tags, HTML comments, emphasis/backtick markers and
  `{…}` morphology codes are removed, pure `[chapter:verse]` reference
  markers such as LUT's `[32:1]` are dropped, and bracket wrappers (`[…]`,
  `[[…]]`) are removed while the words inside are kept (DBY `[land]`, KJV
  `[but]`, GRK Mark 16:8–20 and Luke 23:34, ASV `[Selah`). Chapter read-aloud
  joins the raw verse texts and cleans once, so markers spanning verse
  boundaries survive intact and are spoken as one utterance. `Stop` kills the
  engine subprocess; with Speech Dispatcher it runs `spd-say -C` (cancel all
  queued/current daemon messages), waits for that cancel process to finish,
  and only then starts a new utterance or returns to idle, avoiding a
  cancel/new-speak race. Language follows the translation's language code:
  English uses `en-us` for espeak, Hebrew `he`, Greek `el`, Arabic `ar`, Latin
  via Italian (`it`), and Chinese `zh` maps to Mandarin `cmn` for espeak-ng
  (Speech Dispatcher keeps `zh`); other ISO codes are passed through. Voice
  coverage depends on the data shipped by the installed Speech Dispatcher or
  espeak-ng package: languages without a matching voice (for example some of
  the smaller translation languages such as Hawaiian, Haitian Creole, Burmese,
  Thai, Persian and others on minimal installs) may fall back to the engine's
  default voice or fail with an error shown in the reader. Emmaus does not
  bundle voice data. Pause/resume, current-verse highlighting, per-voice
  selection and non-Linux voice pickers are not built yet. Headless CI cannot
  verify actual audio output: **manual audio verification on a real Linux
  desktop with `speech-dispatcher` or `espeak-ng` installed is still needed**
  (including checking a bracketed passage such as GRK Mark 16 and a Chinese
  translation on espeak-ng).
- Updates (manual, or optional once-a-day): **Settings → Updates** and
  **About → Updates** have **Check for updates**. A check is one read-only HTTPS
  GET to the public GitHub Releases API
  (`https://api.github.com/repos/helioryn/emmaus/releases/latest`, with
  `User-Agent: Emmaus-Desktop` and GitHub's JSON `Accept` header); there is no
  update server, no account and no telemetry. The release tag is compared as
  semver against the generated `AppVersion.VERSION` (shown in the sidebar, About
  and Settings), and only a newer stable version is reported. Drafts,
  prereleases, non-version tags such as `packs-v2`, tags with a platform suffix
  and releases without a Linux package are ignored. The card reports up to date,
  or update available with the version, up to 600 characters of release notes,
  and links to the release page and the selected Linux download (AppImage, then
  `.deb`, `.rpm` or tarball) opened in the desktop browser through
  `DesktopLinks`; if the browser cannot be opened the address is shown to copy.
  Offline, timeout, rate-limit and HTTP errors show a plain message and a retry
  is always available; the app remains fully usable offline. **Check once a day
  automatically** is off by default, and when on checks at most once every 24
  hours at launch (preference in `settings.autoUpdateCheck`, last-check epoch
  seconds in Android/macOS-compatible `settings.lastUpdateCheck`). Nothing is
  downloaded or installed by the app: no auto-update, no self-replace, and no
  telemetry.
- Welcome tour: after the library is ready on first run, a short five-step tour
  introduces only features present on Linux (reader and study panel,
  search/dictionary/topics, notes/highlights/bookmarks and Notebook, translation
  packs, reading plans, sermon desk, exports/backup, read-aloud, and
  Settings/About/updates). **Skip**, **Back**, **Next** and **Finish** are
  available on every step; finishing or skipping saves
  Android/macOS-compatible `settings.onboarded = "1"` (an existing `"1"` skips
  the tour), and **Show welcome tour** in Settings or About replays it at any
  time.

- Menu bar, keyboard shortcuts and accessibility: the main window has a native
  menu bar (`File`, `Navigate`, `Go`, `Reading`, `Help`) wired only to actions
  that exist on Linux, with shortcuts shown beside the items and enabled once
  the library is ready. `File` has Settings, About Emmaus and Quit; `Navigate`
  opens the other sidebar screens (Settings is in File); `Go` has Go to
  reference and Back/Forward history; `Reading` toggles Read aloud / Stop
  reading; `Help` has the welcome tour, Check for updates (which opens
  Settings from another screen so the result is visible), Source repository
  and Licence. The window title includes the current screen, app name and
  generated version (`Emmaus — Home — 1.3.0`, or `Emmaus — Library error —
  1.3.0` if the library fails to open). Shortcuts use Ctrl, Alt or F1 and
  never plain letters, so typing in text fields keeps working (Ctrl+C/V/X/A/Z
  are never intercepted): `Ctrl+1` Home, `Ctrl+2` Read, `Ctrl+F` Search,
  `Ctrl+3` Notebook, `Ctrl+4` Journey, `Ctrl+5` Follow, `Ctrl+6` Reading
  plans, `Ctrl+7` Sermons, `Ctrl+8` Translations & packs, `Ctrl+9` Memory, `Ctrl+,` Settings,
  `F1` About, `Ctrl+G` Go to reference, `Alt+Left` / `Alt+Right` Back/Forward
  history, `Ctrl+R` Read aloud / Stop reading, `Ctrl+Q` Quit. Shortcuts are
  handled at the window level via `onPreviewKeyEvent` with a pure,
  unit-tested mapping table (mapping, conflict and parsing rules); the same
  list is shown in **Settings → Keyboard shortcuts** and **About → Keyboard
  shortcuts**. Accessibility semantics were added across the app: sidebar
  items, search scopes, Notebook tabs/tags, theme choices and sermon status
  chips expose selected state; switches and day/stop checkboxes use toggleable
  semantics; reader toolbar and verse action bar controls have roles and
  labels; the speed pill/slider, packs download/remove/status, Settings/About
  controls, the updates card and onboarding steps are labelled; rich clickable
  rows and cards (Home cards, Notebook notes/highlights/bookmarks, study
  mentions and cross-references, dictionary/topic rows, milestone cards) keep
  their visible text as the accessible name and use click labels instead of
  short contentDescriptions; dialogs have visible titles and labelled
  close/cancel controls. Custom pill/chip controls show a visible keyboard
  focus ring; Material3 fields and buttons keep their defaults, and
  Tab/Shift+Tab order follows the logical layout. **Known limits:** Compose
  Multiplatform 1.13 desktop maps text/contentDescription, roles, selected and
  toggleable state and progress, but not `stateDescription`, `paneTitle`,
  `heading` or `liveRegion` hints yet, so those hints are best-effort only;
  selected/completed state is exposed through `selected`/toggleable rather
  than repeated in labels. Headless CI cannot run a screen reader or real Tab
  traversal, so a manual Orca/screen-reader and keyboard walkthrough on a real
  Linux desktop is still pending. Focus trapping/restoration in dialogs has
  not been manually verified beyond Compose Desktop's dialog behaviour.

- Chapter guides (T-20261221-121 Slice C): the pure `DesktopChapterGuides.kt`
  model parses the stored verse ranges, clamps them to the chapter, labels
  passages and orders the attribution footer; `DesktopBible` reads
  `chapter_guides`, `book_guides`, `guide_sources` and the live top-six
  cross-references (excluding the same chapter), returning empty lists on an
  older library without the tables so the screen shows its honest empty state.
  The screen is localized in the five locales and shows attribution notices
  verbatim in English. Android/macOS ports follow separately.

## Third-party libraries

- [Apache PDFBox](https://pdfbox.apache.org/) 2.0.37 (Apache License 2.0) writes
  chapter handout PDFs headlessly. Gradle resolves `pdfbox`, `fontbox` and
  `commons-logging` (about 4.4 MB of jars total).
- [DejaVu Sans](https://dejavu-fonts.github.io/) 2.37 (Bitstream Vera and Arev
  Fonts licences, including Tavmjong Bah's 2006 Arev copyright; permissive) is
  bundled at `src/main/resources/fonts/DejaVuSans.ttf` (759,720 bytes, about
  382 KB compressed in the app jar) for non-Latin handout PDF text. The full
  copyright and licence notices ship beside it in
  `src/main/resources/fonts/DejaVuSans-LICENSE.txt`; PDFBox embeds only the
  glyph subset a handout uses in each generated PDF.

## Tests

```bash
cd desktop
./gradlew test
```
