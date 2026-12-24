# Chapter guides — source audit and data build (T-20261221-121 Slice C)

Status: **shipped for the desktop Study desk** (data + desktop screen).
Audit date: 2026-12-24.

The chapter guide feature is built entirely from human-written,
public-domain works. Nothing is generated or paraphrased by a model: the
importer extracts the authors' own text deterministically, cleans scan/page
furniture, and splits it into the sections the author already wrote.

## Hard gates used (same as the commentary audit)

A source is bundled only when all of these hold:

1. It is verifiably public domain (author died long ago and the edition was
   published before 1929, i.e. US public domain) or CC-licensed with attribution.
2. The download source clearly marks the licence/rights or is a library scan of
   a pre-1929 edition, and the edition is identifiable.
3. Redistribution in the app (including the project's commercial-licence path)
   is permitted by the work's own terms.

Not used: SermonCite's curated datasets, prose or assets; modern copyrighted
study notes; scraped sites without a redistribution licence.

## Chosen sources

| Source id | Work | Author (dates) | Edition / date | Licence evidence | What it supplies |
|---|---|---|---|---|---|
| `matthew-henry` | **Matthew Henry's Commentary** — *Exposition of the Old and New Testaments*, chapter introductions | Matthew Henry (1662–1714) | 1706–1710 | Public domain; Free Use Bible API marks CC Public Domain Mark 1.0 (`https://creativecommons.org/publicdomain/mark/1.0/`); already bundled in `commentaries` | `what_happens` (the chapter introduction) and `outline` (the author's own enumerated "I. … II. …" points) |
| `kidder-questions` | *Questions on the New Testament* | Daniel P. Kidder, ed. (1815–1891) | New York: Lane & Scott, 1850 | Public domain (published 1850; Internet Archive item `questionsonnewte00kidd`, Library of Congress digitised copy — "The Library of Congress is unaware of any copyright restrictions for this item") | `question` — the per-chapter study questions (1–5 per chapter, deterministic pick) |
| `hodgkin-christ-scriptures` | *Christ in All the Scriptures* | A. M. Hodgkin | 3rd ed. (eleventh thousand), London: Alfred Holness, 1909 | Public domain (published 1909, pre-1929; Internet Archive item `christinallscrip00hodguoft`, University of Toronto scan marked `NOT_IN_COPYRIGHT`) | `christ` — the book's chapter on Christ in that Bible book |
| `scofield` | *Scofield Reference Notes* — book introductions | C. I. Scofield (1843–1921) | 1917 edition | Public domain (CrossWire module licence: Public Domain); already bundled in `commentaries` | `timeline` — the book's own `DATE:` line for NT books where the 1917 edition has one |
| `openbible-crossrefs` | Bible Cross References (`cross_references.txt`, 2024-11-04) | openbible.info | 2024-11-04 | CC BY 4.0, `https://creativecommons.org/licenses/by/4.0/`; already bundled as `cross_refs` | `Connections` in the UI — the top cross-reference targets for the chapter, queried live from the bundled table |

Attribution strings shown in the app footer and recorded in `DATA-LICENSES.md`:

- Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain.
- Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.
- A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain.
- C. I. Scofield, Scofield Reference Notes (1917 edition), public domain.
- Cross references from www.openbible.info (CC BY 4.0).

## Candidates checked and rejected (or deferred)

| Candidate | Why not in v1 |
|---|---|
| **J. M. Freeman-style "Christ in the book" notes** | The brief suggested J. M. Freeman; no clean digitised public-domain copy with a verifiable edition page was found. Hodgkin (1909) covers the same "Christ in every book" need from a verifiable archive.org scan, so it was used instead. |
| **R. A. Torrey, *The Bible and How to Study It*** | Method book, not per-chapter material; nothing to map to chapters. |
| **"The New Testament for Learners"** (Oort, Hooykaas & Kuenen, 1900) | Historical-critical textbook; no per-chapter question/answer list; not used. |
| **James B. Crane, *The Scripture Teacher and Practical Question Book*** (1860) | Per-chapter questions and answers, but the only scan (Google Books OCR) is too degraded to ship readable text. Dropped rather than ship garbled prose. |
| **"Questions on the Old Testament with Notes"** (1859) | Questions with answers, but organised in ~80 lessons that each cover a block of chapters; it also includes the Apocrypha. Not per-chapter, so not used. **OT chapters have no questions in v1.** |
| **Eliza R. Snow, *Bible Questions and Answers for Children*** (1881) | Confessionally specific content (LDS distinctives); unsuitable as a general Bible study guide. |
| **G. W. Bush, *Scripture Questions* / *Questions and Notes*** (1829–1833) | Per-chapter questions only (no answers) and volume-by-volume; OCR availability partial. Deferred. |
| **James M. Gray, *Christian Workers' Commentary*** (1915) | Sections are whole-book blocks, not 1,189 chapters; questions are discussion prompts only. Deferred. |
| **SermonCite / modern study guides** | Not public domain; not copied or referenced. |

