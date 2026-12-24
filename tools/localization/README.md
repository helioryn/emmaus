# Localization workflow

Emmaus keeps every UI string in one shared table per locale under
`localization/`. Each platform's resources/bindings are **generated** from those
JSON files by `tools/localization/export_strings.py`; do not edit generated
files by hand.

| Locale | Source file | Status |
|---|---|---|
| English | `localization/en.json` | Source of truth (`schema: 1`, 1576 keys) |
| Spanish | `localization/es.json` | AI-drafted full table (1576/1576 keys), **pending native review** |
| Portuguese (Brazil) | `localization/pt-BR.json` | AI-drafted full table (1576/1576 keys), **pending native review** |
| French | `localization/fr.json` | AI-drafted full table (1576/1576 keys), **pending native review** |
| German | `localization/de.json` | AI-drafted full table (1576/1576 keys), **pending native review** |

First-wave languages are Spanish, Portuguese (Brazil), French and German.
Translations are AI-drafted from `en.json` against the biblical-term glossary
and tone guide in `GLOSSARY.md`, then reviewed by a native speaker before
shipping. The first-wave tables are complete drafts (every `en.json` key,
including plurals and `{args}` placeholders) and are marked `pending native
review` in each file's `note` and in the locale table above; runtime English
fallback still exists per key for future partial locales. Android translated
resources (`values-es`, `values-pt-rBR`, `values-fr`, `values-de`), desktop
`i18n/<locale>.json` and the Swift table are generated from these drafts.

**Scripture text is not translated through this system.** Bible translations
are separate licensed packs/library data; these tables cover only app chrome
(menus, settings, buttons, labels, accessibility text). Legal/attribution
notices (licence summary, YTC/CC BY-ND notice, data sources) stay verbatim in
English until reviewed.

## Table schema (schema 1, backward compatible)

```json
{
  "schema": 1,
  "locale": "es",
  "strings": {
    "settings_title": {"text": "Ajustes"},
    "app_chapter_unavailable_named": {
      "text": "Este capítulo no está disponible en {translation}.",
      "args": [{"name": "translation", "type": "string"}]
    },
    "app_imported_packs": {
      "plural": {
        "one": "Se importó {count} traducción.",
        "other": "Se importaron {count} traducciones."
      },
      "args": [{"name": "count", "type": "int"}]
    }
  }
}
```

Rules (enforced by the exporter):

- Keys match `^[a-z][a-z0-9_]*$`. New desktop chrome keys use the `desktop_`
  prefix; the generator sorts every emitted output by key (pre-existing
  `en.json` entries are mostly alphabetical, with new `desktop_*` keys grouped
  alphabetically).
- Every entry has **exactly one** of `text` (non-empty string) or `plural`
  (object with at least `other`; quantities `zero`, `one`, `two`, `few`,
  `many`, `other`).
- `args` declares each placeholder name and type (`string` or `int`). Every
  `{name}` in the text must be declared and every declared arg must be used.
- Plural entries must declare `count` as the first, `int` arg. `count` is
  passed to the plural helper and the remaining args follow in order.
- Locale files may be partial while in progress: missing keys fall back to
  English **per key** at runtime. Shipping first-wave locales must carry every
  key (checked strictly with `--check --locale <x>`); unknown keys, kind/args
  mismatches and invalid plural quantities are rejected against `en.json`.
- Every key in `en.json` must be referenced by Android (`R.string.*` /
  `R.plurals.*`) or desktop (`DesktopStringKeys.<key>`) so dead strings fail
  `--check`.

## Exporter commands

