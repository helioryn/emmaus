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
| KJV | King James Version (1769), with Strong's numbers, morphology, red letters | Open Scriptures Hebrew Bible / KJV OSIS project |
| BSB | Berean Standard Bible | berean.bible; dedicated to the public domain (CC0) |
| WEB | World English Bible | eBible.org / Michael Johnson |
| ASV | American Standard Version (1901) | eBible.org / public domain |
| YLT | Young's Literal Translation (1898) | eBible.org / public domain |
| TR | Textus Receptus (Scrivener 1894 family) | public domain |
| BYZ | Byzantine Textform 2013 | Robinson–Pierpont; public domain |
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

eBible.org distributes these texts with a per-translation license statement in
`translations.csv`; each one above is marked there as public domain. The importer
at `tools/import_free_bibles.py` reads from `https://ebible.org/Scriptures/`.

### Packs — openly licensed

| Code | Translation | License | Obligation |
|---|---|---|---|
| TUR | Yorumsuz Türkçe Çeviri (YTC), Turkish (eBible.org `turytc`) | **CC BY-ND 4.0**, https://creativecommons.org/licenses/by-nd/4.0/ | © 2023-2025 İsmail Serinken and eBible.org, CC BY-ND 4.0. Source: https://ebible.org/turytc/. Redistribute the verse text verbatim only — do not change its words or punctuation; keep this copyright, source and licence notice with any copy or pack. |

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

### Licensed translations are not used

NIV, NASB and NKJV are not bundled, fetched, cached or redistributed. The former
API.Bible integration was removed in December 2026: no key is stored, no request
goes to `rest.api.bible`, and the app ships only public-domain or openly licensed
texts. Translation packs keep the licence and attribution of the text they carry;
install only packs whose terms you accept.

## What the app displays

Emmaus shows the attribution for openly licensed data in the reader footer, on
verse share cards, and in Settings → About. A fork must keep those notices
intact.

## If you are adding data

See [CONTRIBUTING.md](CONTRIBUTING.md#adding-a-bible). A pull request that adds a
translation or dataset without updating this file will not be merged.

## Reporting a licensing problem

If you believe something here is attributed incorrectly or should not be bundled,
open an issue or email **licensing@helioryn.com**. It will be removed first and
discussed afterwards.
