#!/usr/bin/env python3
"""Tests for the eBible Greek TR/BYZ importer (tools/import_bible.py).

Run with:
    python3 -m unittest discover -s tools -p 'test_*.py'

The parser tests use small synthetic USFM fixtures and always run. The
database checks run only when Resources/bible-full.db (or a library bible.db
with TR/BYZ rows) has been built.
"""
import re
import sqlite3
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(Path(__file__).resolve().parent))
import import_bible as ib  # noqa: E402


class GreekNormalisationTest(unittest.TestCase):
    def test_accents_breathings_iota_subscript_and_punctuation_are_removed(self):
        self.assertEqual(
            ib.normalise_greek_text("Καὶ ἐλθόντες εἰς τὴν οἰκίαν, εὗρον·"),
            "και ελθοντες εις την οικιαν ευρον",
        )
        self.assertEqual(ib.normalise_greek_text("τῷ θεῷ"), "τω θεω")

    def test_final_sigma_is_normalised(self):
        self.assertEqual(ib.normalise_greek_text("υιοσ"), "υιος")
        self.assertEqual(ib.normalise_greek_text("λόγος"), "λογος")
        self.assertEqual(ib.normalise_greek_text("Ἰησοῦς Χριστός"), "ιησους χριστος")

    def test_bare_lemma_numbers_and_morphology_codes_do_not_leak(self):
        self.assertEqual(ib.normalise_greek_text("γη 1093 N-NSF"), "γη")
        self.assertEqual(ib.normalise_greek_text("OMIT 2822 omit"), "")

    def test_apostrophe_elision_is_removed_without_joining_words(self):
        self.assertEqual(ib.normalise_greek_text("κατ᾿"), "κατ")
        self.assertEqual(ib.normalise_greek_text("κατ᾿ ὄναρ"), "κατ οναρ")


