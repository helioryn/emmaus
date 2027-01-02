# Tools

Helper scripts used to build or maintain repository assets. They are run by
hand, not by the app builds, unless noted.

## App icon

All Emmaus icon assets are generated from one source artwork:

- `tools/icon-master.png` — owner-chosen modern icon (2026-12-22): a deep
  espresso-brown rounded tile, a cream open Bible with subtle page lines, and a
  golden winding path rising from the spine to a bright golden flame. Bold
  simple shapes that stay legible at 48px.
  1024×1024 opaque render; the white margin/shadow outside the tile is cropped
  away by the generator.

Regenerate every derived icon with:

```bash
python3 tools/make_icons.py
```

The script uses only the Python 3 standard library (no Pillow/ImageMagick), so
it runs on Linux and macOS alike. It crops the rounded tile out of the master,
applies an anti-aliased rounded-square mask matching the previous icon
geometry (4.3 % transparent margin, corner radius 190 on the 936px tile), and
resizes with Lanczos-3. Do not edit the derived files by hand.

Outputs:

| File | Platform / use | Size and format |
|---|---|---|
| `Resources/AppIcon.icns` | macOS bundle (`build_app.sh` copies it; `EmmausApp.swift` sets the Dock icon) | ICNS with PNG chunks `icp4`–`ic14` (16, 32, 64, 128, 256, 512, 1024 and @2x aliases) |
| `Resources/AppIcon.iconset/icon_*.png` | Local Xcode/iconset output (gitignored, not committed) | 16–1024 PNG |
| `Resources/AppIcon-1024.png` | Local reference render (gitignored, not committed) | 1024 PNG |
| `android/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` | Android legacy launcher icon | 48/72/96/144/192 PNG with transparent corners |
| `android/app/src/main/res/mipmap-{...}/ic_launcher_foreground.png` | Android adaptive-icon foreground (`mipmap-anydpi-v26/ic_launcher.xml`) | 108/162/216/324/432 opaque full-bleed tile background + emblem; the tile background inside the inner square is edge-clamped outwards so the 108dp layer has no seams. Emblem content stays within ~34dp radius of centre (inside the 33-36dp visible mask), centred for circle/squircle masks. Background colour is `@color/ic_launcher_background` (`values/colors.xml`, `#27140B`; inert because the foreground is opaque) |
| `docs/play/icon-512.png` | App icon, also used as the AppImage icon (`desktop/package_linux.sh` copies it to `emmaus.png`) | 512 PNG, rounded tile with transparent corners |
| `desktop/src/main/resources/icon.png` | Linux jpackage icon (`iconFile` in `desktop/build.gradle.kts`) and the Compose window icon (`Main.kt`) | 512 PNG, rounded tile with transparent corners |
| `desktop/src/main/resources/icon.ico` | Windows jpackage/MSI icon (`iconFile` in `desktop/build.gradle.kts`) and the Compose window icon on Windows | Multi-size ICO (16, 24, 32, 48, 64, 128, 256), PNG-compressed entries |

`desktop/build.gradle.kts` also points macOS jpackage at
`../Resources/AppIcon.icns`.

Not generated here:

- `android/app/src/main/res/drawable/ic_notification.xml` is a separate
  notification vector, unchanged.
- Android 13 themed-icon `<monochrome>` layer is not set yet (the adaptive icon
  has background + foreground only).
- Website favicons/social images live in the `helioryn-web` repository and are
  updated separately.

Platform builds that display the icon natively (macOS `.app`/Dock, Windows MSI, Android launcher masks) still need an on-device visual
check in addition to the local Forge checks.

## Commentaries

`tools/fetch_commentaries.py` downloads the public-domain / CC commentary works
listed in `WORKS` from the Free Use Bible API
(`https://bible.helloao.org/api/c/`) into `data/raw/commentaries/<work>/`
(one JSON file per chapter; a `complete.json` volume is split into chapters
when the API offers one, and existing files are kept). Pass work ids to fetch a
subset:

