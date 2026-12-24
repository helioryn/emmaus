# Commentary expansion — source audit and plan (T-20261222-128)

Status: **Slice 1 audit + Slice A chosen works landed on the branch**
(`feat/T-20261222-128-commentaries`). Audit date: 2026-12-24.
Owner request: add public-domain Puritan divines, Spurgeon and Jonathan
Edwards, and Apostolic Fathers/Early Church resources, and make the Study desk
flow well rather than only adding rows.

This document records the licensing evidence, size estimates and verse-mapping
plan for every candidate. `DATA-LICENSES.md` is the user-facing licence record;
the table below is the engineering audit behind it.

## Hard licensing gates used

A work is bundled only when **all** of these hold:

1. The work is verifiably public domain (author died long ago and the edition
   was published before 1929, i.e. US public domain) or is CC-licensed with
   attribution preserved.
2. The download source clearly marks the licence (Free Use Bible API metadata
   or CrossWire SWORD module metadata checked on 2026-12-24), and the edition
   is identifiable.
3. Redistribution in the app (including the project's commercial-licence path)
   is permitted by the work's own terms.

What is **not** acceptable:

- **Monergism (monergism.com):** free to read/download for personal use is not
  a redistribution licence. Link-out only unless written permission is
  obtained. Nothing from Monergism is bundled, scraped or cached.
- CCEL formatted PDF/HTML files that carry their own "non-commercial copy /
  no modification" notice, even when the underlying historical work is public
  domain. Prefer a public-domain plain-text/XML/plain-JSON source where the
  underlying text is PD; otherwise link out.
- Journal articles unless CC-BY or another open-access licence; otherwise link
  to the DOI/publisher page.
- Modern copyrighted study notes or commentaries, or scraping sites whose
  terms forbid redistribution.

## Candidate audit

Body sizes below are the extracted, whitespace-cleaned text that
`tools/import_commentaries.py` would insert (measured from the Free Use Bible
API `complete.json` on 2026-12-24). JSON sizes are the compressed-in-format API
downloads; database growth is slightly higher because of row/page overhead
(measured library import: +57.3 MiB for Gill + Lightfoot).

| Candidate | Author (dates) | Edition / date | Licence evidence | Verse-mapped? | Entries | Body text | Verdict |
|---|---|---|---|---|---|---|---|
| **John Gill** (`john-gill`) | John Gill (1697–1771) | *An Exposition of the Old and New Testaments* (1746–1763) | PD; Free Use Bible API marks `https://creativecommons.org/publicdomain/mark/1.0/`; author d. 1771, pre-1929 | Yes, all 66 books, 1,189 chapters | 29,707 | 45.4 MB | **Chosen for Slice A** |
| **John Lightfoot** (`lightfoot`) | John Lightfoot (1602–1675) | *A Commentary on the New Testament from the Talmud and Hebraica* (Latin 1658–1674; English translation 1859) | PD; CrossWire `Lightfoot` module: "Distribution License Public Domain" (transcribed from philologos.org); Free Use API metadata points to that module | Yes, Gospels only (Matthew 1–27, Mark, Luke, John 1–16, 18–21; source lacks Matt 28 and John 17) | 849 | 1.7 MB | **Chosen for Slice A** |
| Adam Clarke (`adam-clarke`) | Adam Clarke (1760/1762–1832) | *Commentary and Critical Notes on the Bible* (1810–1826) | PD; CrossWire `Clarke` module: "Distribution License Public Domain" | Yes, all 66 books | 21,051 | 17.9 MB | Verified; **held back** — +~21 MB would take the bundled DB to ~319 MB; better in a future commentary study pack |
| John Calvin (`john-calvin`) | John Calvin (1509–1564) | Calvin Translation Society English texts (19th c.) | PD; API marks Public Domain Mark 1.0, CCEL identifies electronic texts as public domain | Yes, 48 books | 7,332 | 46.8 MB | Verified; not chosen — large (46.8 MB), and its longest entry (93,022 chars) exceeds the importer's 60,000-char cap, so it needs segmenting first |
| Keil–Delitzsch (`keil-delitzsch`) | C. F. Keil (d. 1888), F. Delitzsch (d. 1890) | 19th-century English translation | PD; API marks Public Domain Mark 1.0 | Yes, OT only (39 books) | 6,515 | 21.6 MB | Verified; not chosen this slice (OT only, +~22 MB) |
| Barnes (`barnes`) | Albert Barnes (1798–1870) | *Notes, Explanatory and Practical, on the New Testament* (19th c.) | PD; CrossWire `Barnes` module: "Distribution License Public Domain" | Yes, NT only (27 books) | 7,431 | 14.8 MB | Verified; not chosen this slice (NT only, +~15 MB) |
| Spurgeon, *Treasury of David* | C. H. Spurgeon (1834–1892) | 1869–1885 (Psalms only) | Underlying work is PD; CCEL hosts it (`https://www.ccel.org/ccel/spurgeon/treasury1.html` … `treasury6.html`) but CCEL's formatted PDF/HTML carries a non-commercial/no-modification notice | Needs segmentation: Psalms only, expository sections + quoted authors per psalm/verse | — | — | **Link-out only for now.** Not in Free Use Bible API. Bundle later only from a verified PD plain-text source with verse segmentation, or obtain permission for CCEL's files. |
| Jonathan Edwards | Jonathan Edwards (1703–1758) | Sermons and treatises (18th c.) | PD; CCEL has public-domain editions (`https://www.ccel.org/ccel/edwards`) | No — sermons/treatises, not a verse-by-verse commentary | — | — | **Link-out only / Slice C.** Belongs in the scripture-indexed sermon library; needs sermon-to-text indexing. |
| Puritan divines (Owen, Watson, Bunyan, Baxter, Matthew Poole) | 17th c. | e.g. CCEL `owen`, `watson`, `bunyan`, `baxter` pages | PD by age (d. 1600s); CCEL hosts editions | Mostly no — treatises/sermons; Poole's *Annotations* is verse-based but not in the Free Use API and needs parsing | — | — | **Link-out only for Slice A.** Poole's *Annotations* is the strongest next verse-mapped candidate if a clean PD structured source is found. |
| Apostolic Fathers / Ante-Nicene Fathers (ANF vol. 1) | Early Church; eds. Roberts & Donaldson, rev. Coxe (1885) | 1885; CCEL plain text lists `Rights: Public Domain` (`https://www.ccel.org/ccel/schaff/anf01.html`) | PD (1885 publication) | No — work-level texts, not verse-mapped (scripture references are incidental) | — | — | **Slice B.** Needs work-level entries/schema and a Study-desk Early Church library; do not bolt onto `commentaries` verse rows. Also J. B. Lightfoot's Apostolic Fathers translations (1869/1889) are PD (`https://www.ccel.org/ccel/lightfoot/fathers.html`) — different person from John Lightfoot above. |
| Monergism | — | — | No redistribution licence; personal use only | — | — | — | **Link-out only.** No scraping, no copying. |
| Journal articles | — | — | Only CC-BY/OA acceptable; otherwise DOI/publisher link | — | — | — | Not bundled. No article is needed for v1; link out if a future feature cites one. |

Also checked and rejected for this slice: `tsk` (Treasury of Scripture
Knowledge) is a cross-reference list rather than commentary and the app
already ships 344k cross-references; `dutkant`, `mak`, `rieger`, `dtn`, `family`,
`tfg`, `pnt`, `abbott`, `burkitt`, `catena`, `quotingpassages`, `spurious` are
either non-English, copyrighted/unknown, or small/partial without a clear win
for the requested libraries.

## Decision for Slice A

**Bundle John Gill and John Lightfoot.** They give a whole-Bible Puritan-era
exposition plus a Puritan Gospel commentary for the smallest sensible size:

- `Resources/bible.db` before: **238,071,808 bytes (227.0 MiB / 238 MB)**
- `Resources/bible.db` after: **298,176,512 bytes (284.4 MiB / 298 MB)**
- Delta: **+57.3 MiB (+25.3%)**; commentary rows 53,883 → 84,805:
  +29,707 Gill, +849 Lightfoot, and +366 missing chapter entries filled in
  four existing works because the new fetcher splits each work's `complete.json`
  (Geneva +15, Jamieson–Fausset–Brown +20, Scofield +325, Tyndale +6; Matthew
  Henry unchanged). Every work's row count now matches the API's advertised
  `totalNumberOfVerses`.
- Why not three: Adam Clarke is clean and verified, but its 17.9 MB of text
  adds ~21 MB more (≈319 MB total, +34%). Keeping the core under ~300 MB is
  the more conservative call for mobile installs. Clarke stays documented and
  can be enabled by adding `"adam-clarke"` to `WORKS` in
  `tools/fetch_commentaries.py` and rebuilding, or — preferred — in a future
  downloadable commentary study pack (the pack system already splits
  translations; a study pack would need attach/routing work on macOS/Android/
  desktop and a release asset).
- No truncation: the largest Gill/Lightfoot entries are well under the
  importer's 60,000-character cap (measured longest: Gill 20,680, Lightfoot
  29,728, Clarke 37,652; Calvin 93,022).
