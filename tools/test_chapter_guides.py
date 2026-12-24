#!/usr/bin/env python3
"""Unit tests for the deterministic chapter-guide extractors.

Runs without network access, `data/raw/` or `Resources/bible.db`: fixtures are
embedded below. It also checks that every source used by the importer carries a
licence and attribution in the importer table AND in the two user-facing
documents (`DATA-LICENSES.md`, `docs/chapter-guides-sources.md`).
"""
from __future__ import annotations

import hashlib
import json
import sqlite3
import tempfile
import unittest
from pathlib import Path

import import_chapter_guides as imp

ROOT = Path(__file__).resolve().parent.parent


def kidder_fixture() -> str:
    """A miniature scan with all 27 book titles and a few OCR quirks."""
    lines = [
        "THE NEW TESTAMENT.",
        "THE GOSPEL ACCORDING TO ST. MATTHEW.",
        "MATTHEW.",
        "QUESTIONS ON MATTHEW. 10",
        "Chap. I, 1-17. Whose genealogy is here given?",
        "18-25. Who was the mother of Jesus?",
        "What can you relate of the author of this",
        "book, and the occasion of its being written ?",
        "Chap. Ill, 1-6. Who began in these days to",
        "preach ?",
        "What is meant by these days, in the first verse 1",
        "Chap. X, 1-5. Who chose the twelve?",
        "What power didJesus give his disciples?",
        "12-15. What did he send them to do?",
        "What were they not to take with them?",
        "How were they to behave in each city?",
        "What were they to give freely?",
        "What did he say of the sparrows?",
        "What did he say of the hairs of the head?",
    ]
    # Marker-only books (no chapter headings) exercise the single-chapter fallback.
    short_books = {
        "MARK.": "Chap. I, 1-5. What was the beginning of the gospel ?",
        "LUKE.": "Chap. I, 1-4. Why did Luke write his account ?",
        "ST. JOHN.": "Chap. I, 1-5. Who was the Word? Why was he rejected ?",
        "THE ACTS OF THE APOSTLES.": "Chap. I, 1-5. How far had the former treatise gone ?",
        "THE EPISTLE TO THE ROMANS.": "Chap. I, 1-7. How does Paul introduce himself ?",
        "FIRST EPISTLE TO THE CORINTHIANS.": "Chap. I, 1-9. How does Paul begin?",
        "SECOND EPISTLE TO THE CORINTHIANS.": "Chap. I, 1-7. How does he comfort them ?",
        "THE EPISTLE TO THE GALATIANS.": "Chap. I, 1-5. What salutation is given ?",
        "THE EPISTLE TO THE EPHESIANS.": "Chap. I, 1-6. What praise is offered ?",
        "THE EPISTLE TO THE PHILIPPIANS.": "Chap. I, 1-11. How does he pray for them ?",
        "THE EPISTLE TO THE COLOSSIANS.": "Chap. I, 1-8. What thanks are given ?",
        "FIRST EPISTLE TO THE THESSALONIANS.": "Chap. I, 1-10. What report came back ?",
        "SECOND EPISTLE TO THE THESSALONIANS.": "Chap. I, 1-12. What comfort is given ?",
        "FIRST EPISTLE TO TIMOTHY.": "Chap. I, 1-7. What charge is given ?",
        "SECOND EPISTLE TO TIMOTHY.": "Chap. I, 1-7. What gift is stirred up ?",
        "THE EPISTLE TO TITUS.": "Chap. I, 1-4. How does he greet Titus ?",
        "THE EPISTLE TO PHILEMON.": "1-3. With what salutation does Paul begin ?",
        "THE EPISTLE TO THE HEBREWS.": "Chap. I, 1-4. How did God speak ?",
        "THE GENERAL EPISTLE OF JAMES.": "Chap. I, 1-8. What wisdom is promised ?",
        "THE FIRST EPISTLE GENERAL OF PETER.": "Chap. I, 1-9. What living hope is given ?",
        "THE SECOND EPISTLE GENERAL OF PETER.": "Chap. I, 1-8. What grace is multiplied ?",
        "THE FIRST EPISTLE GENERAL OF JOHN.": "Chap. I, 1-10. What fellowship is declared ?",
        "THE SECOND EPISTLE OF JOHN.": "1-4. How does the elder greet her ?",
        "THE THIRD EPISTLE OF JOHN.": "1-4. How does the elder rejoice ?",
        "THE GENERAL EPISTLE OF JUDE.": "1-4. What exhortation is given ?",
        "THE REVELATION OF ST. JOHN THE DIVINE.": "Chap. I, 1-8. How is the book described ?",
    }
    for title, body in short_books.items():
        lines += [title, body]
    lines += ["THE END.", "library stamp"]
    return "\n".join(lines)


