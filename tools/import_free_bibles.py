#!/usr/bin/env python3
"""Append public-domain / free-licence Bibles from eBible.org to Resources/bible.db.

Verse text only (no Strong's, no red letters, no FTS entries). Re-runnable:
a translation is skipped only after a finished import. One that stopped part
way is deleted and imported again. Openly licensed
texts are imported verbatim: USFM entries have only markup converted, VPL
entries use eBible's VPL text directly, and the required attribution and
licence are stored in the translations table.

    python3 tools/import_free_bibles.py
    python3 tools/import_free_bibles.py --db Resources/bible-full.db
"""
import argparse
import html
import io
import json
import re
import shutil
import sqlite3
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DB = ROOT / "Resources" / "bible.db"
CACHE = ROOT / "data" / "raw" / "ebible"
CACHE.mkdir(parents=True, exist_ok=True)

# code, eBible id, name, short, language, lang_code, year, license, direction, sort
TRANS = [
    ("BBE",  "engBBE",     "Bible in Basic English",              "BBE",  "English",     "en", "1949", "Public domain", "ltr", 100),
    ("DBY",  "engDBY",     "Darby Translation",                   "DBY",  "English",     "en", "1890", "Public domain", "ltr", 101),
    ("DRA",  "engDRA",     "Douay-Rheims 1899",                   "DRA",  "English",     "en", "1899", "Public domain", "ltr", 102),
    ("GNV",  "enggnv",     "Geneva Bible 1599",                   "GNV",  "English",     "en", "1599", "Public domain", "ltr", 103),
    ("MSB",  "engmsb",     "Majority Standard Bible",             "MSB",  "English",     "en", "2023", "Public domain", "ltr", 104),
    ("RV",   "eng-rv",     "Revised Version 1885",                "RV",   "English",     "en", "1885", "Public domain", "ltr", 105),
    ("WBT",  "engwebster", "Webster Bible",                       "WBT",  "English",     "en", "1833", "Public domain", "ltr", 106),
    ("WMB",  "engwmb",     "World Messianic Bible",               "WMB",  "English",     "en", "2023", "Public domain", "ltr", 107),

    ("CUVS", "cmn-cu89s",  "Chinese Union Version (Simplified)",  "和合本·简", "Chinese", "zh", "1919", "Public domain", "ltr", 120),
    ("CUVT", "cmn-cu89t",  "Chinese Union Version (Traditional)", "和合本·繁", "Chinese", "zh", "1919", "Public domain", "ltr", 121),

    ("RVR",  "spaRV1909",  "Reina Valera 1909",                   "RV1909", "Spanish",   "es", "1909", "Public domain", "ltr", 130),
    ("LSG",  "fraLSG",     "Louis Segond 1910",                   "LSG",  "French",      "fr", "1910", "Public domain", "ltr", 131),
    ("LUT",  "deu1912",    "Luther Bible 1912",                   "LUT",  "German",      "de", "1912", "Public domain", "ltr", 132),
    ("VFL",  "porbrbsl",   "World Portuguese Bible",              "VFL",  "Portuguese",  "pt", "2010", "Public domain", "ltr", 133),
    ("RIV",  "ita1927",    "Riveduta 1927",                       "RIV",  "Italian",     "it", "1927", "Public domain", "ltr", 134),
    ("SYN",  "russyn",     "Russian Synodal Bible",               "SYN",  "Russian",     "ru", "1876", "Public domain", "ltr", 135),
    ("HSV",  "nld",        "Dutch Bible 1917",                    "HSV",  "Dutch",       "nl", "1917", "Public domain", "ltr", 136),
    ("KOR",  "kor",        "Korean Bible 1910",                   "한국",  "Korean",      "ko", "1910", "Public domain", "ltr", 137),
    ("JPB",  "jpnm",       "Japanese Freedom Bible",              "自由",  "Japanese",    "ja", "2020", "Public domain", "ltr", 138),
    ("VIE",  "vie1934",    "Vietnamese Bible 1923",               "VIE",  "Vietnamese",  "vi", "1923", "Public domain", "ltr", 139),
    ("THA",  "thafb",      "Thai Freedom Bible",                  "THA",  "Thai",        "th", "2019", "Public domain", "ltr", 140),
    ("UKR",  "ukr1871",    "Ukrainian Bible (Kulish)",            "UKR",  "Ukrainian",   "uk", "1871", "Public domain", "ltr", 141),
    ("RON",  "ron1924",    "Romanian Bible 1924",                 "RON",  "Romanian",    "ro", "1924", "Public domain", "ltr", 142),
    ("CEP",  "ces1613",    "Czech Kralická Bible 1613",           "CEP",  "Czech",       "cs", "1613", "Public domain", "ltr", 143),
    ("SRP",  "srp1868",    "Serbian Bible 1868",                  "SRP",  "Serbian",     "sr", "1868", "Public domain", "ltr", 144),
    ("MYA",  "mya",        "Burmese Common Language Bible",       "MYA",  "Burmese",     "my", "2005", "Public domain", "ltr", 145),
    ("EPO",  "epo",        "Esperanto Bible",                     "EPO",  "Esperanto",   "eo", "1926", "Public domain", "ltr", 146),
    ("HAW",  "haw1868",    "Hawaiian Bible 1868",                 "HAW",  "Hawaiian",    "haw", "1868", "Public domain", "ltr", 147),
    ("HAT",  "hat",        "Haitian Creole Bible 1985",           "HAT",  "Haitian",     "ht", "1985", "Public domain", "ltr", 148),
    ("PES",  "pesOPV",     "Old Persian Version Bible",           "PES",  "Persian",     "fa", "1895", "Public domain", "rtl", 149),

    ("HEB2", "heb",        "Modern Hebrew Bible",                 "HEB2", "Hebrew",      "he", "2021", "Public domain", "rtl", 210),
    ("HRV",  "hrv",        "Croatian Bible (Šarić)",              "HRV",  "Croatian",    "hr", "2017", "Public domain", "ltr", 211),
    ("DIO",  "ita1885",    "Diodati 1885",                        "DIO",  "Italian",     "it", "1885", "Public domain", "ltr", 212),
    ("SBL",  "spabll",     "Biblia Libre Latinoamericano",        "SBL",  "Spanish",     "es", "2023", "Public domain", "ltr", 213),
    ("FOB",  "fra_fob",    "French Ostervald 1996",               "FOB",  "French",      "fr", "1996", "Public domain", "ltr", 214),
    ("ASVB", "engasvbt",   "American Standard Version Byzantine Text", "ASVB", "English", "en", "2023", "Public domain", "ltr", 215),
]

