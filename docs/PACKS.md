# On-demand translation packs

Status: **splitter and macOS, Android and Linux desktop runtimes landed.** The
apps open the core plus any packs in their packs folder, import them from
Settings and route every translation-specific read. Shipping builds bundle the
four bundled texts and fetch the rest from the `packs-v2` release.

## Why

Before on-demand packs, the app bundle was ~460 MB because every translation
shipped in one SQLite file. Splitting it lets a first install carry only a
compact core and fetch a translation when it is wanted.

Measured on the current library (`python3 tools/build_packs.py`):

| Piece | Size | Contents |
|---|---|---|
| `core.db` | **250 MB** | Reference library + KJV, HEB, GRK |
| 39 packs | **285 MB** | One file per remaining translation, 4.4–26.2 MB each |
| Total | 535 MB | Same verses as `bible.db` (1,227,985), all hashes verified |

The core is dominated by reference data, not text:

| Table | MB |
|---|---|
| verses (all translations) | 283 |
| commentaries | 116 |
| search (FTS4) | 62 |
| interlinear | 26 |
| strongs + occurrences | 23 |
| cross-references | 8 |

Making commentary a separate **study pack** would take the core to roughly
135 MB. That is a product choice, not a technical one.

## Files

```
core.db                 reference tables + verses/search for KJV, HEB, GRK
<CODE>.db               verses + search for one translation, plus meta
manifest.json           sizes, sha256, verse and index counts
```

Pack databases use the **same table names and columns** as the core
(`verses`, `search`), so the SQL is the same once the file is attached. A
`meta` table records `schema`, `translation` and `built`, and for packs built
from catalogue metadata also the translation's `name`, `short`, `language`,
`lang_code`, `year`, `license`, `attribution`, `source`, `direction` and
`source_url` (first URL in the attribution, when present). The meta row carries
the required attribution/licence notice with the pack itself.

## Build and verify

From a clean clone, the importers write the full library to
`Resources/bible.db`; move it to `Resources/bible-full.db` before splitting:

```bash
bash tools_download.sh
python3 tools/import_bible.py
python3 tools/import_free_bibles.py

mv Resources/bible.db Resources/bible-full.db
python3 tools/verify_vpl.py                        # exact TUR vs eBible VPL check
python3 tools/build_packs.py                       # writes dist/packs/ (4 seconds)
python3 tools/build_packs.py --verify              # counts + sha256 + pack meta
python3 tools/build_packs.py --bundle-core Resources/bible.db   # shipping core (KJV, BSB, HEB, GRK)
```

The shipping `Resources/bible.db` is a compact core: reference tables and
metadata for every translation, plus verses and search rows for the four bundled
texts (KJV, BSB, HEB, GRK). `--bundle-core` rebuilds it from `bible-full.db`.
`--verify` also checks each pack's licence/attribution metadata against the
source `translations` table and the manifest.

`--bundle-core` performs the full split before writing the shipping core, so on
a clean clone the separate `build_packs.py` call and the `--bundle-core` call
above split the library twice; calling `build_packs.py --bundle-core
Resources/bible.db` once and then `--verify` produces the same files in one
pass.

## Try the core-only macOS build

```bash
python3 tools/build_packs.py
EMMAUS_DB_SOURCE=dist/packs/core.db bash build_app.sh
open dist/Emmaus.app
```

It starts with KJV, Hebrew, Greek and the reference library. In Settings →
Offline translations, “Import pack…” adds any `dist/packs/<CODE>.db`; the
translation menu marks anything not installed, and choosing it explains where to
get it. Without rebuilding, the same files can be tested with:

```bash
EMMAUS_DB=dist/packs/core.db EMMAUS_PACKS=dist/packs .build/release/Emmaus
```

The env overrides exist for development only; a downloaded app uses
`~/Library/Application Support/Emmaus/packs`.

The splitter runs entirely in SQLite (`CREATE TABLE … ; INSERT … SELECT`), so it
is fast and does not load the text into Python.

## Hosting

The packs are published as GitHub Release assets on the `packs-v2` tag:

```
https://github.com/helioryn/emmaus/releases/download/packs-v2/manifest.json
https://github.com/helioryn/emmaus/releases/download/packs-v2/<CODE>.db
```

`manifest.json` carries the size, verse count, SHA-256, licence and attribution
for every pack. The files are plain public URLs, so the apps can download them
with no account and no server of ours. `packs-v1` stays online for releases up
to 1.1.x; translation packs stay on `packs-v2`; the manifest URL is the only
constant the apps need.

Publish `packs-v2` as a **prerelease**, so `/releases/latest` stays on the app
release (the Android updater keeps working) and include the rebuilt compact
`bible.db` so the release workflow can fetch it. The library rebuilt with the
full commentary (84,805 rows) and chapter-guide (6,100 rows) tables is
published on a new prerelease tag, **`packs-v3`**, carrying only `bible.db`
(277 MB, SHA-256 `cc7b37ea8364fdd6980c94e6c59bfb3b155ddaba27be6dc7644234c0db168147`).
v1.3.0 reuses this same library (it was first built for the superseded v1.2.1
prep):

```bash
cp Resources/bible.db dist/bible.db
gh release create packs-v3 --repo helioryn/emmaus --prerelease --target <approved-main-sha> \
  --title "Library v3 (Emmaus 1.3.0)" \
  --notes "Rebuilt Emmaus library: 42 translations, commentaries 84,805 rows, chapter guides 6,100 rows, TR/BYZ from eBible.org USFM. Translation packs remain on packs-v2; packs-v1 stays online for releases up to 1.1.x." \
  dist/bible.db
```