HODGKIN_FIXTURE = """\
TABLE OF CONTENTS
II. Christ in the Pentateuch —
1. Genesis 9
JUNK FRONT MATTER

II. CHRIST IN THE PENTATEUCH
1. Genesis
In  the  beginning  God  created  the  heaven  and  the
earth, and the Word was with God.^
10 CHRIST IN ALL THE SCRIPTURES
The rest of the chapter follows the same line of
thought, showing the Lord in the beginning.

12 CHEIST IN ALL THE SCRIPTUREES
2. Exodus
Out of Egypt have I called My Son. The Passover
lamb speaks of Christ our Passover.
13 CHRIST IN THE POETICAL BOOKS 42
1. Job
Job looks for a daysman, a Redeemer who lives.
The Gospels
This section introduces the four Gospels.
Matthew
Christ the King is shown in Matthew.
Mark
Christ the Servant is shown in Mark.
1 AND 2 CORINTHIANS
THE MINISTER OF CHRIST
The first Epistle to the Corinthians and the second
both speak of the minister of Christ.
Revelation
christ the lamb of god
The Lamb of God is the theme of the Revelation.
Genesis|Revelation|Paradise lost|Paradise regained
"""


class OutlineTests(unittest.TestCase):
    def test_splits_roman_numbered_points_in_order(self):
        text = "Intro sentence. In this chapter we have, I. First point (Joh 1:1-5). II. Second point (Joh 1:6-13). III. Third point."
        items = imp.split_outline(text)
        self.assertEqual(["I", "II", "III"], [label for label, _ in items])
        self.assertEqual("First point (Joh 1:1-5).", items[0][1])
        self.assertEqual("Second point (Joh 1:6-13).", items[1][1])
        self.assertEqual("Third point.", items[2][1])

    def test_no_sequence_returns_empty(self):
        self.assertEqual([], imp.split_outline("Only one point I. without a second."))
        self.assertEqual([], imp.split_outline("A plain chapter summary with no enumeration."))

    def test_point_text_is_not_paraphrased(self):
        text = "Here is, I. One thing. II. Two things."
        items = imp.split_outline(text)
        self.assertEqual("One thing.", items[0][1])
        self.assertEqual("Two things.", items[1][1])


