#!/usr/bin/env python3
"""Tests for the release `bible.db` guard (tools/verify_release_db.py).

Runs without network access or a real library: every fixture is a small SQLite
database built in a temporary directory with the required tables and counts.
"""
from __future__ import annotations

import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import verify_release_db as vrd  # noqa: E402


def make_db(path: Path, *, skip_tables: tuple[str, ...] = (), overrides: dict | None = None) -> Path:
    """Build a minimal valid release library, optionally dropping tables or
    overriding row counts (keyed by table name)."""
    overrides = overrides or {}
    counts = dict(vrd.MIN_ROWS)
    counts.update(overrides)
    con = sqlite3.connect(path)
    schemas = {
        "chapter_guides": "book INTEGER, chapter INTEGER, section TEXT, position INTEGER, body TEXT, detail TEXT, source TEXT",
        "book_guides": "book INTEGER, section TEXT, position INTEGER, body TEXT, detail TEXT, source TEXT",
        "guide_sources": "id TEXT, title TEXT, author TEXT, edition TEXT, licence TEXT, attribution TEXT, url TEXT",
        "commentaries": "id INTEGER, work TEXT, book INTEGER, chapter INTEGER, verse_start INTEGER, verse_end INTEGER, body TEXT",
        "cross_refs": "from_book INTEGER, from_chapter INTEGER, from_verse INTEGER, to_book INTEGER, to_chapter INTEGER, to_verse_start INTEGER, to_verse_end INTEGER, votes INTEGER",
        "verses": "translation TEXT, book INTEGER, chapter INTEGER, verse INTEGER, text TEXT",
        "translations": "code TEXT, name TEXT",
    }
    for table, schema in schemas.items():
        if table in skip_tables:
            continue
        con.execute(f"CREATE TABLE {table} ({schema})")
        placeholders = ",".join("?" for _ in schema.split(","))
        if table == "translations":
            required = [(code, code) for code in sorted(vrd.REQUIRED_TRANSLATIONS)]
            rows = required + [
                (f"X{i}", f"Test {i}")
                for i in range(max(0, counts[table] - len(required)))
            ]
        elif table == "verses":
            required = [
                (code, 1, 1, 1, "test verse")
                for code in sorted(vrd.REQUIRED_TRANSLATIONS)
            ]
            rows = required + [
                (f"X{i}", 1, 1, 1, "test verse")
                for i in range(max(0, counts[table] - len(required)))
            ] if counts[table] else []
        elif table == "cross_refs":
            rows = [(1, 1, 1, 1, 1, 1, 1, 1)] + [
                (1, 1, 1, 1, 1, 1, 1, 1) for _ in range(max(0, counts[table] - 1))
            ]
        else:
            rows = [(f"v{i}",) + (0,) * (len(schema.split(",")) - 1) for i in range(counts[table])]
        con.executemany(f"INSERT INTO {table} VALUES ({placeholders})", rows)
    con.commit()
    con.close()
    return path


class VerifyReleaseDbTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self._tmp.name)
        self.addCleanup(self._tmp.cleanup)

    def test_valid_library_passes(self):
        db = make_db(self.dir / "bible.db")
        problems, counts = vrd.check(db)
        self.assertEqual([], problems)
        self.assertEqual(vrd.MIN_ROWS["chapter_guides"], counts["chapter_guides"])
        self.assertEqual(vrd.MIN_ROWS["commentaries"], counts["commentaries"])
        self.assertEqual(0, vrd.main([str(db)]))

    def test_old_library_without_guide_tables_fails(self):
        # The v1.1.3 library has verses/translations/commentaries but no guide tables.
        db = make_db(
            self.dir / "old.db",
            skip_tables=("chapter_guides", "book_guides", "guide_sources"),
        )
        problems, _ = vrd.check(db)
        text = "\n".join(problems)
        for table in ("chapter_guides", "book_guides", "guide_sources"):
            self.assertIn(f"missing table '{table}'", text)
        self.assertEqual(1, vrd.main([str(db)]))

    def test_low_row_counts_fail(self):
        db = make_db(
            self.dir / "thin.db",
            overrides={
                "chapter_guides": 10,
                "book_guides": 2,
                "guide_sources": 0,
                "commentaries": 100,
                "verses": 0,
                "translations": 0,
            },
        )
        problems, _ = vrd.check(db)
        text = "\n".join(problems)
        for table in ("chapter_guides", "book_guides", "guide_sources", "commentaries", "verses", "translations"):
            self.assertIn(f"table '{table}' has", text)
        self.assertEqual(1, vrd.main([str(db)]))

    def test_missing_bundled_translation_fails(self):
        db = make_db(self.dir / "missing-bsb.db")
        con = sqlite3.connect(db)
        con.execute("DELETE FROM translations WHERE code='BSB'")
        con.commit()
        con.close()
        problems, _ = vrd.check(db)
        self.assertTrue(any("missing bundled text(s): BSB" in p for p in problems), problems)

    def test_unresolved_cross_reference_target_fails(self):
        db = make_db(self.dir / "bad-xref.db")
        con = sqlite3.connect(db)
        con.execute("UPDATE cross_refs SET to_verse_start=99")
        con.commit()
        con.close()
        problems, _ = vrd.check(db)
        self.assertTrue(any("cross_refs has" in p and "do not resolve" in p for p in problems), problems)

    def test_missing_required_column_fails(self):
        db = make_db(self.dir / "columns.db")
        con = sqlite3.connect(db)
        con.execute("ALTER TABLE chapter_guides RENAME COLUMN detail TO notes")
        con.commit()
        con.close()
        problems, _ = vrd.check(db)
        self.assertTrue(any("chapter_guides" in p and "detail" in p for p in problems), problems)

    def test_not_a_sqlite_file_fails(self):
        path = self.dir / "bible.db"
        path.write_text("<html>not a database</html>")
        problems, _ = vrd.check(path)
        self.assertTrue(any("not a readable SQLite database" in p for p in problems), problems)
        self.assertEqual(1, vrd.main([str(path)]))

    def test_missing_file_fails(self):
        problems, _ = vrd.check(self.dir / "absent.db")
        self.assertTrue(any("does not exist" in p for p in problems), problems)


if __name__ == "__main__":
    unittest.main()
