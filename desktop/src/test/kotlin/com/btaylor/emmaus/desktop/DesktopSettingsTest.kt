package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSettingsTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-settings-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(43, "John", "John", "NT", "Gospel", 21),
        Book(45, "Romans", "Romans", "NT", "Epistle", 16)
    )

    @Test
    fun themeAndReaderSettingsPersistAcrossLaunches() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.setSetting(DesktopThemes.KEY, "night")
        ReadingAppearance(fontSize = 23, lineSpacing = 12, serif = false).save(store)
        assertEquals(1.1f, DesktopSettings.adjustPanelScale(store, 1f, 0.1f), 0.0001f)
        DesktopSettings.savePosition(store, "KJV", 45, 8, 28)
        DesktopSettings.saveSearchScope(store, SearchScope(SearchScopeKind.NEW))
        store.setSetting(DesktopSettings.KEY_JOURNEY_VIEW, "garden")

        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertNull(reopened.saveError)
        assertEquals("night", reopened.setting(DesktopThemes.KEY))
        assertEquals("night", DesktopThemes.parse(reopened.setting(DesktopThemes.KEY)))
        assertTrue(DesktopThemes.colors(reopened.setting(DesktopThemes.KEY)).isDark)
        assertEquals(ReadingAppearance(fontSize = 23, lineSpacing = 12, serif = false), ReadingAppearance.load(reopened))
        assertEquals(1.1f, DesktopSettings.loadPanelScale(reopened), 0.0001f)
        assertEquals(
            DesktopPosition("KJV", 45, 8, 28),
            DesktopSettings.loadPosition(reopened, books, listOf("BSB", "KJV"))
        )
        assertEquals(SearchScopeKind.NEW, DesktopSettings.loadSearchScope(reopened).kind)
        assertEquals("garden", reopened.setting(DesktopSettings.KEY_JOURNEY_VIEW))

        val settings = JSONObject(file.readText()).getJSONObject("settings")
        assertEquals("KJV", settings.getString("translation"))
        assertEquals("45", settings.getString("book"))
        assertEquals("8", settings.getString("chapter"))
        assertEquals("28", settings.getString("selectedVerse"))
        assertEquals("1.1", settings.getString("panelScale"))
        assertEquals("night", settings.getString("theme"))
        assertEquals("new", settings.getString("searchScope"))
        val leftovers = file.parentFile.listFiles().orEmpty()
            .filter { it.name.startsWith("user.json.tmp") }
        assertTrue(leftovers.isEmpty(), "temporary save files should be removed: $leftovers")
    }

    @Test
    fun loadsAndroidAlignedUserJsonSettings() {
        val file = tempFile()
        file.writeText(
            """
            {
              "settings": {
                "theme": "sepia",
                "translation": "KJV",
                "book": "19",
                "chapter": "23",
                "selectedVerse": "1",
                "panelScale": "1.35",
                "fontSize": "22",
                "lineSpacing": "10",
                "serif": "false",
                "journeyView": "garden"
              }
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        assertNull(store.readError)
        assertEquals("sepia", DesktopThemes.parse(store.setting(DesktopThemes.KEY)))
        assertEquals(
            DesktopPosition("KJV", 19, 23, 1),
            DesktopSettings.loadPosition(store, books, listOf("BSB", "KJV"))
        )
        assertEquals(1.35f, DesktopSettings.loadPanelScale(store), 0.0001f)
        assertEquals(ReadingAppearance(fontSize = 22, lineSpacing = 10, serif = false), ReadingAppearance.load(store))
        assertEquals("garden", store.setting(DesktopSettings.KEY_JOURNEY_VIEW))
    }

    @Test
    fun invalidSavedValuesFallBackAndClamp() {
        val file = tempFile()
        file.writeText(
            """
            {
              "settings": {
                "translation": "TUR",
                "book": "999",
                "chapter": "999",
                "selectedVerse": "-4",
                "panelScale": "9.0"
              }
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        val position = DesktopSettings.loadPosition(store, books, listOf("BSB", "KJV"))
        assertEquals("BSB", position.translationCode)
        assertEquals(43, position.book)
        assertEquals(21, position.chapter)
        assertNull(position.verse)
        assertEquals(DesktopSettings.MAX_PANEL_SCALE, DesktopSettings.loadPanelScale(store), 0.0001f)

        val lowFile = tempFile()
        lowFile.writeText("""{"settings":{"panelScale":"0.1"}}""")
        assertEquals(DesktopSettings.MIN_PANEL_SCALE, DesktopSettings.loadPanelScale(DesktopUserStore(lowFile)), 0.0001f)

        val emptyBooks = DesktopSettings.loadPosition(store, emptyList(), listOf("WEB"))
        assertEquals("WEB", emptyBooks.translationCode)
        assertEquals(43, emptyBooks.book)
    }

    @Test
    fun resolveTranslationPrefersSavedThenDefaultThenInstalled() {
        assertEquals("KJV", DesktopSettings.resolveTranslation("KJV", listOf("BSB", "KJV")))
        assertEquals("BSB", DesktopSettings.resolveTranslation("TUR", listOf("BSB", "KJV")))
        assertEquals("BSB", DesktopSettings.resolveTranslation("", listOf("BSB", "KJV")))
        assertEquals("WEB", DesktopSettings.resolveTranslation("TUR", listOf("WEB")))
        assertEquals("BSB", DesktopSettings.resolveTranslation(null, emptyList()))
    }

    @Test
    fun panelScaleAdjustClampsAndOnlySavesChanges() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertEquals(1.5f, DesktopSettings.adjustPanelScale(store, 1.45f, 0.1f), 0.0001f)
        assertEquals("1.5", store.setting(DesktopSettings.KEY_PANEL_SCALE))
        assertEquals(0.85f, DesktopSettings.adjustPanelScale(store, 0.8f, -0.1f), 0.0001f)
        assertEquals("0.85", store.setting(DesktopSettings.KEY_PANEL_SCALE))

        val untouched = tempFile()
        val fresh = DesktopUserStore(untouched)
        assertEquals(1f, DesktopSettings.adjustPanelScale(fresh, 1f, 0f), 0.0001f)
        assertEquals("", fresh.setting(DesktopSettings.KEY_PANEL_SCALE))
    }

    @Test
    fun searchScopeRoundTripsEveryKind() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        val scopes = listOf(
            SearchScope.All,
            SearchScope(SearchScopeKind.OLD),
            SearchScope(SearchScopeKind.NEW),
            SearchScope(SearchScopeKind.BOOK, 43)
        )
        for (scope in scopes) {
            DesktopSettings.saveSearchScope(store, scope)
            assertEquals(scope, DesktopSettings.loadSearchScope(DesktopUserStore(store.storageFile)))
            assertEquals(scope, DesktopSettings.loadSearchScope(store))
        }
        // A book scope with a missing or invalid book falls back to All.
        store.setSetting(DesktopSettings.KEY_SEARCH_SCOPE, "book")
        store.setSetting(DesktopSettings.KEY_SEARCH_BOOK, "")
        assertEquals(SearchScope.All, DesktopSettings.loadSearchScope(store))
        for (bad in listOf("abc", "0", "67", "999", "-1")) {
            store.setSetting(DesktopSettings.KEY_SEARCH_BOOK, bad)
            assertEquals(SearchScope.All, DesktopSettings.loadSearchScope(store), "searchBook=$bad")
        }
        val missingBookFile = tempFile()
        missingBookFile.writeText("""{"settings":{"searchScope":"book"}}""")
        assertEquals(SearchScope.All, DesktopSettings.loadSearchScope(DesktopUserStore(missingBookFile)))
        val validBook = tempFile()
        validBook.writeText("""{"settings":{"searchScope":"book","searchBook":"43"}}""")
        assertEquals(
            SearchScope(SearchScopeKind.BOOK, 43),
            DesktopSettings.loadSearchScope(DesktopUserStore(validBook))
        )
    }

    @Test
    fun themeIdsMatchAndroidAndFallBackSafely() {
        assertEquals("parchment", DesktopThemes.parse(null))
        assertEquals("parchment", DesktopThemes.parse(""))
        assertEquals("parchment", DesktopThemes.parse("unknown"))
        assertEquals("light", DesktopThemes.parse("light"))
        assertEquals("light", DesktopThemes.parse(" Daylight "))
        assertEquals("sepia", DesktopThemes.parse("SEPIA"))
        assertEquals("night", DesktopThemes.parse("night"))
        assertEquals("night", DesktopThemes.parse("dark"))
        assertEquals("glass", DesktopThemes.parse("glass"))
        assertEquals("dawn", DesktopThemes.parse("dawn"))
        assertEquals("Parchment", DesktopThemes.label("unknown"))
        assertEquals("Night", DesktopThemes.label("night"))
        assertFalse(DesktopThemes.colors("parchment").isDark)
        assertFalse(DesktopThemes.colors("light").isDark)
        assertFalse(DesktopThemes.colors("sepia").isDark)
        assertTrue(DesktopThemes.colors("night").isDark)
        assertTrue(DesktopThemes.colors("glass").isDark)
        assertFalse(DesktopThemes.colors("dawn").isDark)
        assertEquals(6, DesktopThemes.all.size)
    }

    @Test
    fun corruptSettingsFileKeepsCopyThenSavesFreshSettings() {
        val file = tempFile()
        file.writeText("{ definitely not json")
        val store = DesktopUserStore(file)
        assertNotNull(store.readError)
        val copies = file.parentFile.listFiles().orEmpty()
            .filter { it.name.startsWith("user.json.unreadable-") }
        assertEquals(1, copies.size)
        assertEquals("{ definitely not json", copies.single().readText())

        store.setSetting(DesktopThemes.KEY, "night")
        DesktopSettings.savePosition(store, "KJV", 43, 3, 16)
        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertEquals("night", reopened.setting(DesktopThemes.KEY))
        assertEquals(
            DesktopPosition("KJV", 43, 3, 16),
            DesktopSettings.loadPosition(reopened, books, listOf("KJV", "BSB"))
        )
    }
}