Then dispatch the v1.3.0 app release with `db_tag=packs-v3` explicitly. A
manual `workflow_dispatch` run is a dry run by default, so pass `dry_run=false`
to publish:

```bash
gh workflow run release.yml --repo helioryn/emmaus \
  -f tag=v1.3.0 -f db_tag=packs-v3 -f dry_run=false
```

The workflow defaults to the latest non-prerelease release, which is still
**v1.1.3** carrying the 204 MB library rebuilt for `packs-v2` (v1.2.0 is a
pre-release); passing `db_tag=packs-v3` explicitly is required for v1.3.0, and
`packs-v2` stays correct for earlier prerelease rebuilds. Preflight downloads
the resolved `bible.db` and runs `tools/verify_release_db.py`, failing with a
clear error if the library lacks the chapter-guide/commentary tables (the
v1.1.3 library is rejected this way). The release publishes the DMG, APK, four
Linux packages, `bible.db` and `SHA256SUMS-X.Y.Z.txt`; the checksum file lists
bare asset filenames (no `./` prefix) so the website asset checker can match
them.

The Android, macOS and iOS apps bundle the core database inside the app (or use
the core produced locally by `tools/build_packs.py` for a core-only build) and
never download it. The desktop first-run flow is the only core downloader: it
fetches the versioned `releases/download/v1.3.0/bible.db` asset and verifies it
against `DesktopLibrary.BIBLE_DB_SHA256` (failing closed on a missing pin or a
mismatch).

### Release checklist: update the `bible.db` pin

Whenever `bible.db` is rebuilt or republished, update both constants in
`desktop/src/main/kotlin/com/btaylor/emmaus/desktop/DesktopLibrary.kt` in the
same change, before releasing:

1. `DOWNLOAD_URL` — point at the new versioned release asset
   (`https://github.com/helioryn/emmaus/releases/download/vX.Y.Z/bible.db`);
   never use `/releases/latest/`.
2. `BIBLE_DB_SHA256` — copy the asset's 64-character SHA-256 from
   `SHA256SUMS-X.Y.Z.txt` (or the GitHub release asset digest) so the desktop
   downloader fails closed if the asset changes unexpectedly.

For v1.3.0 the pinned asset is `releases/download/v1.3.0/bible.db`, 277,270,528
bytes, SHA-256 `cc7b37ea8364fdd6980c94e6c59bfb3b155ddaba27be6dc7644234c0db168147`
(the `packs-v3` library, published as the v1.3.0 release's `bible.db`).

The desktop tests assert the URL and pin shape; a stale pin makes first-run
downloads fail with a checksum error instead of installing a different library.

## Runtime plan

### macOS (`BibleStore`)

1. Open `core.db` read-only as today.
2. Scan `~/Library/Application Support/Emmaus/packs/*.db`, read each pack's
   `meta`, and `ATTACH DATABASE … AS p_<CODE>`.
3. Route per translation:
   - `chapter`, `verseText`: `p_<CODE>.verses` when attached, `verses` otherwise.
   - FTS: `p_<CODE>.search` when attached.
   - The literal and folded fallbacks use the same table switch.
   - Reference queries (commentary, lexicon, cross-references) stay on the core.
4. `translations` keeps all rows; add `installed` from the attached set so the UI
   can offer “Download” instead of failing with “chapter unavailable”.

### Android (`BibleDb`)

`ATTACH DATABASE` works through `SQLiteDatabase.execSQL`; aliases behave the
same. Pack files live in `filesDir/packs` and are opened read-only. The rest of
the routing mirrors macOS.

### Installing packs

- **Sideload:** download `<CODE>.db` from the release, verify sha256, place it in
  the packs directory (or import through Settings).
- **Play:** Play Asset Delivery is the right channel eventually. For the first
  release, an in-app download from GitHub Releases is simpler and already needs
  the `INTERNET` permission. Serve from a versioned URL, verify the hash, and
  never execute anything from the pack.
- A pack is data only. There is no code loading and no signature requirement;
  the hash is the integrity check.

### Migration

- Existing installs keep their full `bible.db`; nothing disappears.
- New installs ship `core.db` and the manifest, then offer the packs.
- A user who already has the full database can delete it only after a core copy
  exists; the packs directory then becomes the source of truth.

## Phases

1. **Builder + manifest + verification** — done (`tools/build_packs.py`).
2. ~~macOS attach + table routing~~ — done: `PackStore`, per-translation routing
   in `BibleStore`, core-only app via `EMMAUS_DB_SOURCE`.
3. ~~Pack management UI~~ — done for macOS: Settings lists packs, imports `.db`
   files, removes them, opens the folder and rescans.
4. ~~Android equivalent~~ — done: `PackStore.kt`, routing in `BibleDb`, packs in
   `filesDir/packs`, import through the system file picker. Verified on a Pixel 8
   emulator with a core-only APK: Luther chapter loads, `Liebe` returns 200 hits,
   an uninstalled translation explains itself. Then: core-only APK distribution.
5. **Distribution** — GitHub release assets first, Play Asset Delivery later.

## Risks

- **Query routing is the whole feature.** Every read that filters
  `translation = ?` must select the right attached database, or users see
  “chapter unavailable” for installed packs.
- **Schema drift.** Bump `meta.schema` and refuse packs with a different number.
- **Storage.** A user with all packs uses the same space as today; the gain is
  for people who read a few translations.
- **Support load.** “Download failed / wrong file” is a new failure mode; the
  hash check and a clear error message are part of the feature.
