# Localization workflow

Emmaus keeps every UI string in one shared table per locale under
`localization/`. Each platform's resources/bindings are **generated** from those
JSON files by `tools/localization/export_strings.py`; do not edit generated
files by hand.

| Locale | Source file | Status |
|---|---|---|
| English | `localization/en.json` | Source of truth (`schema: 1`) |
| Spanish | `localization/es.json` | Draft sample for the desktop proof surface (partial; falls back per key) |
| Portuguese (Brazil) | `localization/pt-BR.json` | Draft sample (partial) |
| French | `localization/fr.json` | Draft sample (partial) |
| German | `localization/de.json` | Draft sample (partial) |

First-wave languages are Spanish, Portuguese (Brazil), French and German.
Translations are AI-drafted from `en.json` against a biblical-term glossary and
tone guide, then reviewed by a native speaker before shipping. Slice 1 ships
only draft samples for the migrated desktop proof surface; remaining keys fall
back to English at runtime.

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
- Locale files may be partial. Missing keys fall back to English **per key** at
  runtime; unknown keys, kind/args mismatches and invalid plural quantities are
  rejected against `en.json`.
- Every key in `en.json` must be referenced by Android (`R.string.*` /
  `R.plurals.*`) or desktop (`DesktopStringKeys.<key>`) so dead strings fail
  `--check`.

## Exporter commands

```bash
# Regenerate every platform output (Android English XML, desktop Kotlin table,
# desktop i18n JSON resources, Swift table):
python3 tools/localization/export_strings.py

# Verify every committed output matches localization/*.json and keys resolve.
# Plain --check validates partial locale tables against en.json (schema, args,
# placeholders) but allows missing keys; there is no full-coverage gate for
# shipping locales yet. Strict per-locale coverage is checked with
# --check --locale <x> (without --allow-missing), once Android resources exist:
python3 tools/localization/export_strings.py --check

# Per platform:
python3 tools/localization/export_strings.py --platform desktop
python3 tools/localization/export_strings.py --platform swift
python3 tools/localization/export_strings.py --platform android

# Android resources for a translated locale (later slice; full locale).
# --locale <x> is Android-only: use --platform android with any non-English
# --locale (desktop/Swift locale outputs come from the default export; other
# platform combinations are rejected).
python3 tools/localization/export_strings.py --platform android --locale es
python3 tools/localization/export_strings.py --platform android --check --locale es
# Partial locale check (falls back to English at runtime). If values-es/strings.xml
# has not been exported yet, drift checking is skipped for the partial locale:
python3 tools/localization/export_strings.py --platform android --check --locale es --allow-missing

# Android QA pseudo-locale (writes values-en-rXA/strings.xml; delete before commit):
python3 tools/localization/export_strings.py --pseudo en-XA

# Exporter unit tests:
python3 -m unittest tools/localization/test_export_strings.py -v
```

Generated outputs:

| Platform | Output | Consumed by |
|---|---|---|
| Android | `android/app/src/main/res/values/strings.xml` (+ `values-<qual>/strings.xml` per locale when exported) | Android `stringResource`/`pluralStringResource` |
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
4. Add the translation to `localization/<locale>.json` for each locale; partial
   files are fine.
5. Run `python3 tools/localization/export_strings.py --check` and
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

## What is migrated (Slice 1 proof surface)

- Desktop sidebar destinations + brand tagline, menu bar titles/actions, window
  titles, accessibility labels in `DesktopA11y`, Settings screen (including the
  new Language card), About screen + `DesktopAbout` support/version copy, and
  locale-aware MB/percent/date formatting.
- Sample draft translations in es/pt-BR/fr/de cover that proof surface
  (~100 keys each); the long shortcut prose note and a few error strings are
  left untranslated on purpose to exercise per-key English fallback.
- **Still hardcoded English (next slices):** desktop screens Home, Reader,
  Search, Notebook (incl. highlights/bookmarks), Dictionary, Topics,
  Translations & packs, Reading plans, Sermons, Memory, Journey, Follow,
  Onboarding, First run, reading log screen, verse actions/share dialogs,
  update card/UI, speech UI/status, backup/export errors from
  `DesktopBackup`/`DesktopExports`, and the remaining helper widgets. On
  macOS/iOS only the generated `L10nGenerated.swift` table and `L10n.swift`
  runtime exist; SwiftUI views are not migrated yet (and `ios/project.yml`
  needs `xcodegen generate` on macOS to pick up the two new shared files).