## Deterministic extraction rules

All rules are pure text/punctuation handling; no wording is rewritten.

### Matthew Henry (`what_happens`, `outline`)

- Source: `data/raw/commentaries/matthew-henry/<BOOK>-<chapter>.json`, field
  `chapter.introduction` (already fetched by `tools/fetch_commentaries.py`).
- Whitespace is collapsed to single spaces; text is otherwise verbatim.
- `outline`: for each introduction that contains an increasing Roman-numeral
  sequence `I.`, `II.`, `III.` … starting at I and at least two points long,
  the points are split out (`detail` = "I", "II", …; `body` = the point text).
  This recovers the author's own chapter outline (1,073 chapters). Chapters
  without an enumerated outline keep just `what_happens`.

### Kidder (`question`)

- Source: `data/raw/chapter-guides/kidder_1850_djvu.txt` (pinned SHA-256,
  downloaded by `tools/fetch_chapter_guides.py`).
- The scan is split into its 27 New Testament books by the book title lines
  (all 27 present); page headers (`QUESTIONS ON …`) and page numbers are
  dropped; words hyphenated across lines are re-joined.
- Chapter headings are found with a case-insensitive, OCR-loose pattern that
  accepts the scan's `Chap.`, `ChAp.`, `Chap,`, `Uhap.` and `t.-HAP.` forms,
  and OCR-damaged Roman numerals are normalised (`Ill`→III, `IT`→II, `IY`→IV,
  `YI`→VI, `YIII`→VIII, `XYI`→XVI, `XYII`→XVII, `XXYII`→XXVII, `XI Y`→XIV =
  John 14). Lower-case numerals are inline printed cross-references
  (`Chap, xxii, 3.`, `Chap, vi, 5.`) and are not chapter headings. A heading
  must be followed by a verse heading, chapters must be monotonically
  increasing within a book, and a repeated heading never replaces an
  already-seen chapter (duplicate text is ignored). Philemon, 2 John, 3 John
  and Jude have no printed chapter heading in the scan and are treated as
  chapter 1 (they are single-chapter books).
- Each verse heading (the one after a chapter heading, or an inner heading
  such as `18-25.` or `12, 13.`) becomes the question's stored `detail` range
  (`"18-25"`). OCR digit variants are read: `1-T`→1-7, `2-G`→2-6, `7-1 G`→
  7-16, `1-1 V`→1-17, `T— 18`→7-18, `10-1 7`→10-17, `6-1 1`→6-11, `22-2 7`→
  22-27, `5-*7`→5-7, `1*7-23`→17-23, leading `-1-6.`→1-6. Inline printed
  cross-references that name a book and a lower-case Roman chapter
  (`Exod. xxxiv, 28-35.`, `Gal. i, 18-22.`, `1 Cor. v, 3, 4.`) are not verse
  headings: they do not change the range, and are stripped from the start of
  a question when the scan placed them after a question mark. The printed
  questions are the author's own; the 1850 book prints **no answers** — the
  app's "Show passage" reveal shows the Scripture verses the question's
  heading points to.
- Range repair: every parsed range is checked against the chapter's KJV verse
  count (read from the `verses` table). A reversed or out-of-range end is
  repaired deterministically from the next printed heading's start
  (`end = next_start - 1`) or, when there is none, clamped to the chapter's
  last verse; if no valid range results the group's questions are dropped.
  This turns `5-1.` before `8-12.` into 5-7, `17, 3 8.` before `19.` into
  17-18, and `21-38.` in Acts 14 (28 verses) into 21-28. Every stored
  question has a non-null `detail`, and no range exceeds the chapter.
- End-of-chapter questions printed without their own verse heading inherit
  the last printed range in the chapter; the app reveals that passage.
