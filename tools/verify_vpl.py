#!/usr/bin/env python3
"""Verify that a VPL-imported translation matches eBible's VPL text exactly.

    python3 tools/verify_vpl.py
    python3 tools/verify_vpl.py --db Resources/bible-full.db --code TUR --tid turytc

Every DB row must equal the corresponding line of <tid>_vpl.txt byte-for-byte
(after stripping the reference prefix), and the DB must contain every non-empty
VPL row and nothing else. Exit status is non-zero on any difference.
"""
import argparse
import sqlite3
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_free_bibles as imp  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--db", type=Path, default=ROOT / "Resources" / "bible-full.db")
    parser.add_argument("--code", default="TUR")
    parser.add_argument("--tid", default="turytc")
    args = parser.parse_args()

    if not args.db.exists():
        sys.exit(f"missing {args.db}")

    raw = imp.read_vpl(args.tid).decode("utf-8-sig")
    raw_lines = raw.splitlines()
    rows = {}
    skipped_empty = 0
    for b, c, v, text in imp.parse_vpl(raw):
        key = (b + 1, c, v)
        if key in rows:
            sys.exit(f"duplicate VPL verse {key}")
        rows[key] = text
    for line in raw_lines:
        m = imp.VPL_LINE.match(line)
        if m and not m.group(4).strip():
            skipped_empty += 1

    con = sqlite3.connect(f"file:{args.db}?mode=ro", uri=True)
    db = {
        (b, c, v): text
        for b, c, v, text in con.execute(
            "SELECT book,chapter,verse,text FROM verses WHERE translation=?",
            (args.code,),
        )
    }
    con.close()

    missing = sorted(set(rows) - set(db))
    extra = sorted(set(db) - set(rows))
    diffs = sorted(k for k in rows.keys() & db.keys() if rows[k] != db[k])

    print(f"VPL lines: {len(raw_lines)} ({len(rows)} with text, {skipped_empty} empty/footnote-only)")
    print(f"DB rows ({args.code}): {len(db)}")
    print(f"missing in DB: {len(missing)}; extra in DB: {len(extra)}; text diffs: {len(diffs)}")
    for key in missing[:5]:
        print("  missing", key, repr(rows[key])[:120])
    for key in extra[:5]:
        print("  extra", key, repr(db[key])[:120])
    for key in diffs[:5]:
        print("  diff", key, "\n    DB: ", repr(db[key])[:160], "\n    VPL:", repr(rows[key])[:160])

    if missing or extra or diffs:
        sys.exit(1)
    print("OK: exact match")


if __name__ == "__main__":
    main()
