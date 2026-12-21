#!/usr/bin/env python3
"""Export the shared Emmaus UI string table to Android string resources.

Source of truth: localization/<locale>.json
Default output:   android/app/src/main/res/values/strings.xml  (from en.json)

Other locales live beside en.json (for example localization/es.json) and are
exported to values-<locale>/strings.xml. Locale files may omit keys; missing
keys fall back to English at runtime through Android resource resolution.

Usage:
  python3 tools/localization/export_strings.py            # export English
  python3 tools/localization/export_strings.py --check    # verify committed XML
  python3 tools/localization/export_strings.py --locale es
  python3 tools/localization/export_strings.py --pseudo en-XA  # QA pseudo-locale

The table uses "{name}" placeholders with declared argument types so the
exporter can emit Android format specifiers (%1$s, %2$d) safely. Entries with a
"plural" object become <plurals>; "count" must be the first argument and is
also the quantity passed to pluralStringResource at the call site.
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

KEY_RE = re.compile(r"^[a-z][a-z0-9_]*$")
PLACEHOLDER_RE = re.compile(r"\{([a-zA-Z][a-zA-Z0-9_]*)\}")
QUANTITIES = ("zero", "one", "two", "few", "many", "other")

PSEUDO_MAP = str.maketrans(
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz",
    "ÅƁÇÐÉƑĜĤÎĴĶĿḾÑÖÞǪŔŠŢÛṼŴẊÝŽåƀçðéƒĝĥîĵķŀḿñöþǫŕšţûṽŵẋýž",
)


class StringTableError(Exception):
    pass


def load_table(locale: str, path: Path | None = None) -> dict:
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


def to_android_format(text: str, args: list[dict], where: str) -> str:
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
            value = to_android_format(text, args, key)
            lines.append(f'    <string name="{key}">{xml_escape_text(android_string_value(value))}</string>')
        else:
            lines.append(f'    <plurals name="{key}">')
            for quantity in QUANTITIES:
                if quantity not in entry["plural"]:
                    continue
                text = entry["plural"][quantity]
                if pseudo:
                    text = pseudo_text(text)
                value = to_android_format(text, args, key)
                lines.append(
                    f'        <item quantity="{quantity}">{xml_escape_text(android_string_value(value))}</item>'
                )
            lines.append("    </plurals>")
    lines.append("</resources>")
    return "\n".join(lines) + "\n"


def android_qualifier(locale: str) -> str:
    parts = locale.replace("_", "-").split("-")
    qualifier = parts[0]
    for part in parts[1:]:
        if re.fullmatch(r"[A-Z]{2}", part):
            qualifier += "-r" + part
        else:
            qualifier += "-" + part
    return qualifier


def output_path(locale: str) -> Path:
    if locale == "en":
        return RES_DIR / "values" / "strings.xml"
    return RES_DIR / f"values-{android_qualifier(locale)}" / "strings.xml"


def check_references(table: dict) -> None:
    keys = set(table["strings"])
    pattern = re.compile(r"R\.(?:string|plurals)\.([a-z0-9_]+)")
    used = set()
    for path in sorted(JAVA_DIR.rglob("*.kt")):
        text = path.read_text(encoding="utf-8")
        for key in pattern.findall(text):
            used.add(key)
            if key not in keys:
                raise StringTableError(f"{path.relative_to(ROOT)}: unknown resource R.string.{key}")
    unused = sorted(keys - used)
    if unused:
        raise StringTableError(f"unused string keys in table: {', '.join(unused)}")


def write_if_changed(path: Path, content: str, check: bool) -> bool:
    existing = path.read_text(encoding="utf-8") if path.exists() else None
    if existing == content:
        print(f"up to date: {path.relative_to(ROOT)}")
        return False
    if check:
        raise StringTableError(f"drift: {path.relative_to(ROOT)} does not match localization source")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")
    print(f"wrote: {path.relative_to(ROOT)}")
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify outputs and R.string references")
    parser.add_argument("--locale", default="en", help="locale to export from localization/<locale>.json")
    parser.add_argument("--pseudo", metavar="LOCALE", help="write a QA pseudo-locale (e.g. en-XA)")
    args = parser.parse_args()

    try:
        if args.pseudo:
            table = load_table("en")
            out = output_path(args.pseudo)
            content = render_android(table, pseudo=True)
            if args.check:
                print(f"pseudo locale is QA-only; not checked: {out.relative_to(ROOT)}")
                return 0
            write_if_changed(out, content, False)
            print(f"pseudo-locale written to {out.relative_to(ROOT)}; delete before committing")
            return 0

        table = load_table(args.locale)
        content = render_android(table)
        out = output_path(args.locale)
        if args.check:
            if args.locale == "en":
                check_references(table)
            existing = out.read_text(encoding="utf-8") if out.exists() else None
            if existing != content:
                raise StringTableError(f"drift: {out.relative_to(ROOT)} does not match localization source")
            print(f"ok: {out.relative_to(ROOT)} matches localization/{args.locale}.json and references resolve")
            return 0
        write_if_changed(out, content, False)
        if args.locale == "en":
            check_references(table)
        return 0
    except StringTableError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
