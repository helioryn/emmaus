# KJV, TR and Byz provenance audit (pre-release)

**Task:** T-20261224-188 (follow-up to T-101 / PR #95) · **Date:** 2026-12-24
**Status as of 2026-12-31:** KJV, TR and Byz all use eBible.org public-domain USFM. The KJV importer no longer uses the CrossWire-marked files described in the historical audit below.

> **Update — 2026-12-31:** KJV was re-sourced from eBible.org `eng-kjv2006`.
> Its public-domain USFM preserves Strong's numbers and red-letter markup,
> but contains no morphology tags. KJV morphology is no longer present in the
> KJV token and occurrence rows. The audit below records the prior source risk.
>
> **Earlier update — T-20261224-189 (2026-12-24):** TR and Byz are imported from
> eBible.org public-domain USFM (`grctr`, `grcmt`); scrollmapper's `TR.json` /
> `Byz.json` are no longer downloaded or read.

This note records what `tools/import_bible.py` actually reads from the three
scrollmapper files whose per-source READMEs carry non-public-domain labels
(KJV **GPL**; TR and Byz **CC BY-NC-SA 4.0**), what upstream sources they match,
and the safe options before the next release. The summary table is in
[DATA-LICENSES.md](../DATA-LICENSES.md#scripture-translations).

## Historical importer sources before 2026-12-31

| Raw file (from `scrollmapper/bible_databases`) | What `tools/import_bible.py` reads | Where it ends up |
|---|---|---|
| `sources/en/KJV/KJV.json` | Historical book/chapter counts and plain KJV text | Replaced by eBible KJV USFM |
| `sources/en/KJV/KJV-osis.json` | Historical Strong's, morphology, red-letter and heading markup | Replaced by eBible KJV USFM; morphology is not in the replacement source |
| `formats/json/TR.json` **(historical; before T-20261224-189)** | Plain accentless Greek verse text only (`load_scroll("TR","TR")`), no longer downloaded or read | replaced by eBible `grctr_usfm.zip` (see Resolution) |
| `formats/json/Byz.json` **(historical; before T-20261224-189)** | Plain accentless Greek verse text only (`load_scroll("Byz","BYZ")`), no longer downloaded or read | replaced by eBible `grcmt_usfm.zip` (see Resolution) |

Since T-20261224-189, `tools_download.sh` fetches
`data/raw/ebible/grctr_usfm.zip` and `data/raw/ebible/grcmt_usfm.zip` from
`https://ebible.org/Scriptures/`, and `tools/import_bible.py` parses those USFM
zips for `TR` / `BYZ` instead of the two scrollmapper JSON files.

`tools/import_bible.py` does not read scrollmapper's `TR-osis.json` /
`Byz-osis.json` or any of their scripts. The scrollmapper repository `LICENSE`
is MIT, but that covers scrollmapper's own code/packaging; each per-source folder
states its own label:

- `sources/en/KJV/README.md`: **License: GPL** (title: *KJV: King James
  Version (1769) with Strongs Numbers and Morphology and CatchWords*).
- `sources/grc/TR/README.md`: **License: Creative Commons: BY-NC-SA 4.0**
  (title: *TR: Textus Receptus (1550/1894)*).
- `sources/grc/Byz/README.md`: **License: Creative Commons: BY-NC-SA 4.0**
  (title: *Byz: The New Testament in the Original Greek: Byzantine Textform
  2013*).

(Checked read-only on 2026-12-24 against `raw.githubusercontent.com/scrollmapper/bible_databases/master`.)

## KJV (text + Strong's/morphology/red letters) — main finding

**The KJV-osis file is the CrossWire KJV SWORD module, not an independent Open
Scriptures build.** Evidence:

- The scrollmapper KJV title matches the CrossWire **KJV** module Description
  (*King James Version (1769) with Strongs Numbers and Morphology and
  CatchWords*), and the JSON has the CrossWire/OSIS shape (`<w>`, `<q
  who="Jesus">`, `<divineName>`, `<catchWord>`, `eID="..."`).
- The file carries `lemma.TR:` attributes and `morph="robinson:..."` tags. Those
  are the 2023 CrossWire KJV **v3.1** update that integrated Dr Maurice
  Robinson's Greek NT/TR data into the OSIS source (see the module's
  `History_2.11` / `History_3.1` in `mods.d/kjv.conf`).

Upstream licence evidence (read-only, 2026-12-24):

- CrossWire KJV module `mods.d/kjv.conf`
  (`https://www.crosswire.org/ftpmirror/pub/sword/raw/mods.d/kjv.conf`):
  - `DistributionLicense=GPL`
  - About: "It is in this spirit that we in turn offer the KJV2003 Project text
    freely for any purpose. Any copyright that might be obtained for this effort
    is held by CrossWire Bible Society © 2003-2023 and CrossWire Bible Society
    hereby grants a general public license to use this text for any purpose."
  - It also notes that the Strong's numbers come from The Bible Foundation (OT)
    and the KJV2003 Project at CrossWire (NT), with formatting markup from
    Michael Paul Johnson / eBible.org, and that "the rights to the base text are
    held by the Crown of England" (the KJV text itself is public domain in most
    jurisdictions; the UK Crown position is a separate caveat).