```bash
# Regenerate every platform output (Android English XML, desktop Kotlin table,
# desktop i18n JSON resources, Swift table):
python3 tools/localization/export_strings.py

# Verify every committed output matches localization/*.json and keys resolve.
# Plain --check validates locale tables against en.json (schema, args,
# placeholders) and all exports; first-wave shipping tables are full, and
# strict per-locale coverage (no missing keys) is checked with
# --check --locale <x> (without --allow-missing):
python3 tools/localization/export_strings.py --check

# Per platform:
python3 tools/localization/export_strings.py --platform desktop
python3 tools/localization/export_strings.py --platform swift
python3 tools/localization/export_strings.py --platform android

# Android resources for a translated locale. First-wave locales are exported
# and committed (`values-es`, `values-pt-rBR`, `values-fr`, `values-de`).
# --locale <x> is Android-only: use --platform android with any non-English
# --locale (desktop/Swift locale outputs come from the default export; other
# platform combinations are rejected).
python3 tools/localization/export_strings.py --platform android --locale es
python3 tools/localization/export_strings.py --platform android --check --locale es
python3 tools/localization/export_strings.py --platform android --check --locale pt-BR
python3 tools/localization/export_strings.py --platform android --check --locale fr
python3 tools/localization/export_strings.py --platform android --check --locale de
# Partial locale check (for future work-in-progress locales; falls back to
# English at runtime). If values-<qual>/strings.xml has not been exported yet,
# drift checking is skipped for the partial locale:
python3 tools/localization/export_strings.py --platform android --check --locale es --allow-missing

# Android QA pseudo-locale (writes values-en-rXA/strings.xml; delete before commit):
python3 tools/localization/export_strings.py --pseudo en-XA

# Exporter unit tests:
python3 -m unittest tools/localization/test_export_strings.py -v
```

Generated outputs:

| Platform | Output | Consumed by |
|---|---|---|
| Android | `android/app/src/main/res/values/strings.xml` + first-wave `values-es/strings.xml`, `values-pt-rBR/strings.xml`, `values-fr/strings.xml`, `values-de/strings.xml` (other locales via `--platform android --locale <x>`) | Android `stringResource`/`pluralStringResource` |
| Desktop (Kotlin/Compose) | `desktop/src/main/kotlin/com/btaylor/emmaus/desktop/DesktopStringsGenerated.kt` (English table + `DesktopStringKeys` constants) and `desktop/src/main/resources/i18n/<locale>.json` | `DesktopStrings.kt` runtime |
| macOS/iOS (Swift) | `Sources/Emmaus/Generated/L10nGenerated.swift` (English + locale tables) | `Sources/Emmaus/L10n.swift` runtime |

Android and desktop are regenerated from the same `en.json`; if you add a key,
run the exporter once and commit both outputs.

## Adding or changing a string (desktop)

1. Add the key to `localization/en.json` (near its alphabetical spot; the
   generator sorts outputs). Reuse existing `common_*`, `settings_*`, etc. keys
   when the English text is identical.
2. Use the generated constant in Kotlin:
   `DesktopStrings.text(DesktopStringKeys.my_key, arg1, arg2)` or
   `DesktopStrings.plural(DesktopStringKeys.my_key, count, ...)`.
3. Run `python3 tools/localization/export_strings.py` (regenerates the Kotlin
   table, i18n resources, Swift table and Android XML).
4. Add the translation to `localization/<locale>.json` for each first-wave
   locale (keep every table at full `en.json` coverage; see `GLOSSARY.md` for
   terms and tone).
5. Run `python3 tools/localization/export_strings.py` (regenerates desktop,
   Swift and Android English tables), then for changed non-English Android
   resources `--platform android --locale <x>`, then `--check` and each strict
   `--platform android --check --locale <x>`; run
   `cd desktop && ./gradlew test --no-daemon --console=plain`.

To migrate a screen, replace hardcoded `Text("…")`/labels with
`DesktopStrings.text(DesktopStringKeys.…)`; do not branch on locale in UI code.

## Runtime locale resolution (desktop + shared design for macOS/iOS)

Order of precedence:

1. `EMMAUS_LOCALE` environment variable (QA override; accepts supported locales
   and the `en-XA` pseudo-locale, ignored when invalid).
2. Stored setting `locale` in `user.json` (`DesktopSettings.KEY_LOCALE`):
   `system` (default) or `en`, `es`, `pt-BR`, `fr`, `de` (and hidden `en-XA`).
3. OS locale (`Locale.getDefault().toLanguageTag()`; macOS/iOS
   `Locale.preferredLanguages.first`), mapped by language: `es-* → es`,
   `pt-* → pt-BR`, `fr-* → fr`, `de-* → de`, other → `en`.
4. English fallback per missing key.

Desktop applies the setting live: Settings → Language calls
`DesktopSettings.saveLocale` + `DesktopStrings.applyStored(store)`, which
updates Compose snapshot state so screens, the sidebar, menu bar and window
title recompose immediately (no restart). The selector shows native language
names (English, Español, Português (Brasil), Français, Deutsch) plus a
localized **System default** row, and notes that more languages are on the way
and untranslated text stays in English.

