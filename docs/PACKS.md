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
| `Resources/bible.db` core | **277 MB** | Reference library + KJV, BSB, HEB, GRK |
| 50 packs | **428 MB** | One file per catalogue pack; all hashes verified |
| Core + packs | **705 MB** | Full library has 1,569,969 verses across 53 translations |

These are the local rebuilt outputs. The public `packs-v2` release still serves
the previous 39-pack set for 42 translations; the new 50-pack set and rebuilt
core have not been published. User-facing copy and download URLs continue to
describe the currently published assets until the owner approves an update.

The core is dominated by reference data, not text:

| Table | MB |
|---|---|
| commentaries | 116 |
| verses (core translations) | 62 |
| interlinear | 26 |
| strongs + occurrences | 24 |
| search tables | 19 |
| cross-references | 8 |
| chapter guides | 2 |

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

The application release process is owner-run. GitHub Actions are disabled for
this repository, so maintainers build and verify each artifact locally before
uploading assets. Keep `packs-v2` as the translation-pack release; keep
`packs-v1` online for app releases up to 1.1.x. The existing `packs-v3` release
contains an older full `bible.db` and remains the desktop download target until
a rebuilt library is approved and published.

The local rebuild in this checkout has 53 translations, 1,569,969 verses,
84,813 commentary rows, and 6,100 chapter-guide rows. Its compact core is
277,274,624 bytes with SHA-256
`5afb5404fdd1c1ebf2b5a1d8980c9d0b36e4da737811f84f278f15b81e127041`.
It has not been published. Before any approved release, run
`tools/verify_release_db.py`, `tools/build_packs.py --verify`, and the platform
checks, then update release assets, checksums, and the desktop pin together.

The Android and macOS apps bundle the core database inside the app (or use the
core produced locally by `tools/build_packs.py` for a core-only build) and never
download it. The desktop first-run flow is the only core downloader. It fetches
the existing `packs-v3/bible.db` asset and verifies its SHA-256 pin, failing
closed on a missing pin or mismatch.

### Release checklist: update the `bible.db` pin

Whenever `bible.db` is rebuilt or republished, update both constants in
`desktop/src/main/kotlin/com/btaylor/emmaus/desktop/DesktopLibrary.kt` in the
same change, before releasing:

1. `DOWNLOAD_URL` — point at the approved release asset. Avoid
   `/releases/latest/` so the asset remains stable.
2. `BIBLE_DB_SHA256` — copy the asset's 64-character SHA-256 from
   `SHA256SUMS-X.Y.Z.txt` (or the GitHub release asset digest) so the desktop
   downloader fails closed if the asset changes unexpectedly.

The current desktop pin targets `releases/download/packs-v3/bible.db`,
277,270,528 bytes, SHA-256
`cc7b37ea8364fdd6980c94e6c59bfb3b155ddaba27be6dc7644234c0db168147`. The local
rebuilt core above has a different hash and must not replace this pin until the
new asset is approved and published.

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
- **In-app download:** packs download from GitHub Releases, which needs the
  `INTERNET` permission. Serve from a versioned URL, verify the hash, and
  never execute anything from the pack. Emmaus is never store-distributed,
  so there is no store asset-delivery channel.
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
5. **Distribution** — GitHub release assets. No store channel, by policy.

## Risks

- **Query routing is the whole feature.** Every read that filters
  `translation = ?` must select the right attached database, or users see
  “chapter unavailable” for installed packs.
- **Schema drift.** Bump `meta.schema` and refuse packs with a different number.
- **Storage.** A user with all packs uses the same space as today; the gain is
  for people who read a few translations.
- **Support load.** “Download failed / wrong file” is a new failure mode; the
  hash check and a clear error message are part of the feature.