- Questions are kept when they end in `?` or an OCR `!` (normalised to `?`),
  are 10–140 characters, use ordinary punctuation, and have at least two
  words. Obvious scan damage is filtered (stray symbols, single upper-case
  letters, fused camelCase words such as `didJesus`). **This is OCR text and
  some noise remains in shipped questions**, for example `What did Paxil
  mean by his hemg free-born?`, `What does Paul saj of his own religious
  experience?`, and fused `1 What ...` question marks. No wording is corrected
  or paraphrased.
- At most **5** questions per chapter are stored; when a chapter has more,
  evenly spaced indices `round(i*(n-1)/4)` are taken (deterministic, spans the
  whole chapter). Coverage after the repair pass: **260 of 260** NT chapters
  have questions (1,270 rows; 247 chapters have 5, four have 4, three have 3,
  four have 2, and two — Revelation 12 and 16 — have 1 after filtering). OT
  chapters have none in v1 (documented above).

### Hodgkin (`christ`)

- Source: `data/raw/chapter-guides/hodgkin_1909_djvu.txt` (pinned SHA-256).
- Front matter/TOC, contents and index are skipped; the body starts at
  `II. CHRIST IN THE PENTATEUCH` and stops at the index table.
- Recognised book headings: the numbered OT headings (`1. Genesis` …
  `19. Malachi`, skipping the section introductions like `4. The Six Books of
  Kings` and `7. The Minor Prophets`; `Ezra` lost its number in the scan and is
  matched by its `Ezra.` heading run), then the NT headings (`Matthew` …
  `Revelation`, with `The Gospels` ending the OT section). In the 1909 text
  the author treats 1 & 2 Corinthians, 1 & 2 Thessalonians, 1 & 2 Timothy,
  1 & 2 Peter and 2 & 3 John together, so both books in each pair share that
  chapter's text.
- Running page headers (`… CHRIST IN ALL THE SCRIPTURES`, `CHRIST IN THE
  HISTORICAL BOOKS 93`, `CHRIST IN HIS LIFE ON EARTH 223`, OCR variants
  `CHEIST`/`CHKIST`, …) and bare page numbers are dropped; line-break hyphens
  are re-joined; paragraphs keep the scan's blank-line breaks. Coverage: **all
  66 books**. This is also OCR text: some scan noise ships verbatim, for
  example the lower-case sub-headings (`christ, the son of god, the divine
  friend`, `christ the lamb of god`) and the OCR heading `CHKIST OUK KEEPER`
  in Jude. No wording is corrected or paraphrased.

### Scofield (`timeline`)

- Source: `data/raw/commentaries/scofield/<BOOK>-1.json`, the `DATE:` field of
  the book introduction (`Book Introduction - …`).
- Values are cleaned of line wraps and trimmed to whole sentences up to 300
  characters (`…` only when a single sentence is longer than the cap), so the
  date statement stays verbatim. Coverage: **24 books** — the NT Gospels
  (Matthew has no book introduction in the API data and is therefore absent),
  Acts, most Epistles and Revelation. **OT books have no structured DATE line
  in this edition**, and no other verified public-domain structured date table
  was found for v1; their Timeline section is simply absent until a verified
  source is added.

### Connections (live query, not stored)

- `DesktopBible.chapterConnections()` groups the bundled `cross_refs` rows for
  the chapter by target passage, sums `votes`, excludes targets inside the
  same chapter, and returns the top six ordered by score then reference.
  Bundled `cross_refs` already cover all 1,189 chapters.

## Sections the app shows

