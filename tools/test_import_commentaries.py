#!/usr/bin/env python3
"""Tests for tools/import_commentaries.py segmentation and the no-truncation guard.

Run with:
    python3 -m unittest discover -s tools -p 'test_*.py'

These are pure-function checks (no network, no library) for the paragraph-
bounded entry splitter added so a commentary note over the 60,000-character
cap can never be silently truncated during import.
"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_commentaries as ic  # noqa: E402


class SplitOnParagraphBoundaryTest(unittest.TestCase):
    def test_short_body_is_returned_unchanged(self):
        body = "A short note."
        self.assertEqual([body], ic.split_on_paragraph_boundary(body))

    def test_round_trips_exactly(self):
        # No part may exceed the cap, and joining the parts must reproduce the
        # original text byte-for-byte (no dropped text).
        body = ("\n\n".join(f"paragraph {i} " * 40 for i in range(400)))
        parts = ic.split_on_paragraph_boundary(body)
        self.assertGreater(len(parts), 1)
        self.assertTrue(all(len(p) <= ic.MAX_BODY_CHARS for p in parts))
        self.assertEqual("".join(parts), body)

    def test_prefers_paragraph_breaks_over_mid_word_cuts(self):
        block = "word " * 5000  # ~25,000 chars
        body = "\n\n".join([block] * 4)  # ~100,000 chars, three paragraph breaks
        parts = ic.split_on_paragraph_boundary(body, limit=28_000)
        self.assertEqual(len(parts), 4)
        self.assertTrue(all(len(p) <= 28_000 for p in parts))
        # Every boundary lands exactly on a paragraph break: the first part is
        # the first block verbatim and the blocks rejoin exactly.
        self.assertEqual(parts[0], block)
        self.assertEqual("".join(parts), body)

    def test_hard_slice_last_resort_never_exceeds_cap(self):
        # No whitespace at all: the splitter must fall back to hard slices but
        # still never exceed the cap and never lose a character.
        body = "x" * (ic.MAX_BODY_CHARS * 3 + 5)
        parts = ic.split_on_paragraph_boundary(body)
        self.assertTrue(all(len(p) <= ic.MAX_BODY_CHARS for p in parts))
        self.assertEqual("".join(parts), body)


class CleanAndExtractTest(unittest.TestCase):
    def test_clean_collapses_spaces_and_excess_blank_lines(self):
        self.assertEqual(ic.clean("  a  b\n c  "), "a b\n c")
        self.assertEqual(ic.clean("a\n\n\n\nb"), "a\n\nb")

    def test_extract_recovers_text_from_content_tree(self):
        tree = [
            {"type": "paragraph"},
            {"type": "heading", "content": "Title"},
            "plain text",
            [{"type": "line_break"}],
        ]
        self.assertEqual(ic.extract(tree), "\n\n\nTitle\nplain text\n\n")


if __name__ == "__main__":
    unittest.main()