class KidderTests(unittest.TestCase):
    def test_ocr_roman_chapter_numerals(self):
        for raw, expected in [("I", 1), ("Ill", 3), ("YI", 6), ("XXYII", 27), ("xxii", 22), ("XYI", 16), ("IT", 2), ("YIII", 8)]:
            self.assertEqual(expected, imp.kidder_roman(raw), raw)
        self.assertIsNone(imp.kidder_roman("Z9"))

    def test_question_cleanup_and_rejects(self):
        self.assertEqual("Who announced his birth?", imp.kidder_clean_question("Who announced his birth ?"))
        self.assertEqual("What did Pilate do?", imp.kidder_clean_question("What did Pilate do.?"))
        self.assertIsNone(imp.kidder_clean_question("Why?"))
        self.assertIsNone(imp.kidder_clean_question("What happened in the twelfth verse %"))
        self.assertIsNone(imp.kidder_clean_question("What power didJesus give his disciples?"))

    def test_questions_carry_the_verse_range_of_their_heading(self):
        segment = "1-17. Whose genealogy is here given? 18-25. Who was the mother of Jesus? Who announced his birth?"
        parsed = imp.kidder_questions_in_segment(segment, (1, 17))
        self.assertEqual([(1, 17), (18, 25), (18, 25)], [r for r, _ in parsed])
        self.assertEqual("Who announced his birth?", parsed[-1][1])

    def test_selection_is_evenly_spread_and_capped_at_five(self):
        items = [(f"q{i}",) for i in range(9)]
        picked = imp.select_questions(items)
        self.assertEqual(5, len(picked))
        self.assertEqual(["q0", "q2", "q4", "q6", "q8"], [p[0] for p in picked])
        self.assertEqual(items[:5], imp.select_questions(items[:5]))
        self.assertEqual(items[:3], imp.select_questions(items[:3]))

    def test_book_chunking_handles_27_books_and_page_headers(self):
        chunks = imp.kidder_book_chunks(kidder_fixture())
        self.assertEqual(27, len(chunks))
        self.assertIn("Whose genealogy is here given? 18-25. Who was the mother of Jesus?", " ".join(chunks[40]))
        self.assertNotIn("QUESTIONS ON MATTHEW", " ".join(chunks[40]))
        self.assertIn("Who was the mother of Jesus?", " ".join(chunks[40]))
        self.assertIn("the author of this book, and the occasion", " ".join(chunks[40]))

    def test_parse_kidder_yields_bounded_chapters_with_clean_questions(self):
        parsed = imp.parse_kidder(kidder_fixture())
        # Matthew 1, 3 and 10; plus the 4 single-chapter books that had no heading.
        self.assertIn((40, 1), parsed)
        self.assertIn((40, 3), parsed)
        self.assertIn((40, 10), parsed)
        self.assertIn((57, 1), parsed)
        self.assertIn((63, 1), parsed)
        self.assertIn((64, 1), parsed)
        self.assertIn((65, 1), parsed)
        self.assertNotIn((40, 29), parsed)
        for (book, chapter), questions in parsed.items():
            self.assertGreaterEqual(chapter, 1, (book, chapter))
            for verse_range, question in questions:
                self.assertTrue(question.endswith("?"), question)
                self.assertNotIn("didJesus", question)
                if verse_range:
                    self.assertLessEqual(verse_range[0], verse_range[1], question)

    def test_kidder_rows_respect_five_question_cap_and_detail_format(self):
        rows = imp.kidder_rows(kidder_fixture())
        by_chapter = {}
        for _, book, chapter, section, _, body, detail, source in rows:
            self.assertEqual("question", section)
            self.assertEqual("kidder-questions", source)
            by_chapter.setdefault((book, chapter), []).append(detail)
            if detail:
                low, high = detail.split("-")
                self.assertLessEqual(int(low), int(high))
        for keys in by_chapter.values():
            self.assertLessEqual(len(keys), imp.MAX_QUESTIONS)


class HodgkinTests(unittest.TestCase):
    def test_extracts_books_strips_headers_and_unwraps_lines(self):
        books = imp.parse_hodgkin(HODGKIN_FIXTURE)
        self.assertIn(1, books)
        self.assertIn(2, books)
        self.assertIn(18, books)
        self.assertIn(40, books)
        self.assertIn(41, books)
        self.assertIn(46, books)
        self.assertIn(47, books)
        self.assertIn(66, books)
        genesis = books[1]
        self.assertIn("created the heaven and the earth", genesis)
        self.assertNotIn("10 CHRIST IN ALL THE SCRIPTURES", genesis)
        self.assertNotIn("CHEIST", genesis)
        self.assertNotIn("Word was with God.^10", genesis.replace("\n\n", " "))
        self.assertIn("Passover", books[2])
        self.assertNotIn("42", books[18])
        self.assertEqual(books[46], books[47])  # 1 & 2 Corinthians share one chapter
        self.assertIn("Lamb of God", books[66])

    def test_ezra_heading_lost_its_number_in_the_scan(self):
        raw = HODGKIN_FIXTURE.replace(
            "The Gospels",
            "Ezra. Between the dedication of the Temple and the return under Ezra there is a gap.\nThe Gospels",
        )
        books = imp.parse_hodgkin(raw)
        self.assertIn(15, books)
        self.assertIn("Between the dedication of the Temple", books[15])

    def test_hodgkin_rows_one_per_book(self):
        rows = imp.hodgkin_rows(HODGKIN_FIXTURE)
        self.assertEqual(8, len(rows))
        for _, book, chapter, section, position, body, detail, source in rows:
            self.assertEqual("christ", section)
            self.assertEqual("hodgkin-christ-scriptures", source)
            self.assertEqual(0, chapter)
            self.assertEqual(0, position)
            self.assertIsNone(detail)
            self.assertTrue(body)


