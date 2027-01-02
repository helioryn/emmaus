package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCorrectionTest {

    private val vocabulary = SearchCorrection.buildVocabulary(
        listOf(
            "In the beginning God created the heavens and the earth.",
            "In the beginning was the Word.",
            "For God so loved the world, that he gave his only begotten Son.",
            "The LORD is my shepherd; I shall not want.",
            "Mercy verse one",
            "Mercy verse two"
        )
    )

    @Test
    fun buildVocabularyFoldsAndCountsWords() {
        val counts = SearchCorrection.buildVocabulary(listOf("God, god! GOD", "In the beginning"))
        assertEquals(3, counts["god"])
        // Punctuation is dropped, not glued into the token.
        assertEquals(1, counts["beginning"])
    }

    @Test
    fun correctsCommonTypos() {
        assertEquals("beginning", SearchCorrection.correctedQuery("begining", vocabulary))
        assertEquals("heaven", SearchCorrection.correctedQuery("heavan", SearchCorrection.buildVocabulary(listOf("heaven"))))
        assertEquals("Beginning", SearchCorrection.correctedQuery("Begining", vocabulary))
    }

    @Test
    fun correctsPlainWordsInsideAMultiWordQuery() {
        assertEquals("beginning created", SearchCorrection.correctedQuery("beginning creatd", vocabulary))
        assertEquals("god created", SearchCorrection.correctedQuery("god creatd", vocabulary))
    }

    @Test
    fun leavesValidWordsPrefixesAndOperatorsAlone() {
        assertNull(SearchCorrection.correctedQuery("beginning", vocabulary))
        // A trailing bare word is an implicit prefix, so "begi" is a valid query.
        assertNull(SearchCorrection.correctedQuery("begi", vocabulary))
        assertNull(SearchCorrection.correctedQuery("lov*", vocabulary))
        assertNull(SearchCorrection.correctedQuery("AND", vocabulary))
    }

    @Test
    fun leavesPhrasesStrongsAndReferencesAlone() {
        assertNull(SearchCorrection.correctedQuery("\"in the begining\"", vocabulary))
        assertNull(SearchCorrection.correctedQuery("G26", vocabulary))
        assertNull(SearchCorrection.correctedQuery("H430", vocabulary))
        assertNull(SearchCorrection.correctedQuery("John 3:16", vocabulary))
    }

    @Test
    fun suggestionRankingUsesDistanceThenFrequencyAndCapsCandidates() {
        val ranked = SearchCorrection.buildVocabulary(
            listOf("bear bear bear", "bead", "beam", "beat")
        )
        // Equal distance is broken by corpus frequency, then alphabetically,
        // and the list is capped at MAX_CANDIDATES.
        assertEquals(listOf("bear", "bead", "beam"), SearchCorrection.suggest("bea", ranked))

        // A nearer word outranks a far more frequent word two edits away.
        val distance = SearchCorrection.buildVocabulary(
            listOf("abxyefg abxyefg abxyefg", "abcdefgx")
        )
        assertEquals("abcdefgx", SearchCorrection.suggest("abcdefg", distance).first())
    }

    @Test
    fun longerWordsAllowTwoEdits() {
        // Length 7 allows distance 2; length 6 only allows distance 1.
        val longVocab = SearchCorrection.buildVocabulary(listOf("abcdefg"))
        assertEquals("abcdefg", SearchCorrection.correctedQuery("abxyefg", longVocab))
        val shortVocab = SearchCorrection.buildVocabulary(listOf("abcdef"))
        assertNull(SearchCorrection.correctedQuery("abxyef", shortVocab))
    }

    @Test
    fun damerauLevenshteinHandlesTranspositions() {
        assertEquals(1, SearchCorrection.damerauLevenshtein("teh", "the", 1))
        assertEquals(1, SearchCorrection.damerauLevenshtein("heavan", "heaven", 1))
        assertNull(SearchCorrection.damerauLevenshtein("kitten", "sitting", 2))
    }

    @Test
    fun correctedTermIsHighlightedInSnippets() {
        val snippet = BibleSearchSql.highlight("In the beginning God", listOf("beginning"))
        assertTrue(snippet.contains("⟦beginning⟧"))
    }
}
