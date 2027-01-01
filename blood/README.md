# Emmaus Blood — 1.3.0 for macOS and Linux

A native desktop implementation of **Emmaus 1.3.0** written in
[Blood](https://blood-lang.org), pinned to Blood `0.0.30`. It reads the same
`Resources/bible.db` library and the same personal-data SQLite schema
(`user.db`) as the SwiftUI, Android and Compose apps, and uses the same seven
themes (Parchment is the default), five highlight colours and wording from the
1.3.0 release.

It is a full desktop port of the 1.3.0 surfaces, drawn with Blood's native
`ui` package and bundled into an `.app` on macOS and a tarball on Linux.

## What is here

| Entry | What it is |
|---|---|
| `emmaus.app.main` | The desktop app (this README) |
| `emmaus.main` | The earlier read-only CLI companion (`emmaus-blood`) |

### Screens

- **Home** — continue reading, verse for today, reading rhythm and streak,
  today's active-plan reading, recent notes, guided path.
- **Read** — Parchment-style reader with book / chapter / translation toolbar,
  A−/A+ type size, red-letter text, verse selection, selected-verse highlight
  card, five highlights (Amber, Rose, Sage, Sky, Lilac), bookmark, note,
  memory practice, and a **study panel**: cross-references with snippets and
  votes, Strong's-tagged words and lexicon, Hebrew/Greek interlinear with
  morphology, installed-translation comparison, seven commentary works,
  notes, and the chapter guide.
- **Study desk** — the commentary library beside the verse desk, with all the
  same study tabs and a jump-to-reference field.
- **Search** — word/phrase search in one translation or every installed
  translation, with All Scripture / Old Testament / New Testament / current
  book scopes, reference jump, and search history.
- **Library** — all 66 books, chapter grids with read progress, book overviews
  and chapter guides from the public-domain sources.
- **Reading plans** — the six whole-Bible schedules (Bible in a year, NT in 90,
  Gospels in 60, Psalms & Proverbs in 31, Paul in 30, Wisdom in 30) and the
  eight thematic plans, each day with readings, focus and prompt, and per-plan
  progress plus the active plan.
- **Notebook** — notes with search, editing, tags, highlights, bookmarks,
  Markdown export and JSON backup.
- **Memory** — hide/reveal spaced repetition with Again / Good / Easy, due
  queue and review history (same schedule as the other apps).
- **Reading log** — automatic chapter logging, manual additions, streaks and
  books started, day-by-day history.
- **Journey** — the seven curated guided paths with visited stops and
  completion state.
- **Chapter guides** — chapter-by-chapter guides plus book overviews with
  source attribution.
- **Dictionary / Topics / Word study** — Easton, Smith and Hitchcock
  dictionaries, Nave's Topical Bible, and the Strong's lexicon with every
  occurrence.
- **Offline translations** — 4 bundled + 49 free packs from the 1.3.0
  `packs-v3` catalogue with SHA-256 verification, local `CODE.db` import, and
  pack removal. Translation reads route through the installed pack files.
- **Sermons / Sermon notes** — a sermon outline desk (context, observation,
  interpretation, fallen condition, Christ connection, audience, response and
  the outline fields) and a during-service notes pad.
- **Settings** — the seven shared themes, reader type size, library summary,
  local paths, exports, and About / feature guide pages.

### Local data

- Library: `Resources/bible.db` (or `EMMAUS_DB`; the macOS bundle embeds it at
  `Contents/Resources/bible.db`, Linux packages put `bible.db` beside the
  binary).
- Personal data: `user.db`, using the same SQLite tables and location as the
  macOS app — `~/Library/Application Support/Emmaus/user.db` on macOS,
  `~/.local/share/Emmaus/user.db` on Linux. Override with `EMMAUS_HOME`,
  `EMMAUS_USER_DB` or `EMMAUS_PACKS`.
- Packs: `<data dir>/packs/<CODE>.db`.
- No account, no ads, no subscription, no telemetry. The only network request
  is an explicit pack download; the app shells out to system `curl` and checks
  the 1.3.0 SHA-256 catalogue before installing.

## Build and test

Requires Blood `0.0.30` (`curl -fsSL https://blood-lang.org/install.sh | sh`,
then `export PATH="$HOME/.blood/bin:$PATH"`), Clang 16+ (18+ or Apple Clang 17+
on arm64 macOS), and the Git LFS library checked out.

```sh
cd blood
blood check
blood test            # 28 tests: CLI + app data, plans, references, user.db
blood lint
# the CLI companion
blood build emmaus.main -o target/emmaus-blood
# the desktop app (macOS)
blood build emmaus.app.main -o target/emmaus-blood-app-arm64
# Intel macOS cross-build
blood build emmaus.app.main -o target/emmaus-blood-app-x64 --target x86_64-apple-darwin
```

### Package macOS (universal .app)

```sh
cd blood
./scripts/package_macos.sh
# -> blood/dist/Emmaus-Blood.app (universal arm64 + x86_64, bundled bible.db)
```

### Package Linux (arm64 and x86_64)

The Linux `ui` package needs Clang 19+, the Wayland/XCB/xkbcommon/FreeType/
HarfBuzz/Fontconfig development packages and `wgpu-native` v29. The packaged
binaries set `$ORIGIN/lib` as the rpath so `lib/libwgpu_native.so` travels with
the app.

Two prepared Docker containers were used (Debian with `silkeh/clang:19`,
Blood 0.0.30 Linux prebuilt in `/opt/blood`, wgpu-native v29 in
`/opt/wgpu-native`, repo mounted at `/repo`):

```sh
docker run -d --name emmaus-linux --platform linux/arm64 \
  -v "$PWD:/repo" -w /repo silkeh/clang:19 sleep infinity
docker run -d --name emmaus-linux-amd64 --platform linux/amd64 \
  -v "$PWD:/repo" -w /repo silkeh/clang:19 sleep infinity
# in each: install curl git ca-certificates unzip xz-utils pkg-config
# libwayland-dev libxkbcommon-dev libxcb1-dev libxcb-randr0-dev libfreetype-dev
# libharfbuzz-dev libfontconfig1-dev libdbus-1-dev libvulkan1
# download blood-0.0.30-linux-<arch>.tar.gz to /opt/blood and
# wgpu-linux-<arch>-release.zip to /opt/wgpu-native, then write
# /opt/wgpu-native/bin/wgpu-clang:
#   #!/bin/sh
#   exec clang -DUI_LINUX_HAS_WGPU=1 -I/opt/wgpu-native/include \
#     -L/opt/wgpu-native/lib -Wl,-rpath,'$ORIGIN/lib' -Wl,-rpath,'$ORIGIN' "$@"

cd blood
EMMAUS_LINUX_CONTAINER=emmaus-linux EMMAUS_LINUX_ARCH=arm64 ./scripts/package_linux.sh
EMMAUS_LINUX_CONTAINER=emmaus-linux-amd64 EMMAUS_LINUX_ARCH=x64 ./scripts/package_linux.sh
# -> blood/dist/Emmaus-Blood-1.3.0-linux-{arm64,x64}.tar.gz
```

Each Linux tarball contains `emmaus-blood`, `lib/libwgpu_native.so`,
`bible.db`, a `.desktop` file, an `install.sh` user installer and a README.
`blood test` passes against the real library inside both Linux containers.
The container's software Vulkan driver cannot render the GPU shader in
headless mode, so Linux GUI rendering was not visually smoke-tested here; the
same code rendered every screen on macOS with the headless Metal backend.

## Honest limits

- Blood is early pre-alpha (`0.0.30`); this port is pinned to that toolchain.
- The UI uses the host default sans face: the other 1.3.0 apps render the
  reader in a serif face, which the current `ui` font slots do not expose.
- Notes, sermon fields and tags use single-line fields; multi-line editing via
  `ui.editor` is a follow-up.
- Not ported yet: localization beyond English, audio/TTS, share-card PNG and
  handout PDF export, custom reading plans, import of a desktop `user.json`
  backup, journey scene animation, the `hymn/reminders` extras, and the
  Android/Windows targets.
- Pack download uses system `curl` rather than Blood's TLS stack (which is
  unaudited in 0.0.30). No network code runs at startup and there is no
  telemetry.
- Sermons and sermon notes use Blood-only tables (`blood_sermons`,
  `blood_sermon_notes`) in `user.db`, so they do not collide with the macOS
  app's richer JSON-shaped sermon tables; core notes/highlights/bookmarks/
  history/plans/memory/reading-log rows are schema-compatible with macOS.
- Unsigned local builds; nothing is store-signed.

## Generated data

`scripts/gen_data.py` regenerates `src/packcatalog.blood` from
`dist/packs/manifest.json`, and `src/data_plans.blood` / `src/data_paths.blood`
from the shared Android data tables. Run it from the repository root if those
sources change.