Desktop `DesktopStrings` formatting helpers: `formatNumber`, `formatDecimal`,
`megabytes`, `percent`, `formatDate` (decimal rounding is `HALF_UP`, matching
the previous `String.format` behaviour). The Swift `L10n` runtime currently
exposes `formatNumber` and `formatDate` (the macOS/iOS views are not migrated
yet). All of them follow the resolved locale (decimal separators, digit
grouping, month names).

## Pseudo-locale QA (`en-XA`)

- **Desktop:** run with `EMMAUS_LOCALE=en-XA ./gradlew run` (or set the hidden
  `locale` setting to `en-XA`). Every string resolved through `DesktopStrings`
  (the migrated proof surfaces: sidebar, menus, window titles, Settings, About)
  is accented and wrapped in `[ … ]`, placeholders are preserved, and the UI
  checks truncation/overflow without adding a locale file. Screens still
  hardcoded in English are unaffected and stay English.
- **Android:** `python3 tools/localization/export_strings.py --pseudo en-XA`
  writes `values-en-rXA/strings.xml` for a one-off QA build; delete it before
  committing.

## Adding a locale

1. Create `localization/<bcp47>.json` with `schema: 1`, `locale` and `strings`
   (copy from `en.json`; translations can be partial while in progress).
2. Add the locale id to `DesktopLocales` (`options`, `translated`, native name)
   and the equivalent list in `Sources/Emmaus/L10n.swift`, plus any plural rule
   needed in `DesktopPluralRules` / `L10n.pluralQuantity`.
3. Run the exporter: it validates the table, emits
   `desktop/src/main/resources/i18n/<locale>.json` and embeds the locale in
   `L10nGenerated.swift`.
4. For Android, export `values-<qual>/strings.xml` separately once the locale
   is complete (`--platform android --locale <x>`).
5. Run `--check` and the tests.

RTL readiness: the desktop root provides Compose
`LocalLayoutDirection` from the resolved locale (`ar`, `he`, `fa`, `ur` flip to
RTL; no RTL locale ships yet), and `L10n.isRightToLeft(locale:)` exists for
macOS/iOS. No Arabic/Hebrew UI is included in the first wave.

## Translation glossary and tone

`GLOSSARY.md` records the biblical-term glossary and the warm, plain tone guide
used for the first-wave AI drafts (Lord, Scripture, Gospel, repentance,
Strong's, commentary, cross-reference, reading plan, mark/milestone, thread,
and the rest). Native reviewers should correct terms consistently across the
term table rather than per string; see the review checklist there. Never
translate Scripture text or alter placeholders, plural shapes, product name,
translation codes, licence names or attribution URLs.

## What is migrated (desktop)

- Desktop sidebar destinations + brand tagline, menu bar titles/actions, window
  titles, accessibility labels in `DesktopA11y`, Settings screen (including the
  Language card), About screen + `DesktopAbout` support/version copy, and
  locale-aware MB/percent/date formatting.
- **Welcome tour** (`DesktopOnboarding.kt` + `DesktopOnboardingScreen.kt`) and
  **first-run library screen** (`DesktopFirstRun.kt`, including
  `DesktopLibrary.progressLabel` download progress) — migrated in
  T-20261221-124.
- **Home, Journey and Follow screens** (`DesktopHome.kt`), the Journey garden
  scene card + accessibility scene summary/hint
  (`DesktopJourneySceneUi.kt`/`DesktopJourneyScene.kt`), shared data labels via
  `DesktopDataText.kt` (milestone titles/details/categories, guided-path
  titles/subtitles/intros/stops/completion lines, plan names/scopes, sermon
  statuses/untitled) — migrated in T-20261221-124 (pass 2).
- **Speech UI/status** (`DesktopSpeechUi.kt`), **Updates card**
  (`DesktopUpdateUi.kt`), **share card preview dialogs + mark card image label**
  (`DesktopShareCardDialogs.kt`, `DesktopShareCards.kt`) — pass 2.
- **Notebook** (`DesktopNotebook.kt` — notes/highlights/bookmarks tabs, search,
  tag filter, export, edit/remove actions, empty states), **Translations & packs**
  (`DesktopPacks.kt` — catalogue, download/cancel/import/remove messages,
  offline errors, installed/bundled rows), **Dictionary & Topics**
  (`DesktopApp.kt` Dictionary/Topics composables and shared filter chips) and
  the **chapter handout PDF labels** (`DesktopHandoutPdf.kt` — page footer,
  notes heading, credit/prepared lines, unsupported-glyph notices and script
  names) and **update helper strings** (`DesktopUpdates.kt` download labels,
  install hints and error messages) — pass 3.
