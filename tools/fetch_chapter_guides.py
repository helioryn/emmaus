#!/usr/bin/env python3
"""Download the public-domain chapter-guide sources.

Two scanned public-domain books are fetched from Internet Archive as plain text:

  * A. M. Hodgkin, *Christ in All the Scriptures*, 3rd ed. (London: Alfred
    Holness, 1909) — archive.org item `christinallscrip00hodguoft`
    (University of Toronto scan, marked NOT_IN_COPYRIGHT).
  * Daniel P. Kidder (ed.), *Questions on the New Testament* (New York:
    Lane & Scott, 1850) — archive.org item `questionsonnewte00kidd`
    (Library of Congress digitised copy: "unaware of any copyright
    restrictions").

The other two sources of the chapter guides (Matthew Henry's chapter
introductions and Scofield's book introductions) already arrive with
`tools/fetch_commentaries.py`, which must have been run first.

Every download is checked against a pinned SHA-256 so a re-fetch either
proves identical or fails loudly; existing files with the right hash are kept.
Raw files live under `data/raw/chapter-guides/` (gitignored) and are never
committed.

Usage:
    python3 tools/fetch_commentaries.py matthew-henry scofield
    python3 tools/fetch_chapter_guides.py
"""
from __future__ import annotations

import hashlib
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "data" / "raw" / "chapter-guides"

FILES = [
    {
        "name": "hodgkin_1909_djvu.txt",
        "url": "https://archive.org/download/christinallscrip00hodguoft/christinallscrip00hodguoft_djvu.txt",
        "sha256": "968b2e1e9832e6ef41dd3e1ad23843b299cfec4005b4828029b55c380b410cb5",
        "bytes": 716880,
    },
    {
        "name": "kidder_1850_djvu.txt",
        "url": "https://archive.org/download/questionsonnewte00kidd/questionsonnewte00kidd_djvu.txt",
        "sha256": "b58cf9e22e90049087b13dc1d5a4e14acc9fb913167f39e50f9b4f182b3cb4c9",
        "bytes": 286908,
    },
]


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download(url: str, tries: int = 4, timeout: int = 120) -> bytes:
    last = None
    for i in range(tries):
        try:
            request = urllib.request.Request(
                url,
                headers={"User-Agent": "Emmaus-chapter-guides/1.0 (build tool)"},
            )
            with urllib.request.urlopen(request, timeout=timeout) as response:
                return response.read()
        except Exception as exc:  # noqa: BLE001 - retried below
            last = exc
            time.sleep(1.5 * (i + 1))
    raise RuntimeError(f"failed to download {url}: {last}")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    failed = False
    for item in FILES:
        path = OUT / item["name"]
        if path.is_file():
            actual = sha256(path)
            if actual == item["sha256"]:
                print(f"{item['name']}: up to date ({item['bytes']} bytes)")
                continue
            print(f"{item['name']}: hash mismatch on disk ({actual}); re-downloading")
            path.unlink()
        data = download(item["url"])
        path.write_bytes(data)
        actual = sha256(path)
        if actual != item["sha256"]:
            print(
                f"{item['name']}: SHA-256 mismatch: expected {item['sha256']}, got {actual}",
                flush=True,
            )
            path.unlink()
            failed = True
            continue
        print(f"{item['name']}: downloaded {len(data)} bytes, sha256 ok")
    if failed:
        raise SystemExit(1)
    print("FINISHED")


if __name__ == "__main__":
    main()
