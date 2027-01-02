# Data licenses and attribution

Emmaus bundles a lot of material written by other people. This file records where
every piece came from, under what terms, and what a distributor must display.

**The application code is source-available under the PolyForm Noncommercial License 1.0.0 ([LICENSE](LICENSE)); commercial use requires a [paid licence](COMMERCIAL.md).** The data below is *not*
covered by that license; each source keeps its own terms. If you distribute a
build of Emmaus, or a fork, you must preserve the attributions listed here.

## Scripture translations

### Bundled — public domain

| Code | Translation | Source |
|---|---|---|
| KJV | King James Version (1769), with Strong's numbers and red letters; no KJV morphology tags | eBible.org `eng-kjv2006` USFM, **Public Domain outside the UK**; eBible notes the UK Crown printing/import restriction. The prior GPL-labeled CrossWire markup is no longer imported; details in [docs/kjv-tr-byz-provenance.md](docs/kjv-tr-byz-provenance.md) |
| BSB | Berean Standard Bible | berean.bible; dedicated to the public domain (CC0) |
| WEB | World English Bible | eBible.org / Michael Johnson |
| ASV | American Standard Version (1901) | eBible.org / public domain |
| YLT | Young's Literal Translation (1898) | eBible.org / public domain |
| TR | Textus Receptus (Stephanus 1550 / Elzevir 1624 / Scrivener 1881 collation, ed. Robert Adam Boyd) | eBible.org `grctr`, **Public Domain**, https://ebible.org/grctr/ — re-sourced from eBible PD USFM in T-20261224-189; scrollmapper's NC-SA-labelled `TR.json` is no longer used |
| BYZ | Byzantine Textform, Robinson–Pierpont 2018 edition | eBible.org `grcmt`, **Public Domain**, https://ebible.org/grcmt/ — re-sourced from eBible PD USFM in T-20261224-189; scrollmapper's NC-SA-labelled `Byz.json` is no longer used |
| VUL | Clementine Vulgate (1598) | public domain |
| ARB | Arabic Van Dyck | public domain |
| BBE | Bible in Basic English (1949) | eBible.org (`engBBE`) |
| DBY | Darby Translation (1890) | eBible.org (`engDBY`) |
| DRA | Douay-Rheims (1899) | eBible.org (`engDRA`) |
| GNV | Geneva Bible (1599) | eBible.org (`enggnv`) |
| MSB | Majority Standard Bible | eBible.org (`engmsb`) |
| RV | Revised Version (1885) | eBible.org (`eng-rv`) |
| WBT | Webster Bible (1833) | eBible.org (`engwebster`) |
| WMB | World Messianic Bible | eBible.org (`engwmb`) |
| CUVS / CUVT | Chinese Union Version, simplified / traditional (1919) | eBible.org (`cmn-cu89s`, `cmn-cu89t`) |
| RVR | Reina Valera (1909) | eBible.org (`spaRV1909`) |
| LSG | Louis Segond (1910) | eBible.org (`fraLSG`) |
| LUT | Luther Bible (1912) | eBible.org (`deu1912`) |
| VFL | World Portuguese Bible | eBible.org (`porbrbsl`) |
| RIV | Riveduta (1927) | eBible.org (`ita1927`) |
| SYN | Russian Synodal Bible (1876) | eBible.org (`russyn`) |
| HSV | Dutch Bible (1917) | eBible.org (`nld`) |
| KOR | Korean Bible (1910) | eBible.org (`kor`) |
| JPB | Japanese Freedom Bible | eBible.org (`jpnm`) |
| VIE | Vietnamese Bible (1923) | eBible.org (`vie1934`) |
| THA | Thai Freedom Bible | eBible.org (`thafb`) |
| UKR | Ukrainian Bible (Kulish, 1871) | eBible.org (`ukr1871`) |
| RON | Romanian Bible (1924) | eBible.org (`ron1924`) |
| CEP | Czech Kralická Bible (1613) | eBible.org (`ces1613`) |
| SRP | Serbian Bible (1868) | eBible.org (`srp1868`) |
| MYA | Burmese Common Language Bible | eBible.org (`mya`) |
| EPO | Esperanto Bible | eBible.org (`epo`) |
| HAW | Hawaiian Bible (1868) | eBible.org (`haw1868`) |
| HAT | Haitian Creole Bible (1985) | eBible.org (`hat`) |
| PES | Old Persian Version (1895) | eBible.org (`pesOPV`) |
| HEB2 | Modern Hebrew Bible | eBible.org (`heb`) |
| HRV | Croatian Bible (Šarić) | eBible.org (`hrv`) |
| DIO | Diodati 1885 | eBible.org (`ita1885`) |
| SBL | Biblia Libre Latinoamericano | eBible.org (`spabll`) |
| FOB | French Ostervald 1996 | eBible.org (`fra_fob`) |
| ASVB | American Standard Version Byzantine Text | eBible.org (`engasvbt`) |

