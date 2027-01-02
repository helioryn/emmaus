#!/usr/bin/env python3
"""Tests for tools/import_free_bibles.py translation catalogue safety.

Run with:
    python3 -m unittest discover -s tools -p 'test_*.py'

Checks that every translation added to TRANS / OPEN_TRANS follows the hard
licensing gates: unique codes, no non-commercial licence, at least a 2-letter
language code, and a source URL in every openly licensed attribution.
"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_free_bibles as ifb  # noqa: E402

# Licences that are never allowed (non-commercial terms).
FORBIDDEN_LICENCE_MARKERS = ("non-commercial", "noncommercial", "nc", "by-nc")


class TranslationCatalogueTest(unittest.TestCase):
    def _entries(self):
        entries = list(ifb.all_translations())
        # (code, tid, name, short, language, lang_code, year, license,
        #  direction, sort, attribution, fmt)
        self.assertTrue(all(len(e) == 12 for e in entries))
        return entries

    def test_codes_are_unique_and_uppercase(self):
        codes = [e[0] for e in self._entries()]
        self.assertEqual(len(codes), len(set(codes)), "duplicate translation code")
        for code in codes:
            self.assertTrue(code.isupper() and code.isalnum(), code)

    def test_no_non_commercial_licence_is_present(self):
        for e in self._entries():
            license_ = e[7].lower()
            for marker in FORBIDDEN_LICENCE_MARKERS:
                self.assertNotIn(marker, license_, f"{e[0]}: {e[7]}")

    def test_no_restricted_or_unknown_licence(self):
        allowed = {
            "public domain", "cc0", "cc by 4.0", "cc by-sa 4.0", "cc by-nd 4.0",
        }
        for e in self._entries():
            # Only these licence strings (case-insensitively) are permitted.
            self.assertIn(e[7].strip().lower(), allowed, f"{e[0]}: {e[7]}")

    def test_every_open_licence_carries_a_source_url(self):
        for e in self._entries():
            license_ = e[7]
            if license_.lower().startswith("public domain"):
                continue
            self.assertIn("https://ebible.org/", e[10], f"{e[0]} attribution missing source URL")

    def test_language_code_and_year_are_sane(self):
        for e in self._entries():
            lang = e[5]
            year = e[6]
            self.assertTrue(lang.isalpha() and len(lang) >= 2, e[0])
            self.assertTrue(year.isdigit() and len(year) == 4, e[0])


if __name__ == "__main__":
    unittest.main()