class ScofieldTests(unittest.TestCase):
    def test_trim_keeps_whole_sentences_within_limit(self):
        value = (
            "Ephesians was written from Rome in A.D. 64. It is the first in order of the "
            "Prison Epistles. Acts 20:1-27:44. (See Scofield \"Acts 28:30\") and was sent by "
            "Tychicus, who also carried the letter to the Colossians and to Philemon. "
            + "This closing sentence pushes the paragraph well past the 300-character "
            "timeline cap so the sentence-boundary trimming is exercised."
        )
        trimmed = imp.trim_timeline(value)
        self.assertLessEqual(len(trimmed), 300)
        self.assertTrue(trimmed.startswith("Ephesians was written from Rome in A.D. 64."))
        self.assertTrue(trimmed.endswith("."))
        self.assertIn("Prison Epistles", trimmed)
        self.assertNotIn("This closing sentence", trimmed)

    def test_short_values_are_unchanged_and_dates_survive(self):
        value = "A.D. 96"
        self.assertEqual("A.D. 96", imp.trim_timeline(value))
        long_single = "word " * 100
        trimmed = imp.trim_timeline(long_single)
        self.assertLessEqual(len(trimmed), 302)
        self.assertTrue(trimmed.endswith("…") or trimmed.endswith("."))

    def test_scofield_rows_from_bundled_intro_json(self):
        with tempfile.TemporaryDirectory() as tmp:
            raw = Path(tmp)
            wdir = raw / "scofield"
            wdir.mkdir(parents=True)
            (wdir / "JHN-1.json").write_text(
                json.dumps(
                    {
                        "chapter": {
                            "content": [
                                {
                                    "type": "verse",
                                    "number": 1,
                                    "content": [
                                        "Book Introduction - John\nRead first chapter of John\n"
                                        "WRITER: The Apostle John.\nDATE: The date of John's Gospel falls "
                                        "between A.D. 85 and 90. Probably the latter.\nTHEME: The Word."
                                    ],
                                }
                            ]
                        }
                    }
                ),
                encoding="utf-8",
            )
            # No book intro -> no timeline row.
            (wdir / "GEN-1.json").write_text(
                json.dumps({"chapter": {"content": [{"type": "verse", "number": 1, "content": ["In the beginning."]}]}}),
                encoding="utf-8",
            )
            rows = imp.scofield_rows(raw / "commentaries" if (raw / "commentaries").exists() else raw)
            self.assertEqual(1, len(rows))
            _, book, chapter, section, position, body, detail, source = rows[0]
            self.assertEqual((43, 0, "timeline", 0, "scofield"), (book, chapter, section, position, source))
            self.assertEqual(
                "The date of John's Gospel falls between A.D. 85 and 90. Probably the latter.",
                body,
            )


class SourceAndValidationTests(unittest.TestCase):
    def test_every_source_has_attribution_and_a_recognised_licence(self):
        ids = set()
        for source in imp.SOURCES:
            self.assertNotIn(source["id"], ids)
            ids.add(source["id"])
            for key in ("id", "title", "author", "edition", "licence", "attribution", "url"):
                self.assertTrue(str(source[key]).strip(), f"{source['id']} {key}")
            licence = source["licence"].lower()
            self.assertTrue("public domain" in licence or "cc by" in licence, source["id"])
            self.assertTrue(source["url"].startswith("https://"), source["id"])

    def test_sources_are_documented_for_users_and_reviewers(self):
        licences = (ROOT / "DATA-LICENSES.md").read_text(encoding="utf-8")
        audit = (ROOT / "docs" / "chapter-guides-sources.md").read_text(encoding="utf-8")
        for source in imp.SOURCES:
            self.assertIn(source["attribution"], licences, source["id"])
            self.assertIn(source["title"], audit, source["id"])
            self.assertIn(source["attribution"], audit, source["id"])

    def test_validate_rejects_bad_rows(self):
        books = {1: 50, 43: 21}
        good_chapter = [
            ("chapter_guides", 43, 3, "what_happens", 0, "text", None, "matthew-henry"),
            ("chapter_guides", 43, 3, "question", 0, "Who?", "1-8", "kidder-questions"),
        ]
        good_book = [("book_guides", 43, 0, "christ", 0, "text", None, "hodgkin-christ-scriptures")]
        imp.validate(good_chapter, good_book, books)

        bad_cases = [
            [("chapter_guides", 43, 99, "what_happens", 0, "text", None, "matthew-henry")],
            [("chapter_guides", 43, 3, "what_happens", 0, "text", None, "unknown-source")],
            [("chapter_guides", 43, 3, "what_happens", 0, "", None, "matthew-henry")],
            [("chapter_guides", 43, 3, "question", 0, "Who?", "8-1", "kidder-questions")],
            [("chapter_guides", 43, 3, "question", 0, "Who?", "1-8", "kidder-questions")] * 2,
            [
                ("chapter_guides", 43, 3, "question", i, f"Question {i}?", "1-2", "kidder-questions")
                for i in range(6)
            ],
        ]
        for rows in bad_cases:
            with self.assertRaises(ValueError):
                imp.validate(rows, [], books)