eBible.org distributes these texts with a per-translation license statement in
`translations.csv`; each one above is marked there as public domain. The importer
at `tools/import_free_bibles.py` reads from `https://ebible.org/Scriptures/`,
and the core importer (`tools/import_bible.py`) fetches the Greek TR/BYZ USFM
files (`grctr_usfm.zip`, `grcmt_usfm.zip`) from the same host. TR/BYZ licence
evidence and source versions are recorded in
[docs/kjv-tr-byz-provenance.md](docs/kjv-tr-byz-provenance.md).

### Packs — openly licensed

| Code | Translation | License | Obligation |
|---|---|---|---|
| TUR | Yorumsuz Türkçe Çeviri (YTC), Turkish (eBible.org `turytc`) | **CC BY-ND 4.0**, https://creativecommons.org/licenses/by-nd/4.0/ | © 2023-2025 İsmail Serinken and eBible.org, CC BY-ND 4.0. Source: https://ebible.org/turytc/. Redistribute the verse text verbatim only — do not change its words or punctuation; keep this copyright, source and licence notice with any copy or pack. |
| HIN | Hindi Indian Revised Version (IRV), eBible.org `hin2017` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/hin2017/. Preserve attribution and share-alike terms. |
| BEN | Bengali Indian Revised Version (IRV), eBible.org `benirv` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/benirv/. Preserve attribution and share-alike terms. |
| TAM | Tamil Indian Revised Version (IRV), eBible.org `tam2017` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/tam2017/. Preserve attribution and share-alike terms. |
| TEL | Telugu Indian Revised Version (IRV), eBible.org `tel2017` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/tel2017/. Preserve attribution and share-alike terms. |
| MAL | Malayalam Indian Revised Version (IRV), eBible.org `mal` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/mal/. Preserve attribution and share-alike terms. |
| KAN | Kannada Indian Revised Version (IRV), eBible.org `kanirv` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/kanirv/. Preserve attribution and share-alike terms. |
| MAR | Marathi Indian Revised Version (IRV), eBible.org `mar` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/mar/. Preserve attribution and share-alike terms. |
| GUJ | Gujarati Indian Revised Version (IRV), eBible.org `guj2017` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/guj2017/. Preserve attribution and share-alike terms. |
| PAN | Punjabi Indian Revised Version (IRV), eBible.org `pan` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/pan/. Preserve attribution and share-alike terms. |
| ORY | Oriya Indian Revised Version (IRV), eBible.org `ory` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/ory/. Preserve attribution and share-alike terms. |
| ASM | Assamese Indian Revised Version (IRV), eBible.org `asmfb` | **CC BY-SA 4.0** | © 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. Source: https://ebible.org/asmfb/. Preserve attribution and share-alike terms. |

The eleven Indian Revised Version texts above were added from eBible.org USFM
sources in the 1.3.0 fix pass. eBible.org's translation detail pages identify
Bridge Connectivity Solutions as the copyright holder and CC BY-SA 4.0 as the
licence. Their required notices are stored in the translation catalogue and
each generated pack's metadata/manifest.

### More openly licensed full Bibles (added T-20261230-003)

Twenty-one more full-Bible texts from eBible.org USFM, verified against
`translations.csv` on 2027-01-01 (full Protestant canon with 39 OT + 27 NT
books, `Redistributable=True`, no non-commercial term). Licence and copyright
match each eBible.org details page; the notice below is stored in the
translation catalogue, each pack's meta/manifest, and the About/attribution
text.