| Section | Data | v1 status |
|---|---|---|
| What happens | `chapter_guides` → `what_happens` (Matthew Henry) | 1,155 / 1,189 chapters (34 chapters have no introduction in the bundled API text) |
| Outline | `chapter_guides` → `outline` (Matthew Henry's points) | 1,073 chapters |
| Trip-ups | — | **No verified public-domain per-chapter source in v1**; the section is omitted until one is sourced (no invented content) |
| Connections | live `cross_refs` query (openbible.info, CC BY 4.0) | all 1,189 chapters with cross-references |
| Thought | — | **Not provided by the chosen public-domain works**; omitted rather than invented |
| Questions | `chapter_guides` → `question` (Kidder, 1850) | 260 / 260 NT chapters, 1,270 rows, 1–5 per chapter; "Show passage" reveal loads the verse range from the installed translation |
| Timeline | `book_guides` → `timeline` (Scofield 1917 DATE) | 24 NT books (book-level, shown on every chapter of the book) |
| Christ in this book | `book_guides` → `christ` (Hodgkin 1909) | all 66 books (book-level) |

## Data and size

Built by `tools/import_chapter_guides.py` (`--dry-run` prints the digest only):

- `chapter_guides`: **6,100** rows — 1,155 `what_happens`, 3,675 `outline`,
  1,270 `question`.
- `book_guides`: **90** rows — 66 `christ`, 24 `timeline`.
- `guide_sources`: **5** rows (the attribution table shown in the UI footer).
- Rows digest (SHA-256 over sorted rows, deterministic):
  `b28c805a4a3c8339256c1a8cd7430cc1df55a9cae2289ef0efffee3c117de725`
  (re-running the importer on the same raw tree prints the same digest and
  writes identical rows).
- Size: on the 238 MB local test library the import grew the file by
  **+3,244,032 bytes (+3.24 MB, +1.4%)** (238,071,808 → 241,315,840 bytes,
  including the `VACUUM` of the existing file); re-running the importer on
  the same tree rewrites the same rows with a +0 byte delta. On the 537 MB
  full library the same tables added +3,268,608 bytes (+3.27 MB). The rebuilt
  v1.2.1 shipping core (`bible.db`, 277,270,528 bytes) includes them; the
  compact core is small enough to keep them in `bible.db` rather than a
  separate pack.
- `Resources/bible.db` is gitignored and is not committed; a release rebuild
  picks the tables up through the usual rebuild order below. `tools/build_packs.py`
  lists the three new tables in `REFERENCE_TABLES`, so `--bundle-core` and
  `--verify` keep them in the shipping library.

## How to rebuild deterministically

```bash
bash tools_download.sh                         # base library sources
python3 tools/import_bible.py                  # schema + core verses
python3 tools/import_free_bibles.py
python3 tools/fetch_commentaries.py            # includes matthew-henry, scofield
python3 tools/fetch_chapter_guides.py          # Hodgkin 1909 + Kidder 1850 (pinned SHA-256)
python3 tools/import_commentaries.py
python3 tools/import_chapter_guides.py         # chapter_guides, book_guides, guide_sources
mv Resources/bible.db Resources/bible-full.db
python3 tools/build_packs.py --bundle-core Resources/bible.db
python3 tools/build_packs.py --verify
python3 tools/test_chapter_guides.py           # extractor + licence/attribution tests
```

The importer refuses to run if either fetched text's SHA-256 differs from the
pinned value, and validates every row (book/chapter bounds, known source id,
non-empty body, ≤5 questions, non-null question ranges bounded by the
chapter's KJV verse count) before writing. Stray out-of-range commentary
files from the API are skipped, not renumbered: the current Free Use Bible API
serves `matthew-henry/ISA-68.json` (Isaiah 58's introduction filed as chapter
68 of the 66-chapter book), and `matthew_henry_rows` bounds every file by
`books.chapters`. `tools/build_packs.py` fails with an explicit message if a
pre-chapter-guide library is missing the three tables. The tables are
dropped and recreated on each run, then `ANALYZE` and `VACUUM` run, matching
`import_commentaries.py`.

## UI (desktop Study desk)

- Sidebar entry **Chapter guides** (`DesktopScreen.GUIDES`), keyboard reachable
  like every sidebar row.
- Book picker (all 66 books) and chapter picker; the selected chapter's guide
  renders What happens, Outline, Questions (with a 44dp "Show passage" reveal
  that loads the verse range from the installed translation), Timeline,
  Christ in this book and Connections (tap opens the reader at the passage).
- Attribution footer lists the exact source attribution strings above (and
  the openbible.info CC BY 4.0 credit when Connections are shown).
- Empty states: a chapter with no guide rows shows the localized "no guide
  yet" message; Trip-ups/Thought are omitted until a verified source provides
  them; sections without data are not rendered.
- Localized labels (en, es, pt-BR, fr, de) via the shared string tables.

## Not in this slice

- Android and macOS ports: the data tables are in the shared library and the
  `CommentaryCatalog`-style model/strings can be ported directly. Remaining
  work: Android `ChapterGuides.kt` + `ChapterGuidesScreen.kt` + `BibleDb`
  queries + `AppViewModel`/`MainActivity` wiring; macOS
  `ChapterGuides.swift` + `ChapterGuidesView.swift` + `Database.swift`
  queries + `RootView`/sidebar wiring.
- Trip-ups and Thought sections (needs a verifiable public-domain per-chapter
  source; none found in this audit).
- Old Testament questions (see rejected candidates) and OT timeline dates.
- Downloadable pack packaging: the tables are small enough to stay in core.
