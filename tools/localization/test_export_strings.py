#!/usr/bin/env python3
"""Unit tests for tools/localization/export_strings.py (run with unittest).

  python3 -m unittest tools/localization/test_export_strings.py -v
"""

from __future__ import annotations

import importlib.util
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = Path(__file__).resolve().parent / "export_strings.py"


def load_module():
    spec = importlib.util.spec_from_file_location("export_strings", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    spec.loader.exec_module(module)
    return module


exporter = load_module()


class StringTableSchemaTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.english = exporter.load_table("en")
        cls.tables = exporter.load_locale_tables(cls.english)

    def test_english_table_is_schema_one_and_sorted_keys(self):
        self.assertEqual(1, self.english["schema"])
        self.assertEqual("en", self.english["locale"])
        strings = self.english["strings"]
        self.assertGreaterEqual(len(strings), 800)
        # All new desktop foundation keys exist and are referenced from desktop code.
        desktop_keys = {k for k in strings if k.startswith("desktop_")}
        self.assertGreaterEqual(len(desktop_keys), 90)
        desktop_refs = exporter.desktop_key_references()
        self.assertTrue(desktop_keys <= desktop_refs, sorted(desktop_keys - desktop_refs))
        self.assertTrue(desktop_refs <= set(strings), sorted(desktop_refs - set(strings)))

    def test_every_key_is_referenced_by_android_or_desktop(self):
        # Mirrors check_references(english): no dead keys in en.json.
        exporter.check_references(self.english)

    def test_first_wave_locales_cover_every_english_key(self):
        self.assertEqual(["de", "es", "fr", "pt-BR"], sorted(self.tables))
        english_keys = set(self.english["strings"])
        for name, table in self.tables.items():
            self.assertEqual(name, table["locale"])
            keys = table["strings"]
            self.assertIn("settings_title", keys, name)
            # First-wave drafts are full tables: every key is translated, so no
            # runtime fallback is expected for these locales.
            self.assertEqual(english_keys, set(keys), name)
            exporter.compare_tables(table, self.english, allow_missing=False)
            # Pseudo-schema entries are not translated; the product name stays Emmaus.
            self.assertEqual("Emmaus", keys["app_name"]["text"], name)
            self.assertNotEqual(
                self.english["strings"]["desktop_settings_shortcuts_note"]["text"],
                keys["desktop_settings_shortcuts_note"]["text"],
                name,
            )

    def test_settings_about_body_keeps_required_attributions_verbatim(self):
        required = [
            "Yorumsuz Türkçe Çeviri (YTC)",
            "© 2023-2025 İsmail Serinken and eBible.org",
            "CC BY-ND 4.0",
            "https://creativecommons.org/licenses/by-nd/4.0/;",
            "https://ebible.org/turytc/",
            "Tyndale Open Study Notes",
            "https://creativecommons.org/licenses/by-sa/4.0/",
            "https://tyndaleopenresources.com/",
            "NEUU Bible Dictionary Dataset",
            "© 2026 NEUU",
            "CC BY 4.0",
            "https://creativecommons.org/licenses/by/4.0/",
            "https://github.com/neuu-org/bible-dictionary-dataset",
            "BibleData",
            "Brady Stephenson",
            "© 2021–2026 Brady Stephenson",
            "https://github.com/bradystephenson/bible-data",
            "Hitchcock's Bible Names Dictionary",
            "Nave's Topical Dictionary",
        ]
        for name, table in [("en", self.english), *sorted(self.tables.items())]:
            text = table["strings"]["settings_about_body"]["text"]
            for needle in required:
                self.assertIn(needle, text, f"{name}: missing {needle!r} in settings_about_body")

    def test_compare_tables_rejects_mismatched_args_and_unknown_keys(self):
        bad = {
            "schema": 1,
            "locale": "es",
            "strings": {
                "desktop_window_title": {
                    "text": "Emmaus — {screen}",
                    "args": [{"name": "screen", "type": "string"}],
                },
                "totally_unknown_key": {"text": "Hola"},
            },
        }
        with self.assertRaises(exporter.StringTableError) as ctx:
            exporter.compare_tables(bad, self.english, allow_missing=True)
        message = str(ctx.exception)
        self.assertIn("unknown keys", message)
        self.assertIn("args mismatch", message)

    def test_pseudo_locale_keeps_placeholders_and_wraps(self):
        self.assertEqual("[Ĥî {name}]", exporter.pseudo_text("Hi {name}"))
        self.assertEqual("[Šéţţîñĝš]", exporter.pseudo_text("Settings"))
        # Same examples the Kotlin mock asserts in DesktopLocalizationTest.
        self.assertEqual("[Éḿḿåûš]", exporter.pseudo_text("Emmaus"))
        self.assertTrue(exporter.pseudo_text("Imported {count} translations.").startswith("[Imported".replace("Imported", "Îḿþöŕţéð")))


class EmitterDeterminismTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.english = exporter.load_table("en")
        cls.tables = exporter.load_locale_tables(cls.english)
        cls.english_keys = set(cls.english["strings"])

    def test_desktop_kotlin_emitter_is_deterministic_and_complete(self):
        first = exporter.render_desktop_kotlin(self.english)
        second = exporter.render_desktop_kotlin(self.english)
        self.assertEqual(first, second)
        for key in self.english_keys:
            self.assertIn(f'const val {key} = "{key}"', first)
            self.assertIn(f'map["{key}"] = DesktopString(', first)
        # Escaping rules for Kotlin string literals.
        self.assertEqual('"\\$ {count}"', exporter.kotlin_string("$ {count}"))
        self.assertEqual('"a \\"b\\" \\\\ c\\n"', exporter.kotlin_string('a "b" \\ c\n'))
        self.assertIn('"{reference} · {translation}\\n{text}"', first)

    def test_desktop_locale_resources_are_deterministic_and_normalised(self):
        for name, table in sorted(self.tables.items()):
            first = exporter.render_desktop_locale_resource(table)
            second = exporter.render_desktop_locale_resource(table)
            self.assertEqual(first, second)
            payload = json.loads(first)
            self.assertEqual(1, payload["schema"])
            self.assertEqual(name, payload["locale"])
            self.assertEqual(sorted(payload["strings"]), list(payload["strings"]))
            # Schema parity with en.json for every key the locale carries.
            for key, entry in payload["strings"].items():
                self.assertIn(key, self.english_keys)
                self.assertEqual(
                    exporter.arg_signature(entry),
                    exporter.arg_signature(self.english["strings"][key]),
                    f"{name}:{key}",
                )

    def test_swift_emitter_is_deterministic_and_covered_by_locale(self):
        first = exporter.render_swift(self.english, self.tables)
        second = exporter.render_swift(self.english, self.tables)
        self.assertEqual(first, second)
        self.assertIn("import Foundation", first)
        self.assertIn('"en": en,', first)
        self.assertIn('"pt-BR": pt_BR,', first)
        self.assertIn("static func build_pt_BR() -> [String: L10nString]", first)
        for key in self.english_keys:
            self.assertIn(f'table["{key}"] = L10nString(', first)
        # Swift escaping: backslash is escaped before quotes so interpolation stays literal.
        self.assertEqual('"a \\"b\\" \\\\(x)\\n"', exporter.swift_string('a "b" \\(x)\n'))
        self.assertIn('L10nString(text: "\\"quoted\\"")', exporter.render_swift(
            {"locale": "en", "schema": 1, "strings": {"q": {"text": '"quoted"'}}}, {}))

    def test_android_renderer_still_emits_expected_resources(self):
        xml = exporter.render_android(self.english)
        self.assertIn('name="app_name"', xml)
        self.assertIn("<plurals name=\"app_imported_packs\">", xml)
        self.assertIn('quantity="other"', xml)
        self.assertTrue(xml.endswith("</resources>\n"))
        # New desktop keys land in Android resources too, keeping one source of truth.
        self.assertIn('name="desktop_settings_language_title"', xml)
        self.assertEqual("values", exporter.output_path("en").parent.name)
        self.assertEqual("values-pt-rBR", exporter.output_path("pt-BR").parent.name)
        self.assertEqual("values-b+zh+Hans", exporter.output_path("zh-Hans").parent.name)

    def test_cli_rejects_non_android_platform_for_non_english_locale(self):
        for platform in ("desktop", "swift", "all", None):
            command = [sys.executable, str(SCRIPT), "--locale", "es"]
            if platform is not None:
                command += ["--platform", platform]
            result = subprocess.run(command, cwd=str(ROOT), capture_output=True, text=True)
            self.assertEqual(1, result.returncode, (platform, result.stdout, result.stderr))
            self.assertIn("--platform android", result.stderr)
            self.assertNotIn("wrote:", result.stdout)
        # The documented per-locale Android export still parses (dry --check avoids writes).
        ok = subprocess.run(
            [sys.executable, str(SCRIPT), "--platform", "android", "--check", "--locale", "es", "--allow-missing"],
            cwd=str(ROOT),
            capture_output=True,
            text=True,
        )
        self.assertEqual(0, ok.returncode, (ok.stdout, ok.stderr))
        self.assertNotIn("drift", ok.stderr)

    def test_android_locale_resources_are_committed_and_pass_strict_check(self):
        # Full first-wave locales ship translated Android resources; strict
        # --check --locale must pass for each exported qualifier.
        expected = {
            "es": "values-es",
            "pt-BR": "values-pt-rBR",
            "fr": "values-fr",
            "de": "values-de",
        }
        for locale, qualifier in expected.items():
            out = exporter.output_path(locale)
            self.assertEqual(qualifier, out.parent.name, locale)
            self.assertTrue(out.exists(), f"{locale}: {out} is not committed")
            result = subprocess.run(
                [sys.executable, str(SCRIPT), "--platform", "android", "--check", "--locale", locale],
                cwd=str(ROOT),
                capture_output=True,
                text=True,
            )
            self.assertEqual(0, result.returncode, (locale, result.stdout, result.stderr))
            self.assertIn(f"ok: {out.relative_to(ROOT)}", result.stdout)

    def test_write_if_changed_is_idempotent(self):
        build_dir = ROOT / "desktop" / "build"
        build_dir.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=str(build_dir)) as tmp:
            target = Path(tmp) / "out.txt"
            self.assertTrue(exporter.write_if_changed(target, "one\n"))
            self.assertFalse(exporter.write_if_changed(target, "one\n"))
            self.assertTrue(exporter.write_if_changed(target, "two\n"))
            self.assertEqual("two\n", target.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