- Attribution strings for both are recorded in `DATA-LICENSES.md`, shown in
  the desktop Study desk reading pane, and added to the About/attribution text
  on desktop, Android and macOS. Tyndale Open Study Notes' existing CC BY-SA
  4.0 notice was corrected to include "Copyright © 2022 by Tyndale House
  Publishers" and the licence/source links.

## Verse mapping and segmentation plan

- Source shape: the Free Use Bible API chapter JSON contains `chapter.content`
  items of `type: "verse"` with an integer `number` and a `content` tree
  (`line_break`/`paragraph` → paragraph breaks, `heading` → line breaks).
- `tools/import_commentaries.py` maps each verse item to one
  `commentaries(work, book, chapter, verse_start, verse_end, body)` row.
  `verse_end` is the verse before the next entry in the chapter (clamped to the
  KJV chapter's last verse), so a note covers the verses up to the next note.
  This matches the existing five works and produces contiguous, non-overlapping
  ranges within a chapter for one work.
- Chosen works are already verse-indexed by the upstream edition, so no manual
  segmentation is needed. Checks done on import: entry count equals the API
  `totalNumberOfVerses` (Gill 29,707; Lightfoot 849); every row has
  `1 <= verse_start <= verse_end <= chapter last verse`; no body exceeds 60,000
  chars; gaps in the upstream text are left as gaps (Lightfoot Matt 28 and John
  17 are absent from the API data and are not invented).
- Follow-up segmentation work if Calvin/Clarke/Spurgeon are added later:
  - Calvin: split entries over 60,000 chars at paragraph boundaries before
    import; decide whether to keep or drop long introductions.
  - Clarke: same importer, no segmentation expected; enable only with a size
    decision or study pack.
  - Spurgeon *Treasury of David*: split each Psalm by its expository sections
    and quoted authors; map each section to the Psalm/verse it discusses (the
    source is not uniformly verse-numbered). Verify a PD plain-text source
    first.
  - Edwards / Puritans / Apostolic Fathers: prose works are not verse
    commentaries. Keep them as work-level resources (Slice B) or
    scripture-indexed sermons (Slice C) rather than forcing verse rows.

## How to rebuild deterministically

`data/raw/` and `Resources/bible.db` are gitignored; they are rebuilt from
upstream and never committed. From a clean clone:

```bash
bash tools_download.sh                # Bible texts, lexicons, cross-references
python3 tools/import_bible.py         # schema + core verses -> Resources/bible.db
python3 tools/import_free_bibles.py   # + public-domain translations
python3 tools/fetch_commentaries.py   # all WORKS -> data/raw/commentaries/<work>/
python3 tools/import_commentaries.py  # commentaries table -> Resources/bible.db
mv Resources/bible.db Resources/bible-full.db
python3 tools/build_packs.py --bundle-core Resources/bible.db
python3 tools/build_packs.py --verify
```

Notes:

- `tools/fetch_commentaries.py` uses each work's `complete.json` (when the API
  offers one) and splits it into the same per-chapter JSON files as before;
  existing files are kept, so reruns only fill gaps. Pass work ids as arguments
  (e.g. `python3 tools/fetch_commentaries.py john-gill lightfoot`) to fetch a
  subset. Missing upstream chapters are reported and left absent.
