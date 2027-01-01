# Emmaus Blood preview

An experimental implementation of Emmaus 1.3.0's core reading and study surface
in [Blood](https://blood-lang.org), pinned to Blood `0.0.30`. It reads the real
`Resources/bible.db` (the same SQLite library the macOS, Android and desktop
apps use) through Blood's pure-Blood `bsqlite` package. Read-only; nothing
leaves the machine.

It is a CLI companion/preview alongside the SwiftUI, Kotlin and Compose apps,
not a replacement for them.

## What works

- `read <book> <chapter>` — a chapter in any translation present in the
  library (`BSB` by default; `KJV`, `HEB`, `GRK` are bundled). Books resolve by
  number (1-66), full name, short name or OSIS id.
- `search <words...>` — case-insensitive phrase search in a translation.
- `word <strongs>` — Strong's lexicon entry (lemma, transliteration, gloss,
  definition, KJV usage) plus occurrence count and references (`G3056`,
  `h430`).
- `xrefs <book> <chapter> <verse>` — cross-references ranked by votes.
- `commentary <book> <chapter> <verse>` — bundled commentary excerpts.
- `translations` — the 53 translation records in the library.
- `books` — the 66 books with chapter counts.
- `plans` — the eight thematic reading plans shipped in 1.3.0.

Global options: `--db PATH` (or `EMMAUS_DB`), `--translation CODE` / `-t`,
`--limit N` / `-n`.

```sh
cd blood
blood test
blood build emmaus.main -o target/emmaus-blood
./target/emmaus-blood read John 1
./target/emmaus-blood read John 3 --translation KJV
./target/emmaus-blood search "beginning was the Word" --limit 3
./target/emmaus-blood word G3056 --limit 5
./target/emmaus-blood xrefs John 1 1
./target/emmaus-blood commentary John 1 1
./target/emmaus-blood plans
```

The library is looked up at `--db`, then `EMMAUS_DB`, then
`Resources/bible.db`, `../Resources/bible.db` or `../../Resources/bible.db`.
From the repository root, `blood/target/emmaus-blood read John 1` picks up
`Resources/bible.db` automatically.

## Build and test

Requires the Blood toolchain 0.0.30 (`curl -fsSL https://blood-lang.org/install.sh | sh`
then `export PATH="$HOME/.blood/bin:$PATH"`) and the Git LFS library checked out.

```sh
cd blood
blood check
blood test
blood lint
blood build emmaus.main -o target/emmaus-blood
```

Library-backed tests in `src/tests.blood` run when `../Resources/bible.db` is
present and skip themselves when it is not.

## Honest limits

- Blood is early pre-alpha; this preview is pinned to `0.0.30` and covers the
  read/search/study core only.
- No native UI, audio/TTS, notes editing, packs download, reminders or sync.
- Read-only: the user database (`user.db`, notes, highlights, marks) is not
  opened yet.
- No network or cryptography code (Blood's crypto/TLS is unaudited).
- No app-store or signed desktop packaging; it is a local CLI binary.
