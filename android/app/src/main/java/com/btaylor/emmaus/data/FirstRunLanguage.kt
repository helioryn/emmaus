package com.btaylor.emmaus.data

import java.util.Locale

/**
 * First-run language matching: pick the catalogue translation whose language
 * matches the device language, so a Spanish phone is offered Reina Valera
 * instead of silently defaulting to English BSB. Pure and unit-tested.
 *
 * Rules: exact language match (region ignored, except Chinese script picks
 * Simplified vs Traditional); original-language texts (Hebrew/Greek/Latin)
 * are only suggested when the device language actually is that language;
 * English devices get no suggestion (BSB default already fits).
 */
object FirstRunLanguage {
    private val originalLanguages = setOf("he", "grc", "la")

    fun suggest(deviceLocale: Locale, translations: List<Translation>): Translation? {
        val language = deviceLocale.language.lowercase(Locale.ROOT)
        if (language.isBlank() || language == "en") return null
        val candidates = translations.filter {
            it.langCode.lowercase(Locale.ROOT) == language
        }
        if (candidates.isEmpty()) return null
        if (language in originalLanguages) return candidates.first()
        if (language == "zh") {
            val traditional = deviceLocale.country.uppercase(Locale.ROOT) in
                setOf("TW", "HK", "MO") ||
                deviceLocale.script.equals("Hant", ignoreCase = true)
            return candidates.firstOrNull {
                it.code == if (traditional) "CUVT" else "CUVS"
            } ?: candidates.first()
        }
        // Prefer a complete, modern-feeling text over archaic ones when the
        // catalogue order does not already say so: catalogue order wins.
        return candidates.firstOrNull { it.langCode.lowercase(Locale.ROOT) !in originalLanguages }
            ?: candidates.first()
    }
}