- `tools/import_commentaries.py` deletes the `commentaries` table rows and
  re-inserts every work in sorted directory/file order, then rebuilds the
  `comm_ref` index, runs `ANALYZE` and `VACUUM`. Rerunning the importer on the
  same raw tree gives the same row contents and counts (verified 2026-12-24:
  two runs both produced 84,805 rows with SHA-256
  `883a1cb11bf19d376fbf6bf6442176bdccfbeea10c4627838cd4a4b778268dc4` over the
  sorted `(work,book,chapter,verse_start,verse_end,body)` rows). The 366
  gap-fill entries come from the `complete.json` split; a very old per-chapter
  raw tree can be short by those entries, so a clean `data/raw/commentaries`
  tree (or re-fetching the affected works from `complete.json`) is required for
  the 84,805-row count.
- The rebuilt `bible.db` for v1.2.1 is published on the `packs-v3` prerelease
  and pinned in `DesktopLibrary.DOWNLOAD_URL` / `BIBLE_DB_SHA256` per the
  release checklist in `docs/PACKS.md` (277,270,528 bytes, SHA-256
  `cc7b37ea8364fdd6980c94e6c59bfb3b155ddaba27be6dc7644234c0db168147`).
- There is no schema migration: `commentaries` is unchanged; new works are
  rows with new `work` ids.