| Code | Translation | eBible id | License |
|---|---|---|---|
| BNC | Bengali Open Contemporary Version | `benobcv` | CC BY-SA 4.0 |
| TEO | Telugu Open Contemporary Version | `telotsa` | CC BY-SA 4.0 |
| MAO | Marathi Open Contemporary Version | `marc` | CC BY-SA 4.0 |
| KNO | Kannada Open Contemporary Version | `kanokcv` | CC BY-SA 4.0 |
| URD | Urdu Indian Revised Version (IRV) | `urd` | CC BY-SA 4.0 |
| NPI | Nepali Unlocked Literal Bible | `npiulb` | CC BY-SA 4.0 |
| CCBS / CCBT | Chinese Contemporary Bible (simplified / traditional) | `cmncbs` / `cmncbt` | CC BY-SA 4.0 |
| TGL | Tagalog Unlocked Literal Bible | `tglulb` | CC BY-SA 4.0 |
| CEB | Cebuano Unlocked Literal Bible | `cebulb` | CC BY-SA 4.0 |
| SWA | Swahili Open Contemporary Version (Neno) | `swhonen` | CC BY-SA 4.0 |
| HAU | Hausa Common Language Bible | `hausa` | CC BY-SA 4.0 |
| YOR | Yoruba Open Contemporary Bible | `yor` | CC BY-SA 4.0 |
| IBO | Igbo Open Contemporary Bible | `ibo` | CC BY-SA 4.0 |
| SHO | Shona Common Language Bible 2017 | `sna` | CC BY-SA 4.0 |
| SLT | Schlachter Bible 1951 | `deu1951` | CC BY 4.0 |
| ULB | Unlocked Literal Bible | `engULB` | CC BY-SA 4.0 |
| ZUL | Contemporary Zulu Bible 2024 | `zul` | CC BY-ND 4.0 |
| POL | Polish UBG Bible | `polubg` | CC BY-ND 4.0 |

Attribution strings (by copyright holder):

- © 2022 Biblica, Inc., CC BY-SA 4.0 — `benobcv`; © 1976, 1990, 2022, 2024
  Biblica, Inc. — `telotsa`; © 1978, 1982, 2008, 2022, 2024 Biblica, Inc. —
  `marc`; © 1999, 2020, 2022 Biblica, Inc. — `kanokcv`; © 1984, 1989, 2009,
  2015 Biblica, Inc. — `swhonen`; © 2009, 2020 Biblica, Inc. — `hausa`;
  © 2009, 2017 Biblica, Inc. — `yor`; © 2020 Biblica, Inc. — `ibo`;
  © 2005, 2018 Biblica, Inc. — `sna`; © 1979, 2005, 2007, 2011, 2022 Biblica,
  Inc. — `cmncbs`; © 1979, 2005, 2007, 2012, 2023 Biblica, Inc. — `cmncbt`.
- © 2019 Bridge Connectivity Solutions Pvt. Ltd. — `urd`.
- © 2018 / 2019 Door43 World Missions Community — `tglulb`, `cebulb`,
  `npiulb`, `engULB`.
- © 2024 City Bible Foundation (CC BY-ND 4.0) — `zul`.
- © 2018 Fundacja Wrota Nadziei (CC BY-ND 4.0) — `polubg`.
- © 1951 Genfer Bibelgesellschaft / Geneva Bible Society (CC BY 4.0) —
  `deu1951`.

CC BY-ND texts (`zul`, `polubg`) are imported verbatim — only USFM markup is
converted, never the wording or punctuation.

The Turkish translation is imported directly from eBible.org's VPL text
(`turytc_vpl.txt`) with no changes to the verse wording or punctuation, and is
distributed as the `TUR` translation pack rather than bundled in the app or in
`bible.db`'s verse text. `tools/verify_vpl.py` checks every `TUR` row against
the VPL export byte-for-byte.

### Bundled — openly licensed

| Code | Translation | License | Obligation |
|---|---|---|---|
| HEB | Westminster Leningrad Codex (vowel-pointed) | Public domain text; digitisation by Open Scriptures / STEPBible under **CC BY 4.0** | Attribute Open Scriptures and STEPBible |
| GRK | Greek New Testament (TAGNT) | **CC BY 4.0**, Tyndale House Cambridge | Attribute "STEPBible.org, CC BY 4.0" |

## Commentaries

Bundled in the `commentaries` table of `bible.db`. Sources, editions and
attribution are recorded per work below and in
`docs/commentary-expansion.md`. Public-domain works are used because their
authors died long ago and the editions were published before 1929 (US public
domain). The Free Use Bible API
(`https://bible.helloao.org/api/c/`) is the download source; its metadata marks
each work's licence and is checked before a work is added.

