#!/usr/bin/env python3
"""Download public-domain / CC commentary chapters from the Free Use Bible API.

Each work listed in WORKS is fetched from https://bible.helloao.org/api/c/.
For a new work directory the API's complete.json volume is downloaded once and
split into the per-chapter files tools/import_commentaries.py reads. When a work
directory already has chapter files, only the missing chapters are requested
(so reruns are quick and keep an existing raw tree). Existing chapter files are
never overwritten.

Pass work ids as arguments to fetch a subset:
    python3 tools/fetch_commentaries.py john-gill lightfoot
    python3 tools/fetch_commentaries.py            # every shipped work
"""
import json
import sys
import time
import urllib.error
import urllib.request
import concurrent.futures
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "data" / "raw" / "commentaries"
OUT.mkdir(parents=True, exist_ok=True)
WORKS = [
    "matthew-henry", "jamieson-fausset-brown", "tyndale", "geneva", "scofield",
    "john-gill", "lightfoot",
]
# Verified public-domain candidate held back for a future commentary study pack
# (18 MB of text, +~21 MB to the bundled library): "adam-clarke". Add its id to
# WORKS to fetch it; the importer reads every directory under
# data/raw/commentaries, so remove any unshipped work directory before import.
BASE = "https://bible.helloao.org/api/c"


def fetch_json(url, tries=4, timeout=120):
    """Return (data, status); status is 'ok', 'missing' (404/410) or 'error'."""
    for i in range(tries):
        try:
            with urllib.request.urlopen(url, timeout=timeout) as r:
                return json.load(r), "ok"
        except urllib.error.HTTPError as exc:
            if exc.code in (404, 410):
                return None, "missing"
            if i == tries - 1:
                return None, "error"
        except Exception:
            if i == tries - 1:
                return None, "error"
        time.sleep(1.5 * (i + 1))
    return None, "error"


def chapter_file(work, book_id, chapter):
    path = OUT / work / f"{book_id}-{chapter}.json"
    return path if path.exists() and path.stat().st_size > 100 else None


def write_complete(work, complete):
    wrote = 0
    workdir = OUT / work
    workdir.mkdir(parents=True, exist_ok=True)
    for book in complete.get("books", []):
        bid = book.get("id")
        if not bid:
            continue
        for item in book.get("chapters", []):
            chapter = item.get("chapter")
            if not isinstance(chapter, dict):
                continue
            number = chapter.get("number")
            if not isinstance(number, int) or number <= 0:
                continue
            if chapter_file(work, bid, number) is not None:
                continue
            # The importer reads only the chapter payload; keep the same shape
            # as the per-chapter endpoint response.
            (workdir / f"{bid}-{number}.json").write_text(
                json.dumps({"chapter": chapter}, ensure_ascii=False), encoding="utf-8"
            )
            wrote += 1
    return wrote


def fetch_per_chapter(work, jobs):
    workdir = OUT / work
    workdir.mkdir(parents=True, exist_ok=True)

    def fetch(job):
        bid, ch, path = job
        data, status = fetch_json(f"{BASE}/{work}/{bid}/{ch}.json")
        if status != "ok" or not data or "chapter" not in data:
            return (status, path)
        path.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
        return ("ok", path)

    ok = 0
    gaps = 0
    failed = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
        for status, path in ex.map(fetch, jobs):
            if status == "ok":
                ok += 1
            elif status == "missing":
                gaps += 1
            else:
                failed += 1
                print("fail", path, flush=True)
    return ok, gaps, failed


def fetch_work(work):
    books_data, status = fetch_json(f"{BASE}/{work}/books.json")
    if status != "ok" or not books_data:
        print("FAILED books", work, flush=True)
        return
    missing = []
    total = 0
    for book in books_data.get("books", []):
        bid = book["id"]
        nch = book.get("numberOfChapters", 0)
        for ch in range(1, nch + 1):
            total += 1
            path = OUT / work / f"{bid}-{ch}.json"
            if chapter_file(work, bid, ch) is None:
                missing.append((bid, ch, path))
    if not missing:
        print(f"{work}: up to date ({total} chapters)", flush=True)
        return
    has_existing = any(OUT.joinpath(work).glob("*.json"))
    print(f"{work}: {len(missing)}/{total} chapters missing", flush=True)
    if not has_existing:
        complete, complete_status = fetch_json(f"{BASE}/{work}/complete.json", timeout=180)
        if complete_status == "ok" and complete and "books" in complete:
            wrote = write_complete(work, complete)
            print(f"{work}: complete.json split -> wrote {wrote} chapter files", flush=True)
            return
        print(f"{work}: complete.json unavailable ({complete_status}); using chapter requests", flush=True)
    ok, gaps, failed = fetch_per_chapter(work, missing)
    print(f"{work}: chapters ok={ok} missing_upstream={gaps} failed={failed}", flush=True)


def main():
    selected = [w for w in sys.argv[1:] if w in WORKS]
    unknown = [w for w in sys.argv[1:] if w not in WORKS]
    if unknown:
        print("unknown work(s): " + ", ".join(unknown), flush=True)
        print("known: " + ", ".join(WORKS), flush=True)
        print("FINISHED", flush=True)
        return
    works = selected or WORKS
    for work in works:
        fetch_work(work)
    print("FINISHED", flush=True)


if __name__ == "__main__":
    main()
