package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MorphologyTest {

    // ---- Greek ------------------------------------------------------------

    @Test
    fun greekExpansionBecomesLowercasePhrases() {
        val expansion = "Function=Verb; Tense=Aorist; Voice=Passive; Mood=Participle; " +
            "Case=Genitive; Number=Singular; Gender=Masculine"
        assertEquals(
            "verb, aorist, passive, participle, genitive, singular, masculine",
            Morphology.greek(expansion)
        )
    }

    @Test
    fun greekExpansionDropsParentheticalDetails() {
        val expansion = "Function=Verb; Stem=Qal (hence Action=Simple; Voice=Active); " +
            "Form=Perfect (hence Tense=Past/present; Mood=Indicative); Person=Third"
        assertEquals("verb, qal, perfect, 3rd person", Morphology.greek(expansion))
    }

    @Test
    fun greekExpandsThirdPerson() {
        assertEquals(
            "verb, aorist, active, indicative, 3rd person, singular",
            Morphology.greek("Function=Verb; Tense=Aorist; Voice=Active; Mood=Indicative; Person=3rd; Number=Singular")
        )
    }

    @Test
    fun greekCompoundCodeCombinesParts() {
        val table = mapOf(
            "T-GSM" to "Function=Definite article; Case=Genitive; Number=Singular; Gender=Masculine",
            "N-GSM" to "Function=Noun; Case=Genitive; Number=Singular; Gender=Masculine"
        )
        assertEquals(
            "definite article, genitive, singular, masculine, noun",
            Morphology.greek("T-GSM;N-GSM") { table[it] }
        )
    }

    @Test
    fun greekCodeUsesLookupAndIgnoredUnknownParts() {
        val table = mapOf(
            "V-AAI-3S" to "Function=Verb; Tense=Aorist; Voice=Active; Mood=Indicative; Person=3rd; Number=Singular"
        )
        assertEquals(
            "verb, aorist, active, indicative, 3rd person, singular",
            Morphology.greek("V-AAI-3S/UNKNOWN") { table[it] }
        )
    }

    @Test
    fun greekCodeWithKnownExpansionParsesDirectly() {
        assertEquals(
            "verb, aorist, passive, participle",
            Morphology.greek("V-APP-NPM", "Function=Verb; Tense=Aorist; Voice=Passive; Mood=Participle")
        )
    }

    @Test
    fun describeFallsBackToPlainGreekIndeclinables() {
        assertEquals("conjunction", Morphology.describe("grc", "CONJ"))
        assertEquals("preposition", Morphology.describe("grc", "PREP"))
    }

    // ---- Hebrew -----------------------------------------------------------

    @Test
    fun hebrewQalPerfectParses() {
        assertEquals(
            "verb, qal, perfect, 3rd person, masculine, singular",
            Morphology.hebrew("Vqp3ms")
        )
    }

    @Test
    fun hebrewCodeWithLanguagePrefixParses() {
        assertEquals(
            "verb, qal, perfect, 3rd person, masculine, singular",
            Morphology.hebrew("HVqp3ms")
        )
    }

    @Test
    fun hebrewNounParses() {
        assertEquals(
            "noun, common, feminine, singular, absolute",
            Morphology.hebrew("Ncfsa")
        )
        assertEquals(
            "noun, common, masculine, plural, absolute",
            Morphology.hebrew("HNcmpa")
        )
    }

    @Test
    fun hebrewPrefixesParse() {
        assertEquals("conjunction", Morphology.hebrew("HC"))
        assertEquals("preposition", Morphology.hebrew("HR"))
        assertEquals("article", Morphology.hebrew("HTd"))
        assertEquals("object marker", Morphology.hebrew("HTo"))
    }

    @Test
    fun hebrewCompoundCodeParsesInOrder() {
        assertEquals(
            "preposition, noun, common, feminine, singular, absolute",
            Morphology.hebrew("HR/Ncfsa")
        )
        assertEquals(
            "conjunction, article, noun, common, masculine, singular, absolute",
            Morphology.hebrew("HC/Td/Ncmsa")
        )
    }

    @Test
    fun hebrewParticipleHasNoPerson() {
        assertEquals(
            "verb, piel, participle, feminine, singular, absolute",
            Morphology.hebrew("HVprfsa")
        )
    }

    @Test
    fun hebrewConsecutiveImperfectParses() {
        assertEquals(
            "verb, qal, consecutive imperfect, 3rd person, masculine, singular",
            Morphology.hebrew("HVqw3ms")
        )
    }

    @Test
    fun hebrewInfinitiveConstructParses() {
        assertEquals(
            "verb, hithpael, infinitive construct, construct",
            Morphology.hebrew("HVtcc")
        )
    }

    @Test
    fun describeDispatchesOnLanguage() {
        assertEquals(
            "noun, common, feminine, singular, absolute",
            Morphology.describe("he", "HNcfsa")
        )
        assertNull(Morphology.describe("he", ""))
    }
}