class DeterminismTests(unittest.TestCase):
    def test_digest_is_stable_across_order_and_repeat_runs(self):
        rows = [
            ("chapter_guides", 43, 3, "question", 1, "Second?", "1-2", "kidder-questions"),
            ("chapter_guides", 43, 3, "question", 0, "First?", "1-8", "kidder-questions"),
        ]
        first = imp.rows_digest(rows)
        second = imp.rows_digest(list(reversed(rows)))
        self.assertEqual(first, second)
        self.assertEqual(len(first), 64)

    def test_build_rows_is_deterministic_and_writes_idempotently(self):
        with tempfile.TemporaryDirectory() as tmp:
            raw = Path(tmp) / "raw"
            commentary = raw / "commentaries"
            (commentary / "matthew-henry").mkdir(parents=True)
            (commentary / "scofield").mkdir(parents=True)
            (raw / "chapter-guides").mkdir(parents=True)
            (commentary / "matthew-henry" / "JHN-3.json").write_text(
                json.dumps(
                    {
                        "chapter": {
                            "introduction": "In this chapter we have, I. The new birth (Joh 3:1-21). II. John's testimony (Joh 3:22-36).",
                            "content": [],
                        }
                    }
                ),
                encoding="utf-8",
            )
            (commentary / "scofield" / "JHN-1.json").write_text(
                json.dumps(
                    {
                        "chapter": {
                            "content": [
                                {
                                    "type": "verse",
                                    "number": 1,
                                    "content": [
                                        "Book Introduction - John\nDATE: A.D. 85-90.\nTHEME: Life."
                                    ],
                                }
                            ]
                        }
                    }
                ),
                encoding="utf-8",
            )
            (raw / "chapter-guides" / imp.KIDDER_FILE).write_text(kidder_fixture(), encoding="utf-8")
            (raw / "chapter-guides" / imp.HODGKIN_FILE).write_text(HODGKIN_FIXTURE, encoding="utf-8")

            first_chapter, first_book = imp.build_rows(raw)
            second_chapter, second_book = imp.build_rows(raw)
            self.assertEqual(first_chapter, second_chapter)
            self.assertEqual(first_book, second_book)
            self.assertEqual(
                imp.rows_digest(first_chapter + first_book),
                imp.rows_digest(second_chapter + second_book),
            )

            books = {book: 50 for book in range(1, 67)}
            imp.validate(first_chapter, first_book, books)

            db = Path(tmp) / "test.db"
            imp.write_db(db, first_chapter, first_book)
            imp.write_db(db, first_chapter, first_book)  # rerun replaces rows, no duplicates
            con = sqlite3.connect(db)
            self.assertEqual(len(first_chapter), con.execute("SELECT COUNT(*) FROM chapter_guides").fetchone()[0])
            self.assertEqual(len(first_book), con.execute("SELECT COUNT(*) FROM book_guides").fetchone()[0])
            self.assertEqual(len(imp.SOURCES), con.execute("SELECT COUNT(*) FROM guide_sources").fetchone()[0])
            row = con.execute(
                "SELECT body,detail,source FROM chapter_guides WHERE book=40 AND chapter=1 AND section='question' ORDER BY position LIMIT 1"
            ).fetchone()
            self.assertEqual(("Whose genealogy is here given?", "1-17", "kidder-questions"), row)
            con.close()


if __name__ == "__main__":
    unittest.main(verbosity=2)