# Openly licensed texts from eBible.org. Their licence and copyright notice are
# shown in the app (reader credit, share cards, Settings -> About) and recorded
# in DATA-LICENSES.md. CC BY-ND allows redistribution of the unmodified text
# with attribution: USFM entries have only markup converted, and VPL entries are
# imported verbatim, never the words or punctuation.
# code, eBible id, name, short, language, lang_code, year, license, direction,
# sort, attribution, source format
# TUR uses eBible's VPL text directly so every verse matches turytc_vpl.txt
# verbatim (including Psalm headings and Song of Solomon speaker labels).
OPEN_TRANS = [
    (
        "TUR", "turytc", "Yorumsuz Türkçe Çeviri (YTC)", "YTC", "Turkish", "tr",
        "2025", "CC BY-ND 4.0", "ltr", 150,
        "© 2023-2025 İsmail Serinken and eBible.org, CC BY-ND. https://ebible.org/turytc/",
        "vpl",
    ),
    # Indian Revised Version family (Bridge Connectivity Solutions),
    # CC BY-SA 4.0, verified on each eBible.org details page 2026-12-31.
    (
        "HIN", "hin2017", "Hindi Indian Revised Version (IRV)", "IRV", "Hindi", "hi",
        "2019", "CC BY-SA 4.0", "ltr", 151,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/hin2017/",
        "usfm",
    ),
    (
        "BEN", "benirv", "Bengali Indian Revised Version (IRV)", "IRV", "Bengali", "bn",
        "2019", "CC BY-SA 4.0", "ltr", 152,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/benirv/",
        "usfm",
    ),
    (
        "TAM", "tam2017", "Tamil Indian Revised Version (IRV)", "IRV", "Tamil", "ta",
        "2019", "CC BY-SA 4.0", "ltr", 153,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/tam2017/",
        "usfm",
    ),
    (
        "TEL", "tel2017", "Telugu Indian Revised Version (IRV)", "IRV", "Telugu", "te",
        "2019", "CC BY-SA 4.0", "ltr", 154,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/tel2017/",
        "usfm",
    ),
    (
        "MAL", "mal", "Malayalam Indian Revised Version (IRV)", "IRV", "Malayalam", "ml",
        "2019", "CC BY-SA 4.0", "ltr", 155,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/mal/",
        "usfm",
    ),
    (
        "KAN", "kanirv", "Kannada Indian Revised Version (IRV)", "IRV", "Kannada", "kn",
        "2019", "CC BY-SA 4.0", "ltr", 156,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/kanirv/",
        "usfm",
    ),
    (
        "MAR", "mar", "Marathi Indian Revised Version (IRV)", "IRV", "Marathi", "mr",
        "2019", "CC BY-SA 4.0", "ltr", 157,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/mar/",
        "usfm",
    ),
    (
        "GUJ", "guj2017", "Gujarati Indian Revised Version (IRV)", "IRV", "Gujarati", "gu",
        "2019", "CC BY-SA 4.0", "ltr", 158,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/guj2017/",
        "usfm",
    ),
    (
        "PAN", "pan", "Punjabi Indian Revised Version (IRV)", "IRV", "Punjabi", "pa",
        "2019", "CC BY-SA 4.0", "ltr", 159,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/pan/",
        "usfm",
    ),
    (
        "ORY", "ory", "Oriya Indian Revised Version (IRV)", "IRV", "Oriya", "or",
        "2019", "CC BY-SA 4.0", "ltr", 160,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/ory/",
        "usfm",
    ),
    (
        "ASM", "asmfb", "Assamese Indian Revised Version (IRV)", "IRV", "Assamese", "as",
        "2019", "CC BY-SA 4.0", "ltr", 161,
        "© 2017-2019 Bridge Connectivity Solutions, CC BY-SA 4.0. https://ebible.org/asmfb/",
        "usfm",
    ),
    # More freely redistributable texts from eBible.org, verified against
    # translations.csv on 2027-01-01 (full Protestant canon, redistributable,
    # no non-commercial licence). Attribution + licence follow each eBible.org
    # details page and DATA-LICENSES.md.
    (
        "BNC", "benobcv", "Bengali Open Contemporary Version", "OCV", "Bengali", "bn",
        "2022", "CC BY-SA 4.0", "ltr", 162,
        "© 2022 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/benobcv/",
        "usfm",
    ),
    (
        "TEO", "telotsa", "Telugu Open Contemporary Version", "OCV", "Telugu", "te",
        "2024", "CC BY-SA 4.0", "ltr", 163,
        "© 1976, 1990, 2022, 2024 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/telotsa/",
        "usfm",
    ),
    (
        "MAO", "marc", "Marathi Open Contemporary Version", "OCV", "Marathi", "mr",
        "2024", "CC BY-SA 4.0", "ltr", 164,
        "© 1978, 1982, 2008, 2022, 2024 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/marc/",
        "usfm",
    ),
    (
        "KNO", "kanokcv", "Kannada Open Contemporary Version", "OCV", "Kannada", "kn",
        "2022", "CC BY-SA 4.0", "ltr", 165,
        "© 1999, 2020, 2022 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/kanokcv/",
        "usfm",
    ),
    (
        "URD", "urd", "Urdu Indian Revised Version (IRV)", "IRV", "Urdu", "ur",
        "2019", "CC BY-SA 4.0", "ltr", 166,
        "© 2019 Bridge Connectivity Solutions Pvt. Ltd., CC BY-SA 4.0. https://ebible.org/urd/",
        "usfm",
    ),
    (
        "NPI", "npiulb", "Nepali Unlocked Literal Bible", "ULB", "Nepali", "ne",
        "2019", "CC BY-SA 4.0", "ltr", 167,
        "© 2019 Door43 World Missions Community, CC BY-SA 4.0. https://ebible.org/npiulb/",
        "usfm",
    ),
    (
        "CCBS", "cmncbs", "Chinese Contemporary Bible (Simplified)", "当代译本·简", "Chinese", "zh",
        "2022", "CC BY-SA 4.0", "ltr", 168,
        "© 1979, 2005, 2007, 2011, 2022 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/cmncbs/",
        "usfm",
    ),
    (
        "CCBT", "cmncbt", "Chinese Contemporary Bible (Traditional)", "當代譯本·繁", "Chinese", "zh",
        "2023", "CC BY-SA 4.0", "ltr", 169,
        "© 1979, 2005, 2007, 2012, 2023 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/cmncbt/",
        "usfm",
    ),
    (
        "TGL", "tglulb", "Tagalog Unlocked Literal Bible", "ULB", "Tagalog", "tl",
        "2018", "CC BY-SA 4.0", "ltr", 170,
        "© 2018 Door43 World Missions Community, CC BY-SA 4.0. https://ebible.org/tglulb/",
        "usfm",
    ),
    (
        "CEB", "cebulb", "Cebuano Unlocked Literal Bible", "ULB", "Cebuano", "ceb",
        "2019", "CC BY-SA 4.0", "ltr", 171,
        "© 2019 Door43 World Missions Community, CC BY-SA 4.0. https://ebible.org/cebulb/",
        "usfm",
    ),
    (
        "SWA", "swhonen", "Swahili Open Contemporary Version (Neno)", "NEN", "Swahili", "sw",
        "2015", "CC BY-SA 4.0", "ltr", 172,
        "© 1984, 1989, 2009, 2015 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/swhonen/",
        "usfm",
    ),
    (
        "HAU", "hausa", "Hausa Common Language Bible", "CL", "Hausa", "ha",
        "2020", "CC BY-SA 4.0", "ltr", 173,
        "© 2009, 2020 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/hausa/",
        "usfm",
    ),
    (
        "YOR", "yor", "Yoruba Open Contemporary Bible", "OCV", "Yoruba", "yo",
        "2017", "CC BY-SA 4.0", "ltr", 174,
        "© 2009, 2017 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/yor/",
        "usfm",
    ),
    (
        "IBO", "ibo", "Igbo Open Contemporary Bible", "OCV", "Igbo", "ig",
        "2020", "CC BY-SA 4.0", "ltr", 175,
        "© 2020 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/ibo/",
        "usfm",
    ),
    (
        "ZUL", "zul", "Contemporary Zulu Bible 2024", "CZ24", "Zulu", "zu",
        "2024", "CC BY-ND 4.0", "ltr", 176,
        "© 2024 City Bible Foundation, CC BY-ND 4.0. https://ebible.org/zul/",
        "usfm",
    ),
    (
        "SHO", "sna", "Shona Common Language Bible 2017", "CL", "Shona", "sn",
        "2018", "CC BY-SA 4.0", "ltr", 177,
        "© 2005, 2018 Biblica, Inc., CC BY-SA 4.0. https://ebible.org/sna/",
        "usfm",
    ),
    (
        "POL", "polubg", "Polish UBG Bible", "UBG", "Polish", "pl",
        "2018", "CC BY-ND 4.0", "ltr", 178,
        "© 2018 Fundacja Wrota Nadziei, CC BY-ND 4.0. https://ebible.org/polubg/",
        "usfm",
    ),
    (
        "SLT", "deu1951", "Schlachter Bible 1951", "SLT", "German", "de",
        "1951", "CC BY 4.0", "ltr", 179,
        "© 1951 Genfer Bibelgesellschaft (Geneva Bible Society), CC BY 4.0. https://ebible.org/deu1951/",
        "usfm",
    ),
    (
        "ULB", "engULB", "Unlocked Literal Bible", "ULB", "English", "en",
        "2017", "CC BY-SA 4.0", "ltr", 180,
        "© 2017 Door43 World Missions Community, CC BY-SA 4.0. https://ebible.org/engULB/",
        "usfm",
    ),
]