- **Search** (`DesktopSearch.kt`/`DesktopSearchScreen.kt`, `ReferenceJumpDialog`,
  `PackPromptDialog` — scope chips/summary via `searchScopeLabel` in
  `DesktopDataText.kt`, translation mode menu, results/sections/tips, idle
  suggestions, pack prompt, errors) and **verse actions + note editor**
  (`DesktopVerseActions.kt` — note/highlight/bookmark/memorise/copy/share/read-
  aloud chips with states/a11y, highlight palette names, note dialog, tags and
  mentions) — pass 4.
- **Reading log** (`DesktopReadingLogScreen.kt`/`DesktopReadingLog.kt` — summary
  card, rhythm/book progress, day-by-day entries, manual add-reading dialog and
  notices, day/source labels; reuses the `reading_log_*` keys), **speech engine
  status/errors** (`DesktopSpeech.kt` — no-engine/Windows summaries, engine
  descriptions, launch/exit errors, passage fallback), **export validation and
  filenames** (`DesktopExports.kt` — notebook/handout/backup names and path
  errors) and **backup summary/validation** (`DesktopBackup.kt` — localized
  summary plurals, parse errors, backup filename) — pass 5.
- **Memory practice** (`DesktopMemory.kt`/`DesktopMemoryScreen.kt` — grade
  labels/details, due labels, recall messages, reference validation errors,
  reveal-stage labels, practice/review/add/saved-verse UI and a11y, starter
  actions, translation picker/fallback captions; reuses the `memory_*` keys
  from #89) and **share-card filenames/export/render errors**
  (`DesktopShareCards.kt` — file names, PNG validation kind/example, render
  error, PNG writer check) — pass 6.
- **Reading plans** (`DesktopPlans.kt`/`DesktopPlansScreen.kt` and Home's
  `TodayReadingCard` — list/detail/builder UI, progress, active/complete states,
  restart/delete dialogs, validation errors, custom-plan subtitle plural and
  localized built-in plan names/subtitles via `DesktopDataText`) — pass 7.
- **Sermons** (`DesktopSermons.kt`/`DesktopSermonsScreen.kt` — list/empty state,
  template picker, editor fields/prompts/a11y, outline editor, status chips,
  Markdown export headings/filename/errors, autosave/export notices) — pass 7.
  Shared `SermonTemplate` titles/summaries/prompts and outline point scaffolds
  are still English data pending a shared-data slice.
- **Library/pack store errors** (`DesktopLibrary.kt`/`DesktopPackStore.kt` —
  library download/checksum/size errors, pack import/validation/download/
  checksum errors) — pass 7.
- **Reader** (`DesktopApp.kt` and the daily-verse widget — toolbar book/
  chapter/translation menus, appearance menu/stepper labels and a11y, Go to/Export
  handout dialogs and notices, history nav, not-installed/chapter-unavailable
  states, chapter heading testaments and hint, study panel notes/mentions/
  cross-references/commentary/interlinear sections and a11y, startup messages)
  — pass 7.
- First-wave drafts in es/pt-BR/fr/de now cover every `en.json` key (1576).
- **Still hardcoded English (next slices):** shared Markdown export
  headings/body layout (`NoteExport`/`Handout` data models — needs a
  shared-data slice), shared `SermonTemplate` titles/summaries/prompts, desktop
  Study desk prose (`DesktopStudyScreen.kt`) and About licence/attribution
  prose (`DesktopAbout.kt`), plus format strings, reference examples and
  translation codes in `DesktopApp.kt`/`DesktopReading.kt`/`DesktopDailyVerse.kt`
  and data/setting keys in `DesktopKeybindings.kt` (not prose).
- On macOS/iOS only the generated `L10nGenerated.swift` table and `L10n.swift`
  runtime exist; SwiftUI views are not migrated yet, there is no in-app
  language picker or `CFBundleLocalizations` entry, and `ios/project.yml` needs
  `xcodegen generate` on macOS to pick up the two new shared files. Android has
  translated resources for the first-wave locales; the per-app language picker
  (Android 13+) and any remaining hardcoded Android strings still need a slice.