```bash
python3 tools/fetch_commentaries.py                # all shipped works
python3 tools/fetch_commentaries.py john-gill lightfoot
```

`tools/import_commentaries.py` rebuilds the `commentaries` table in
`Resources/bible.db` from every directory under `data/raw/commentaries`, then
recreates the `comm_ref` index, runs `ANALYZE` and `VACUUM`. It is
deterministic for a given raw tree (rows are deleted and inserted in sorted
work/chapter order). The importer maps each verse item's `verse_start` to the
verse before the next note (clamped to the KJV chapter's last verse).

Licence evidence, per-work attribution, candidate audit and the rebuild order
(including `build_packs.py --bundle-core`) are in
[`docs/commentary-expansion.md`](../docs/commentary-expansion.md) and
[`DATA-LICENSES.md`](../DATA-LICENSES.md). Do not add a work without recording
its source, edition, licence evidence and attribution there first.

## Chapter guides

The chapter guides (T-20261221-121 Slice C) are built from public-domain works
only:

- `tools/fetch_chapter_guides.py` downloads the two scanned books whose text
  is not already in `data/raw/`: A. M. Hodgkin, *Christ in All the Scriptures*
  (3rd ed., 1909) and Daniel P. Kidder, *Questions on the New Testament*
  (1850), both from Internet Archive, into
  `data/raw/chapter-guides/`. Both downloads are verified against a pinned
  SHA-256 and skipped when the file already matches.
- `tools/import_chapter_guides.py` builds the `chapter_guides`, `book_guides`
  and `guide_sources` tables in `Resources/bible.db` from:
  - Matthew Henry's chapter introductions (`data/raw/commentaries/matthew-henry`),
  - Scofield's book-introduction `DATE:` lines (`data/raw/commentaries/scofield`),
  - the two fetched texts above.
  It only cleans whitespace/page furniture and splits the authors' own text;
  it never paraphrases. OCR-damaged Kidder chapter headings and verse ranges
  are normalised monotonically, ranges are bounded by each chapter's KJV verse
  count (repaired from the next heading or clamped to the last verse), inline
  printed cross-references are not treated as headings, and stray out-of-range
  commentary files (the API's `matthew-henry/ISA-68.json`) are skipped, not
  renumbered. Re-running on the same raw tree prints the same rows digest and
  rewrites the same rows. `--dry-run` parses and validates without touching the
  database; `--raw`/`--db` override the paths.

```bash
python3 tools/fetch_commentaries.py matthew-henry scofield   # prerequisite raw text
python3 tools/fetch_chapter_guides.py
python3 tools/import_chapter_guides.py
python3 tools/test_chapter_guides.py                         # extractor + licence tests
```

`tools/build_packs.py` copies the three new tables into the core library
(`REFERENCE_TABLES`). Sources, editions, licence evidence, coverage, rejected
candidates and rebuild order are in
[`docs/chapter-guides-sources.md`](../docs/chapter-guides-sources.md) and
[`DATA-LICENSES.md`](../DATA-LICENSES.md).

## Release database check

`tools/verify_release_db.py` opens a release `bible.db` read-only and fails
unless it is a valid SQLite library (`PRAGMA quick_check` ok) with the
chapter-guide, commentary, verse and translation tables the apps expect
(`chapter_guides` ≥ 6,000 rows, `book_guides` ≥ 60, `guide_sources` ≥ 1,
`commentaries` ≥ 50,000, plus non-empty `verses` and `translations`). Run it as a
local pre-release check against the library selected for packaging
so an old library without the guide tables cannot be packaged by mistake:

```bash
python3 tools/verify_release_db.py Resources/bible.db
python3 tools/test_release_db.py
```

## Android APK signer check

Before approving a sideload APK, provide the expected sideload certificate
digest independently as `EMMAUS_APK_CERT_SHA256` and run:

```bash
tools/verify_android_apk.sh path/to/Emmaus.apk
```

The helper verifies the APK signature and requires one signer whose SHA-256
matches the configured digest. Keystore passwords belong in environment
variables, never Gradle `-P` arguments.
