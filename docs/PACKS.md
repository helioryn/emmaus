# On-demand translation packs

Status: **splitter and macOS, Android and Linux desktop runtimes landed.** The
apps open the core plus any packs in their packs folder, import them from
Settings and route every translation-specific read. Shipping builds bundle the
four bundled texts and fetch the rest from the `packs-v2` release.

## Why

The app bundle is ~460 MB because every translation ships in one SQLite file.
Splitting it lets a first install carry only the core library and fetch a
translation when it is wanted.

Measured on the current library (`python3 tools/build_packs.py`):

| Piece | Size | Contents |
|---|---|---|
| `core.db` | **190 MB** | Reference library + KJV, HEB, GRK |
| 39 packs | **275 MB** | One file per remaining translation, 3.7–21.9 MB each |
| Total | 465 MB | Same verses as `bible.db` (1,226,542), all hashes verified |

The core is dominated by reference data, not text:

| Table | MB |
|---|---|
| verses (all translations) | 266 |
| commentaries | 54 |
| search (FTS4) | 59 |
| interlinear | 27 |
| strongs + occurrences | 22 |
| cross-references | 13 |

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
`meta` table records `schema`, `translation` and `built`.

## Build and verify

```bash
python3 tools/build_packs.py            # writes dist/packs/ (4 seconds)
python3 tools/build_packs.py --verify   # counts + sha256
python3 tools/build_packs.py --bundle-core Resources/bible.db   # shipping core (KJV, BSB, HEB, GRK)
```

The shipping `Resources/bible.db` is a compact core: reference tables and
metadata for every translation, plus verses and search rows for the four bundled
texts (KJV, BSB, HEB, GRK). `--bundle-core` rebuilds it from `bible-full.db`.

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

`manifest.json` carries the size, verse count and SHA-256 for every pack. The
files are plain public URLs, so both apps can download them with no account and
no server of ours. `packs-v1` stays online for releases up to 1.1.x; a future
pack set gets a new tag (`packs-v3`); the manifest URL is the only constant the
apps need.

The apps do not download the core database: it ships inside the app, or is
produced locally by `tools/build_packs.py` for a core-only build.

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
