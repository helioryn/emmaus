# On-demand translation packs

Status: **splitter done, runtime integration not landed.** The apps still open the
single `bible.db`. This document is the design and the measured groundwork.

## Why

The app bundle is ~460 MB because every translation ships in one SQLite file.
Splitting it lets a first install carry only the core library and fetch a
translation when it is wanted.

Measured on the current library (`python3 tools/build_packs.py`):

| Piece | Size | Contents |
|---|---|---|
| `core.db` | **190 MB** | Reference library + KJV, HEB, GRK |
| 38 packs | **270 MB** | One file per remaining translation, 3.7–21.9 MB each |
| Total | 460 MB | Same verses as `bible.db` (1,195,483), all hashes verified |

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
```

The splitter runs entirely in SQLite (`CREATE TABLE … ; INSERT … SELECT`), so it
is fast and does not load the text into Python.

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
2. **macOS attach + table routing** — read packs from Application Support; test
   against a core-only build in `dist/`.
3. **Pack management UI** — list installed/available, import from file, delete.
4. **Android attach + same UI**, then a core-only APK (≈40 MB + core compression).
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
