#!/usr/bin/env python3
"""Export the shared Emmaus UI string tables to the platform bindings.

Source of truth: localization/<locale>.json (English in en.json; other locales
live beside it, for example localization/es.json or localization/pt-BR.json).

Platform outputs:
  android  android/app/src/main/res/values/strings.xml (English) and
           values-<qualifier>/strings.xml for --locale <x>; the qualifier
           follows Android's resource rules: a two-letter language code with an
           optional two-letter region becomes values-es or values-es-rMX;
           anything with a script, a three-digit region or another BCP 47
           subtag uses the BCP 47 form (values-b+zh+Hans, values-b+es+419).
  desktop  desktop/src/main/kotlin/com/btaylor/emmaus/desktop/DesktopStringsGenerated.kt
           (English table + DesktopStringKeys constants) and one runtime
           resource per translated locale under
           desktop/src/main/resources/i18n/<locale>.json.
  swift    Sources/Emmaus/Generated/L10nGenerated.swift (English + translated
           locale tables consumed by the hand-written L10n runtime).

Locale files may omit keys; missing keys fall back to English at runtime (per
key on every platform). `--check --locale <x>` cross-checks a locale against
en.json and requires full coverage unless --allow-missing is given. Plain
`--check` verifies every platform output and every locale table against en.json.

Usage:
  python3 tools/localization/export_strings.py                    # export all platforms (English)
  python3 tools/localization/export_strings.py --check            # verify all platform outputs
  python3 tools/localization/export_strings.py --platform desktop # desktop only
  python3 tools/localization/export_strings.py --platform swift   # Swift only
  python3 tools/localization/export_strings.py --platform android --locale es
  python3 tools/localization/export_strings.py --check --locale es
  python3 tools/localization/export_strings.py --pseudo en-XA     # Android QA pseudo-locale

The table uses "{name}" placeholders with declared argument types so each
exporter can emit safe format specifiers (Android %1$s, Kotlin/Swift named
formatting). Entries with a "plural" object become Android <plurals> and a
plural map on Kotlin/Swift; "count" must be the first argument and is also the
quantity passed to pluralStringResource / plural helpers at the call site.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE_DIR = ROOT / "localization"
RES_DIR = ROOT / "android" / "app" / "src" / "main" / "res"
JAVA_DIR = ROOT / "android" / "app" / "src" / "main" / "java"
DESKTOP_KOTLIN_DIR = ROOT / "desktop" / "src" / "main" / "kotlin" / "com" / "btaylor" / "emmaus" / "desktop"
DESKTOP_GENERATED = DESKTOP_KOTLIN_DIR / "DesktopStringsGenerated.kt"
DESKTOP_RES_DIR = ROOT / "desktop" / "src" / "main" / "resources" / "i18n"
SWIFT_GENERATED = ROOT / "Sources" / "Emmaus" / "Generated" / "L10nGenerated.swift"
PLATFORMS = ("android", "desktop", "swift", "all")

KEY_RE = re.compile(r"^[a-z][a-z0-9_]*$")
PLACEHOLDER_RE = re.compile(r"\{([a-zA-Z][a-zA-Z0-9_]*)\}")
QUANTITIES = ("zero", "one", "two", "few", "many", "other")

LANGUAGE_RE = re.compile(r"^[a-z]{2,3}$")
SCRIPT_RE = re.compile(r"^[A-Z][a-z]{3}$")
REGION_RE = re.compile(r"^(?:[A-Z]{2}|[0-9]{3})$")
VARIANT_RE = re.compile(r"^(?:[A-Za-z0-9]{5,8}|[0-9][A-Za-z0-9]{3})$")

PSEUDO_MAP = str.maketrans(
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz",
    "ÅƁÇÐÉƑĜĤÎĴĶĿḾÑÖÞǪŔŠŢÛṼŴẊÝŽåƀçðéƒĝĥîĵķŀḿñöþǫŕšţûṽŵẋýž",
)


class StringTableError(Exception):
    pass


def parse_locale(locale: str) -> tuple[str, str | None, str | None, list[str]]:
    """Split a locale name into (language, script, region, variants).

    Accepts `en`, `es_MX`, `es-MX`, `zh_Hans`, `zh_Hans_CN`, `es_419` and
    variant forms such as `en_XA`. Rejects anything that cannot become a safe
    Android resource qualifier, so names are validated before paths are built.
    """
    if not isinstance(locale, str) or not locale or "/" in locale or "\\" in locale:
        raise StringTableError(f"invalid locale name {locale!r}")
    parts = re.split(r"[_-]", locale)
    if not parts or not LANGUAGE_RE.match(parts[0]):
        raise StringTableError(
            f"invalid locale name {locale!r}: language must be a lowercase 2-3 letter code"
        )
    language = parts[0]
    rest = parts[1:]
    script = None
    region = None
    variants: list[str] = []
    if rest and SCRIPT_RE.match(rest[0]):
        script = rest.pop(0)
    if rest and REGION_RE.match(rest[0]):
        region = rest.pop(0)
    for subtag in rest:
        if not VARIANT_RE.match(subtag):
            raise StringTableError(
                f"invalid locale name {locale!r}: unsupported subtag {subtag!r}"
            )
        variants.append(subtag)
    return language, script, region, variants


def android_qualifier(locale: str) -> str:
    language, script, region, variants = parse_locale(locale)
    # Simple qualifiers only cover two-letter languages (optionally with a
    # two-letter region); three-letter languages and 3-digit regions need b+.
    if len(language) == 2 and script is None and not variants and (region is None or len(region) == 2):
        qualifier = language
        if region:
            qualifier += "-r" + region
        return qualifier
    qualifier = "b+" + language
    if script:
        qualifier += "+" + script
    if region:
        qualifier += "+" + region
    for variant in variants:
        qualifier += "+" + variant
    return qualifier


def load_table(locale: str, path: Path | None = None) -> dict:
    parse_locale(locale)
    path = path or (SOURCE_DIR / f"{locale}.json")
    if not path.exists():
        raise StringTableError(f"missing string table: {path}")
    with path.open(encoding="utf-8") as handle:
        pairs = json.load(handle, object_pairs_hook=check_duplicate_keys)
    if pairs.get("schema") != 1:
        raise StringTableError(f"{path}: unsupported schema {pairs.get('schema')!r}")
    if pairs.get("locale") != locale:
        raise StringTableError(f"{path}: locale is {pairs.get('locale')!r}, expected {locale!r}")
    strings = pairs.get("strings")
    if not isinstance(strings, dict) or not strings:
        raise StringTableError(f"{path}: 'strings' must be a non-empty object")
    for key, entry in strings.items():
        validate_entry(key, entry, path)
    return pairs


def check_duplicate_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise StringTableError(f"duplicate JSON key: {key}")
        result[key] = value
    return result


def validate_entry(key: str, entry: dict, path: Path) -> None:
    where = f"{path.name}:{key}"
    if not KEY_RE.match(key):
        raise StringTableError(f"{where}: key must match {KEY_RE.pattern}")
    if not isinstance(entry, dict):
        raise StringTableError(f"{where}: entry must be an object")
    args = entry.get("args", [])
    if not isinstance(args, list):
        raise StringTableError(f"{where}: 'args' must be a list")
    names = []
    for arg in args:
        if not isinstance(arg, dict) or "name" not in arg or arg.get("type") not in ("string", "int"):
            raise StringTableError(f"{where}: each arg needs name and type string|int")
        if not re.match(r"^[a-zA-Z][a-zA-Z0-9_]*$", arg["name"]):
            raise StringTableError(f"{where}: invalid arg name {arg['name']!r}")
        if arg["name"] in names:
            raise StringTableError(f"{where}: duplicate arg {arg['name']!r}")
        names.append(arg["name"])
    mandatory = {"text", "plural"}
    present = mandatory & set(entry)
    if len(present) != 1:
        raise StringTableError(f"{where}: exactly one of 'text' or 'plural' is required")
    if "text" in entry:
        if not isinstance(entry["text"], str) or not entry["text"]:
            raise StringTableError(f"{where}: 'text' must be a non-empty string")
        check_placeholders(where, entry["text"], names)
    else:
        plural = entry["plural"]
        if not isinstance(plural, dict) or "other" not in plural:
            raise StringTableError(f"{where}: 'plural' object needs at least 'other'")
        if not names or names[0] != "count" or args[0]["type"] != "int":
            raise StringTableError(f"{where}: plurals need 'count' as the first int arg")
        for quantity, text in plural.items():
            if quantity not in QUANTITIES:
                raise StringTableError(f"{where}: unknown plural quantity {quantity!r}")
            if not isinstance(text, str) or not text:
                raise StringTableError(f"{where}: plural.{quantity} must be a non-empty string")
            check_placeholders(f"{where}.{quantity}", text, names)


def check_placeholders(where: str, text: str, names: list[str]) -> None:
    used = set(PLACEHOLDER_RE.findall(text))
    declared = set(names)
    unknown = used - declared
    if unknown:
        raise StringTableError(f"{where}: undeclared placeholders {sorted(unknown)}")
    unused = declared - used
    if unused:
        raise StringTableError(f"{where}: unused args {sorted(unused)}")


def arg_signature(entry: dict) -> list[tuple[str, str]]:
    return [(arg["name"], arg["type"]) for arg in entry.get("args", [])]


def compare_tables(table: dict, english: dict, allow_missing: bool) -> None:
    """Cross-check a locale table against en.json before it is exported."""
    locale_keys = set(table["strings"])
    english_keys = set(english["strings"])
    problems: list[str] = []

    unknown = sorted(locale_keys - english_keys)
    if unknown:
        problems.append(f"unknown keys not in en.json: {', '.join(unknown)}")

    missing = sorted(english_keys - locale_keys)
    if missing and not allow_missing:
        problems.append(
            f"missing keys ({len(missing)}): {', '.join(missing)} "
            "(pass --allow-missing for a partial locale; runtime falls back to English)"
        )
    elif missing:
        print(f"note: {len(missing)} keys missing; falling back to English at runtime")

    for key in sorted(locale_keys & english_keys):
        loc = table["strings"][key]
        eng = english["strings"][key]
        if ("text" in loc) != ("text" in eng):
            eng_kind = "text" if "text" in eng else "plural"
            loc_kind = "text" if "text" in loc else "plural"
            problems.append(f"{key}: kind mismatch (en is {eng_kind}, locale is {loc_kind})")
            continue
        if arg_signature(loc) != arg_signature(eng):
            problems.append(
                f"{key}: args mismatch (en {arg_signature(eng)}, locale {arg_signature(loc)})"
            )
        if "plural" in loc:
            missing_other = "other" not in loc["plural"]
            extra = sorted(set(loc["plural"]) - set(QUANTITIES))
            if missing_other or extra:
                problems.append(f"{key}: invalid plural quantities {sorted(loc['plural'])}")

    if problems:
        raise StringTableError(
            f"{table['locale']}: does not match en.json:\n  - " + "\n  - ".join(problems)
        )


def to_android_format(text: str, args: list[dict]) -> str:
    """Convert {name} placeholders to positional Android format specifiers."""
    if not args:
        return text
    types = {arg["name"]: ("d" if arg["type"] == "int" else "s") for arg in args}
    order = [arg["name"] for arg in args]
    out = []
    pos = 0
    for match in PLACEHOLDER_RE.finditer(text):
        literal = text[pos : match.start()]
        out.append(literal.replace("%", "%%"))
        name = match.group(1)
        out.append(f"%{order.index(name) + 1}${types[name]}")
        pos = match.end()
    out.append(text[pos:].replace("%", "%%"))
    return "".join(out)


def xml_escape_text(value: str) -> str:
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def android_string_value(value: str) -> str:
    """Quote and escape a value the way aapt expects in XML text."""
    escaped = (
        value.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\n", "\\n")
        .replace("\t", "\\t")
    )
    return f'"{escaped}"'


def pseudo_text(value: str) -> str:
    """Wrap and accent literal segments, leaving placeholders intact."""
    parts = []
    pos = 0
    for match in PLACEHOLDER_RE.finditer(value):
        parts.append(value[pos : match.start()].translate(PSEUDO_MAP))
        parts.append(match.group(0))
        pos = match.end()
    parts.append(value[pos:].translate(PSEUDO_MAP))
    return "[" + "".join(parts) + "]"


def render_android(table: dict, pseudo: bool = False) -> str:
    locale = table["locale"]
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        f"<!-- Generated from localization/{locale}.json by tools/localization/export_strings.py. Do not edit by hand. -->",
        "<resources>",
    ]
    for key in sorted(table["strings"]):
        entry = table["strings"][key]
        args = entry.get("args", [])
        if "text" in entry:
            text = pseudo_text(entry["text"]) if pseudo else entry["text"]
            value = to_android_format(text, args)
            lines.append(f'    <string name="{key}">{xml_escape_text(android_string_value(value))}</string>')
        else:
            lines.append(f'    <plurals name="{key}">')
            for quantity in QUANTITIES:
                if quantity not in entry["plural"]:
                    continue
                text = entry["plural"][quantity]
                if pseudo:
                    text = pseudo_text(text)
                value = to_android_format(text, args)
                lines.append(
                    f'        <item quantity="{quantity}">{xml_escape_text(android_string_value(value))}</item>'
                )
            lines.append("    </plurals>")
    lines.append("</resources>")
    return "\n".join(lines) + "\n"


def output_path(locale: str) -> Path:
    qualifier = android_qualifier(locale)
    if locale == "en":
        return RES_DIR / "values" / "strings.xml"
    return RES_DIR / f"values-{qualifier}" / "strings.xml"


def check_references(table: dict, require_all_keys: bool = True, desktop_keys: set[str] | None = None) -> None:
    keys = set(table["strings"])
    pattern = re.compile(r"R\.(?:string|plurals)\.([a-z0-9_]+)")
    used = set()
    for path in sorted(JAVA_DIR.rglob("*.kt")):
        text = path.read_text(encoding="utf-8")
        for key in pattern.findall(text):
            used.add(key)
            if key not in keys:
                raise StringTableError(f"{path.relative_to(ROOT)}: unknown string key {key}")
    if desktop_keys is None:
        desktop_keys = desktop_key_references()
    unknown_desktop = sorted(desktop_keys - keys)
    if unknown_desktop:
        raise StringTableError(
            "desktop: unknown string keys not in en.json: " + ", ".join(unknown_desktop)
        )
    used |= desktop_keys
    if require_all_keys:
        unused = sorted(keys - used)
        if unused:
            raise StringTableError(f"unused string keys in table: {', '.join(unused)}")


def discover_locale_names() -> list[str]:
    """Every translated locale table beside en.json, in stable filename order."""
    names: list[str] = []
    for path in sorted(SOURCE_DIR.glob("*.json")):
        name = path.stem
        if name == "en":
            continue
        parse_locale(name)
        names.append(name)
    return names


def load_locale_tables(english: dict) -> dict[str, dict]:
    """Load and validate every non-English locale table against en.json."""
    tables: dict[str, dict] = {}
    for name in discover_locale_names():
        table = load_table(name)
        compare_tables(table, english, allow_missing=True)
        tables[name] = table
    return tables


def desktop_key_references() -> set[str]:
    """String keys referenced from desktop Kotlin via generated DesktopStringKeys."""
    pattern = re.compile(r"DesktopStringKeys\.([a-z0-9_]+)")
    used: set[str] = set()
    if not DESKTOP_KOTLIN_DIR.exists():
        return used
    for path in sorted(DESKTOP_KOTLIN_DIR.rglob("*.kt")):
        if path == DESKTOP_GENERATED:
            continue
        text = path.read_text(encoding="utf-8")
        used.update(pattern.findall(text))
    return used


def kotlin_string(value: str) -> str:
    out = ['"']
    for ch in value:
        if ch == "\\":
            out.append("\\\\")
        elif ch == '"':
            out.append('\\"')
        elif ch == "$":
            out.append("\\$")
        elif ch == "\n":
            out.append("\\n")
        elif ch == "\r":
            out.append("\\r")
        elif ch == "\t":
            out.append("\\t")
        elif ord(ch) < 0x20:
            out.append(f"\\u{ord(ch):04x}")
        else:
            out.append(ch)
    out.append('"')
    return "".join(out)


def swift_string(value: str) -> str:
    out = ['"']
    for ch in value:
        if ch == "\\":
            out.append("\\\\")
        elif ch == '"':
            out.append('\\"')
        elif ch == "\n":
            out.append("\\n")
        elif ch == "\r":
            out.append("\\r")
        elif ch == "\t":
            out.append("\\t")
        elif ord(ch) < 0x20:
            out.append(f"\\u{{{ord(ch):04x}}}")
        else:
            out.append(ch)
    out.append('"')
    return "".join(out)


def render_desktop_kotlin(english: dict) -> str:
    strings = english["strings"]
    lines = [
        "package com.btaylor.emmaus.desktop",
        "",
        "// Generated from localization/en.json by tools/localization/export_strings.py.",
        "// Do not edit by hand. Regenerate: python3 tools/localization/export_strings.py --platform desktop",
        "",
        "/** Compile-checked keys for every entry in localization/en.json. */",
        "internal object DesktopStringKeys {",
    ]
    for key in sorted(strings):
        lines.append(f'    const val {key} = {kotlin_string(key)}')
    lines += [
        "}",
        "",
        "internal object DesktopStringsGenerated {",
        f"    val english: Map<String, DesktopString> by lazy {{ buildEnglish() }}",
        "",
        "    private fun buildEnglish(): Map<String, DesktopString> {",
        f"        val map = LinkedHashMap<String, DesktopString>({len(strings)})",
    ]
    for key in sorted(strings):
        entry = strings[key]
        parts = []
        args = entry.get("args", [])
        if args:
            rendered_args = ", ".join(
                f"DesktopArg({kotlin_string(arg['name'])}, {kotlin_string(arg['type'])})"
                for arg in args
            )
            parts.append(f"args = listOf({rendered_args})")
        if "text" in entry:
            parts.append(f"text = {kotlin_string(entry['text'])}")
        else:
            forms = ", ".join(
                f"{kotlin_string(q)} to {kotlin_string(entry['plural'][q])}"
                for q in QUANTITIES
                if q in entry["plural"]
            )
            parts.append(f"plural = mapOf({forms})")
        lines.append(f"        map[{kotlin_string(key)}] = DesktopString({', '.join(parts)})")
    lines += [
        "        return map",
        "    }",
        "}",
        "",
    ]
    return "\n".join(lines)


def render_desktop_locale_resource(table: dict) -> str:
    payload = {"schema": 1, "locale": table["locale"], "strings": {}}
    for key in sorted(table["strings"]):
        entry = table["strings"][key]
        clean: dict = {}
        if entry.get("args"):
            clean["args"] = entry["args"]
        if "text" in entry:
            clean["text"] = entry["text"]
        else:
            clean["plural"] = {
                q: entry["plural"][q] for q in QUANTITIES if q in entry["plural"]
            }
        payload["strings"][key] = clean
    return json.dumps(payload, ensure_ascii=False, indent=2) + "\n"


def swift_identifier(locale: str) -> str:
    return re.sub(r"[^A-Za-z0-9_]", "_", locale)


def render_swift(english: dict, tables: dict[str, dict]) -> str:
    all_tables = {"en": english}
    all_tables.update(tables)
    names = sorted(all_tables)
    lines = [
        "// Generated from localization/*.json by tools/localization/export_strings.py.",
        "// Do not edit by hand. Regenerate: python3 tools/localization/export_strings.py --platform swift",
        "import Foundation",
        "",
        "enum L10nGenerated {",
        "    static let locales: [String: [String: L10nString]] = [",
    ]
    for name in names:
        lines.append(f"        {swift_string(name)}: {swift_identifier(name)},")
    lines.append("    ]")
    lines.append("")
    for name in names:
        lines.append(
            f"    static let {swift_identifier(name)}: [String: L10nString] = build_{swift_identifier(name)}()"
        )
    lines.append("")
    for name in names:
        table = all_tables[name]
        strings = table["strings"]
        ident = swift_identifier(name)
        lines += [
            f"    private static func build_{ident}() -> [String: L10nString] {{",
            "        var table: [String: L10nString] = [:]",
        ]
        for key in sorted(strings):
            entry = strings[key]
            parts = []
            args = entry.get("args", [])
            if args:
                rendered_args = ", ".join(
                    f"({swift_string(arg['name'])}, {swift_string(arg['type'])})"
                    for arg in args
                )
                parts.append(f"args: [{rendered_args}]")
            if "text" in entry:
                parts.append(f"text: {swift_string(entry['text'])}")
            else:
                forms = ", ".join(
                    f"{swift_string(q)}: {swift_string(entry['plural'][q])}"
                    for q in QUANTITIES
                    if q in entry["plural"]
                )
                parts.append(f"plural: [{forms}]")
            lines.append(
                f"        table[{swift_string(key)}] = L10nString({', '.join(parts)})"
            )
        lines += [
            "        return table",
            "    }",
            "",
        ]
    lines += [
        "}",
        "",
    ]
    return "\n".join(lines)


def check_desktop_outputs(english: dict, tables: dict[str, dict]) -> None:
    key_refs = desktop_key_references()
    unknown = sorted(key_refs - set(english["strings"]))
    if unknown:
        raise StringTableError(
            "desktop: unknown string keys not in en.json: " + ", ".join(unknown)
        )
    generated = render_desktop_kotlin(english)
    existing = DESKTOP_GENERATED.read_text(encoding="utf-8") if DESKTOP_GENERATED.exists() else None
    if existing != generated:
        raise StringTableError(
            f"drift: {DESKTOP_GENERATED.relative_to(ROOT)} does not match localization/en.json"
        )
    expected_names = set()
    for name in sorted(tables):
        out = DESKTOP_RES_DIR / f"{name}.json"
        expected_names.add(out.name)
        content = render_desktop_locale_resource(tables[name])
        existing = out.read_text(encoding="utf-8") if out.exists() else None
        if existing != content:
            raise StringTableError(
                f"drift: {out.relative_to(ROOT)} does not match localization/{name}.json"
            )
    if DESKTOP_RES_DIR.exists():
        extra = sorted(
            path.name for path in DESKTOP_RES_DIR.glob("*.json") if path.name not in expected_names
        )
        if extra:
            raise StringTableError(
                "stale desktop locale resource(s) not in localization/: " + ", ".join(extra)
            )
    print(
        f"ok: desktop strings match localization/en.json and {len(tables)} locale resource(s)"
    )


def export_desktop(english: dict, tables: dict[str, dict]) -> None:
    write_if_changed(DESKTOP_GENERATED, render_desktop_kotlin(english))
    for name in sorted(tables):
        out = DESKTOP_RES_DIR / f"{name}.json"
        write_if_changed(out, render_desktop_locale_resource(tables[name]))


def check_swift_outputs(english: dict, tables: dict[str, dict]) -> None:
    generated = render_swift(english, tables)
    existing = SWIFT_GENERATED.read_text(encoding="utf-8") if SWIFT_GENERATED.exists() else None
    if existing != generated:
        raise StringTableError(
            f"drift: {SWIFT_GENERATED.relative_to(ROOT)} does not match localization/*.json"
        )
    print(f"ok: Swift string table matches localization/ ({1 + len(tables)} locale(s))")


def export_swift(english: dict, tables: dict[str, dict]) -> None:
    write_if_changed(SWIFT_GENERATED, render_swift(english, tables))


def write_if_changed(path: Path, content: str) -> bool:
    existing = path.read_text(encoding="utf-8") if path.exists() else None
    if existing == content:
        print(f"up to date: {path.relative_to(ROOT)}")
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    print(f"wrote: {path.relative_to(ROOT)}")
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify outputs and string key references")
    parser.add_argument("--locale", default="en", help="locale to export from localization/<locale>.json")
    parser.add_argument(
        "--platform",
        choices=PLATFORMS,
        default="all",
        help="output platform(s) to export or check (default: all)",
    )
    parser.add_argument("--pseudo", metavar="LOCALE", help="write a QA pseudo-locale (e.g. en-XA) for Android")
    parser.add_argument(
        "--allow-missing",
        action="store_true",
        help="allow a partial locale table when checking/validating (missing keys fall back to English)",
    )
    args = parser.parse_args()
    platforms = set(PLATFORMS[:-1]) if args.platform == "all" else {args.platform}

    try:
        english = load_table("en")
        if args.pseudo:
            if args.locale != "en":
                raise StringTableError("--pseudo renders en.json; do not combine it with --locale")
            parse_locale(args.pseudo)
            if args.pseudo == "en":
                raise StringTableError("the pseudo-locale name must differ from en")
            if args.check:
                raise StringTableError(
                    "--check does not apply to a QA pseudo-locale; run --pseudo without --check"
                )
            content = render_android(english, pseudo=True)
            out = output_path(args.pseudo)
            write_if_changed(out, content)
            print(f"pseudo-locale written to {out.relative_to(ROOT)}; delete before committing")
            return 0

        if args.locale != "en":
            # Per-locale export targets Android resources; desktop and Swift
            # locale outputs are regenerated from every localization/<locale>.json
            # by the default platform export.
            if platforms != {"android"}:
                raise StringTableError(
                    "--locale <locale> exports Android resources only; pass --platform android "
                    "(desktop/Swift locale outputs come from the default export)"
                )
            table = load_table(args.locale)
            compare_tables(table, english, allow_missing=True if not args.check else args.allow_missing)
            content = render_android(table)
            out = output_path(args.locale)
            if args.check:
                refs = desktop_key_references()
                check_references(english, desktop_keys=refs)
                if not args.allow_missing:
                    check_references(table, desktop_keys=refs)
                existing = out.read_text(encoding="utf-8") if out.exists() else None
                if existing is None and args.allow_missing:
                    print(
                        f"note: {out.relative_to(ROOT)} is not exported yet; "
                        "skipping drift check for partial locale"
                    )
                    return 0
                if existing != content:
                    raise StringTableError(f"drift: {out.relative_to(ROOT)} does not match localization source")
                print(f"ok: {out.relative_to(ROOT)} matches localization/{args.locale}.json and references resolve")
                return 0
            check_references(english, desktop_keys=desktop_key_references())
            write_if_changed(out, content)
            return 0

        tables = load_locale_tables(english)
        if args.check:
            if "android" in platforms:
                refs = desktop_key_references()
                check_references(english, desktop_keys=refs)
                content = render_android(english)
                out = output_path("en")
                existing = out.read_text(encoding="utf-8") if out.exists() else None
                if existing != content:
                    raise StringTableError(
                        f"drift: {out.relative_to(ROOT)} does not match localization/en.json"
                    )
                print(f"ok: {out.relative_to(ROOT)} matches localization/en.json and references resolve")
            if "desktop" in platforms:
                check_desktop_outputs(english, tables)
            if "swift" in platforms:
                check_swift_outputs(english, tables)
            return 0

        refs = desktop_key_references()
        if "android" in platforms:
            check_references(english, desktop_keys=refs)
        if "desktop" in platforms:
            unknown = sorted(refs - set(english["strings"]))
            if unknown:
                raise StringTableError(
                    "desktop: unknown string keys not in en.json: " + ", ".join(unknown)
                )
            export_desktop(english, tables)
        if "swift" in platforms:
            export_swift(english, tables)
        if "android" in platforms:
            write_if_changed(output_path("en"), render_android(english))
        return 0
    except StringTableError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