| Work id | Work | Author (dates) | Edition / date | Licence and basis | Source / evidence | Attribution to display |
|---|---|---|---|---|---|---|
| `geneva` | Geneva Bible Notes | Geneva translators | 1560 / 1599 | Public domain (pre-1929) | Free Use Bible API `geneva`; CrossWire SWORD `Geneva` module | Geneva Bible translation notes (1560, 1599), public domain. |
| `matthew-henry` | Matthew Henry's Commentary | Matthew Henry (1662–1714) | Exposition of the Old and New Testaments, 1706–1710 | Public domain (CC Public Domain Mark 1.0 on API metadata) | `https://creativecommons.org/publicdomain/mark/1.0/`; Free Use Bible API `matthew-henry` | Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain. |
| `jamieson-fausset-brown` | Jamieson–Fausset–Brown | Robert Jamieson, A. R. Fausset, David Brown (1802–1910) | 1871 | Public domain (CC Public Domain Mark 1.0 on API metadata) | `https://creativecommons.org/publicdomain/mark/1.0/`; Free Use Bible API `jamieson-fausset-brown` | Robert Jamieson, A. R. Fausset and David Brown, A Commentary on the Old and New Testaments (1871), public domain. |
| `john-gill` | John Gill's Exposition of the Bible | John Gill (1697–1771) | An Exposition of the Old and New Testaments, 1746–1763 | Public domain (author d. 1771; CC Public Domain Mark 1.0 on API metadata) | `https://creativecommons.org/publicdomain/mark/1.0/`; Free Use Bible API `john-gill` | John Gill, An Exposition of the Old and New Testaments (1746–1763), public domain. |
| `lightfoot` | John Lightfoot's Commentary | John Lightfoot (1602–1675) | A Commentary on the New Testament from the Talmud and Hebraica (Latin 1658–1674; English translation 1859) | Public domain (author d. 1675; translation pre-1929; CrossWire module licence: Public Domain) | `https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Lightfoot` (transcribed from philologos.org); Free Use Bible API `lightfoot` | John Lightfoot, A Commentary on the New Testament from the Talmud and Hebraica (English translation 1859), public domain. |
| `scofield` | Scofield Reference Notes | C. I. Scofield (1843–1921) | 1917 edition | Public domain (CrossWire module licence: Public Domain) | `https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Scofield`; Free Use Bible API `scofield` | C. I. Scofield, Scofield Reference Notes (1917 edition), public domain. |
| `tyndale` | Tyndale Open Study Notes | Tyndale House Publishers | © 2022 | **CC BY-SA 4.0** — attribution and share-alike required | `https://tyndaleopenresources.com/`; `https://creativecommons.org/licenses/by-sa/4.0/`; Free Use Bible API `tyndale` (format converted to JSON with no wording changes) | Tyndale Open Study Notes, Copyright © 2022 by Tyndale House Publishers, licensed under CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/). Source: https://tyndaleopenresources.com/. Format converted to JSON by the Free Use Bible API without wording changes. |
| `adam-clarke` | Adam Clarke's Commentary | Adam Clarke (c. 1760/1762–1832) | Commentary and Critical Notes on the Bible, 1810–1826 | Public domain (author d. 1832; CrossWire `Clarke` module licence: Public Domain) | `https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Clarke`; Free Use Bible API `adam-clarke` | Adam Clarke, Commentary and Critical Notes on the Bible (1810–1826), public domain. |
| `keil-delitzsch` | Keil & Delitzsch Commentary on the Old Testament | C. F. Keil (d. 1888), F. Delitzsch (d. 1890) | 19th-century English translation (OT only) | Public domain (authors pre-1929; CC Public Domain Mark 1.0 on API metadata) | `https://creativecommons.org/publicdomain/mark/1.0/`; Free Use Bible API `keil-delitzsch` | C. F. Keil and F. Delitzsch, Commentary on the Old Testament (English translation, 19th century), public domain. |
| `barnes` | Barnes' Notes on the New Testament | Albert Barnes (1798–1870) | Notes, Explanatory and Practical, on the New Testament, 19th c. (NT only) | Public domain (author d. 1870; CrossWire `Barnes` module licence: Public Domain) | `https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Barnes`; Free Use Bible API `barnes` | Albert Barnes, Notes, Explanatory and Practical, on the New Testament (19th century), public domain. |