class GreekUsfmParsingTest(unittest.TestCase):
    def test_markup_footnotes_and_dot_markers(self):
        self.assertEqual(
            ib.strip_ebible_markup(r'\w Βίβλος|strong="G0976"\w* \w γενέσεως|strong="G1078"\w*'),
            "Βίβλος  γενέσεως ",
        )
        fn = r"\w λόγον|strong=\"G3056\"\w* \f + \fr 1:1 \ft variant reading\f* \w κατ|strong=\"G2596\"\w*᾿"
        self.assertEqual(ib.normalise_greek_text(ib.strip_ebible_markup(fn)), "λογον κατ")

    def test_iter_reads_verses_continuations_and_skips_empty_and_subscriptions(self):
        mat = (
            "\\id MAT\n"
            "\\c 1\n"
            "\\p\n"
            "\\v 1 \\w Βίβλος|strong=\"G0976\"\\w* \\w γενέσεως|strong=\"G1078\"\\w* Δαβίδ\n"
            "\\v 2 \\w Ἀβραὰμ|strong=\"G0011\"\\w* ἐγέννησε \\f + \\fr 1:2 \\ft variant\\f* \\w τὸν|strong=\"G3588\"\\w* Ἰσαάκ\n"
            "\\q1 καὶ \\w τὴν|strong=\"G3588\"\\w* \\w οἰκίαν|strong=\"G3614\"\\w*\n"
            "\\v 3   \n"
            "\\v 4 \\w μόνῳ|strong=\"G3441\"\\w* \\w σοφῷ|strong=\"G4678\"\\w*\n"
            "\\d \\w Πρὸς|strong=\"G4314\"\\w* \\w Ῥωμαίους|strong=\"G4514\"\\w* \\w ἐγράφη|strong=\"G1125\"\\w*\n"
        )
        mrk = (
            "\\id MRK\n"
            "\\c 1\n"
            "\\p\n"
            "\\v 1 \\w υιοσ|strong=\"G5207\"\\w* γη 1093 N-NSF\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "greek.zip"
            with zipfile.ZipFile(path, "w") as z:
                z.writestr("00-FRTtest.usfm", "\\id FRT\n\\mt1 Front matter\n")
                z.writestr("46-MATtest.usfm", mat)
                z.writestr("47-MRKtest.usfm", mrk)
            rows = list(ib.iter_ebible_greek_verses(path))
        self.assertEqual(
            rows,
            [
                (40, 1, 1, "βιβλος γενεσεως δαβιδ"),
                (40, 1, 2, "αβρααμ εγεννησε τον ισαακ και την οικιαν"),
                (40, 1, 4, "μονω σοφω"),
                (41, 1, 1, "υιος γη"),
            ],
        )

    def test_download_script_uses_ebible_greek_not_scrollmapper_tr_byz(self):
        script = (ROOT / "tools_download.sh").read_text(encoding="utf-8")
        self.assertIn("https://ebible.org/Scriptures/grctr_usfm.zip", script)
        self.assertIn("https://ebible.org/Scriptures/grcmt_usfm.zip", script)
        self.assertNotIn("formats/json/TR.json", script)
        self.assertNotIn("formats/json/Byz.json", script)


class KjvUsfmParsingTest(unittest.TestCase):
    def test_keeps_headings_strongs_red_letters_and_additions_without_morphology(self):
        gen = (
            "\\id GEN Genesis\n"
            "\\c 1\n"
            "\\d A \\w Psalm|strong=\"H4210\"\\w*.\n"
            "\\q1\n"
            "\\v 1 \\nd \\+w LORD|strong=\"H3068\"\\+w*\\nd*, "
            "\\wj \\+w Jesus|strong=\"G2424\"\\+w*\\wj* "
            "\\+add was\\+add* \\w seen|strong=\"H7200\"\\w*."
            " \\f + \\ft note text\\f*\n"
            "\\v 2 plain words\\n"
        )
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "kjv.zip"
            with zipfile.ZipFile(path, "w") as archive:
                archive.writestr("02-GENeng-kjv2006.usfm", gen)
            rows = list(ib.iter_ebible_kjv_verses(path))

        self.assertEqual([(r[0], r[1], r[2]) for r in rows], [(1, 1, 1), (1, 1, 2)])
        first = rows[0]
        self.assertEqual(first[3], "A Psalm. LORD, Jesus was seen.")
        self.assertFalse(any("note text" in token["t"] for token in first[4]))
        self.assertTrue(first[5])
        heading = [token for token in first[4] if token.get("h")]
        self.assertEqual("".join(token["t"] for token in heading), "A Psalm.")
        red = [token for token in first[4] if token.get("r")]
        self.assertTrue(any("Jesus" in token["t"] for token in red))
        self.assertTrue(any("i" in token and "was" in token["t"] for token in first[4]))
        self.assertTrue(any(token.get("s") == ["G2424"] for token in first[4]))
        self.assertFalse(any("m" in token for token in first[4]))

    def test_download_script_uses_public_domain_ebible_kjv_source(self):
        script = (ROOT / "tools_download.sh").read_text(encoding="utf-8")
        self.assertIn("https://ebible.org/Scriptures/eng-kjv2006_usfm.zip", script)
        self.assertNotIn("sources/en/KJV/KJV.json", script)
        self.assertNotIn("KJV-osis.json", script)


def _library_path():
    for name in ("bible-full.db", "bible.db"):
        path = ROOT / "Resources" / name
        if path.is_file():
            return path
    return None


class BuiltLibraryTest(unittest.TestCase):
    def setUp(self):
        path = _library_path()
        if path is None:
            self.skipTest("Resources/bible-full.db / bible.db is not built")
        self.con = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
        tr = self.con.execute("SELECT COUNT(*) FROM verses WHERE translation='TR'").fetchone()[0]
        if tr == 0:
            self.con.close()
            self.skipTest("selected library is the compact core without the TR/BYZ packs")

    def tearDown(self):
        if getattr(self, "con", None) is not None:
            self.con.close()

    def _verse(self, code, book, chapter, verse):
        row = self.con.execute(
            "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?",
            (code, book, chapter, verse),
        ).fetchone()
        return row[0] if row else None

    def test_tr_and_byz_row_counts_and_books(self):
        self.assertEqual(self.con.execute("SELECT COUNT(*) FROM verses WHERE translation='TR'").fetchone()[0], 7957)
        self.assertEqual(self.con.execute("SELECT COUNT(*) FROM verses WHERE translation='BYZ'").fetchone()[0], 7953)
        for code in ("TR", "BYZ"):
            self.assertEqual(
                self.con.execute("SELECT COUNT(DISTINCT book) FROM verses WHERE translation=?", (code,)).fetchone()[0],
                27,
            )

    def test_spot_verses_john_3_16(self):
        self.assertEqual(
            self._verse("TR", 43, 3, 16),
            "ουτω γαρ ηγαπησεν ο θεος τον κοσμον ωστε τον υιον αυτου τον μονογενη "
            "εδωκεν ινα πας ο πιστευων εις αυτον μη αποληται αλλ εχη ζωην αιωνιον",
        )
        self.assertEqual(
            self._verse("BYZ", 43, 3, 16),
            "ουτως γαρ ηγαπησεν ο θεος τον κοσμον ωστε τον υιον αυτου τον μονογενη "
            "εδωκεν ινα πας ο πιστευων εις αυτον μη αποληται αλλ εχη ζωην αιωνιον",
        )

    def test_byz_coverage_matches_ebible_markers_and_omits_empty_verses(self):
        # grcmt has 7,957 verse markers; four are empty (omitted) and skipped.
        for key in ((43, 8, 10), (45, 14, 24), (45, 14, 25), (45, 14, 26)):
            self.assertIsNotNone(self._verse("BYZ", *key), key)
        for key in ((42, 17, 36), (44, 8, 37), (44, 15, 34), (44, 24, 7)):
            self.assertIsNone(self._verse("BYZ", *key), key)

    def test_all_tr_byz_text_is_plain_greek_with_final_sigma(self):
        for code in ("TR", "BYZ"):
            bad = 0
            for (text,) in self.con.execute("SELECT text FROM verses WHERE translation=?", (code,)):
                if not text or re.search(r"[^\u03b1-\u03c9\u03c2 ]", text):
                    bad += 1
                    continue
                for word in text.split():
                    if word.endswith("\u03c3") or "\u03c2" in word[:-1]:
                        bad += 1
                        break
            self.assertEqual(bad, 0, code)

    def test_sources_and_attributions_use_ebible_not_scrollmapper(self):
        sources = self.con.execute("SELECT value FROM meta WHERE key='sources'").fetchone()[0]
        self.assertIn("eBible.org grctr/grcmt", sources)
        for code in ("TR", "BYZ"):
            license_, attribution = self.con.execute(
                "SELECT license, attribution FROM translations WHERE code=?", (code,)
            ).fetchone()
            self.assertEqual(license_, "Public Domain")
            self.assertIn("eBible.org", attribution)
            self.assertRegex(attribution, r"grctr|grcmt")
            self.assertNotIn("scrollmapper", attribution.lower())
            self.assertNotIn("NC-SA", attribution)


if __name__ == "__main__":
    unittest.main()