## Study desk UX v1 (desktop)

The Compose desktop Study desk (Linux and Windows previews; code under
`desktop/src/main/kotlin/com/btaylor/emmaus/desktop/DesktopStudyScreen.kt`)
adds a dedicated **Study desk** sidebar entry and upgrades the reader's Study
panel:

- **Library browse:** bundled works grouped by era (Reformation, Puritans,
  18th–19th century, Modern; Early Church reserved for Slice B), each row
  showing title, author + dates, a one-line description, note count and
  licence.
- **Reading flow:** verse header + verse text, the selected work's note, other
  works at the same verse as switch chips (keeps the verse), Previous/Next note
  buttons that skip gaps and cross chapters/books, and a Chapter overview list
  that jumps to any note in the chapter. Opening the Study desk from the
  reader's Study panel carries the selected verse and work.
- **Find:** search inside commentaries in the current work or all works,
  jump-by-reference at the top, and a persisted Recently read list
  (`settings.commentaryRecent` in `user.json`).
- **Standards:** 44dp minimum targets (`DesktopCommentary.MIN_TARGET_DP`),
  keyboard focus rings, selected/button semantics, accessible names, plain
  empty states for no library/no note/no matches, existing theme tokens and
  fonts, no animation (nothing to reduce).
- **Tests:** `DesktopStudyTest.kt` covers catalogue grouping/order, work
  selection, ranges, snippets, recent persistence/dedupe/cap, the 44dp target,
  navigation wiring and database queries (neighbours, ranges, chapter lists,
  scoped search) against a temporary SQLite library.
- **Screenshot:** `docs/screenshots/desktop-study-desk.png` renders the Study
  desk at John 3:16 in John Gill with the rebuilt library (headless Compose
  `ImageComposeScene`).

**Ports:** the full Study desk UI is desktop-only in this slice; Android's
`StudySheet` and macOS `StudyPanel` are separate UIs. Both platforms already
read the same `commentaries` table; the shared `CommentaryCatalog` is shipped
on Android (work names, order and attribution) and the macOS name map/About
notice is updated, so the new works display correctly there once the rebuilt
`bible.db` ships. Porting the Study desk layout (library groups, neighbour
navigation, chapter overview, find, recently read) to Android and macOS is the
next slice.
