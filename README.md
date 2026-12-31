<div align="center">

# Emmaus

**Scripture, opened.**

A free, offline-first study Bible for macOS and Android, with Linux and early
Windows previews. 42 translations, the original languages,
344,000 cross-references, and a real study desk — on your own device. No
account. No ads. No subscription.

[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/license-PolyForm%20Noncommercial%201.0.0-orange.svg)](LICENSE)
[![CI](https://github.com/helioryn/emmaus/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/helioryn/emmaus/actions/workflows/ci.yml)
[![Platforms](https://img.shields.io/badge/platforms-macOS%2014%2B%20%7C%20Android%208%2B%20%7C%20Linux%20preview%20%7C%20Windows%20preview-lightgrey.svg)](#download)
[![Bibles](https://img.shields.io/badge/offline%20Bibles-42-8a6d3b.svg)](#the-library)
[![Status](https://img.shields.io/badge/status-beta-orange.svg)](#project-status)
[![PRs welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](CONTRIBUTING.md)

[Website](https://helioryn.com/emmaus) · [The library](#the-library) · [Screenshots](#screenshots) · [Download](#download) · [Contributing](CONTRIBUTING.md) · [Roadmap](#roadmap)

</div>

![Emmaus on macOS — the reader with the study panel open](docs/screenshots/desktop-study.jpg)

## What this is

Emmaus is a study Bible, not a reading app with a verse-of-the-day bolted on. The
entire library lives on your device, so it works on a plane, in a basement, or
wherever the signal isn't. Open a chapter and the study desk is one click away:
cross-references, commentary, the Hebrew and Greek behind every word, a lexicon,
and a place to write.

It is built for the kind of reading where you stop and ask *what does that word
mean, and where else does it appear?*

## The promise

**Emmaus is free. Not free-trial, not freemium, not free-with-an-account.**

- **No paid tier.** Every feature is in the free app.
- **No accounts.** Nothing to sign up for, nothing to log in to.
- **No ads, ever.** Not now, not "later, to support development".
- **No telemetry.** The app does not phone home. Your reading stays on your device.
- **No AI rewriting scripture.** The text is the text.
- **No app stores.** Emmaus is distributed directly and is never store-signed.

This is a covenant, not a marketing line. Contributions that add advertising,
tracking, paywalls, or a required account will be declined — see
[CONTRIBUTING.md](CONTRIBUTING.md).

> If someone forks this project and adds ads or a subscription, that fork is not
> Emmaus, and it may not use the name or the icon.

## The library

**42 offline translations, 1.23 million verses.** All public domain or openly
licensed. Four ship with the install; the other 38 are one-click packs, and all
of them are searchable once installed.

| | |
|---|---|
| **English (13)** | KJV with Strong's and red letters, BSB, WEB, ASV, YLT, BBE, Darby, Douay-Rheims, Geneva 1599, Majority Standard, Revised Version 1885, Webster, World Messianic |
| **Original languages (6)** | Hebrew (Westminster Leningrad Codex), Greek New Testament, Textus Receptus, Byzantine Textform, Clementine Vulgate, Arabic Van Dyck |
| **Chinese** | Union Version, simplified and traditional |
| **Spanish · French · German · Portuguese · Italian** | Reina Valera 1909, Louis Segond 1910, Luther 1912, World Portuguese, Riveduta 1927 |
| **Russian · Ukrainian · Serbian · Czech · Romanian · Dutch** | Synodal, Kulish, Daničić-Karadžić 1868, Kralická 1613, 1924, 1917 |
| **Korean · Japanese · Vietnamese · Thai · Burmese · Persian** | 1910, Freedom Bible, 1923, Freedom Bible, Common Language, Old Persian Version |
| **Turkish** | Yorumsuz Türkçe Çeviri (YTC), CC BY-ND 4.0, © 2023-2025 İsmail Serinken and eBible.org |
| **Esperanto · Hawaiian · Haitian Creole** | 1926, 1868, 1985 |

The install ships four translations (KJV with Strong's, BSB, Hebrew WLC and Greek
New Testament) plus the full study library. The other 38 translations are free,
one-click packs: download only the ones you want, and they work offline like the
rest. Nothing copyrighted is shipped in the app; packs keep their own licence
and attribution.

## What you can do

| Study | Notes | Reading |
|---|---|---|
| **Interlinear** — Hebrew and Greek word by word, with morphology | **Verse notes** — written in place, kept locally | **Reading plans** — Bible in a year, NT in 90 days, Gospels in 60, Psalms & Proverbs in 31, Paul in 30, Wisdom in 30 |
| **Word study** — Strong's, BDB-style Hebrew, Abbott-Smith/LSJ Greek | **Five highlight colours** and bookmarks | **Streaks and progress** across every plan |
| **Every occurrence** — concordance for each Strong's number | **Markdown export** of everything you've written | **Full-text search** — phrase, prefix, and reference |
| **344,000 cross-references** ranked by votes | **Translation compare** — read a verse in every version at once | **⌘K** — jump to any reference instantly |
| **Commentary** — Matthew Henry, Jamieson-Fausset-Brown, Geneva, John Gill, John Lightfoot, Scofield, Tyndale Open Study Notes | | **Pronunciation** — text-to-speech for Hebrew, Greek, Latin, and Arabic |
| **Reference** — Easton, Smith, Hitchcock, Nave's Topical Bible | | |

## Screenshots

<table>
<tr>
<td align="center"><img src="docs/screenshots/android-home.jpg" width="240"><br><sub>Home — continue reading, streaks</sub></td>
<td align="center"><img src="docs/screenshots/android-reader.jpg" width="240"><br><sub>Reader — KJV with Strong's</sub></td>
<td align="center"><img src="docs/screenshots/android-search.jpg" width="240"><br><sub>Search — every word, offline</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/android-chinese.jpg" width="240"><br><sub>Chinese Union Version</sub></td>
<td align="center"><img src="docs/screenshots/android-settings.jpg" width="240"><br><sub>Settings — appearance, pronunciation and online Bibles</sub></td>
<td align="center"><img src="docs/screenshots/desktop-study.jpg" width="240"><br><sub>macOS — reader + study panel</sub></td>
</tr>
</table>

## Download

| Platform | Status | How |
|---|---|---|
| **macOS 14+** | Beta 1.3.0 | [Download `Emmaus-1.3.0.dmg`](../../releases/download/v1.3.0/Emmaus-1.3.0.dmg) (75 MB DMG; unsigned beta, not store-signed) or build from source (below). |
| **Android 8+** | Beta 1.3.0 | [Download `Emmaus-1.3.0.apk`](../../releases/download/v1.3.0/Emmaus-1.3.0.apk) (71 MB, signed sideload) or build it (below). Add any of the other translations from the [translation packs](../../releases/tag/packs-v2). |
| **Linux (preview)** | Preview 1.3.0 | Debian/Ubuntu [`.deb`](../../releases/download/v1.3.0/emmaus_1.3.0_amd64.deb) (66 MB), Fedora/openSUSE [`.rpm`](../../releases/download/v1.3.0/emmaus_1.3.0_x86_64.rpm) (66 MB), portable [AppImage](../../releases/download/v1.3.0/Emmaus-1.3.0-x86_64.AppImage) (73 MB) or [tarball](../../releases/download/v1.3.0/emmaus_1.3.0_amd64.tar.gz) (75 MB), plus the [library](../../releases/download/v1.3.0/bible.db) (204 MB). Place the library beside the app or pass `--db=`. Reader with passage history and reference jump, study panel, search across installed translations with scopes, dictionary and topics, translation packs, and notes, highlights, bookmarks and Notebook today, plus red-letter words of Christ and verse share-card PNG export; Settings, About/Support, persistent settings, extra Home cards, reading plans with Today's Reading, the sermon desk with Markdown export, notes/handout exports plus JSON backup/import, read-aloud/TTS, a manual opt-in-daily update check (opens GitHub Releases; no auto-install), a welcome tour, Journey mark-card PNG export and a native menu bar with Ctrl-based keyboard shortcuts and accessibility semantics (manual screen-reader check pending) are on `main` for the next release. |
| **Windows (preview)** | Preview 1.3.0 | [Download `Emmaus-1.3.0.msi`](../../releases/download/v1.3.0/Emmaus-1.3.0.msi) (77 MB MSI; Windows 10/11 x64). Early, unsigned preview — SmartScreen may warn, so choose **More info → Run anyway**. Runs the shared Compose desktop app with Windows paths and keeps app data in `%LOCALAPPDATA%\Emmaus`; no `bible.db` is bundled (it is fetched or chosen on first run), read-aloud/TTS is not available yet, and there is no in-app update install. The 1.3.0 MSI was built from newer desktop code than the 1.3.0 Linux packages: reading plans (no OS reminders), the sermon desk, Markdown/PDF notes and handout exports, JSON backup/import, share cards and Settings are included. Build steps: [desktop/README.md](desktop/README.md). |

All of them share the same idea in native toolkits: SwiftUI on the Mac, Kotlin +
Compose on Android, and Compose Multiplatform for the Linux and Windows previews.
No Electron, no web view, no shared runtime.

The Android app is a beta sideload. It reads, searches, studies, and takes notes
with the same library, distributed directly and never through an app store.
Expect rough edges
and tell us about them.

### Installing (no store, no store signing)

Emmaus is never store-signed, so some systems warn once on first install.
That warning is expected; the app itself installs and runs on every
platform below. Verify the published SHA-256 before opening anything.

- **macOS:** open the DMG, drag Emmaus to Applications, try to open it once,
  then go to System Settings → Privacy & Security and click **Open Anyway**.
  After that it opens normally, and Sparkle delivers updates.
- **Android:** open the APK and allow installs from your browser/files app
  when Android asks. Updates install in-app after that.
- **Windows:** run the MSI; if SmartScreen warns, choose
  **More info → Run anyway**.
- **Linux:** install the `.deb`/`.rpm` with your package manager, or make
  the AppImage executable (`chmod +x`) and run it. Keep `bible.db` beside
  the app or pass `--db=`.
- **iOS:** there is no iOS version and none is planned. Apple does not
  allow installing an unsigned app on a real iPhone, and Emmaus will not
  be store-signed to change that.

## Build from source

**The Bible library is not in this repository.** It is 459 MB of public-domain
and openly licensed text, generated from the sources rather than committed. You
need it before the app will start.

```bash
git clone https://github.com/helioryn/emmaus.git
cd emmaus

# 1. Download the source texts (~1 GB, one time)
bash tools_download.sh

# 2. Build the full library (the importers write Resources/bible.db)
python3 tools/import_bible.py
python3 tools/import_free_bibles.py

# 3. Build the shipping core (Resources/bible.db) and packs (dist/packs/)
mv Resources/bible.db Resources/bible-full.db
python3 tools/build_packs.py --bundle-core Resources/bible.db
python3 tools/build_packs.py --verify

# 4. Run it
bash build_app.sh          # macOS: produces dist/Emmaus.app
open dist/Emmaus.app
```

The shipping `Resources/bible.db` is the compact core (reference tables, metadata
for every translation, and the four bundled texts: KJV, BSB, HEB, GRK). The full
library stays in `Resources/bible-full.db`; it is the input for
`tools/build_packs.py` and the test suite. `python3 tools/verify_vpl.py` verifies
the `TUR` rows against eBible.org's VPL export.

macOS 14+ on both Apple Silicon and Intel. Building needs the Xcode Command Line
Tools; `build_app.sh` compiles a universal binary (`--arch arm64 --arch x86_64`)
and fails if either slice is missing from `dist/Emmaus.app` or its Sparkle
framework. The build script probes the installed SDKs and picks one whose
SwiftUI macros the toolchain can load; set `EMMAUS_SDK=/path/to/SDK.sdk` to force
one. To package a DMG, run `bash tools/release_macos.sh` (ad-hoc signed;
Emmaus is not notarized or store-signed).

For Android, one command copies the library into the app and verifies it:

```bash
./sync_assets.sh
cd android && ./gradlew :app:assembleDebug
```

`./sync_assets.sh --fetch` will also build the database from scratch if you don't
have it yet.

## Localization

UI strings live in `localization/<locale>.json` (`en.json` is the source of
truth; Spanish, Portuguese (Brazil), French and German are first-wave locales
with full AI-drafted tables pending native review). `tools/localization/export_strings.py`
generates Android `strings.xml` (+ first-wave `values-xx/strings.xml`), the
desktop Compose table (`DesktopStringsGenerated.kt` + `i18n/<locale>.json`) and
the Swift `L10nGenerated.swift` table; run it after editing a table and verify
with `python3 tools/localization/export_strings.py --check`. Desktop Settings →
Language switches the UI live (System default or a first-wave language,
English fallback for missing keys); `EMMAUS_LOCALE=en-XA` enables the QA
pseudo-locale. Scripture text is not translated through this system. See
`tools/localization/README.md` and `tools/localization/GLOSSARY.md` for the
full workflow, schema rules, glossary/tone and what is still hardcoded.

## Project status

| | |
|---|---|
| **macOS** | Beta 1.1.3. Reader, study desk, word study, notes, plans with reminders, search, packs, TTS, sermon desk, Sparkle updates. |
| **Android** | Beta 1.1.3. Reader, study sheet, word study, notes, plans with reminders, search, packs, trails, glosses, tags/backlinks, parsing search, dictionary, topics, sermon desk, Markdown export, tablet side panel, in-app updates. |
| **Linux** | Preview 1.1.3. Reader with passage history and reference jump, study panel, search across installed translations with scopes, dictionary and topics, translation packs, and notes, highlights, bookmarks and Notebook from the same library, with red-letter words of Christ and verse share-card PNG export. On `main` for the next release: Settings, About/Support, persistent settings, Home cards (Verse for today, Jump Back In, quick actions), reading plans with Today's Reading, the sermon desk (templates, outline, Markdown export), notes Markdown export, chapter handouts (Markdown and PDF), JSON backup/import, read-aloud/TTS, an update check (manual or optional daily; opens GitHub Releases, never auto-installs), a welcome tour, Journey mark-card PNG export, and a menu bar with keyboard shortcuts and accessibility semantics (manual screen-reader check pending). |
| **Windows** | Preview 1.1.3 (early, unsigned). `Emmaus-1.1.3.msi` is attached to the 1.1.3 release and built from newer desktop code than the 1.1.3 Linux packages: the shared Compose desktop app with reading plans (no OS reminders), the sermon desk, Markdown/PDF notes and handout exports, JSON backup/import, share cards and Settings. Per-machine MSI install (`C:\Program Files\Emmaus`) with app data in `%LOCALAPPDATA%\Emmaus`; the Bible library is fetched or chosen on first run (not bundled); read-aloud/TTS is not available yet and there is no in-app update install. Unsigned, so SmartScreen warns. Installs and launches on Windows 10/11; expect early rough edges. |
| **iOS** | No iOS version, and none planned. An unsigned app cannot install on a real iPhone, and Emmaus is never store-signed. |
| **Sync** | Not built (planned): cross-device sync of notes, highlights and bookmarks between desktop and mobile — opt-in, end-to-end encrypted, never a required account. |

Emmaus is maintained by one developer. That is the honest reason features arrive
in order rather than all at once — and the reason contributions are genuinely
useful, not ceremonial.

## Roadmap

- [x] Linux desktop preview: reader, study panel, search, dictionary, topics, translation packs, notes, highlights, bookmarks and Notebook
- [x] Linux packages: `.deb`, `.rpm`, AppImage and tarball
- [x] Linux parity: red letters, verse share cards and Journey mark cards join Settings/About, Home cards, reading plans, the sermon desk, notes/handout exports, JSON backup/import, read-aloud/TTS, update check and welcome tour on `main` for the next release (release is a separate owner decision)
- [x] Signed Android sideload with in-app updates
- [x] Full-text search across all 42 translations on macOS
- [ ] Opt-in, end-to-end encrypted sync between desktop and mobile (notes, highlights, bookmarks) — never a required account.
- [ ] VoiceOver and TalkBack pass
- [x] Shrink the install: a compact core (204 MB in the packs-v2 rebuild) plus on-demand translation packs
- [ ] More public-domain translations, as licenses allow

Have a look at the [open issues](../../issues) — anything labelled
`good first issue` is scoped to be finishable in an evening.

Project policies: [Contributing](CONTRIBUTING.md) ·
[Code of Conduct](CODE_OF_CONDUCT.md) · [Security](SECURITY.md) ·
[Data licenses](DATA-LICENSES.md) · [License](LICENSE)

## Contributing

Contributions are welcome: code, translations, documentation, test reports,
accessibility fixes, and bug triage. Read [CONTRIBUTING.md](CONTRIBUTING.md)
first — it covers the build, the review process, and the rules that keep this
project healthy.

<a id="good-first-issues"></a>
**Good first issues:** indexing the eBible.org translations into the
macOS FTS table so the literal-scan fallback can be retired, Linux-friendly
scripts in `tools/`, accessibility labels, and extra tests around navigation
state.

## Data, licenses and attribution

The **code** is source-available under the
[PolyForm Noncommercial License 1.0.0](LICENSE): free for personal, church,
school, charity, and government use. Commercial use requires a
[paid licence](COMMERCIAL.md). It is **not open source**. The **name and icon**
are not covered by the licence; forks must use their own name. Outside
contributions require agreeing to the [CLA](CLA.md).

The **Scripture and reference data** come from many sources with their own terms.
Public-domain texts are unrestricted. Others require attribution — STEPBible
lexicons and morphology are CC BY 4.0, openbible.info cross-references are CC BY 4.0,
Brady Stephenson's BibleData (Hitchcock, Nave's) and the NEUU Bible Dictionary
Dataset (Easton, Smith) are CC BY 4.0, the Open Scriptures Strong's dictionaries
are CC BY-SA, Tyndale Open Study Notes are CC BY-SA, and the Yorumsuz Türkçe
Çeviri (YTC) is CC BY-ND 4.0 (verbatim redistribution with attribution). The app
displays the required notices.

Every source, license, and attribution string is documented in
[DATA-LICENSES.md](DATA-LICENSES.md). If you add a translation or dataset, you must
document it there in the same pull request.

## Privacy

Emmaus has no analytics, no crash reporting service, and no server. Notes,
highlights, bookmarks, and reading history live in a SQLite file in your app
support directory. The only network requests are: downloading the Bible library
on first run (Linux and the Windows preview) or a translation pack; checking for
an app update (on the Linux and Windows desktop previews, a read-only request to
GitHub Releases when you press **Check for updates**, or at most once a day if
you turn on the optional daily check, which is off by default; on Android it
checks the same GitHub Releases API, and on macOS Sparkle checks the signed
appcast); and opening a support or licence link in your browser when you
click it. No update is ever installed automatically, no personal data is sent,
and packs are verified by SHA-256 before they are opened.

## Support

Emmaus has no ads, accounts, or paid features. If it has been useful, you can
help cover hosting and pack storage — entirely optional, with no
effect on what you can use. See [SPONSORS.md](SPONSORS.md) for ways to support
the project.

## Acknowledgements

Emmaus stands on work done by others and given away freely: the
[STEPBible](https://github.com/STEPBible/STEPBible-Data) project at Tyndale House
Cambridge, [Open Scriptures](https://github.com/openscriptures),
[openbible.info](https://www.openbible.info/), [eBible.org](https://ebible.org/),
the [scrollmapper](https://github.com/scrollmapper/bible_databases) datasets,
[Brady Stephenson's BibleData](https://github.com/bradystephenson/bible-data),
and the [NEUU Bible Dictionary Dataset](https://github.com/neuu-org/bible-dictionary-dataset).

And to the translators, mostly unnamed, who did the work centuries before any of
us were born.

---
<p align="center">
  <a href="https://paypal.me/nordicnomad73">
    <img src="Resources/paypal-qr-smaller.png"
         alt="Donate to Emmaus through PayPal"
         width="200">
  </a>
  <br>
  <strong>Support Emmaus Development</strong>
  <br>
  <a href="https://paypal.me/nordicnomad73">Donate via PayPal</a>
</p>


<div align="center">

**Soli Deo gloria.**

</div>