Notes:

- `john-gill` and `lightfoot` were added in December 2026 (T-20261222-128);
  `adam-clarke`, `keil-delitzsch` and `barnes` were added in January 2027
  (T-20261230-003). `john-calvin` is verified public domain but its longest
  entry (93,022 chars) exceeds the importer's 60,000-char segmenting cap, so
  it stays deferred until entries are split at paragraph boundaries on import
  (see `docs/commentary-expansion.md`).
- The Lightfoot work is John Lightfoot (1602–1675), the Puritan divine, not
  J. B. Lightfoot's editions of the Apostolic Fathers. The Free Use Bible API
  data has no Matthew 28 or John 17 chapter for this work; those chapters have
  no Lightfoot entry.
- **Not bundled (link-out only):** Monergism-hosted resources, CCEL's formatted
  Spurgeon/Edwards files, and other sites without a clear redistribution
  licence are not copied into the app or database. See
  `docs/commentary-expansion.md` for the full candidate audit, including
  Spurgeon, Edwards and the Apostolic Fathers.

### Licensed translations are not used

NIV, NASB and NKJV are not bundled, fetched, cached or redistributed. The former
API.Bible integration was removed in December 2026: no key is stored, no request
goes to `rest.api.bible`, and the app ships only public-domain or openly licensed
texts. Translation packs keep the licence and attribution of the text they carry;
install only packs whose terms you accept.

## Chapter guides

Bundled in the `chapter_guides`, `book_guides` and `guide_sources` tables of
`bible.db` (T-20261221-121 Slice C). Every row is verbatim public-domain text
extracted deterministically by `tools/import_chapter_guides.py`; the audit,
extraction rules and candidate rejections are in
`docs/chapter-guides-sources.md`.

