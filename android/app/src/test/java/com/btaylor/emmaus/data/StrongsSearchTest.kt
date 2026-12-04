package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrongsSearchTest {
    private fun entry(
        id: String,
        lemma: String = "",
        translit: String = "",
        gloss: String = "",
        usage: String = "",
        definition: String = ""
    ) = StrongsEntry(
        id = id, lang = "grc", lemma = lemma, translit = translit, pronounce = "",
        derivation = "", definition = definition, kjvUsage = usage, gloss = gloss,
        morph = "", parent = "", extended = ""
    )

    @Test
    fun inflectionsAreStemmed() {
        assertTrue("sanctify" in StrongsSearch.terms("sanctified"))
        assertTrue("hallow" !in StrongsSearch.terms("sanctified"))
        assertEquals(listOf("christ"), StrongsSearch.terms("Christ"))
    }

    @Test
    fun glossBeatsADefinitionMention() {
        val gaius = entry("G1050", lemma = "Γάϊος", translit = "Gaios", gloss = "Gaius",
            definition = "A Macedonian who was converted under Paul, a companion of Christ.")
        val christ = entry("G5547", lemma = "Χριστός", translit = "Christos", gloss = "Christ")
        val ranked = StrongsSearch.ranked(listOf(gaius, christ), "Christ", 10)
        assertEquals("G5547", ranked.first().id)
    }

    @Test
    fun usageFindsInflectedWords() {
        val sanctify = entry("G37", lemma = "ἁγιάζω", translit = "hagiazō",
            gloss = "to sanctify", usage = "hallow, be holy, sanctify")
        val other = entry("G1050", gloss = "Gaius", definition = "A companion, sanctified by grace.")
        val ranked = StrongsSearch.ranked(listOf(other, sanctify), "sanctified", 10)
        assertEquals("G37", ranked.first().id)
    }

    @Test
    fun exactGreekTransliterationWins() {
        val a = entry("G2424", translit = "Iēsous", gloss = "Jesus")
        val b = entry("G5547", translit = "Christos", gloss = "Christ")
        val ranked = StrongsSearch.ranked(listOf(a, b), "Christos", 10)
        assertEquals("G5547", ranked.first().id)
    }

    @Test
    fun equalMatchesPreferTheLowerStrongsNumber() {
        val obscure = entry("G20010", lemma = "ἁγιοποιέω", translit = "hagiopoieō", gloss = "to sanctify")
        val common = entry("G37", lemma = "ἁγιάζω", translit = "hagiazō", gloss = "to sanctify", usage = "hallow, sanctify")
        val ranked = StrongsSearch.ranked(listOf(obscure, common), "sanctified", 10)
        assertEquals("G37", ranked.first().id)
    }
}
