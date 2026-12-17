#!/usr/bin/env python3
"""Split Resources/bible-full.db into a core database and one pack per translation.

    python3 tools/build_packs.py                 # writes dist/packs/
    python3 tools/build_packs.py --verify        # check counts and hashes
    python3 tools/build_packs.py --bundle-core Resources/bible.db

Core keeps the reference library (lexicons, commentary, cross-references,
interlinear) and the three texts the interlinear depends on: KJV, HEB, GRK.
Every other translation becomes a pack with the same `verses` and `search`
schema, so the apps can ATTACH it and query the same SQL.

`--bundle-core` additionally writes the shipping library (`Resources/bible.db`):
the same reference tables plus the four translations bundled in the app (KJV,
BSB, HEB, GRK). Pack runtime loading lives in docs/PACKS.md.
"""
import argparse
import hashlib
import json
import sqlite3
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "Resources" / "bible-full.db"
OUT = ROOT / "dist" / "packs"
CORE_TRANSLATIONS = ("KJV", "HEB", "GRK")
BUNDLED_TRANSLATIONS = ("KJV", "BSB", "HEB", "GRK")
REFERENCE_TABLES = (
    "books", "translations", "meta", "strongs", "occurrences", "cross_refs",
    "commentaries", "dictionary", "topics", "interlinear", "morph", "plan_days",
)
PACK_TABLE_DDL = """
CREATE TABLE meta(
    key TEXT PRIMARY KEY,
    value TEXT
);
"""


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def placeholders(values):
    return ",".join("?" for _ in values)


def build_core(source: Path, target: Path, codes):
    if target.exists():
        target.unlink()
    con = sqlite3.connect(target)
    con.execute("PRAGMA journal_mode=OFF")
    con.execute("PRAGMA synchronous=OFF")
    con.execute(f"ATTACH DATABASE '{source}' AS src")

    for table in REFERENCE_TABLES:
        src_ddl = con.execute(
            "SELECT sql FROM src.sqlite_master WHERE type='table' AND name=?", (table,)
        ).fetchone()[0]
        con.execute(src_ddl)
        con.execute(f"INSERT INTO {table} SELECT * FROM src.{table}")
        for index in con.execute(
            "SELECT sql FROM src.sqlite_master WHERE type='index' AND tbl_name=? AND sql IS NOT NULL",
            (table,),
        ):
            con.execute(index[0])

    for table in ("verses", "search"):
        ddl = con.execute(
            "SELECT sql FROM src.sqlite_master WHERE type='table' AND name=?", (table,)
        ).fetchone()[0]
        con.execute(ddl)
        con.execute(
            f"INSERT INTO {table} SELECT * FROM src.{table} "
            f"WHERE translation IN ({placeholders(codes)})",
            tuple(codes),
        )
        for index in con.execute(
            "SELECT sql FROM src.sqlite_master WHERE type='index' AND tbl_name=? AND sql IS NOT NULL",
            (table,),
        ):
            con.execute(index[0])

    con.commit()
    con.execute("DETACH DATABASE src")
    con.close()


def build_pack(source: Path, target: Path, code: str):
    if target.exists():
        target.unlink()
    con = sqlite3.connect(target)
    con.execute("PRAGMA journal_mode=OFF")
    con.execute("PRAGMA synchronous=OFF")
    con.execute(PACK_TABLE_DDL)
    con.execute(f"ATTACH DATABASE '{source}' AS src")

    for table in ("verses", "search"):
        ddl = con.execute(
            "SELECT sql FROM src.sqlite_master WHERE type='table' AND name=?", (table,)
        ).fetchone()[0]
        con.execute(ddl)
        con.execute(f"INSERT INTO {table} SELECT * FROM src.{table} WHERE translation=?", (code,))
        for index in con.execute(
            "SELECT sql FROM src.sqlite_master WHERE type='index' AND tbl_name=? AND sql IS NOT NULL",
            (table,),
        ):
            con.execute(index[0])

    con.execute("INSERT INTO meta(key,value) VALUES('schema','1')")
    con.execute("INSERT INTO meta(key,value) VALUES('translation',?)", (code,))
    con.execute("INSERT INTO meta(key,value) VALUES('built',?)", (time.strftime("%Y-%m-%d"),))
    con.commit()
    con.execute("DETACH DATABASE src")
    con.close()


