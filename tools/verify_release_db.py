#!/usr/bin/env python3
"""Verify that a release `bible.db` carries the study library the apps need.

    python3 tools/verify_release_db.py Resources/bible.db

Opens the database read-only and fails with a clear message unless it is a
readable SQLite database (`PRAGMA quick_check`) whose tables and minimum row
counts match the shipping library:

- `chapter_guides` (book, chapter, section, position, body, detail, source) — 6,000+ rows
- `book_guides` (book, section, position, body, detail, source) — 60+ rows
- `guide_sources` (id, title, author, edition, licence, attribution, url) — 1+ rows
- `commentaries` — 50,000+ rows
- `verses` and `translations` — present and non-empty
- `cross_refs` — present and each target resolves to a bundled KJV verse

Forge-0 and the manual release checklist run this against the selected library,
so an old library without the chapter-guide tables (such as v1.1.3) can never
be packaged into a release again. Exit status is non-zero on any problem.
"""
from __future__ import annotations

import argparse
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# Required columns per table; `commentaries`, `verses` and `translations` only
# need to exist with rows (their full schema is checked by the apps/tests).
REQUIRED_COLUMNS = {
    "chapter_guides": ("book", "chapter", "section", "position", "body", "detail", "source"),
    "book_guides": ("book", "section", "position", "body", "detail", "source"),
    "guide_sources": ("id", "title", "author", "edition", "licence", "attribution", "url"),
    "commentaries": (),
    "cross_refs": ("to_book", "to_chapter", "to_verse_start"),
    "verses": ("translation",),
    "translations": ("code", "name"),
}

REQUIRED_TRANSLATIONS = {"KJV", "BSB", "HEB", "GRK"}

MIN_ROWS = {
    "chapter_guides": 6000,
    "book_guides": 60,
    "guide_sources": 1,
    "commentaries": 50000,
    "cross_refs": 1,
    "verses": 1,
    "translations": 53,
}


def check(path: Path) -> tuple[list[str], dict[str, int]]:
    """Check the database at [path] read-only.

    Returns `(problems, counts)`. `problems` is empty when the library is
    usable; `counts` holds the row count for each table that could be counted.
    """
    path = Path(path)
    problems: list[str] = []
    counts: dict[str, int] = {}
    if not path.is_file():
        return [f"{path} does not exist (expected a bible.db file)"], counts
    try:
        con = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
    except sqlite3.Error as error:
        return [f"{path} is not a readable SQLite database: {error}"], counts
    try:
        try:
            result = con.execute("PRAGMA quick_check").fetchone()
        except sqlite3.Error as error:
            return [f"{path} is not a readable SQLite database: {error}"], counts
        quick_check = result[0] if result else ""
        if quick_check != "ok":
            problems.append(f"PRAGMA quick_check failed: {quick_check}")
        tables = {
            row[0]
            for row in con.execute("SELECT name FROM sqlite_master WHERE type='table'")
        }
        for table, columns in REQUIRED_COLUMNS.items():
            if table not in tables:
                problems.append(
                    f"missing table '{table}' (old or wrong bible.db library without the study data)"
                )
                continue
            have = {row[1] for row in con.execute(f"PRAGMA table_info({table})")}
            missing = [column for column in columns if column not in have]
            if missing:
                problems.append(
                    f"table '{table}' is missing column(s): {', '.join(missing)}"
                )
            try:
                count = con.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
            except sqlite3.Error as error:
                problems.append(f"could not count rows in '{table}': {error}")
                continue
            counts[table] = count
            minimum = MIN_ROWS[table]
            if count < minimum:
                problems.append(
                    f"table '{table}' has {count:,} row(s), expected at least {minimum:,}"
                )
            if table == "translations":
                try:
                    codes = {
                        row[0]
                        for row in con.execute("SELECT code FROM translations")
                    }
                    missing_codes = sorted(REQUIRED_TRANSLATIONS - codes)
                    if missing_codes:
                        problems.append(
                            "translations is missing bundled text(s): "
                            + ", ".join(missing_codes)
                        )
                except sqlite3.Error as error:
                    problems.append(f"could not inspect translation codes: {error}")
            if table == "verses":
                for code in sorted(REQUIRED_TRANSLATIONS):
                    try:
                        verse_count = con.execute(
                            "SELECT COUNT(*) FROM verses WHERE translation=?", (code,)
                        ).fetchone()[0]
                    except sqlite3.Error as error:
                        problems.append(f"could not inspect bundled verses for {code}: {error}")
                        break
                    if verse_count == 0:
                        problems.append(f"verses is missing bundled text rows for {code}")
        if "cross_refs" in tables and "verses" in tables:
            try:
                unresolved = con.execute("""
                    SELECT COUNT(*) FROM cross_refs c
                    LEFT JOIN verses v ON v.translation='KJV'
                        AND v.book=c.to_book AND v.chapter=c.to_chapter
                        AND v.verse=c.to_verse_start
                    WHERE v.verse IS NULL
                """).fetchone()[0]
                if unresolved:
                    problems.append(
                        f"cross_refs has {unresolved:,} target(s) that do not resolve in KJV"
                    )
            except sqlite3.Error as error:
                problems.append(f"could not verify cross-reference targets: {error}")
    except sqlite3.Error as error:
        problems.append(f"could not read {path}: {error}")
    finally:
        con.close()
    return problems, counts


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument(
        "db",
        nargs="?",
        type=Path,
        default=ROOT / "Resources" / "bible.db",
        help="path to bible.db (default: Resources/bible.db)",
    )
    args = parser.parse_args(argv)
    problems, counts = check(args.db)
    if problems:
        print(f"error: {args.db} is not a usable Emmaus release library:", file=sys.stderr)
        for problem in problems:
            print(f"  - {problem}", file=sys.stderr)
        return 1
    summary = ", ".join(f"{table} {counts[table]:,}" for table in REQUIRED_COLUMNS)
    print(f"{args.db} ok: {summary}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