| Source id | Work | Author (dates) | Edition / date | Licence and basis | Source / evidence | Attribution to display |
|---|---|---|---|---|---|---|
| `matthew-henry` | *Exposition of the Old and New Testaments* — chapter introductions | Matthew Henry (1662–1714) | 1706–1710 | Public domain (CC Public Domain Mark 1.0 on API metadata) | `https://creativecommons.org/publicdomain/mark/1.0/`; Free Use Bible API `matthew-henry` (already bundled in `commentaries`) | Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain. |
| `kidder-questions` | *Questions on the New Testament* | Daniel P. Kidder, ed. (1815–1891) | New York: Lane & Scott, 1850 | Public domain (published 1850; Library of Congress digitised copy, "unaware of any copyright restrictions") | Internet Archive item `questionsonnewte00kidd`, `questionsonnewte00kidd_djvu.txt` (OCR text; questions only — the 1850 book prints no answers) | Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain. |
| `hodgkin-christ-scriptures` | *Christ in All the Scriptures* | A. M. Hodgkin | 3rd ed. (eleventh thousand), London: Alfred Holness, 1909 | Public domain (published 1909, pre-1929; University of Toronto scan marked NOT_IN_COPYRIGHT) | Internet Archive item `christinallscrip00hodguoft`, `christinallscrip00hodguoft_djvu.txt` (OCR text) | A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain. |
| `scofield` | *Scofield Reference Notes* — book introductions (`DATE:` lines) | C. I. Scofield (1843–1921) | 1917 edition | Public domain (CrossWire module licence: Public Domain) | `https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Scofield`; Free Use Bible API `scofield` (already bundled in `commentaries`) | C. I. Scofield, Scofield Reference Notes (1917 edition), public domain. |
| `openbible-crossrefs` | Bible Cross References (used for the guide's Connections list, queried live from `cross_refs`) | openbible.info | `cross_references.txt`, 2024-11-04 | **CC BY 4.0**, `https://creativecommons.org/licenses/by/4.0/` | `https://www.openbible.info/labs/cross-references/` (already bundled as `cross_refs`) | Cross references from www.openbible.info (CC BY 4.0). |

Notes:

- The Kidder and Hodgkin texts are Internet Archive OCR scans of the named
  public-domain editions; the importer strips running page headers and page
  numbers, joins line-wrapped words and splits the sources along the authors'
  own headings. No text is paraphrased, generated or spell-corrected; some OCR
  noise therefore ships verbatim (documented in `docs/chapter-guides-sources.md`).
  `tools/fetch_chapter_guides.py` pins both files' SHA-256.
- Questions: Daniel P. Kidder's 1850 question book contains questions only.
  The app's "Show passage" reveal shows the verses of the question's printed
  verse-range heading (clamped to the chapter's last verse in the KJV where
  the scan's range is damaged) in the reader's installed translation — it does
  not invent an answer. Questions printed after the last heading inherit that
  heading's range.
- Not bundled: J. M. Freeman, R. A. Torrey, James B. Crane, G. W. Bush,
  James M. Gray, "Questions on the Old Testament with Notes" (1859), Eliza R.
  Snow (see `docs/chapter-guides-sources.md` for why each was rejected or
  deferred). SermonCite's datasets and prose are not copied or used.
- Offline: all guide rows live in `bible.db`; nothing is fetched at runtime.

## Reference data

Besides Scripture, `bible.db` ships the study reference library: the `strongs`
lexicon, `interlinear` word data, `morph` codes, `cross_refs`, `dictionary`
entries and `topics` (plus the `occurrences` concordance extracted from the
bundled KJV USFM text, documented above). `tools_download.sh` fetches the source
files and `tools/import_bible.py` builds these tables. Commentaries are covered
in their own section above.

| Dataset | Author / source | Licence | Attribution to display |
|---|---|---|---|
| `interlinear`, `morph`, and extended `strongs` entries | STEPBible (Tyndale House Cambridge) — [STEPBible-Data](https://github.com/STEPBible/STEPBible-Data): TAHOT, TAGNT, TBESH, TBESG, TEHMC, TEGMC | **CC BY 4.0**, https://creativecommons.org/licenses/by/4.0/ | "STEP Bible", https://www.STEPBible.org, CC BY 4.0. |
| `strongs` base entries | Open Scriptures — [strongs](https://github.com/openscriptures/strongs) (`strongs-hebrew-dictionary.js`, `strongs-greek-dictionary.js`) | **CC BY-SA** (file headers: "Copyright 2010 [Hebrew] / 2009 [Greek], Open Scriptures. CC-BY-SA."; licence version not stated, see note below) | "Strong's Hebrew and Greek dictionaries, Copyright 2009–2010 Open Scriptures, CC BY-SA. https://github.com/openscriptures/strongs" |
| `cross_refs` | openbible.info — [Bible Cross References](https://www.openbible.info/labs/cross-references/) (`cross_references.txt`, 2024-11-04) | **CC BY 4.0**, https://creativecommons.org/licenses/by/4.0/ (site licence link; file header `#www.openbible.info CC-BY`) | "Cross references from www.openbible.info (CC BY 4.0)." |
| `dictionary` — Easton, Smith | NEUU — [Bible Dictionary Dataset](https://github.com/neuu-org/bible-dictionary-dataset) (`data/01_parsed/*.json`) | Dataset and scripts **CC BY 4.0**, Copyright © 2026 NEUU, https://creativecommons.org/licenses/by/4.0/; source dictionaries public domain (Easton 1897, Smith 1863) | "Bible Dictionary Dataset: Biblical Dictionaries from CCEL, © 2026 NEUU, CC BY 4.0. https://github.com/neuu-org/bible-dictionary-dataset. Easton's Bible Dictionary (1897) and Smith's Bible Dictionary (1863), public domain." |
| `dictionary` — Hitchcock, `topics` — Nave's | Brady Stephenson — [BibleData](https://github.com/bradystephenson/bible-data) (`HitchcocksBibleNamesDictionary.csv`, `NavesTopicalDictionary.csv`) | **CC BY 4.0**, Copyright © 2021–2026 Brady Stephenson, https://creativecommons.org/licenses/by/4.0/ | "Hitchcock's Bible Names Dictionary and Nave's Topical Dictionary from BibleData by Brady Stephenson, © 2021–2026 Brady Stephenson, CC BY 4.0, https://github.com/bradystephenson/bible-data. Cite: Brady Stephenson (2026), BibleData: Structured Datasets from the Holy Bible, https://doi.org/10.5281/zenodo.19539956." |
| `verses` — ARB (Arabic Van Dyck) | MaatheusGois — [bible](https://github.com/maatheusgois/bible) (`versions/ar/svd.json`) | Repository **MIT**, Copyright © 2024 MaatheusGois, https://github.com/maatheusgois/bible/blob/main/LICENSE; text public domain (Arabic Van Dyck; eBible.org `arb_vdv` metadata in the older file copy marks it public domain, attribution not required) | "Arabic Van Dyck Bible, public domain. Downloaded via MaatheusGois/bible (MIT, Copyright © 2024 MaatheusGois)." |
| KJV — `eng-kjv2006` | eBible.org — [King James (Authorized) Version](https://ebible.org/bible/details.php?id=eng-kjv2006), USFM archive `eng-kjv2006_usfm.zip` | **Public Domain outside the UK**; eBible notes the UK Crown printing/import restriction. Contains Strong's and red-letter markup, no morphology tags. | "King James Version (1769), public domain outside the UK, eBible.org `eng-kjv2006`; UK Crown printing/import restriction applies." |
| Download host — `scrollmapper/bible_databases` | [scrollmapper/bible_databases](https://github.com/scrollmapper/bible_databases): `formats/json/` ASV, BSB, YLT, VulgClementine, WLC; `sources/extras/cross_references.txt` | Repository **MIT**, Copyright © 2024 Scrollmapper, https://github.com/scrollmapper/bible_databases/blob/master/LICENSE. Texts keep their own terms — see the translation tables above. | "Scripture texts and cross-references downloaded from scrollmapper/bible_databases, MIT License, Copyright © 2024 Scrollmapper." |

Notes:

- **Downloaded vs imported.** The unused `eastons.json` download was removed
  from `tools_download.sh` in T-20261224-188; the Easton and Smith rows in
  `dictionary` come from the NEUU dataset, and Hitchcock and Nave's from Brady
  Stephenson's BibleData files. `bible.db` builds `dictionary` from the NEUU
  letter files (currently Easton `EAS` and Smith `SMI` definitions; the
  importer also maps a Hitchcock `HTT` code if present) and from
  `Hitchcock.json`.
- **Scrollmapper per-translation notices and provenance audit.** The
  per-translation README files in `scrollmapper/bible_databases` label ASV,
  YLT, VulgClementine and WLC as Public Domain, BSB as CC0, KJV as **GPL**,
  and TR and Byz as **CC BY-NC-SA 4.0**. Emmaus no longer downloads or imports
  the KJV or TR/Byz files carrying those labels. KJV now comes from eBible's
  `eng-kjv2006` Public Domain USFM; TR and Byz come from eBible's public-domain
  `grctr`/`grcmt` USFM. TR and Byz were public-domain Greek texts distributed by
  scrollmapper under an NC-SA label, so in T-20261224-189 they were re-sourced
  from eBible.org's public-domain USFM files (`grctr`, `grcmt`) and the
  scrollmapper `TR.json` / `Byz.json` downloads were dropped; no scrollmapper
  TR/Byz text is imported. The full audit, licence evidence, text comparison
  and re-source details are in
  [docs/kjv-tr-byz-provenance.md](docs/kjv-tr-byz-provenance.md).
- **Open Scriptures Strong's licence version.** The JS dictionary headers state
  `CC-BY-SA` without a version and the repository has no `LICENSE` file.
  Attribution is shown; confirm the licence version with Open Scriptures.

## What the app displays

Emmaus shows the attribution for openly licensed data in the reader footer, on
verse share cards, and in Settings → About. The About screen names the NEUU
Bible Dictionary Dataset (© 2026 NEUU, CC BY 4.0), Brady Stephenson's BibleData
(Hitchcock's Bible Names Dictionary and Nave's Topical Dictionary, © 2021–2026
Brady Stephenson, CC BY 4.0), STEPBible (CC BY 4.0), openbible.info
cross-references (CC BY 4.0), Open Scriptures Strong's dictionaries (CC BY-SA),
Tyndale Open Study Notes (CC BY-SA 4.0) and Yorumsuz Türkçe Çeviri (CC BY-ND
4.0), with their licence and source URLs; `settings_about_body` (Android and the
localized tables), `DesktopAbout.DATA_ATTRIBUTION` and the macOS About card
carry the notices. A fork must keep those notices intact.

## If you are adding data

See [CONTRIBUTING.md](CONTRIBUTING.md#adding-a-bible). A pull request that adds a
translation or dataset without updating this file will not be merged.

## Reporting a licensing problem

If you believe something here is attributed incorrectly or should not be bundled,
open an issue or email **licensing@helioryn.com**. It will be removed first and
discussed afterwards.
