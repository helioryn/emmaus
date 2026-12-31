#!/usr/bin/env python3
"""Build the `chapter_guides`, `book_guides` and `guide_sources` tables.

Every row is taken verbatim from a public-domain work; nothing here writes
new prose. The importer only extracts, cleans whitespace/page furniture and
splits a source into its own sections and questions, deterministically:

  * `what_happens` / `outline` — the chapter introduction Matthew Henry wrote
    for that chapter (already bundled in `commentaries`), with its enumerated
    "I. ... II. ..." points parsed out.
  * `question` — the per-chapter questions from Daniel P. Kidder's
    *Questions on the New Testament* (1850), capped at five per chapter.
    The book prints questions only; the answer shown in the app is the
    Scripture passage the question's own verse-range heading points to.
  * `christ` — the per-book chapter of A. M. Hodgkin's *Christ in All the
    Scriptures* (3rd ed., 1909). Books the author treats together (for
    example 1 & 2 Corinthians) share that chapter's text.
  * `timeline` — the "DATE" line of C. I. Scofield's 1917 book introduction
    for books where that edition gives one (NT Gospels, Acts, Epistles and
    Revelation).

Sources, editions, licence evidence and extraction rules are recorded in
`docs/chapter-guides-sources.md` and `DATA-LICENSES.md`.

Usage:
    python3 tools/import_chapter_guides.py
    python3 tools/import_chapter_guides.py --raw DIR --db PATH
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_RAW = ROOT / "data" / "raw"
DEFAULT_DB = ROOT / "Resources" / "bible.db"

# helloao commentary file ids -> books.id
CODES = {
    "GEN": 1, "EXO": 2, "LEV": 3, "NUM": 4, "DEU": 5, "JOS": 6, "JDG": 7, "RUT": 8,
    "1SA": 9, "2SA": 10, "1KI": 11, "2KI": 12, "1CH": 13, "2CH": 14, "EZR": 15,
    "NEH": 16, "EST": 17, "JOB": 18, "PSA": 19, "PRO": 20, "ECC": 21, "SNG": 22,
    "ISA": 23, "JER": 24, "LAM": 25, "EZK": 26, "DAN": 27, "HOS": 28, "JOL": 29,
    "AMO": 30, "OBA": 31, "JON": 32, "MIC": 33, "NAM": 34, "HAB": 35, "ZEP": 36,
    "HAG": 37, "ZEC": 38, "MAL": 39, "MAT": 40, "MRK": 41, "LUK": 42, "JHN": 43,
    "ACT": 44, "ROM": 45, "1CO": 46, "2CO": 47, "GAL": 48, "EPH": 49, "PHP": 50,
    "COL": 51, "1TH": 52, "2TH": 53, "1TI": 54, "2TI": 55, "TIT": 56, "PHM": 57,
    "HEB": 58, "JAS": 59, "1PE": 60, "2PE": 61, "1JN": 62, "2JN": 63, "3JN": 64,
    "JUD": 65, "REV": 66,
}

# Raw source files fetched by tools/fetch_chapter_guides.py.
HODGKIN_FILE = "hodgkin_1909_djvu.txt"
KIDDER_FILE = "kidder_1850_djvu.txt"
HODGKIN_SHA256 = "968b2e1e9832e6ef41dd3e1ad23843b299cfec4005b4828029b55c380b410cb5"
KIDDER_SHA256 = "b58cf9e22e90049087b13dc1d5a4e14acc9fb913167f39e50f9b4f182b3cb4c9"
HODGKIN_URL = "https://archive.org/download/christinallscrip00hodguoft/christinallscrip00hodguoft_djvu.txt"
KIDDER_URL = "https://archive.org/download/questionsonnewte00kidd/questionsonnewte00kidd_djvu.txt"

SOURCES = [
    {
        "id": "matthew-henry",
        "title": "Matthew Henry's Commentary",
        "author": "Matthew Henry (1662–1714)",
        "edition": "Exposition of the Old and New Testaments (1706–1710), chapter introductions",
        "licence": "Public domain (CC Public Domain Mark 1.0 on the Free Use Bible API record)",
        "attribution": "Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain.",
        "url": "https://bible.helloao.org/api/c/matthew-henry/books.json",
    },
    {
        "id": "kidder-questions",
        "title": "Questions on the New Testament",
        "author": "Daniel P. Kidder, ed. (1815–1891)",
        "edition": "New York: Lane & Scott, 1850",
        "licence": "Public domain (published 1850; Library of Congress digitised copy, no known copyright restrictions)",
        "attribution": "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.",
        "url": "https://archive.org/details/questionsonnewte00kidd",
    },
    {
        "id": "hodgkin-christ-scriptures",
        "title": "Christ in All the Scriptures",
        "author": "A. M. Hodgkin",
        "edition": "3rd edition (eleventh thousand), London: Alfred Holness, 1909",
        "licence": "Public domain (published 1909, before 1929; University of Toronto scan marked NOT_IN_COPYRIGHT)",
        "attribution": "A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain.",
        "url": "https://archive.org/details/christinallscrip00hodguoft",
    },
    {
        "id": "scofield",
        "title": "Scofield Reference Notes",
        "author": "C. I. Scofield (1843–1921)",
        "edition": "1917 edition, book introductions (DATE notes)",
        "licence": "Public domain (CrossWire module licence: Public Domain)",
        "attribution": "C. I. Scofield, Scofield Reference Notes (1917 edition), public domain.",
        "url": "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Scofield",
    },
    {
        "id": "openbible-crossrefs",
        "title": "Bible Cross References",
        "author": "openbible.info",
        "edition": "cross_references.txt, 2024-11-04 (the bundled `cross_refs` table)",
        "licence": "CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/",
        "attribution": "Cross references from www.openbible.info (CC BY 4.0).",
        "url": "https://www.openbible.info/labs/cross-references/",
    },
]

MAX_QUESTIONS = 5

# ---------------------------------------------------------------------------
# Matthew Henry: chapter introduction + enumerated outline
# ---------------------------------------------------------------------------

ROMAN = [
    "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII",
    "XIII", "XIV", "XV", "XVI", "XVII", "XVIII", "XIX", "XX", "XXI", "XXII",
    "XXIII", "XXIV", "XXV", "XXVI", "XXVII", "XXVIII",
]
ROMAN_TO_INT = {r: i + 1 for i, r in enumerate(ROMAN)}


def clean_prose(text: str) -> str:
    """Collapse line-wrap whitespace in a pre-digital prose block."""
    text = text.replace("\r", " ")
    text = re.sub(r"\s+", " ", text)
    return text.strip()


def split_outline(text: str):
    """Split the Roman-numbered points of a chapter introduction.

    Returns a list of (roman_label, point_text) when the introduction has an
    enumerated sequence I., II., ...; otherwise an empty list. Pure and
    deterministic: only matches an increasing sequence starting at I.
    """
    cands = [
        (m.start(), m.end(), ROMAN_TO_INT[m.group(1)])
        for m in re.finditer(r"(?:^|\s|\()([IVX]{1,4})\.\s+", text)
        if m.group(1) in ROMAN_TO_INT
    ]
    best = None
    for start_i, (_, _, value) in enumerate(cands):
        if value != 1:
            continue
        seq = [cands[start_i]]
        expect = 2
        for s2, e2, v2 in cands[start_i + 1:]:
            if v2 == expect:
                seq.append((s2, e2, v2))
                expect += 1
        if len(seq) >= 2 and (best is None or len(seq) > len(best)):
            best = seq
    if not best:
        return []
    items = []
    for j, (_, end, value) in enumerate(best):
        stop = best[j + 1][0] if j + 1 < len(best) else len(text)
        point = clean_prose(text[end:stop])
        if point:
            items.append((ROMAN[value - 1], point))
    return items


def load_json_text(path: Path, key: str):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return None
    value = data.get("chapter", {}).get(key)
    if isinstance(value, str) and value.strip():
        return clean_prose(value)
    return None


def matthew_henry_rows(commentary_dir: Path, books: dict[int, int]):
    """Rows from data/raw/commentaries/matthew-henry/<BOOK>-<chapter>.json.

    Files outside the book's real chapter range are skipped: the Free Use Bible
    API currently carries a stray Matthew Henry `ISA-68.json` (Isaiah 58's
    introduction filed as chapter 68 of a 66-chapter book). It is not
    renumbered or merged.
    """
    rows = []
    workdir = commentary_dir / "matthew-henry"
    if not workdir.is_dir():
        return rows
    for path in sorted(workdir.glob("*.json")):
        m = re.match(r"^([A-Z0-9]{3})-(\d+)\.json$", path.name)
        if not m or m.group(1) not in CODES:
            continue
        book, chapter = CODES[m.group(1)], int(m.group(2))
        max_chapter = books.get(book, 0)
        if chapter < 1 or chapter > max_chapter:
            continue
        intro = load_json_text(path, "introduction")
        if not intro:
            continue
        rows.append(("chapter_guides", book, chapter, "what_happens", 0, intro, None, "matthew-henry"))
        for position, (label, point) in enumerate(split_outline(intro)):
            rows.append(("chapter_guides", book, chapter, "outline", position, point, label, "matthew-henry"))
    rows.sort(key=lambda r: (r[1], r[2], r[3], r[4]))
    return rows


# ---------------------------------------------------------------------------
# Kidder, Questions on the New Testament (1850)
# ---------------------------------------------------------------------------

KIDDER_TITLES = [
    ("MATTHEW.", 40), ("MARK.", 41), ("LUKE.", 42), ("ST. JOHN.", 43),
    ("THE ACTS OF THE APOSTLES.", 44), ("THE EPISTLE TO THE ROMANS.", 45),
    ("FIRST EPISTLE TO THE CORINTHIANS.", 46), ("SECOND EPISTLE TO THE CORINTHIANS.", 47),
    ("THE EPISTLE TO THE GALATIANS.", 48), ("THE EPISTLE TO THE EPHESIANS.", 49),
    ("THE EPISTLE TO THE PHILIPPIANS.", 50), ("THE EPISTLE TO THE COLOSSIANS.", 51),
    ("FIRST EPISTLE TO THE THESSALONIANS.", 52), ("SECOND EPISTLE TO THE THESSALONIANS.", 53),
    ("FIRST EPISTLE TO TIMOTHY.", 54), ("SECOND EPISTLE TO TIMOTHY.", 55),
    ("THE EPISTLE TO TITUS.", 56), ("THE EPISTLE TO PHILEMON.", 57),
    ("THE EPISTLE TO THE HEBREWS.", 58), ("THE GENERAL EPISTLE OF JAMES.", 59),
    ("THE FIRST EPISTLE GENERAL OF PETER.", 60), ("THE SECOND EPISTLE GENERAL OF PETER.", 61),
    ("THE FIRST EPISTLE GENERAL OF JOHN.", 62), ("THE SECOND EPISTLE OF JOHN.", 63),
    ("THE THIRD EPISTLE OF JOHN.", 64), ("THE GENERAL EPISTLE OF JUDE.", 65),
    ("THE REVELATION OF ST. JOHN THE DIVINE.", 66),
]
KIDDER_TITLE_NAMES = {name for name, _ in KIDDER_TITLES}
KIDDER_SINGLE_CHAPTER = {57, 63, 64, 65}  # Philemon, 2 John, 3 John, Jude
KIDDER_BOOK_CHAPTERS = {
    40: 28, 41: 16, 42: 24, 43: 21, 44: 28, 45: 16, 46: 16, 47: 13, 48: 6, 49: 6,
    50: 4, 51: 4, 52: 5, 53: 3, 54: 6, 55: 4, 56: 3, 57: 1, 58: 13, 59: 5, 60: 5,
    61: 3, 62: 5, 63: 1, 64: 1, 65: 1, 66: 22,
}
KIDDER_HEAD_RE = re.compile(
    r"(?<![A-Za-z])[A-Za-z.\-]{0,8}hap\b\s*[.,]?\s*"
    r"([A-Za-z0-9]{1,8}(?:\s+[IVXl1O0Y]{1,3})?)\s*[,.]\s*",
    re.IGNORECASE,
)
# OCR reads digits in verse ranges as these letters (e.g. 1-T = 1-7, 2-G = 2-6,
# 1-1 V = 1-17, T- 18 = 7-18); '*' is stray scan noise inside a number.
KIDDER_OCR_CHARS = "0-9lIOTGV*"
KIDDER_NUM = rf"[{KIDDER_OCR_CHARS}]{{1,3}}(?:\s+[{KIDDER_OCR_CHARS}]{{1,2}})?"
KIDDER_INITIAL_RANGE_RE = re.compile(
    rf"^[-–—]?\s*({KIDDER_NUM})\s*[-–—,]\s*({KIDDER_NUM})\s*[.,]\s*"
)
KIDDER_INITIAL_SINGLE_RE = re.compile(
    rf"^[-–—]?\s*({KIDDER_NUM})\s*[.,]\s*"
)
KIDDER_INNER_RANGE_RE = re.compile(
    rf"(?:^|\s)({KIDDER_NUM})\s*[-–—,]\s*({KIDDER_NUM})\s*[.,]\s+(?=[A-Z\"'(]|$)"
)
KIDDER_LEAD_SINGLE_RE = re.compile(
    rf"(?:^|(?<=[?!]))\s*({KIDDER_NUM})\s*[.,]\s+(?=[A-Z\"'(])"
)
# Inline cross-references printed in the source ("Exod. xxxiv, 28-35.",
# "Chap, xxii, 3.", "1 Cor. v, 3, 4.") trail the preceding question; they are
# not verse-range headings and must not start a new range or chapter.
BOOK_REF_PREFIX_RE = re.compile(
    r"(?:[0-9]\s*)?[A-Za-z]+\.?,?\s+[ivxlIVXL]+,\.?\s*$"
)
QUESTION_LEADING_REF_RE = re.compile(
    r"^\s*(?:[0-9]\s*)?[A-Za-z]+\.?,?\s+[ivxlIVXL]+,\s*\d+(?:\s*[-,]\s*\d+)?\s*[.,]\s*"
)
QUESTION_ALLOWED_RE = re.compile(r"[A-Za-z0-9 ,.;:'\"()\-?]+")
QUESTION_OCR_REJECT_RE = re.compile(r"[^A-Za-z0-9 ,.;:'\"()\-?]")


def kidder_roman(token: str):
    """Read OCR-damaged Roman chapter numerals (Ill, YI, XI Y, XXYII...)."""
    token = re.sub(r"\s+", "", token).upper()
    token = (
        token.replace("Y", "V")
        .replace("T", "I")
        .replace("L", "I")
        .replace("1", "I")
        .replace("O", "I")
        .replace("0", "I")
    )
    return ROMAN_TO_INT.get(token)


def kidder_num(token: str):
    """Read a verse number with OCR letter-for-digit substitutions."""
    text = re.sub(r"\s+", "", token).replace("*", "")
    text = (
        text.replace("l", "1")
        .replace("I", "1")
        .replace("O", "0")
        .replace("o", "0")
        .replace("T", "7")
        .replace("G", "6")
        .replace("V", "7")
    )
    if not text.isdigit():
        return None
    value = int(text)
    return value if value > 0 else None


def kidder_stream_lines(raw: str):
    """Strip blank lines, unwrap hyphenated words and wrapped book titles."""
    rawlines = [re.sub(r"\s+", " ", line).strip() for line in raw.split("\n")]
    lines = [line for line in rawlines if line]
    out = []
    for line in lines:
        if out and out[-1].endswith("-") and line[:1].islower():
            out[-1] = out[-1][:-1] + line
        elif out and out[-1].endswith("-") and (out[-1][:-1] + line) in KIDDER_TITLE_NAMES:
            out[-1] = out[-1][:-1] + line
        elif out and (out[-1] + " " + line) in KIDDER_TITLE_NAMES:
            out[-1] = out[-1] + " " + line
        else:
            out.append(line)
    return out


def kidder_book_chunks(raw: str):
    """Split the scanned question book into its 27 New Testament books."""
    lines = kidder_stream_lines(raw)
    title_at = {}
    for index, line in enumerate(lines):
        for name, book in KIDDER_TITLES:
            if line == name:
                title_at[index] = book
    marks = sorted(title_at.items())
    if len(marks) != 27:
        raise ValueError(f"expected 27 book titles in the Kidder scan, found {len(marks)}")
    end = len(lines)
    for index in range(marks[-1][0], len(lines)):
        if lines[index] == "THE END.":
            end = index
            break
    chunks = {}
    for k, (start, book) in enumerate(marks):
        stop = marks[k + 1][0] if k + 1 < len(marks) else end
        body = []
        for index in range(start + 1, stop):
            line = lines[index]
            if not line or re.fullmatch(r"\d+", line):
                continue
            # page running heads: "QUESTIONS ON MATTHEW." / "12 QUESTIONS ON MARK." / "QUESTIONS OX LUKE. 13"
            if re.search(r"QUESTIONS\s+(?:ON|OX|OK|OIST)\b", line):
                continue
            body.append(line)
        chunks[book] = body
    return chunks


def kidder_clean_question(text: str):
    """Return a readable question ending in '?' or None for OCR noise."""
    q = QUESTION_LEADING_REF_RE.sub("", text).strip()
    q = re.sub(r"\s+", " ", q).strip().lstrip("\"'").strip()
    q = re.sub(r"\.\s*\?$", "?", q)
    q = re.sub(r"\s+([?,.;:])", r"\1", q)
    if not q.endswith("?"):
        return None
    if len(q) < 10 or len(q) > 140:
        return None
    if QUESTION_OCR_REJECT_RE.search(q):
        return None
    # OCR line-wrap fusions such as "didJesus" / "inChrist" mark a damaged question.
    if re.search(r"[a-z][A-Z]", q):
        return None
    if "?" in q[:-1]:
        return None
    words = q[:-1].split()
    if len(words) < 2:
        return None
    for word in words:
        core = word.strip(".,;:()\"'")
        if not core:
            return None
        if len(core) == 1 and not core.isdigit():
            if not core.isalpha():
                return None
            if core.isupper():
                return None
    return q


def kidder_chapter_marks(text: str, max_chapter: int):
    """Chapter headings in increasing order; duplicates/inline refs are skipped."""
    marks = []
    last = 0
    for m in KIDDER_HEAD_RE.finditer(text):
        raw = m.group(1).strip()
        if raw.islower():
            # Inline cross-refs reuse the heading word with a lower-case numeral:
            # "Chap, xxii, 3." / "Chap, vi, 5.".
            continue
        chapter = kidder_roman(raw)
        if chapter is None or chapter < 1 or chapter > max_chapter:
            continue
        if chapter <= last:
            # Never overwrite an earlier chapter; monotonic progression only.
            continue
        if not (
            KIDDER_INITIAL_RANGE_RE.match(text[m.end():])
            or KIDDER_INITIAL_SINGLE_RE.match(text[m.end():])
        ):
            continue
        marks.append((m.start(), m.end(), chapter))
        last = chapter
    return marks


def kidder_parse_initial(segment: str):
    """Parse the verse heading right after a chapter marker."""
    m = KIDDER_INITIAL_RANGE_RE.match(segment)
    if m:
        low = kidder_num(m.group(1))
        high = kidder_num(m.group(2))
        if low is not None and high is not None:
            return (low, high), segment[m.end():]
    m = KIDDER_INITIAL_SINGLE_RE.match(segment)
    if m:
        value = kidder_num(m.group(1))
        if value is not None:
            return (value, value), segment[m.end():]
    return None, segment


def kidder_repair_ranges(ranges, max_verse):
    """Clamp/drop OCR-damaged ranges using the next heading and chapter length.

    A reversed or out-of-range end is repaired from the next printed heading's
    start (end = next_start - 1) or the chapter's last verse; if no valid range
    can be derived the entry is dropped (its questions are not shipped).
    """
    out = list(ranges)
    n = len(ranges)
    for i, rng in enumerate(ranges):
        if rng is None:
            out[i] = None
            continue
        low, high = rng
        if low is None or low < 1 or (max_verse is not None and low > max_verse):
            out[i] = None
            continue
        end = high if (high is not None and high >= low) else None
        if end is not None and max_verse is not None and end > max_verse:
            end = None
        if end is None:
            next_start = None
            for j in range(i + 1, n):
                nxt = ranges[j]
                if nxt is not None and nxt[0] is not None and nxt[0] > low:
                    next_start = nxt[0]
                    break
            if next_start is not None:
                end = next_start - 1
            elif max_verse is not None:
                end = max_verse
        if end is not None and max_verse is not None:
            end = min(end, max_verse)
        out[i] = (low, end) if (end is not None and end >= low) else None
    return out


def _push_ordered(ordered, verse_range, text):
    if ordered and ordered[-1][0] == verse_range:
        ordered[-1][1].append(text)
    else:
        ordered.append((verse_range, [text]))


def kidder_questions_in_segment(segment: str, initial_range=None, max_verse=None):
    """Extract (range, question) pairs from one chapter segment."""
    events = []
    for m in KIDDER_INNER_RANGE_RE.finditer(segment):
        token_start = m.start(1)
        before = segment[max(0, token_start - 45):token_start]
        if BOOK_REF_PREFIX_RE.search(before):
            continue
        low = kidder_num(m.group(1))
        high = kidder_num(m.group(2))
        if low is None or high is None:
            continue
        events.append((token_start, m.end(), (low, high)))
    chunks = []
    start = 0
    current = initial_range
    for pos, end, rng in events:
        chunks.append((current, segment[start:pos]))
        current = rng
        start = end
    chunks.append((current, segment[start:]))

    ordered = []
    for rng, chunk in chunks:
        sub_start = 0
        local = rng
        for m in KIDDER_LEAD_SINGLE_RE.finditer(chunk):
            value = kidder_num(m.group(1))
            if value is None:
                continue
            text = chunk[sub_start:m.start()]
            if text.strip():
                _push_ordered(ordered, local, text)
            local = (value, value)
            sub_start = m.end()
        tail = chunk[sub_start:]
        if tail.strip():
            _push_ordered(ordered, local, tail)

    repaired = kidder_repair_ranges([r for r, _ in ordered], max_verse)
    out = []
    for (_, texts), fixed in zip(ordered, repaired):
        if fixed is None:
            continue
        for text in texts:
            # The scan often reads a question mark as "!"; treat both as ends.
            for part in re.split(r"[?!]", text)[:-1]:
                question = kidder_clean_question(part + "?")
                if question:
                    out.append((fixed, question))
    return out


def parse_kidder(raw: str, chapter_verses=None):
    """Return {(book, chapter): [(verse_start, verse_end), question]}."""
    chunks = kidder_book_chunks(raw)
    out = {}
    for book, lines in sorted(chunks.items()):
        text = " ".join(lines)
        max_chapter = KIDDER_BOOK_CHAPTERS.get(book, 0)
        marks = kidder_chapter_marks(text, max_chapter)
        if not marks and book in KIDDER_SINGLE_CHAPTER:
            marks = [(0, 0, 1)]
        for index, (_, end_pos, chapter) in enumerate(marks):
            stop = marks[index + 1][0] if index + 1 < len(marks) else len(text)
            initial, segment = kidder_parse_initial(text[end_pos:stop])
            max_verse = None
            if chapter_verses is not None:
                max_verse = chapter_verses.get((book, chapter))
            questions = kidder_questions_in_segment(segment, initial, max_verse)
            if questions:
                out[(book, chapter)] = questions
    return out


def select_questions(questions, limit=MAX_QUESTIONS):
    """Deterministically pick at most `limit` questions, spread across the chapter."""
    if len(questions) <= limit:
        return list(questions)
    n = len(questions)
    indices = []
    for i in range(limit):
        index = round(i * (n - 1) / (limit - 1))
        if index not in indices:
            indices.append(index)
    return [questions[index] for index in indices]


def kidder_rows(raw: str, chapter_verses=None):
    rows = []
    parsed = parse_kidder(raw, chapter_verses)
    for (book, chapter), questions in sorted(parsed.items()):
        for position, (verse_range, question) in enumerate(select_questions(questions)):
            if not verse_range:
                continue
            low, high = verse_range
            if chapter_verses is not None and (book, chapter) in chapter_verses:
                max_verse = chapter_verses[(book, chapter)]
                low = max(1, low)
                high = min(high, max_verse)
            if high < low:
                continue
            detail = f"{low}-{high}"
            rows.append(("chapter_guides", book, chapter, "question", position, question, detail, "kidder-questions"))
    return rows


# ---------------------------------------------------------------------------
# Hodgkin, Christ in All the Scriptures (1909)
# ---------------------------------------------------------------------------

HODGKIN_OT = {
    "1. GENESIS": 1, "2. EXODUS": 2, "3. LEVITICUS": 3, "4. NUMBERS": 4,
    "5. DEUTERONOMY": 5, "1. JOSHUA": 6, "2. JUDGES": 7, "3. RUTH": 8,
    "5. 1 SAMUEL": 9, "6. 2 SAMUEL": 10, "7. 1 KINGS": 11, "8. 2 KINGS": 12,
    "9. 1 CHRONICLES": 13, "10. 2 CHRONICLES": 14, "12. NEHEMIAH": 16,
    "13. ESTHER": 17, "1. JOB": 18, "2. PSALMS": 19, "3. PROVERBS": 20,
    "4. ECCLESIASTES": 21, "5. THE SONG OF SONGS": 22, "2. ISAIAH": 23,
    "3. JEREMIAH": 24, "4. LAMENTATIONS": 25, "5. EZEKIEL": 26, "6. DANIEL": 27,
    "8. HOSEA": 28, "9. JOEL": 29, "10. AMOS": 30, "11. OBADIAH": 31,
    "12. JONAH": 32, "13. MICAH": 33, "14. NAHUM": 34, "15. HABAKKUK": 35,
    "16. ZEPHANIAH": 36, "17. HAGGAI": 37, "18. ZECHARIAH": 38, "19. MALACHI": 39,
}
HODGKIN_NT = {
    "MATTHEW": 40, "MARK": 41, "LUKE": 42, "JOHN": 43, "ACTS": 44, "ROMANS": 45,
    "1 AND 2 CORINTHIANS": (46, 47), "GALATIANS": 48, "EPHESIANS": 49,
    "PHILIPPIANS": 50, "COLOSSIANS": 51,
    "1 AND 2 THESSALONIANS": (52, 53), "1 AND 2 TIMOTHY": (54, 55),
    "TITUS": 56, "PHILEMON": 57, "HEBREWS": 58, "JAMES": 59,
    "1 AND 2 PETER": (60, 61), "1 JOHN": 62, "2 AND 3 JOHN": (63, 64),
    "JUDE": 65, "REVELATION": 66,
}
HODGKIN_SKIP_OT = {
    "4. THE SIX BOOKS OF KINGS", "7. THE MINOR PROPHETS", "1. GENERAL VIEW OF PROPHECY",
}
HODGKIN_HEADER_RE = re.compile(r"(?:CHR[I1]ST|CHKIST|CHEIST)\s+IN\b")
HODGKIN_SECTION_RE = re.compile(
    r"^(?:[IVX]+\.?\s+.*(?:CHRIST|CHKIST|CHEIST)\s+IN\b.*|THE GOSPELS)$"
)


def hodgkin_is_header(line: str) -> bool:
    if not line:
        return False
    if re.fullmatch(r"[0-9A-Z ,.'\-]+", line) and HODGKIN_HEADER_RE.search(line):
        return True
    return False


def hodgkin_heading(line: str):
    upper = re.sub(r"\s+", " ", line).strip().upper()
    if not upper:
        return None
    if upper == "EZRA." or upper.startswith("EZRA."):
        # In the 1909 scan the "11. Ezra" heading lost its number and runs into the text.
        return ("book", 15, "ezra")
    if upper.startswith("11. EZRA"):
        return ("book", 15, None)
    if upper in HODGKIN_OT:
        return ("book", HODGKIN_OT[upper], None)
    if upper in HODGKIN_SKIP_OT:
        return ("skip", None, None)
    if upper in HODGKIN_NT:
        return ("book", HODGKIN_NT[upper], None)
    if HODGKIN_SECTION_RE.match(upper):
        return ("skip", None, None)
    return None


def parse_hodgkin(raw: str):
    """Return {book_id: cleaned section text} for the 66 Bible books."""
    lines = []
    for line in raw.split("\n"):
        cleaned = re.sub(r"\s+", " ", line).strip()
        lines.append(cleaned)

    start = 0
    for index, line in enumerate(lines):
        if re.fullmatch(r"II\.?\s+CHRIST IN THE PENTATEUCH", line, re.I) and line.isupper():
            start = index
            break
    end = len(lines)
    for index in range(start, len(lines)):
        if re.match(r"^(?:INDEX|INDEX\.)\s*$", lines[index]) or lines[index].startswith("Genesis|Revelation"):
            end = index
            break

    headings = []
    for index in range(start + 1, end):
        heading = hodgkin_heading(lines[index])
        if heading:
            headings.append((index, heading))

    books = {}
    for k, (index, (kind, book, special)) in enumerate(headings):
        if kind != "book":
            continue
        stop = headings[k + 1][0] if k + 1 < len(headings) else end
        body = []
        for x in range(index + 1, stop):
            line = lines[x]
            if hodgkin_is_header(line) or re.fullmatch(r"\d{1,3}", line):
                continue
            body.append(line)
        if special == "ezra":
            m = re.match(r"^Ezra\.\s+(.*)$", lines[index])
            if m and m.group(1):
                body.insert(0, m.group(1))
        paragraphs = []
        current = []

        def flush():
            if not current:
                return
            joined = current[0]
            for line in current[1:]:
                if joined.endswith("-") and line[:1].islower():
                    joined = joined[:-1] + line
                else:
                    joined = joined + " " + line
            text = re.sub(r"\s+", " ", joined).strip()
            if text and not hodgkin_is_header(text):
                paragraphs.append(text)
            current.clear()

        for line in body:
            if line:
                current.append(line)
            else:
                flush()
        flush()
        text = "\n\n".join(paragraphs).strip()
        if isinstance(book, tuple):
            for one in book:
                books[one] = text
        else:
            books[book] = text
    return books


def hodgkin_rows(raw: str):
    rows = []
    books = parse_hodgkin(raw)
    for book in sorted(books):
        text = books[book]
        if not text:
            continue
        rows.append(("book_guides", book, 0, "christ", 0, text, None, "hodgkin-christ-scriptures"))
    return rows


# ---------------------------------------------------------------------------
# Scofield: book introduction DATE lines (timeline)
# ---------------------------------------------------------------------------

SENTENCE_END_RE = re.compile(r"(?<=[a-z0-9\)])\.(?=\s)")
MAX_TIMELINE_CHARS = 300


def trim_timeline(value: str, limit: int = MAX_TIMELINE_CHARS) -> str:
    """Keep whole sentences up to `limit` characters (never cut mid-sentence)."""
    value = clean_prose(value)
    if len(value) <= limit:
        return value
    out = ""
    start = 0
    for match in SENTENCE_END_RE.finditer(value):
        sentence = value[start:match.end()].strip()
        candidate = sentence if not out else out + " " + sentence
        if len(candidate) > limit:
            break
        out = candidate
        start = match.end()
    if not out:
        cut = value[:limit].rsplit(" ", 1)[0].rstrip(";:,")
        out = cut + "…"
    if out and out[-1] not in ".?!" and not out.endswith("…"):
        out += "."
    return out


def scofield_rows(commentary_dir: Path):
    """DATE field from each Scofield book introduction (when present)."""
    rows = []
    workdir = commentary_dir / "scofield"
    if not workdir.is_dir():
        return rows
    for path in sorted(workdir.glob("*-1.json")):
        m = re.match(r"^([A-Z0-9]{3})-1\.json$", path.name)
        if not m or m.group(1) not in CODES:
            continue
        book = CODES[m.group(1)]
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            continue
        content = data.get("chapter", {}).get("content", [])
        if not content:
            continue
        first = content[0].get("content")
        if isinstance(first, list):
            first = "".join(str(x) for x in first)
        if not isinstance(first, str) or not first.startswith("Book Introduction"):
            continue
        match = re.search(r"DATE:\s*(.*?)(?=\s(?:WRITER|THEME|TITLE):|\Z)", first, re.S)
        if not match:
            continue
        value = trim_timeline(match.group(1))
        if value:
            rows.append(("book_guides", book, 0, "timeline", 0, value, None, "scofield"))
    rows.sort(key=lambda r: (r[1], r[3], r[4]))
    return rows


# ---------------------------------------------------------------------------
# Writing the database + determinism digest
# ---------------------------------------------------------------------------

DDL = [
    """
    CREATE TABLE chapter_guides(
        book INTEGER NOT NULL,
        chapter INTEGER NOT NULL,
        section TEXT NOT NULL,
        position INTEGER NOT NULL,
        body TEXT NOT NULL,
        detail TEXT,
        source TEXT NOT NULL,
        PRIMARY KEY(book, chapter, section, position)
    )
    """,
    """
    CREATE TABLE book_guides(
        book INTEGER NOT NULL,
        section TEXT NOT NULL,
        position INTEGER NOT NULL,
        body TEXT NOT NULL,
        detail TEXT,
        source TEXT NOT NULL,
        PRIMARY KEY(book, section, position)
    )
    """,
    """
    CREATE TABLE guide_sources(
        id TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        author TEXT NOT NULL,
        edition TEXT NOT NULL,
        licence TEXT NOT NULL,
        attribution TEXT NOT NULL,
        url TEXT NOT NULL
    )
    """,
]


def rows_digest(rows) -> str:
    digest = hashlib.sha256()
    for row in sorted(rows, key=lambda r: (r[0], r[1], r[2], r[3], r[4])):
        digest.update(json.dumps(list(row), ensure_ascii=False).encode("utf-8"))
        digest.update(b"\n")
    return digest.hexdigest()


def build_rows(raw_dir: Path, books: dict[int, int], chapter_verses: dict[tuple[int, int], int]):
    commentary_dir = raw_dir / "commentaries"
    chapter_rows = []
    chapter_rows += matthew_henry_rows(commentary_dir, books)
    kidder_path = raw_dir / "chapter-guides" / KIDDER_FILE
    if kidder_path.is_file():
        chapter_rows += kidder_rows(
            kidder_path.read_text(encoding="utf-8", errors="ignore"), chapter_verses
        )
    book_rows = []
    hodgkin_path = raw_dir / "chapter-guides" / HODGKIN_FILE
    if hodgkin_path.is_file():
        book_rows += hodgkin_rows(hodgkin_path.read_text(encoding="utf-8", errors="ignore"))
    book_rows += scofield_rows(commentary_dir)
    return chapter_rows, book_rows


def validate(chapter_rows, book_rows, books, chapter_verses):
    """Fail fast if any row breaks the schema, bounds or attribution rules."""
    source_ids = {s["id"] for s in SOURCES}
    for source in SOURCES:
        for key in ("id", "title", "author", "edition", "licence", "attribution", "url"):
            if not str(source.get(key, "")).strip():
                raise ValueError(f"source {source.get('id')} is missing {key}")
        if "public domain" not in source["licence"].lower() and "cc by" not in source["licence"].lower():
            raise ValueError(f"source {source['id']} has no recognised licence")
        if not source["url"].startswith("https://"):
            raise ValueError(f"source {source['id']} url must be https")
    chapter_keys = set()
    for table, book, chapter, section, position, body, detail, source in chapter_rows:
        if table != "chapter_guides":
            raise ValueError(f"unexpected table {table}")
        if source not in source_ids:
            raise ValueError(f"unknown source {source}")
        if book not in books:
            raise ValueError(f"book out of range: {book}")
        max_ch = books[book]
        if chapter < 1 or chapter > max_ch:
            raise ValueError(f"chapter out of range: {book}:{chapter} (max {max_ch})")
        key = (book, chapter, section, position)
        if key in chapter_keys:
            raise ValueError(f"duplicate chapter guide key {key}")
        chapter_keys.add(key)
        if not str(body).strip():
            raise ValueError(f"empty body for {key}")
        if section not in ("what_happens", "outline", "question"):
            raise ValueError(f"unknown chapter section {section}")
        if section == "question":
            if detail is None:
                raise ValueError(f"question without a verse range for {key}")
            parts = detail.split("-")
            if len(parts) != 2 or not all(p.isdigit() for p in parts):
                raise ValueError(f"bad question range {detail!r} for {key}")
            start, end_c = int(parts[0]), int(parts[1])
            max_verse = chapter_verses.get((book, chapter))
            if max_verse is None or max_verse < 1:
                raise ValueError(f"missing verse count for {book}:{chapter}")
            if start < 1 or end_c < start or end_c > max_verse:
                raise ValueError(
                    f"question range {detail!r} out of bounds for {book}:{chapter} (max {max_verse})"
                )
    question_counts = {}
    book_keys = set()
    for table, book, chapter, section, position, body, detail, source in book_rows:
        if table != "book_guides":
            raise ValueError(f"unexpected table {table}")
        if source not in source_ids:
            raise ValueError(f"unknown source {source}")
        if book not in books:
            raise ValueError(f"book out of range: {book}")
        key = (book, section, position)
        if key in book_keys:
            raise ValueError(f"duplicate book guide key {key}")
        book_keys.add(key)
        if not str(body).strip():
            raise ValueError(f"empty body for {key}")
        if section not in ("christ", "timeline"):
            raise ValueError(f"unknown book section {section}")
    for _, book, chapter, section, _, _, _, _ in chapter_rows:
        if section == "question":
            question_counts[(book, chapter)] = question_counts.get((book, chapter), 0) + 1
    for key, count in question_counts.items():
        if count > MAX_QUESTIONS:
            raise ValueError(f"too many questions for {key}: {count}")


# Coverage floors, just under the documented counts in
# docs/chapter-guides-sources.md (what_happens 1,155 chapters, outline
# 1,073, questions 260 NT chapters, christ 66 books, timeline 24 books).
# A partial raw tree must fail loudly instead of producing a thin library
# whose guides screen looks empty.
COVERAGE_MINIMUMS = {
    ("chapter", "what_happens"): 1100,
    ("chapter", "outline"): 1000,
    ("chapter", "question"): 250,
    ("book", "christ"): 66,
    ("book", "timeline"): 20,
}


def validate_coverage(chapter_rows, book_rows):
    """Fail if guide coverage is below the floors (distinct chapters/books)."""
    seen = {}
    for _table, book, chapter, section, *_rest in chapter_rows:
        seen.setdefault(("chapter", section), set()).add((book, chapter))
    for _table, book, _chapter, section, *_rest in book_rows:
        seen.setdefault(("book", section), set()).add(book)
    problems = []
    for key, minimum in COVERAGE_MINIMUMS.items():
        count = len(seen.get(key, set()))
        if count < minimum:
            problems.append(f"{key[1]} covers {count}, need at least {minimum}")
    if problems:
        raise ValueError(
            "chapter guide coverage too thin (partial raw data?): "
            + "; ".join(problems)
        )


def write_db(db_path: Path, chapter_rows, book_rows):
    con = sqlite3.connect(db_path)
    cur = con.cursor()
    for table in ("chapter_guides", "book_guides", "guide_sources"):
        cur.execute(f"DROP TABLE IF EXISTS {table}")
    for ddl in DDL:
        cur.execute(ddl)
    cur.execute("CREATE INDEX chapter_guides_ref ON chapter_guides(book, chapter)")
    cur.execute("CREATE INDEX book_guides_ref ON book_guides(book)")
    cur.executemany(
        "INSERT INTO chapter_guides(book,chapter,section,position,body,detail,source) VALUES(?,?,?,?,?,?,?)",
        [(r[1], r[2], r[3], r[4], r[5], r[6], r[7]) for r in chapter_rows],
    )
    cur.executemany(
        "INSERT INTO book_guides(book,section,position,body,detail,source) VALUES(?,?,?,?,?,?)",
        [(r[1], r[3], r[4], r[5], r[6], r[7]) for r in book_rows],
    )
    cur.executemany(
        "INSERT INTO guide_sources(id,title,author,edition,licence,attribution,url) VALUES(?,?,?,?,?,?,?)",
        [
            (s["id"], s["title"], s["author"], s["edition"], s["licence"], s["attribution"], s["url"])
            for s in SOURCES
        ],
    )
    con.commit()
    con.execute("ANALYZE")
    con.commit()
    con.execute("VACUUM")
    con.commit()
    con.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--raw", default=str(DEFAULT_RAW), help="raw data directory")
    parser.add_argument("--db", default=str(DEFAULT_DB), help="bible.db path")
    parser.add_argument("--dry-run", action="store_true", help="parse and validate only")
    args = parser.parse_args()
    raw_dir = Path(args.raw)
    db_path = Path(args.db)

    kidder_path = raw_dir / "chapter-guides" / KIDDER_FILE
    hodgkin_path = raw_dir / "chapter-guides" / HODGKIN_FILE
    if not kidder_path.is_file() or not hodgkin_path.is_file():
        raise SystemExit(
            "missing raw chapter-guide texts; run `python3 tools/fetch_chapter_guides.py` first"
        )
    kidder_sha = hashlib.sha256(kidder_path.read_bytes()).hexdigest()
    hodgkin_sha = hashlib.sha256(hodgkin_path.read_bytes()).hexdigest()
    if kidder_sha != KIDDER_SHA256 or hodgkin_sha != HODGKIN_SHA256:
        raise SystemExit(
            "raw chapter-guide text hash mismatch; "
            f"kidder={kidder_sha} hodgkin={hodgkin_sha}"
        )

    if db_path.is_file():
        con = sqlite3.connect(db_path)
        books = {row[0]: row[1] for row in con.execute("SELECT id,chapters FROM books")}
        chapter_verses = {
            (row[0], row[1]): row[2]
            for row in con.execute(
                "SELECT book,chapter,MAX(verse) FROM verses WHERE translation='KJV' "
                "GROUP BY book,chapter"
            )
        }
        con.close()
    else:
        raise SystemExit(f"missing library database {db_path}")
    if not chapter_verses:
        raise SystemExit(
            f"{db_path} has no KJV verse counts; chapter guide ranges need the KJV text"
        )

    chapter_rows, book_rows = build_rows(raw_dir, books, chapter_verses)
    validate(chapter_rows, book_rows, books, chapter_verses)
    validate_coverage(chapter_rows, book_rows)

    counts = {}
    for row in chapter_rows + book_rows:
        counts[row[3]] = counts.get(row[3], 0) + 1
    chapters_with_guide = len({(r[1], r[2]) for r in chapter_rows if r[3] != "question"})
    chapters_with_questions = len({(r[1], r[2]) for r in chapter_rows if r[3] == "question"})
    books_with_christ = len({r[1] for r in book_rows if r[3] == "christ"})
    books_with_timeline = len({r[1] for r in book_rows if r[3] == "timeline"})
    digest = rows_digest(chapter_rows + book_rows)

    summary = {
        "chapter_rows": len(chapter_rows),
        "book_rows": len(book_rows),
        "chapters_with_what_happens": chapters_with_guide,
        "chapters_with_questions": chapters_with_questions,
        "books_with_christ": books_with_christ,
        "books_with_timeline": books_with_timeline,
        "sections": dict(sorted(counts.items())),
        "rows_sha256": digest,
    }
    print(json.dumps(summary, indent=2, sort_keys=True))
    if args.dry_run:
        return
    before = db_path.stat().st_size
    write_db(db_path, chapter_rows, book_rows)
    after = db_path.stat().st_size
    print(f"DB {before} -> {after} bytes ({after - before:+d}, {(after - before) / 1e6:+.2f} MB)")


if __name__ == "__main__":
    main()
