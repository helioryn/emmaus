# On-demand translation packs

Status: **splitter and macOS, Android and Linux desktop runtimes landed.** The
apps open the core plus any packs in their packs folder, import them from
Settings and route every translation-specific read. Shipping builds bundle the
four bundled texts and fetch the rest from the `packs-v4` release.

## Why

Before on-demand packs, the app bundle was ~460 MB because every translation
shipped in one SQLite file. Splitting it lets a first install carry only a
compact core and fetch a translation when it is wanted.

Measured on the current library (`python3 tools/build_packs.py`):

| Piece | Size | Contents |
|---|---|---|
| `core.db` | **312 MiB** | Reference library + KJV, BSB, HEB, GRK |
| 74 packs | **558 MiB** | One file per remaining translation; largest is 25 MiB |
| Total | **870 MiB** | Same 2,347,041 verses as the full library; all hashes verified |

The core contains 93,349 verses for the four bundled translations, 119,810
commentary rows, 6,100 chapter guides, and 90 book guides. The full local
library contains 78 translation records and 2,347,041 verses.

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

The pinned shipping core is tracked as `Resources/bible.db` with Git LFS. Install
Git LFS before cloning, or run `git lfs pull` after `git pull`. To regenerate
the library from upstream sources instead, the importers write the full library
to `Resources/bible.db`; move it to `Resources/bible-full.db` before splitting:

```bash
bash tools_download.sh
python3 tools/import_bible.py
python3 tools/import_free_bibles.py
python3 tools/fetch_commentaries.py
python3 tools/import_commentaries.py
python3 tools/fetch_chapter_guides.py
python3 tools/import_chapter_guides.py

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

## Hosting and release preparation

The 1.3.0 pack catalog is built locally and configured for these GitHub Release
asset URLs:

```
https://github.com/helioryn/emmaus/releases/download/packs-v4/manifest.json
https://github.com/helioryn/emmaus/releases/download/packs-v4/<CODE>.db
```

The manifest records each pack's size, verse count, SHA-256, licence and
attribution. The 74 translation packs total 585,383,936 bytes. The matching
compact library is 327,544,832 bytes, SHA-256
`07dab549aec1490292bdadeeb1d3fa632a31a7406a1233ccba2f05e300530bb1`.
These v1.3.0 assets have not been published. Until the owner approves a release,
the configured `packs-v4` URLs will not resolve.

Forge-0 is the project's only CI system. Before any release, run
`sh scripts/forge ci --full` on a machine with the required macOS, Android and
desktop toolchains, then build the platform artifacts locally and review the
checksums. After explicit owner approval, create the `packs-v4` prerelease and
upload `Resources/bible.db`, `dist/packs/manifest.json`, and all
`dist/packs/<CODE>.db` files. Create the versioned app release and upload the
approved platform builds and checksum file manually. Do not dispatch a GitHub
Actions workflow; none is used by this project.

The Android and macOS apps bundle the core database inside the app (or use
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

For v1.3.0 the pinned asset is configured as
`releases/download/v1.3.0/bible.db`. The rebuilt library is 327,544,832 bytes,
SHA-256
`07dab549aec1490292bdadeeb1d3fa632a31a7406a1233ccba2f05e300530bb1`;
`BIBLE_DB_SHA256` is pinned to this digest, and `DOWNLOAD_URL` stays on the
v1.3.0 asset (owned by T-20261230-001). The asset is not published yet; the pin
must match the file uploaded by the owner.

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
