package com.btaylor.emmaus.desktop

import androidx.compose.ui.unit.LayoutDirection
import com.btaylor.emmaus.audio.ReadingSpeed
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.MilestoneCategory
import com.btaylor.emmaus.data.Milestones
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopLocalizationTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        DesktopStrings.reset()
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun tempStore(): DesktopUserStore {
        val dir = Files.createTempDirectory("emmaus-desktop-i18n-test").toFile().also { tempDirs += it }
        return DesktopUserStore(File(dir, "user.json"))
    }

    @Test
    fun localeResolutionFollowsSettingOsAndQaOverride() {
        // System/default follows the OS language, mapping regional tags to first-wave locales.
        assertEquals("es", DesktopLocales.resolve(null, "es-MX"))
        assertEquals("pt-BR", DesktopLocales.resolve("system", "pt-PT"))
        assertEquals("fr", DesktopLocales.resolve("system", "fr-CA"))
        assertEquals("de", DesktopLocales.resolve("system", "de-AT"))
        assertEquals("en", DesktopLocales.resolve("system", "ja-JP"))
        assertEquals("en", DesktopLocales.resolve("system", ""))
        // Explicit setting wins over the OS and is canonicalised.
        assertEquals("fr", DesktopLocales.resolve("fr", "de-DE"))
        assertEquals("pt-BR", DesktopLocales.resolve("pt_br", "en-US"))
        assertEquals("pt-BR", DesktopLocales.resolve("pt", "en-US"))
        assertEquals("es", DesktopLocales.resolve("es-419", "en-US"))
        // Unknown values fall back to the OS rather than breaking.
        assertEquals("de", DesktopLocales.resolve("klingon", "de-DE"))
        // EMMAUS_LOCALE QA override wins when valid, including the pseudo-locale.
        assertEquals("en-XA", DesktopLocales.resolve("es", "es-ES", "en-XA"))
        assertEquals("en-XA", DesktopLocales.resolve("system", "es-ES", "en_xa"))
        // An invalid EMMAUS_LOCALE value is ignored and the stored setting applies.
        assertEquals("es", DesktopLocales.resolve("es", "es-ES", "not-a-locale"))
        assertEquals("es", DesktopLocales.resolve("es", "es-ES", "system"))
        assertNull(DesktopLocales.canonical("tlh"))
    }

    @Test
    fun firstWaveOptionsUseNativeNamesAndSystemIsLocalized() {
        assertEquals(
            listOf("system", "en", "es", "pt-BR", "fr", "de"),
            DesktopLocales.options.map { it.id }
        )
        assertEquals(
            listOf("English", "Español", "Português (Brasil)", "Français", "Deutsch"),
            DesktopLocales.translated.map { DesktopLocales.nativeName(it) }
        )
        assertEquals("System default", DesktopLocales.optionLabel("system", DesktopStringsState.english))
        assertEquals("Idioma del sistema", DesktopLocales.optionLabel("system", DesktopStringsState.load("es")))
        // Language names stay in their own language even when the UI is in another locale.
        assertEquals("Français", DesktopLocales.optionLabel("fr", DesktopStringsState.load("de")))
        assertEquals("Pseudo-locale (en-XA)", DesktopLocales.nativeName("en-XA"))
    }

    @Test
    fun localeSettingPersistsAndRepairsUnknownValues() {
        val store = tempStore()
        assertEquals("system", DesktopSettings.loadLocale(store))
        DesktopSettings.saveLocale(store, "pt_br")
        assertEquals("pt-BR", DesktopSettings.loadLocale(store))
        assertEquals("pt-BR", DesktopUserStore(store.storageFile).setting(DesktopSettings.KEY_LOCALE))

        DesktopSettings.saveLocale(store, "es")
        assertEquals("es", DesktopSettings.loadLocale(DesktopUserStore(store.storageFile)))
        // Saving the same value does not churn the file timestamping semantics.
        DesktopSettings.saveLocale(store, "es")
        assertEquals("es", store.setting(DesktopSettings.KEY_LOCALE))

        DesktopSettings.saveLocale(store, "xx-bogus")
        assertEquals("system", DesktopSettings.loadLocale(store))
        // Hand-edited hidden QA value is preserved for pseudo-locale testing.
        store.setSetting(DesktopSettings.KEY_LOCALE, "en-XA")
        assertEquals("en-XA", DesktopSettings.loadLocale(store))
    }

    @Test
    fun selectingSpanishSwitchesStringsAndPartialTablesFallBackPerKey() {
        val english = DesktopStringsState.english
        val spanish = DesktopStringsState.load("es")
        assertEquals("es", spanish.locale)
        assertEquals("Ajustes", spanish.text(DesktopStringKeys.settings_title))
        assertEquals("Inicio", spanish.text(DesktopStringKeys.app_tab_home))
        assertEquals("Archivo", spanish.text(DesktopStringKeys.desktop_menu_file))
        assertEquals("Idioma", spanish.text(DesktopStringKeys.desktop_settings_language_title))
        assertEquals("Emmaus — Inicio — 1.2.3", spanish.text(DesktopStringKeys.desktop_window_title, "Inicio", "1.2.3"))

        // The full first-wave draft translates the long shortcuts note too.
        val noteKey = DesktopStringKeys.desktop_settings_shortcuts_note
        assertNotEquals(english.text(noteKey), spanish.text(noteKey))
        assertTrue(spanish.text(noteKey).startsWith("Los atajos"), spanish.text(noteKey))
        assertTrue(spanish.has(noteKey))

        // Partial tables (still valid while a locale is in progress) fall back per key to English.
        val partial = DesktopStringsState.loadFromJson(
            "es",
            """{"schema":1,"locale":"es","strings":{"settings_title":{"text":"Ajustes"}}}"""
        )
        assertEquals("Ajustes", partial.text(DesktopStringKeys.settings_title))
        assertEquals(english.text(DesktopStringKeys.app_tab_home), partial.text(DesktopStringKeys.app_tab_home))
        assertTrue(partial.has(DesktopStringKeys.app_tab_home))

        // Unknown keys return the key itself so missing strings are visible, not blank.
        assertEquals("missing_key_xyz", spanish.text("missing_key_xyz"))
    }

    @Test
    fun firstWaveLocaleTablesAreCompleteAndTranslateEveryKey() {
        val english = DesktopStringsState.english
        val expected = mapOf(
            "es" to "Ajustes",
            "pt-BR" to "Configurações",
            "fr" to "Réglages",
            "de" to "Einstellungen"
        )
        for ((locale, title) in expected) {
            val state = DesktopStringsState.load(locale)
            assertEquals(locale, state.locale)
            assertEquals(title, state.text(DesktopStringKeys.settings_title), locale)
            // Every table carries the full draft set, including long notes and plurals.
            val noteKey = DesktopStringKeys.desktop_settings_shortcuts_note
            assertTrue(state.has(noteKey), "$locale shortcuts note present")
            assertNotEquals(english.text(noteKey), state.text(noteKey), "$locale shortcuts note translated")
            assertNotEquals(
                english.plural(DesktopStringKeys.app_imported_packs, 3),
                state.plural(DesktopStringKeys.app_imported_packs, 3),
                "$locale plural translated"
            )
            // A representative sample of every screen family is translated.
            for (key in listOf(
                DesktopStringKeys.app_tab_home,
                DesktopStringKeys.home_greeting_morning,
                DesktopStringKeys.reader_tap_hint,
                DesktopStringKeys.search_placeholder,
                DesktopStringKeys.notebook_title,
                DesktopStringKeys.dictionary_title,
                DesktopStringKeys.topics_title,
                DesktopStringKeys.library_plans_title,
                DesktopStringKeys.sermons_empty_title,
                DesktopStringKeys.plans_title,
                DesktopStringKeys.milestone_title_first_light,
                DesktopStringKeys.journey_the_garden_path,
                DesktopStringKeys.onboarding_continue,
                DesktopStringKeys.support_title
            )) {
                assertNotEquals(english.text(key), state.text(key), "$locale $key")
            }
            // Placeholders survive translation and are filled from declared args.
            val saved = state.text(DesktopStringKeys.desktop_a11y_sidebar_saved, "X", 1234)
            assertTrue(saved.startsWith("X, "), saved)
            assertTrue(saved.contains("1") && saved.contains("234"), saved)
            assertNotEquals(english.text(DesktopStringKeys.desktop_a11y_sidebar_saved, "X", 1234), saved)
            // Locale-aware integer grouping is applied to declared int placeholders.
            val german = DesktopStringsState.load("de")
            assertEquals("X, 1.234 gespeichert", german.text(DesktopStringKeys.desktop_a11y_sidebar_saved, "X", 1234))
        }
    }

    @Test
    fun placeholdersUseDeclaredOrderAndLocaleAwareIntegerFormatting() {
        val spanish = DesktopStringsState.load("es")
        val english = DesktopStringsState.english
        assertEquals("1.234", spanish.formatNumber(1234))
        assertEquals("1,234", english.formatNumber(1234))
        assertEquals("1,5", spanish.formatDecimal(1.5))
        assertEquals("1.5", english.formatDecimal(1.5))
        // Rounding is HALF_UP like the previous String.format("%.1f"), not DecimalFormat's default HALF_EVEN.
        assertEquals("2.3", english.formatDecimal(2.25))
        assertEquals("1.3", english.formatDecimal(1.25))
        assertEquals("1,5 MB", spanish.megabytes(1_572_864L))
        assertEquals("1.5 MB", english.megabytes(1_572_864L))
        assertEquals("2,3%", spanish.percent(0.023f))
        assertEquals("2.3%", english.percent(0.023f))
        assertEquals("0 MB", english.megabytes(100L, fractionDigits = 0))

        // Multiple placeholders map by declared argument order, not by text position.
        val notice = english.text(
            DesktopStringKeys.desktop_about_translation_notice,
            "KJV",
            "Public domain"
        )
        assertEquals("Current translation notice (KJV): Public domain", notice)

        // Missing args leave placeholders visible instead of crashing.
        assertEquals(
            "Default translation: {name}",
            english.text(DesktopStringKeys.desktop_settings_default_translation_a11y)
        )
        // Extra args are ignored.
        assertEquals(
            "Day 4",
            english.text(DesktopStringKeys.plans_day, 4, "extra")
        )
    }

    @Test
    fun datesFollowSelectedLocale() {
        val instant = Instant.parse("2026-12-21T10:00:00Z")
        val english = DesktopStringsState.english.formatDate(instant, "MMMM yyyy", ZoneOffset.UTC)
        val spanish = DesktopStringsState.load("es").formatDate(instant, "MMMM yyyy", ZoneOffset.UTC)
        val french = DesktopStringsState.load("fr").formatDate(instant, "MMMM yyyy", ZoneOffset.UTC)
        val german = DesktopStringsState.load("de").formatDate(instant, "MMMM yyyy", ZoneOffset.UTC)
        assertEquals("December 2026", english)
        assertEquals("diciembre 2026", spanish)
        assertTrue(french.contains("2026") && french != english)
        assertTrue(german.contains("2026") && german != english)
    }

    @Test
    fun pluralRulesSelectPerLanguageAndFallBackForMissingForms() {
        assertEquals("one", DesktopPluralRules.quantity("en", 1))
        assertEquals("other", DesktopPluralRules.quantity("en", 0))
        assertEquals("other", DesktopPluralRules.quantity("es", 0))
        assertEquals("one", DesktopPluralRules.quantity("es", 1))
        assertEquals("one", DesktopPluralRules.quantity("fr", 0))
        assertEquals("one", DesktopPluralRules.quantity("fr", 1))
        assertEquals("other", DesktopPluralRules.quantity("fr", 2))
        assertEquals("one", DesktopPluralRules.quantity("pt", 0))
        assertEquals("one", DesktopPluralRules.quantity("pt-BR", 1))
        assertEquals("other", DesktopPluralRules.quantity("pt", 2))
        assertEquals("one", DesktopPluralRules.quantity("de", 1))
        assertEquals("other", DesktopPluralRules.quantity("de", 0))

        val english = DesktopStringsState.english
        assertEquals(
            "Imported 1 translation.",
            english.plural(DesktopStringKeys.app_imported_packs, 1)
        )
        assertEquals(
            "Imported 2 translations.",
            english.plural(DesktopStringKeys.app_imported_packs, 2)
        )
        // Full Spanish table uses its own plural forms.
        val spanish = DesktopStringsState.load("es")
        assertEquals(
            "Se importaron 3 traducciones.",
            spanish.plural(DesktopStringKeys.app_imported_packs, 3)
        )
        assertEquals(
            "Se importó 1 traducción.",
            spanish.plural(DesktopStringKeys.app_imported_packs, 1)
        )

        // A locale plural uses that language's rules (French 0 -> singular).
        val frenchJson = """
            {
              "schema": 1,
              "locale": "fr",
              "strings": {
                "app_imported_packs": {
                  "plural": {"one": "Importée {count} traduction.", "other": "Importé {count} traductions."},
                  "args": [{"name": "count", "type": "int"}]
                }
              }
            }
        """.trimIndent()
        val french = DesktopStringsState.loadFromJson("fr", frenchJson)
        assertEquals("Importée 0 traduction.", french.plural(DesktopStringKeys.app_imported_packs, 0))
        assertEquals("Importée 1 traduction.", french.plural(DesktopStringKeys.app_imported_packs, 1))
        assertEquals("Importé 2 traductions.", french.plural(DesktopStringKeys.app_imported_packs, 2))

        // A locale entry with only "other" still resolves instead of dropping the string.
        val partialJson = """
            {"schema":1,"locale":"de","strings":{"app_imported_packs":{"plural":{"other":"Importiert: {count}"},"args":[{"name":"count","type":"int"}]}}}
        """.trimIndent()
        val partial = DesktopStringsState.loadFromJson("de", partialJson)
        assertEquals("Importiert: 1", partial.plural(DesktopStringKeys.app_imported_packs, 1))
        assertEquals("Importiert: 7", partial.plural(DesktopStringKeys.app_imported_packs, 7))
    }

    @Test
    fun malformedLocaleTableIsIgnoredAndFallsBackToEnglish() {
        val state = DesktopStringsState.loadFromJson("es", "{ not json")
        assertEquals("Settings", state.text(DesktopStringKeys.settings_title))
        val wrongSchema = DesktopStringsState.loadFromJson(
            "es",
            """{"schema":2,"locale":"es","strings":{"settings_title":{"text":"Ajustes"}}}"""
        )
        assertEquals("Settings", wrongSchema.text(DesktopStringKeys.settings_title))
        val wrongLocale = DesktopStringsState.loadFromJson(
            "es",
            """{"schema":1,"locale":"fr","strings":{"settings_title":{"text":"Réglages"}}}"""
        )
        assertEquals("Settings", wrongLocale.text(DesktopStringKeys.settings_title))
    }

    @Test
    fun homeJourneyFollowDataLabelsAndSpeechFollowSelectedLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals(
                "Bienvenido de nuevo. Tus lecturas, tu ritmo y tus hilos se quedan en este dispositivo.",
                DesktopStrings.text(DesktopStringKeys.desktop_home_welcome_body)
            )
            assertEquals(
                "Continuar leyendo X 3",
                DesktopStrings.text(DesktopStringKeys.desktop_home_continue_a11y, "X", 3)
            )
            val milestone = Milestones.all.first { it.id == "first_light" }
            assertEquals("Primera luz", milestoneTitle(milestone))
            assertEquals("Abriste la Palabra. Un comienzo que merece una marca.", milestoneDetail(milestone))
            assertEquals("Ritmo", milestoneCategoryLabel(MilestoneCategory.RHYTHM))
            val path = GuidedPaths.all.first { it.id == "emmaus-road" }
            assertEquals("El camino de Emaús", pathTitle(path))
            assertEquals("El camino y el desconocido", pathStopPrompt(path, 0))
            assertEquals("Caminante del camino", pathCompletionTitle(path))
            assertTrue(DesktopJourneyScene.hintText().startsWith("14 días"))
            assertTrue(DesktopJourneyScene.accessibilitySummary(3, 2).contains("3 faroles"))
            val defaultPreset = ReadingSpeed.presets.first { it.multiplier == ReadingSpeed.DEFAULT }
            assertEquals("Predeterminada", readingSpeedPresetName(defaultPreset))
            assertEquals(
                "Guardado solo en este equipo. No se sube nada.",
                DesktopStrings.text(DesktopStringKeys.desktop_share_local_only)
            )
            assertEquals("Actualizaciones", DesktopStrings.text(DesktopStringKeys.desktop_update_title))

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals("Der Weg nach Emmaus", pathTitle(path))
            assertEquals("Erste Notiz", milestoneTitle(Milestones.all.first { it.id == "first_note" }))
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun notebookPacksDictionaryTopicsAndHandoutKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals(
                "Buscar en el cuaderno",
                DesktopStrings.text(DesktopStringKeys.desktop_notebook_search_a11y)
            )
            assertEquals(
                "Mencionado en 2 notas",
                DesktopStrings.plural(DesktopStringKeys.desktop_notebook_mentions, 2)
            )
            assertEquals(
                "Se importó TRV.",
                DesktopStrings.text(DesktopStringKeys.desktop_packs_imported, "TRV")
            )
            assertEquals(
                "No se pudo cargar el catálogo",
                DesktopStrings.text(DesktopStringKeys.desktop_packs_could_not_load_catalogue)
            )
            assertEquals(
                "Buscar en el diccionario",
                DesktopStrings.text(DesktopStringKeys.desktop_dictionary_search_a11y)
            )
            assertEquals(
                "Buscar en temas",
                DesktopStrings.text(DesktopStringKeys.desktop_topics_search_a11y)
            )
            assertEquals(
                "Página 2 de 5",
                DesktopStrings.text(DesktopStringKeys.desktop_handout_pdf_page, 2, 5)
            )
            assertEquals(
                "Escritura: eBible.org",
                DesktopStrings.text(DesktopStringKeys.desktop_handout_pdf_scripture_credit, "eBible.org")
            )
            assertEquals(
                "Cirílico",
                DesktopStrings.text(DesktopStringKeys.desktop_script_cyrillic)
            )

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals(
                "Wörterbuch durchsuchen",
                DesktopStrings.text(DesktopStringKeys.desktop_dictionary_search_a11y)
            )
            assertEquals(
                "Seite 1 von 3",
                DesktopStrings.text(DesktopStringKeys.desktop_handout_pdf_page, 1, 3)
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun searchAndVerseActionKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals(
                "Palabra, frase, número de Strong o referencia…",
                DesktopStrings.text(DesktopStringKeys.desktop_search_placeholder)
            )
            assertEquals(
                "Ámbito: Antiguo Testamento · todas las traducciones instaladas",
                DesktopStrings.text(
                    DesktopStringKeys.desktop_search_scope_line,
                    searchScopeLabel(SearchScope(SearchScopeKind.OLD), null),
                    DesktopStrings.text(DesktopStringKeys.desktop_search_all_installed_lower)
                )
            )
            assertEquals(
                "Editar la nota en John 3:16",
                DesktopStrings.text(DesktopStringKeys.desktop_verse_note_edit_a11y, "John 3:16")
            )
            assertEquals("salvia", highlightColourName(2))
            assertEquals(
                "Nota en John 3:16",
                DesktopStrings.text(DesktopStringKeys.desktop_note_dialog_title, "John 3:16")
            )
            assertEquals(
                "No se pudo buscar en la biblioteca (Boom).",
                DesktopStrings.text(DesktopStringKeys.desktop_search_library_failed, "Boom")
            )

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals(
                "Wort, Phrase, Strong-Nummer oder Stelle…",
                DesktopStrings.text(DesktopStringKeys.desktop_search_placeholder)
            )
            assertEquals(
                "Notiz zu John 3:16",
                DesktopStrings.text(DesktopStringKeys.desktop_note_dialog_title, "John 3:16")
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun readingLogSpeechExportsAndBackupKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            val today = LocalDate.of(2026, 12, 24)
            assertEquals(
                "Hoy",
                DesktopReadingLog.dayLabel(today, today)
            )
            assertEquals(
                "leído aquí",
                DesktopReadingLog.sourceLabel(ReadingLogEntry.SOURCE_READER)
            )
            assertEquals(
                "No se encontró ningún motor de voz",
                DesktopSpeech.NO_ENGINE_SUMMARY
            )
            assertEquals(
                "3 notas, 2 resaltados, 1 marcador, 5 días de plan, 0 sermones, 1 hilo, " +
                    "10 capítulos leídos, 2 versículos para memorizar, 3 entradas de lectura, 4 ajustes, " +
                    "0 notas de sermón",
                BackupSummary(3, 2, 1, 5, 0, 1, 4, 10, 2, 3).line()
            )
            assertEquals("Notas de Emmaus.md", DesktopExports.notesFileName())
            assertEquals(
                "Elige dónde guardar: archivo PDF.",
                DesktopExports.exportError(null, "archivo PDF", "pdf", "Folleto.pdf")
            )
            assertEquals(
                "Emmaus-backup-2026-12-24.json",
                DesktopBackup.fileName(today)
            )
            assertEquals(
                "Ese archivo no es JSON válido.",
                (DesktopBackup.parse("{ nope") as BackupParse.Invalid).message
            )

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals(
                "Wähle, wohin gespeichert wird: PDF-Datei.",
                DesktopExports.exportError(null, "PDF-Datei", "pdf", "Handout.pdf")
            )
            assertEquals("Heute", DesktopReadingLog.dayLabel(today, today))
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun memoryAndShareCardKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals("Otra vez", MemoryGrade.AGAIN.label)
            assertEquals("Muéstralo otra vez hoy", MemoryGrade.AGAIN.detail)
            assertEquals("Primeras letras", RevealStage.FIRST_LETTERS.label)
            assertEquals(
                "El texto de este versículo aún no está disponible.",
                MemoryRecall.check("", "").message
            )
            assertEquals(
                "Ese libro no está en tu biblioteca.",
                DesktopMemory.validateReference(null, 1, 1, null, "KJV", true) { true }
            )
            assertEquals(
                "Elige dónde guardar: PNG de tarjeta de versículo.",
                DesktopShareCards.verseCardExportError(null)
            )
            assertEquals(
                "No se pudo renderizar tarjeta de versículo: boom",
                DesktopStrings.text(
                    DesktopStringKeys.desktop_share_render_failed,
                    DesktopStrings.text(DesktopStringKeys.desktop_share_verse_kind),
                    "boom"
                )
            )

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals("Nochmal", MemoryGrade.AGAIN.label)
            assertEquals("Gut", MemoryGrade.GOOD.label)
            assertEquals(
                "Dieser Verstext ist noch nicht verfügbar.",
                MemoryRecall.check("", "").message
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun plansKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals(
                "La Biblia en un año",
                DesktopPlans.builtInPlans(emptyList()).first { it.id == "bible-year" }.name
            )
            val blank = DesktopPlans.validateCustomPlan("", emptyList(), emptyList())
            assertEquals("Ponle un nombre a tu plan.", blank.nameError)
            assertEquals("Añade al menos un día.", blank.generalError)
            val badToken = DesktopPlans.validateCustomPlan("Plan", listOf("nope"), emptyList())
            assertEquals(
                "No se pudo leer \"nope\". Prueba con \"John 3:16\" o \"Psalms 23-25\".",
                badToken.dayErrors[1]
            )
            assertEquals(
                "Tus propias lecturas, 3 días",
                DesktopStrings.plural(DesktopStringKeys.desktop_plans_custom_subtitle, 3)
            )

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals(
                "Gib deinem Plan einen Namen.",
                DesktopPlans.validateCustomPlan("", emptyList(), emptyList()).nameError
            )
            assertEquals(
                "Tag 2 von 30",
                DesktopStrings.text(DesktopStringKeys.desktop_plans_day_of, 2, 30)
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun sermonKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals("Borrador", DesktopSermons.statusLabel("draft"))
            assertEquals("Predicado", DesktopSermons.statusLabel("preached"))
            assertEquals(
                "Elige dónde guardar el archivo Markdown.",
                DesktopSermons.exportError(null)
            )
            val markdown = DesktopSermons.markdown(
                Sermon(title = "", reference = "Juan 3:16", bigIdea = "Dios nos ama."),
                "RVR"
            )
            assertTrue(markdown.contains("## Idea principal"))
            assertTrue(markdown.contains("**Texto:** Juan 3:16 · RVR"))

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals("Entwurf", DesktopSermons.statusLabel("draft"))
            assertEquals(
                "Wähle, wo die Markdown-Datei gespeichert werden soll.",
                DesktopSermons.exportError(null)
            )
            assertEquals(
                "3 Punkte der Gliederung",
                DesktopStrings.plural(DesktopStringKeys.desktop_sermons_outline_points, 3)
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun libraryAndPackErrorsFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            val dir = Files.createTempDirectory("emmaus-desktop-i18n-pack").toFile()
                .also { tempDirs += it }
            val missing = File(dir, "missing.db")
            DesktopPackStore(File(dir, "packs")).use { store ->
                val readError = runCatching { store.install(missing, "missing.db") }.exceptionOrNull()
                assertEquals("No se pudo leer missing.db.", readError?.message)
                val textFile = File(dir, "notes.txt").apply { writeText("hello") }
                val notDb = runCatching { store.install(textFile) }.exceptionOrNull()
                assertEquals("Ese archivo no es una base de datos.", notDb?.message)
            }
            val failed = DesktopLibrary.download(
                File(dir, "library.db"),
                expectedSha256 = "not-a-sha"
            )
            assertEquals(
                "Falta el pin de suma de comprobación de la biblioteca de la Biblia; se niega a descargar.",
                failed.exceptionOrNull()?.message
            )

            DesktopStrings.install(DesktopStringsState.load("de", requested = "de"))
            assertEquals(
                "Download fehlgeschlagen (HTTP 404).",
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_http, 404)
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun readerKeysFollowLocale() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals(
                "Capítulo 1. Cambiar de capítulo",
                DesktopStrings.text(DesktopStringKeys.desktop_reader_change_chapter, 1)
            )
            assertEquals(
                "Capítulo 3",
                DesktopStrings.text(DesktopStringKeys.desktop_reader_chapter, 3)
            )
            assertEquals(
                "Este capítulo no está disponible en RVR.",
                DesktopStrings.text(DesktopStringKeys.desktop_reader_chapter_unavailable, "RVR")
            )
            assertEquals(
                "Abrir nota sobre Génesis 1:1",
                DesktopStrings.text(DesktopStringKeys.desktop_reader_open_note_a11y, "Génesis 1:1")
            )
            assertEquals(
                "ANTIGUO TESTAMENTO",
                DesktopStrings.text(DesktopStringKeys.testament_old).uppercase()
            )
            assertEquals(
                "No se pudo abrir https://example.org. Copia la dirección en tu navegador.",
                DesktopStrings.text(DesktopStringKeys.desktop_menu_url_failed, "https://example.org")
            )
            assertEquals(
                "No se pudo abrir la biblioteca: boom",
                DesktopStrings.text(DesktopStringKeys.desktop_reader_err_open_library, "boom")
            )

            DesktopStrings.install(DesktopStringsState.load("fr", requested = "fr"))
            assertEquals(
                "Traduction : RVR. Changer de traduction",
                DesktopStrings.text(DesktopStringKeys.desktop_reader_change_translation, "RVR")
            )
        } finally {
            DesktopStrings.reset()
        }
    }

    @Test
    fun pseudoLocaleAccentsTextKeepsPlaceholdersAndSupportsPlurals() {
        assertEquals("[Ĥî {name}]", pseudoText("Hi {name}"))
        assertEquals("[Šéţţîñĝš]", pseudoText("Settings"))
        // Text without placeholders still wraps.
        assertEquals("[Éḿḿåûš]", pseudoText("Emmaus"))

        val pseudo = DesktopStringsState.load(DesktopLocales.PSEUDO)
        assertTrue(pseudo.pseudo)
        assertEquals("en-XA", pseudo.locale)
        assertEquals(LayoutDirection.Ltr, pseudo.layoutDirection)
        assertEquals("[Šéţţîñĝš]", pseudo.text(DesktopStringKeys.settings_title))
        val plural = pseudo.plural(DesktopStringKeys.app_imported_packs, 2)
        assertTrue(plural.startsWith("[") && plural.endsWith("]"), plural)
        assertEquals(pseudoText("Imported {count} translations.").replace("{count}", "2"), plural)
        // Pseudo-locale ignores translated tables so every layout sees expanded English.
        assertFalse(pseudo.text(DesktopStringKeys.settings_title) == "Ajustes")
    }

    @Test
    fun liveStateSwitchUpdatesChromeAndRtlReadinessIsPresent() {
        try {
            DesktopStrings.install(DesktopStringsState.load("es", requested = "es"))
            assertEquals("es", DesktopStrings.locale)
            assertEquals("Ajustes", DesktopStrings.text(DesktopStringKeys.settings_title))
            assertEquals(
                "Ajustes",
                DesktopSidebar.itemLabel(DesktopScreen.SETTINGS)
            )
            assertEquals("Ajustes…", DesktopMenuModel.labelFor(DesktopMenuAction.NAV_SETTINGS, speaking = false))
            assertEquals(
                "Emmaus — Inicio — 1.1.3",
                DesktopWindowTitle.title(DesktopScreen.HOME.title, "1.1.3")
            )
            assertEquals("Archivo", DesktopMenuModel.menus.first().title)
            assertEquals(LayoutDirection.Ltr, DesktopStrings.layoutDirection)

            DesktopStrings.install(DesktopStringsState.load("fr", requested = "fr"))
            assertEquals("Réglages", DesktopStrings.text(DesktopStringKeys.settings_title))
            assertEquals("Fichier", DesktopMenuModel.menus.first().title)

            // RTL readiness: no RTL locale ships yet, but the layout direction helper
            // flips as soon as an RTL language/locale tag is resolved.
            val arabic = DesktopStringsState(requested = "ar", locale = "ar", pseudo = false, table = emptyMap())
            assertEquals(LayoutDirection.Rtl, arabic.layoutDirection)
            assertEquals("Settings", arabic.text(DesktopStringKeys.settings_title))
        } finally {
            DesktopStrings.reset()
        }
    }
}