# VPL exports use a few different USFM book codes from the USFM zip.
VPL_BOOK_ALIASES = {
    "SOL": "SNG", "EZE": "EZK", "JOE": "JOL", "NAH": "NAM", "MAR": "MRK",
    "JOH": "JHN", "PHI": "PHP", "JAM": "JAS", "1JO": "1JN", "2JO": "2JN",
    "3JO": "3JN",
}
VPL_LINE = re.compile(r"^([A-Z0-9]{3}) (\d+):(\d+) (.*)$")

# USFM markers whose lines are headings/metadata, not verse text.
SKIP_MARKERS = {"s", "r", "d", "toc", "mt", "h", "ide", "rem", "sts", "cp",
                "ca", "cl", "vp", "ts", "sp"}

USFM_CODES = {
    "GEN":0,"EXO":1,"LEV":2,"NUM":3,"DEU":4,"JOS":5,"JDG":6,"RUT":7,"1SA":8,"2SA":9,
    "1KI":10,"2KI":11,"1CH":12,"2CH":13,"EZR":14,"NEH":15,"EST":16,"JOB":17,"PSA":18,
    "PRO":19,"ECC":20,"SNG":21,"ISA":22,"JER":23,"LAM":24,"EZK":25,"DAN":26,"HOS":27,
    "JOL":28,"AMO":29,"OBA":30,"JON":31,"MIC":32,"NAM":33,"HAB":34,"ZEP":35,"HAG":36,
    "ZEC":37,"MAL":38,"MAT":39,"MRK":40,"LUK":41,"JHN":42,"ACT":43,"ROM":44,"1CO":45,
    "2CO":46,"GAL":47,"EPH":48,"PHP":49,"COL":50,"1TH":51,"2TH":52,"1TI":53,"2TI":54,
    "TIT":55,"PHM":56,"HEB":57,"JAS":58,"1PE":59,"2PE":60,"1JN":61,"2JN":62,"3JN":63,
    "JUD":64,"REV":65,
}


