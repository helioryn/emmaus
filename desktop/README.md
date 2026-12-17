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

## Build Linux packages

On Linux, with JDK 21 and `rpm`/`rpmbuild`, `dpkg`, and FUSE (`libfuse2` or
`libfuse2t64`) installed:

```bash
cd desktop
bash package_linux.sh 1.1.1
```

It writes these to `../dist` (or `EMMAUS_DIST`):

- `emmaus_1.1.1_amd64.deb` — Debian, Ubuntu, Mint, Pop!_OS
- `emmaus_1.1.1_x86_64.rpm` — Fedora, RHEL, openSUSE
- `Emmaus-1.1.1-x86_64.AppImage` — portable, no install
- `emmaus_1.1.1_amd64.tar.gz` — the unpacked app image, for any other distro

The underlying Gradle tasks are `packageDeb`, `packageRpm` and
`createDistributable`. The script builds the AppImage from that app image with
`appimagetool` 1.9.1 (downloaded and checksum-verified). The packages do not
contain `bible.db`; install the library at `/usr/share/emmaus/bible.db` or pass
`--db=` when launching. An AppImage needs FUSE; without it, run it with
`--appimage-extract-and-run`.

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