- CrossWire module page `ModInfo.jsp?modName=KJV` shows the same About text and
  **Distribution License: GPL**.

**Risk.** The KJV text is public domain, but the Strong's tagging, morphology,
red-letter markup, catchwords and the derived `occurrences` table are the parts
that come from the CrossWire KJV module. Its machine-readable licence field says
**GPL**, while its prose About grants use "for any purpose". Emmaus code is
PolyForm Noncommercial 1.0.0 and offers a paid commercial licence
(`COMMERCIAL.md`); relying on a GPL-labelled data file for bundled data without
written clarification is a genuine release risk. The `occurrences` concordance
and KJV word-study features are derived from this markup, so it is not just the
KJV verse text that would be affected.

**Safe options, in order of cost:**

1. **Ask CrossWire (and record the answer).** Request written confirmation that
   the KJV module text and markup may be used under the About grant without GPL
   obligations, or that `DistributionLicense` should be corrected. No data
   change; keep the reply in this repo and update `DATA-LICENSES.md`.
2. **Re-source KJV text + Strong's + red letters from eBible `eng-kjv2006`
   (public domain).** `https://ebible.org/Scriptures/eng-kjv2006_usfm.zip`
   (checked 2026-12-24) has `\w ...|strong="H01254"\w*`, `\wj` red-letter
   markup and `\add`, and eBible marks it Public Domain
   (`https://ebible.org/eng-kjv2006/`). It has **no morphology**, so this would
   drop the KJV morphology tags (and change Strong's details/occurrences),
   requiring a rebuild, `occurrences`/token verification and app tests. Not a
   trivial same-PR swap.
3. Keep the CrossWire KJV file and document an owner-accepted risk decision if
   option 1 cannot be obtained before the release.

**Recommendation:** do not ship an unreviewed GPL-labelled data file; resolve
with option 1 before the release, and fall back to option 2 if CrossWire does
not confirm. **Flagged to the owner as a real release-blocker risk.**

## TR and Byz (Greek text) — secondary finding

**Status: resolved by T-20261224-189.** The two scrollmapper files are no
longer downloaded or imported; see Resolution below. The rest of this section
is the original T-20261224-188 audit, kept for history.

**What is used (at audit time).** Only the plain accentless verse text of
`TR.json` (7,957 non-empty verses) and `Byz.json` (7,949 non-empty verses) is
imported; the app does not take Strong's, morphology or markup from these
files.

**Upstream position.** The underlying editions are public domain:

- **TR** — Textus Receptus (1550/1894 family; Stephanus/Scrivener). Public
  domain by age. eBible `grctr` ("The Greek Textus Receptus New Testament with
  manuscript annotations by Adam Boyd", Public Domain, 7,957 verses,
  `https://ebible.org/grctr/`,
  `https://ebible.org/Scriptures/grctr_usfm.zip`) and eBible `grcbyz` (1904
  Patriarchal Greek NT, Public Domain) are PD sources.
- **BYZ** — Robinson–Pierpont Byzantine Textform. eBible `grcmt`
  ("Robinson-Pierpont 2018 edition", Public Domain, 7,957 verses,
  `https://ebible.org/grcmt/`,
  `https://ebible.org/Scriptures/grcmt_usfm.zip`) is a PD source.

**Text comparison (2026-12-24, read-only):**

- `Byz.json` vs eBible `grcmt` USFM after stripping accents/punctuation/markup
  and normalising final sigma: **~93% identical characters** (7,398 of 7,949
  verses); remaining differences are eBible markup quirks and editorial
  `omit`/variant markers (e.g. `γη 1093 N-NSF` bare tag lines in the USFM). It
  is the same Robinson–Pierpont family; eBible's USFM writes non-final `σ`
  where scrollmapper normalises to final `ς`.
- `TR.json` vs eBible `grctr` after stripping accents/punctuation: **~69%
  identical**; the differences are largely movable-nu/orthographic forms
  (e.g. scrollmapper `εγεννησεν` where eBible prints `εγεννησε`) plus the
  eBible manuscript annotations. Same Textus Receptus family, not byte-identical
  editions.

**Risk.** The scrollmapper file READMEs label TR and Byz **CC BY-NC-SA 4.0**:
the **NC** term conflicts with `COMMERCIAL.md`/paid commercial licensing, and
**SA** could be argued to attach to the derived `bible.db` if the label is
treated as valid. Because the underlying Greek texts are public domain, the
exposure is lower than KJV, but the file as downloaded carries an explicit
NC-SA label and should not be left undocumented before a release.

**Safe options:**

1. **Re-source TR and BYZ from eBible `grctr` (PD) and `grcmt` (PD)** — both are
   public domain and already available as USFM/zip. This changes displayed text
   (accents are present in `grctr`; `grcmt` uses non-final sigma and `omit`
   markers to clean), so it needs an importer change, a `bible.db` rebuild,
   accent/verse-count checks and pack verification. This is more than a
   download URL swap but is a contained follow-up.
2. Keep the current scrollmapper text and record the maintainer's justification
   (public-domain underlying text) plus owner acceptance of the NC-SA label
   risk in `DATA-LICENSES.md`/this file.

**Recommendation:** schedule the eBible PD re-source (option 1) as a small
pre-release task; if the owner chooses to keep the current files, record that
decision explicitly. At minimum, do not describe the current downloads as
simply "public domain" without noting the scrollmapper label (already updated
in `DATA-LICENSES.md`).

## Resolution (TR/Byz re-sourced from eBible public domain, T-20261224-189)

**Sources and licence evidence (read-only checks, 2026-12-24).**

- **TR — eBible `grctr`**: `https://ebible.org/grctr/`,
  `https://ebible.org/grctr/copyright.htm`,
  `https://ebible.org/Scriptures/grctr_usfm.zip` (787,928 bytes; zip entries
  dated 2026-12-07; page generated 8 Dec 2026 from source files dated 7 Dec
  2026). Metadata page: *"The Greek Textus Receptus New Testament with
  manuscript annotations by Adam Boyd"*, **Public Domain**, *"Manuscript
  comparison footnotes dedicated to the Public Domain by Adam Boyd. The Greek
  Textus Receptus New Testament is firmly in the Public Domain due to its
  age."* Embedded `copr.htm` says Public Domain; `translations.csv` row
  `grctr`: `Redistributable=True`, `Copyright=public domain`,
  `license=Public Domain`, `NTbooks=27`, `NTchapters=260`, `NTverses=7957`,
  `shortTitle=Textus Receptus`, `sourceDate=2026-12-07`. The USFM introduction
  (`01-INTgrctr.usfm`) describes the collation of Stephanus 1550, Elzevir
  1624 and Scrivener 1881, ed. Robert Adam Boyd, September 2022.
- **BYZ — eBible `grcmt`**: `https://ebible.org/grcmt/`,
  `https://ebible.org/grcmt/copyright.htm`,
  `https://ebible.org/Scriptures/grcmt_usfm.zip` (866,795 bytes; zip entries
  dated 2026-12-07; page generated 7 Dec 2026 from source files dated 12 Dec
  2025). Metadata page: *"The Greek New Testament according to the Byzantine
  Text form. Robinson-Pierpont 2018 edition"*, translated by Maurice A.
  Robinson and William G. Pierpont, **Public Domain**, *"This public domain
  Bible translation is brought to you courtesy of eBible.org."* Embedded
  `copr.htm` says Public Domain; `translations.csv` row `grcmt`:
  `Redistributable=True`, `Copyright=public domain`, `license=Public Domain`,
  `NTbooks=27`, `NTchapters=260`, `NTverses=7957`,
  `shortTitle=Greek Majority Text NT`, `sourceDate=2024-01-11`.

**eBible format quirks and deterministic handling.**

- The USFM zips also carry front matter (`00-FRT`, `01-INT`), `\id`, `\h`,
  `\toc*`, `\mt*`, intro/book abbreviations; files are read in sorted name
  order and books mapped by their `\id` USFM code (`USFM_CODES`), never by
  position. The NT files are 27 per zip (Matthew–Revelation; book numbers
  40–66 in `bible.db`).
- **grctr** has accents/punctuation, `\w ... |strong="G…"\w*` word markup,
  `\f + \fr … \ft …\f*` manuscript-comparison footnotes (343 footnotes) and
  `\q1`/`\p`/`\m` continuation lines (576/27/13 lines; text continues the open
  verse). Footnotes are removed (not verse text); continuation lines are
  appended; the 14 trailing `\d` epistle subscriptions ("written to … from
  …") are excluded (the old scrollmapper `TR.json` had appended the Romans
  subscription in brackets to Romans 16:27).
- **grcmt** is unaccented and writes non-final `σ` everywhere (e.g. `υιοσ`),
  wraps most words in `\w ... |strong=… x-morph=…\w*`, and leaves occasional
  bare lemma/morphology tokens such as `γη 1093 N-NSF` or `OMIT`. Normalisation
  keeps only Greek letters, so those annotation tokens are dropped rather than
  imported. `grcmt` has no footnotes; it has 7,957 `\v` markers, four of which
  are empty (omitted verses: **Luke 17:36, Acts 8:37, Acts 15:34, Acts 24:7**).
  Empty verses are skipped (no invented text), giving 7,953 rows.
- **Mapping to the existing representation.** `tools/import_bible.py`
  (`normalise_greek_text` / `strip_ebible_markup` / `iter_ebible_greek_verses`)
  produces the same plain accentless lowercase Greek the library used before:
  strip USFM footnotes/cross-refs/figures, unwrap `\w` words, remove leftover
  tags; NFD-decompose and drop combining marks (accents, breathings, iota
  subscript), lowercase, keep only `α`–`ω`/final `ς` (punctuation, apostrophe
  elisions, digits and Latin lemma/morph codes become spaces), collapse
  whitespace, and normalise sigma to word-final `ς` (`σ` → `ς` at word end;
  any non-final `ς` → `σ`). Duplicate verse keys are not expected (zero found
  in either zip).
- **Before/after text comparison after normalisation.**
  - **TR:** 7,957 old and 7,957 new rows, same verse keys (27 books). 5,664
    of 7,957 verses (71.18%) are byte-identical to the old scrollmapper text
    (the audit's rough ~69% character estimate is consistent); 2,293 differ
    mainly by movable-nu / orthographic forms (`εγεννησε` in eBible vs
    `εγεννησεν` in scrollmapper) and by removing scrollmapper's inline
    annotation artefacts (`(15:6)` parenthetical references, `OMIT`, bare
    lemma numbers, duplicated variant words) — 48 old TR verses contained
    non-Greek artefact text. TR text is 5,524 chars / 10,366 UTF-8 bytes
    shorter.
  - **BYZ:** 7,949 old → 7,953 new rows (27 books; +4 rows). All 7,949 old
    keys are retained; 4 verses absent from old scrollmapper are added (John
    8:10, Romans 14:24–26). 7,385 of 7,949 shared verses (92.90%) are
    byte-identical to old (matching the audit's ~93%); remaining differences
    remove scrollmapper's 162 artefact verses (`OMIT`, lemma numbers,
    duplicated words) and apply the normalised spelling/sigma. Per-book counts
    change only in John (878 → 879) and Romans (430 → 433); BYZ text is 8,595
    chars / 14,926 UTF-8 bytes shorter.
- **Rebuild and determinism.** Full pipeline in a task worktree
  (`tools_download.sh` check all `KEEP`; `import_bible.py`;
  `import_free_bibles.py`; `import_commentaries.py`): core DB 230,907,904
  bytes with TR 7,957 / BYZ 7,953 rows and matching FTS `search` rows; full
  library 1,227,985 verses, 476,434,432 bytes (476.4 MB) across 42
  translations + 53,883 commentary entries. The pre-change
  `Resources/bible-full.db` was 475,926,528 bytes (475.9 MB), 1,195,483 verses
  and 41 translations; the +507,904-byte (+0.11%) full-DB difference includes
  unrelated free-bible cache updates in the rebuild (TUR added 31,059 verses;
  VUL 30,112 → 31,434; EPO 30,985 → 31,102), while TR/BYZ text itself is
  25,292 UTF-8 bytes shorter. Two independent pipeline runs produced
  byte-identical SQLite files: core SHA-256 `e7b528b0cdaf9839d483b28f5023293a5ead7054df9d09e09097d2f9d8009113`,
  full library SHA-256 `a50a78b90507ba82d328df06127532bf483fddc84d9f28b348d7dca7e607d2b3`.
- `translations` metadata for TR/BYZ now names eBible.org (`grctr` /
  `grcmt`) and Public Domain; `meta.sources` includes
  `eBible.org grctr/grcmt (TR/BYZ, public domain)`. Tests:
  `tools/test_import_bible.py` (synthetic USFM normalisation/parsing, plus
  built-library row-count/spot-verse/John 8:10/omitted-verse/source-string
  checks) and the existing desktop tests cover the change.

## Other notes

- `eastons.json` (garydavenport73, MIT) was fetched by `tools_download.sh` but
  never read by `import_bible.py`; its download was dropped in T-20261224-188
  and the row removed from `DATA-LICENSES.md`. Easton/Smith come from NEUU and
  Hitchcock/Nave's from BibleData (both CC BY 4.0 attributed in-app).
- `openbible.info` wording was aligned to **CC BY 4.0** in in-app copy and
  `meta.sources`; the `cross_references.txt` header itself says
  `#www.openbible.info CC-BY`, and the site licence is CC BY 4.0.
- A rebuilt `bible.db` records the corrected attribution/licence string in
  `meta.sources` (`tools/import_bible.py`) including eBible.org for TR/BYZ; the
  release build should be rebuilt after this change so the database carries the
  NEUU/BibleData CC BY 4.0 and eBible TR/BYZ notices.

## Resolution: KJV re-sourced from eBible

The importer now reads `data/raw/ebible/eng-kjv2006_usfm.zip`, fetched from
`https://ebible.org/Scriptures/eng-kjv2006_usfm.zip`. eBible identifies the
1769-standardized KJV and its Strong's encoding as Public Domain. The USFM also
contains `\\wj` red-letter markup, `\\add` additions, and `\\nd` divine-name
markers; it has no morphology tags. Emmaus retains Strong's lookup, red-letter
display and word occurrences. KJV-specific morphology was removed from the
occurrence data; Greek and Hebrew morphology remain sourced from STEPBible.

This removes the CrossWire module's GPL metadata from the KJV source path. eBible
notes a separate UK Crown printing/import restriction; its public-domain status
applies outside the UK. The app's direct distribution is not geofenced.

The source archive SHA-256 is
`66d1480f2ce891547d0006cde812eafca759876d74d928b161770475a1e2e56e`. The new
source yields 31,102 verses across 66 books, 349,308 Strong's-tagged word
tokens, 2,028 red-letter verses and 325,980 deduplicated occurrence rows; it
produces no KJV morphology tags.
The 1769 source differs in punctuation, divine-name casing, paragraph marks and
Psalm superscriptions from the previous file; the importer carries Psalm
superscriptions into verse 1 as heading tokens.

`tools_download.sh` fetches the official archive; `tools/import_bible.py`
parses it and derives the `occurrences` table from its Strong's tags. The full
library must be rebuilt after the source change, then `tools/verify_release_db.py`
and the pack verifier run before a release.

## Status before release

1. **KJV GPL-tagged markup:** resolved in the importer by switching to eBible
   `eng-kjv2006`; no CrossWire clarification is required for the shipped source.
2. **KJV morphology:** removed from KJV occurrence data because the public-domain
   source has no morphology. This is documented product behavior.
3. **TR/BYZ NC-SA label:** resolved in T-20261224-189 by re-sourcing from eBible
   `grctr`/`grcmt` (both Public Domain); no scrollmapper TR/Byz text is
   downloaded or imported.