def log(*a):
    print(*a, flush=True)


def fetch_zip(name, url):
    zpath = CACHE / name
    if zpath.exists() and zpath.stat().st_size > 100_000:
        try:
            with zipfile.ZipFile(zpath) as z:
                if z.namelist():
                    return zpath
        except zipfile.BadZipFile:
            log("replacing unreadable", zpath.name)
            zpath.unlink()
    else:
        if zpath.exists():
            log("replacing truncated", zpath.name)
            zpath.unlink()
    log("downloading", url)
    req = urllib.request.Request(url, headers={
        "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 "
                      "(KHTML, like Gecko) Chrome/124.0 Safari/537.36",
        "Referer": "https://ebible.org/Scriptures/",
    })
    with urllib.request.urlopen(req, timeout=300) as r, open(zpath, "wb") as f:
        shutil.copyfileobj(r, f)
    log("  ", zpath.stat().st_size // 1024, "KB")
    return zpath


def download(tid):
    return fetch_zip(f"{tid}.usfm.zip", f"https://ebible.org/Scriptures/{tid}_usfm.zip")


def download_vpl(tid):
    return fetch_zip(f"{tid}_vpl.zip", f"https://ebible.org/Scriptures/{tid}_vpl.zip")


def strip_markup(s):
    s = re.sub(r"\\f\b.*?\\f\*", "", s, flags=re.S)
    s = re.sub(r"\\x\b.*?\\x\*", "", s, flags=re.S)
    s = re.sub(r"\\fig\b.*?\\fig\*", "", s, flags=re.S)
    s = re.sub(r"\\w\s+([^\\|]*?)\|.*?\\w\*", r"\1", s)
    s = re.sub(r"\\\+?w\s+([^\\|]*?)\\+?w\*", r"\1", s)
    s = re.sub(r"\|[^\\]*", "", s)
    s = re.sub(r"\\[a-zA-Z0-9+\-]+\*?", " ", s)
    s = s.replace("~", " ")
    s = html.unescape(s)
    return re.sub(r"\s+", " ", s).strip()


def parse_usfm(src):
    """Yield (book_index, chapter, verse, text). Accepts bytes, a path, or a binary stream."""
    if isinstance(src, (bytes, bytearray)):
        fh = io.TextIOWrapper(io.BytesIO(src), encoding="utf-8-sig", errors="replace")
    elif hasattr(src, "read"):
        fh = io.TextIOWrapper(src, encoding="utf-8-sig", errors="replace")
    else:
        fh = io.TextIOWrapper(open(src, "rb"), encoding="utf-8-sig", errors="replace")
    book = None
    chapter = 0
    verse = None
    buf = []

    def flush():
        nonlocal verse, buf
        if verse is None:
            return None
        text = strip_markup(" ".join(buf))
        out = (book, chapter, verse, text) if text and book is not None else None
        verse, buf = None, []
        return out

    for raw in fh:
        line = raw.rstrip("\n")
        m = re.match(r"^\\id\s+([A-Z0-9]{3})", line)
        if m:
            book = USFM_CODES.get(m.group(1))
            continue
        m = re.match(r"^\\c\s+(\d+)", line)
        if m:
            r = flush()
            if r:
                yield r
            chapter = int(m.group(1))
            continue
        m = re.match(r"^\\v\s+(\d+)(?:-(\d+))?[a-z]?\s*(.*)$", line)
        if m:
            r = flush()
            if r:
                yield r
            verse = int(m.group(1))
            buf = [m.group(3)]
            continue
        if line.startswith("\\"):
            marker = re.match(r"^\\([a-zA-Z0-9+\-]+)", line)
            tag = marker.group(1) if marker else ""
            # Paragraph, poetry and indent markers (\p, \q1, \q2, \m, \pi1…)
            # can carry continuation text for the open verse, so keep them and
            # let strip_markup remove the marker. Skip headings, titles and
            # speaker labels instead.
            if tag in SKIP_MARKERS or tag.rstrip("0123456789") in SKIP_MARKERS:
                continue
            if verse is not None:
                buf.append(line)
            continue
        if verse is not None:
            buf.append(line)
    r = flush()
    if r:
        yield r


def parse_vpl(text):
    """Yield (book_index, chapter, verse, text) from an eBible VPL export.

    The verse text is used exactly as published. Lines with no verse text are
    footnote-only verses (e.g. LUK 17:36) and are skipped.
    """
    if isinstance(text, (bytes, bytearray)):
        text = text.decode("utf-8-sig")
    for raw in text.splitlines():
        if not raw.strip():
            continue
        m = VPL_LINE.match(raw)
        if not m:
            raise ValueError(f"unexpected VPL line: {raw[:60]!r}")
        code = VPL_BOOK_ALIASES.get(m.group(1), m.group(1))
        book = USFM_CODES.get(code)
        if book is None:
            raise ValueError(f"unknown VPL book: {m.group(1)!r}")
        verse_text = m.group(4)
        if not verse_text.strip():
            continue
        yield (book, int(m.group(2)), int(m.group(3)), verse_text)


def read_vpl(tid):
    zpath = download_vpl(tid)
    with zipfile.ZipFile(zpath) as z:
        name = f"{tid}_vpl.txt"
        if name not in z.namelist():
            names = [n for n in z.namelist() if n.lower().endswith(".txt")]
            if not names:
                raise ValueError(f"no .txt file in {zpath.name}")
            name = names[0]
        return z.read(name)


def load_vpl(tid):
    return list(parse_vpl(read_vpl(tid)))


# A full Protestant canon is about 31,000 verses. Anything shorter, without a
# completion marker, is a load that stopped part way and must be imported again.
COMPLETE_VERSES = 20_000


def verse_count(con, code):
    return con.execute(
        "SELECT COUNT(*) FROM verses WHERE translation=?", (code,)
    ).fetchone()[0]


def mark_complete(con, code, count):
    con.execute(
        "INSERT OR REPLACE INTO meta(key,value) VALUES(?,?)",
        (f"free:{code}", str(count)),
    )


def clear_translation(con, code):
    con.execute("DELETE FROM verses WHERE translation=?", (code,))
    con.execute("DELETE FROM translations WHERE code=?", (code,))
    con.execute("DELETE FROM meta WHERE key=?", (f"free:{code}",))
    con.commit()


def _backup_has_verses(path):
    if not path.exists() or path.stat().st_size < 1_000_000:
        return False
    try:
        con = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
        try:
            count = con.execute("SELECT COUNT(*) FROM verses").fetchone()[0]
        finally:
            con.close()
    except sqlite3.Error:
        return False
    return count > 1000


def ready(con, code):
    """True when this translation already finished a previous run."""
    count = verse_count(con, code)
    row = con.execute(
        "SELECT value FROM meta WHERE key=?", (f"free:{code}",)
    ).fetchone()
    if row is not None and row[0] == str(count) and count > 0:
        return True
    if row is None and count >= COMPLETE_VERSES:
        mark_complete(con, code, count)
        con.commit()
        return True
    if count:
        log(f"{code:5} incomplete ({count} verses), importing again")
        clear_translation(con, code)
    return False


def all_translations():
    for code, tid, name, short, language, lang_code, year, lic, direction, sort in TRANS:
        attribution = f"{name} — courtesy of eBible.org ({tid}). {lic}."
        yield (code, tid, name, short, language, lang_code, year, lic,
               direction, sort, attribution, "usfm")
    yield from OPEN_TRANS


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--db", type=Path, default=DB,
        help="target database (default: Resources/bible.db)",
    )
    args = parser.parse_args()
    db = args.db
    if not db.exists():
        sys.exit(f"missing {db}")
    backup = db.with_suffix(".db.before-free-bibles")
    # The first failed core build left a backup that is only an empty schema.
    # Keep a backup that already holds verses; replace the empty one.
    if not _backup_has_verses(backup):
        log("backing up db ->", backup.name)
        shutil.copy2(db, backup)

    con = sqlite3.connect(db)
    con.execute("PRAGMA journal_mode=OFF")
    con.execute("PRAGMA synchronous=OFF")
    con.execute("PRAGMA cache_size=-200000")

    total = 0
    for (code, tid, name, short, language, lang_code, year, lic, direction, sort,
         attribution, fmt) in all_translations():
        if ready(con, code):
            have = verse_count(con, code)
            log(f"{code:5} already present ({have} verses), skipping")
            continue
        cache = CACHE / (f"{tid}_vpl.zip" if fmt == "vpl" else f"{tid}.usfm.zip")
        try:
            rows = []
            if fmt == "vpl":
                for b, c, v, text in load_vpl(tid):
                    rows.append((code, b + 1, c, v, text, None, 0))
            else:
                zpath = download(tid)
                with zipfile.ZipFile(zpath) as z:
                    names = [n for n in z.namelist() if n.lower().endswith(".usfm")]
                    for n in names:
                        m = re.match(r"^(\d+)-([A-Z0-9]{3})", Path(n).name)
                        if not m or m.group(2) not in USFM_CODES:
                            continue
                        with z.open(n) as fh:
                            data = fh.read()
                        for r in parse_usfm(data):
                            rows.append((code, r[0] + 1, r[1], r[2], r[3], None, 0))
            if not rows:
                log(f"{code:5} FAILED to parse")
                continue
            con.executemany(
                "INSERT OR REPLACE INTO verses(translation,book,chapter,verse,text,tokens,has_red)"
                " VALUES(?,?,?,?,?,?,?)", rows)
            con.execute(
                "INSERT OR REPLACE INTO translations(code,name,short,language,lang_code,year,license,"
                "attribution,has_strongs,has_red,has_interlinear,source,bible_id,sort,direction)"
                " VALUES(?,?,?,?,?,?,?,?,0,0,0,'local',NULL,?,?)",
                (code, name, short, language, lang_code, year, lic,
                 attribution, sort, direction))
            mark_complete(con, code, len(rows))
            con.commit()
            log(f"{code:5} OK {len(rows):>6} verses  ({name})")
            total += len(rows)
        except Exception as e:  # keep going on a single bad download
            log(f"{code:5} ERROR {e}")
            try:
                clear_translation(con, code)
            except Exception as cleanup:
                log(f"{code:5} could not clear the partial rows: {cleanup}")
            try:
                cache.unlink()
            except OSError:
                pass

    con.execute(
        "INSERT OR REPLACE INTO meta(key,value) VALUES('built',?)",
        (time.strftime("%Y-%m-%d"),),
    )
    con.commit()
    con.close()
    log(f"done: {total} verses added; db = {db.stat().st_size // (1024*1024)} MB")


if __name__ == "__main__":
    main()