def describe(con, path: Path, code=None):
    verses = con.execute(
        "SELECT COUNT(*) FROM verses" + (" WHERE translation=?" if code else ""),
        (code,) if code else (),
    ).fetchone()[0]
    indexed = con.execute(
        "SELECT COUNT(*) FROM search" + (" WHERE translation=?" if code else ""),
        (code,) if code else (),
    ).fetchone()[0]
    return {
        "file": path.name,
        "bytes": path.stat().st_size,
        "sha256": sha256(path),
        "verses": verses,
        "search_rows": indexed,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--verify", action="store_true", help="check an existing split")
    parser.add_argument(
        "--bundle-core", metavar="PATH",
        help="also write the shipping core (KJV, BSB, HEB, GRK) for Resources/bible.db",
    )
    args = parser.parse_args()

    if not SOURCE.exists():
        raise SystemExit(f"missing {SOURCE}; run the importers first")
    OUT.mkdir(parents=True, exist_ok=True)

    source = sqlite3.connect(SOURCE)
    translations = source.execute(
        "SELECT code,name,lang_code,source,sort FROM translations WHERE source='local' ORDER BY sort"
    ).fetchall()
    source.close()

    if args.verify:
        manifest = json.loads((OUT / "manifest.json").read_text())
        core = sqlite3.connect(OUT / manifest["core"]["file"])
        total_verses = core.execute("SELECT COUNT(*) FROM verses").fetchone()[0]
        print(f"core: {manifest['core']['verses']} verses")
        for pack in manifest["packs"]:
            path = OUT / pack["file"]
            con = sqlite3.connect(path)
            count = con.execute("SELECT COUNT(*) FROM verses").fetchone()[0]
            indexed = con.execute("SELECT COUNT(*) FROM search").fetchone()[0]
            con.close()
            status = "ok" if count == pack["verses"] and indexed == pack["search_rows"] else "MISMATCH"
            if sha256(path) != pack["sha256"]:
                status = "HASH MISMATCH"
            total_verses += count
            print(f"{pack['code']:5} {count:6} verses {indexed:6} indexed {status}")
        print(f"total verses: {total_verses}")
        raise SystemExit(0 if total_verses else 1)

    started = time.time()
    core_path = OUT / "core.db"
    print("core: reference library +", ", ".join(CORE_TRANSLATIONS))
    build_core(SOURCE, core_path, CORE_TRANSLATIONS)
    core_con = sqlite3.connect(core_path)
    core = describe(core_con, core_path)
    core["translations"] = list(CORE_TRANSLATIONS)
    core_con.close()

    packs = []
    for code, name, lang, source_kind, sort in translations:
        if code in CORE_TRANSLATIONS:
            continue
        target = OUT / f"{code}.db"
        print(f"pack: {code} — {name}")
        build_pack(SOURCE, target, code)
        con = sqlite3.connect(target)
        info = describe(con, target, code)
        info.update({"code": code, "name": name, "lang": lang})
        con.close()
        packs.append(info)

    manifest = {
        "schema": 1,
        "built": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "core": core,
        "packs": packs,
    }
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")

    if args.bundle_core:
        target = Path(args.bundle_core)
        print("bundle core:", ", ".join(BUNDLED_TRANSLATIONS), "->", target)
        build_core(SOURCE, target, BUNDLED_TRANSLATIONS)

    core_mb = core["bytes"] / 1048576
    pack_mb = sum(p["bytes"] for p in packs) / 1048576
    print(f"\ncore {core_mb:.0f} MB, {len(packs)} packs {pack_mb:.0f} MB, "
          f"{(core_mb + pack_mb):.0f} MB total, {time.time() - started:.0f}s")


if __name__ == "__main__":
    main()
