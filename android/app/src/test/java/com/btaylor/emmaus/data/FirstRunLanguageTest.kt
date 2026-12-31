package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class FirstRunLanguageTest {
    private fun tr(code: String, lang: String) =
        Translation(code, code, code, lang, "ltr", false, false, false)

    private val catalogue = listOf(
        tr("BSB", "en"), tr("HEB", "he"), tr("GRK", "grc"),
        tr("RVR", "es"), tr("LSG", "fr"), tr("LUT", "de"),
        tr("CUVS", "zh"), tr("CUVT", "zh"), tr("TUR", "tr")
    )

    @Test
    fun spanishDeviceGetsSpanishBible() {
        assertEquals("RVR", FirstRunLanguage.suggest(Locale("es", "MX"), catalogue)?.code)
    }

    @Test
    fun englishDeviceGetsNoSuggestion() {
        assertNull(FirstRunLanguage.suggest(Locale.US, catalogue))
    }

    @Test
    fun unmatchedLanguageGetsNoSuggestion() {
        assertNull(FirstRunLanguage.suggest(Locale("pl"), catalogue))
    }

    @Test
    fun chineseScriptPicksRightUnionVersion() {
        assertEquals("CUVT", FirstRunLanguage.suggest(Locale("zh", "TW"), catalogue)?.code)
        assertEquals("CUVS", FirstRunLanguage.suggest(Locale("zh", "CN"), catalogue)?.code)
    }
}
