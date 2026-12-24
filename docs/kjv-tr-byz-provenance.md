# KJV, TR and Byz provenance audit (pre-release)

**Task:** T-20261224-188 (follow-up to T-101 / PR #95) · **Date:** 2026-12-24
**Status:** audit and recommendation only — no data was re-sourced in this PR.

This note records what `tools/import_bible.py` actually reads from the three
scrollmapper files whose per-source READMEs carry non-public-domain labels
(KJV **GPL**; TR and Byz **CC BY-NC-SA 4.0**), what upstream sources they match,
and the safe options before the next release. The summary table is in
[DATA-LICENSES.md](../DATA-LICENSES.md#scripture-translations).

## What Emmaus imports from each file

| Raw file (from `scrollmapper/bible_databases`) | What `tools/import_bible.py` reads | Where it ends up |
|---|---|---|
| `sources/en/KJV/KJV.json` | Book/chapter counts; plain KJV verse text when its length is within 15% of the OSIS plain text (`build()`, lines ~485–531) | `books`, and the KJV rows of `verses` / `search` |
| `sources/en/KJV/KJV-osis.json` | OSIS markup: words (`<w lemma="strong:...">`), Strong's numbers, morphology (`morph="robinson:..."` / `strongMorph:...`), red letters (`<q who="Jesus">`), italics (`<transChange>`), headings (`<title>`), divine-name casing, and the `occurrences` rows built from the word tokens (`build()`, lines ~513–540) | `verses.tokens`, `verses.has_red` (KJV), `occurrences` |
| `formats/json/TR.json` | Plain accentless Greek verse text only (`load_scroll("TR","TR")`, lines ~756–758) | `verses` / `search` for translation `TR` |
| `formats/json/Byz.json` | Plain accentless Greek verse text only (`load_scroll("Byz","BYZ")`) | `verses` / `search` for translation `BYZ` |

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

**What is used.** Only the plain accentless verse text of `TR.json` (7,957
non-empty verses) and `Byz.json` (7,949 non-empty verses) is imported; the app
does not take Strong's, morphology or markup from these files.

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

## Other notes

- `eastons.json` (garydavenport73, MIT) was fetched by `tools_download.sh` but
  never read by `import_bible.py`; its download was dropped in T-20261224-188
  and the row removed from `DATA-LICENSES.md`. Easton/Smith come from NEUU and
  Hitchcock/Nave's from BibleData (both CC BY 4.0 attributed in-app).
- `openbible.info` wording was aligned to **CC BY 4.0** in in-app copy and
  `meta.sources`; the `cross_references.txt` header itself says
  `#www.openbible.info CC-BY`, and the site licence is CC BY 4.0.
- A rebuilt `bible.db` records the corrected attribution/licence string in
  `meta.sources` (`tools/import_bible.py`); the release build should be rebuilt
  after this change so the database carries the NEUU/BibleData CC BY 4.0 notice.

## Owner decision required before release

1. **KJV tagging (GPL label vs permissive About):** approve contacting CrossWire
   for written clarification, and/or approve re-sourcing KJV from eBible
   `eng-kjv2006` (PD) with the loss of morphology — **release-blocker risk**.
2. **TR/BYZ NC-SA label:** approve re-sourcing from eBible `grctr`/`grcmt` (PD)
   or accept the documented public-domain basis for the current text.
