# Emmaus for Linux (preview)

A Compose Multiplatform desktop build that shares the Android models, morphology,
plans, sermons, search parser and the same SQLite library.

## Run from the repository

```bash
cd desktop
./gradlew run
```

It looks for the library in this order:

1. `--db=/path/to/bible.db` (or `EMMAUS_DB`)
2. `Resources/bible.db` in the app resources directory (packaged builds)
3. `~/.local/share/Emmaus/bible.db`
4. `/usr/share/emmaus/bible.db`
5. `Resources/bible.db`, `../Resources/bible.db`, or the Android asset

The repository's `Resources/bible.db` is the 227 MB core library.

## Build a Linux package

On Linux, with JDK 17 or newer:

```bash
cd desktop
./gradlew packageDeb
```

The `.deb` is under `desktop/build/compose/binaries/main/deb/`. It does not
contain `bible.db`; install the library at `/usr/share/emmaus/bible.db` or pass
`--db=` when launching.

`./gradlew createDistributable` produces an unpacked app image for the current
platform. AppImage packaging is the next step.

## What works in this preview

- Reader with book/chapter/translation navigation
- Study panel: cross-references, commentary, interlinear
- Full-text search in the current translation
- Dictionary (Easton, Smith, Hitchcock)
- Topics (Nave's)

Plans, sermons, notes, packs and TTS are the next Linux slices. The macOS app
remains SwiftUI; this build is for Linux.

## Tests

```bash
cd desktop
./gradlew test
```
