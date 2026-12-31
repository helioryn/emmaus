package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordRunsTest {
    private fun verse(tokens: List<Token>?, text: String = "") =
        Verse(number = 16, text = text, tokens = tokens)

    @Test
    fun multiIdTokenKeepsEveryId() {
        val runs = WordRuns.build(verse(listOf(Token("loved", strongs = listOf("G25", "G26")))))
        val word = runs.single { !it.verseNumber }
        assertEquals(listOf("G25", "G26"), word.strongs)
        assertEquals(0, word.tokenIndex)
    }

    @Test
    fun phraseTokenWordsShareTokenIdentityAndMorph() {
        val runs = WordRuns.build(
            verse(listOf(Token("in the beginning", strongs = listOf("G746"), morph = listOf("N-NSF"))))
        ).filterNot { it.verseNumber }
        assertEquals(listOf("in", "the", "beginning"), runs.map { it.text })
        assertTrue(runs.all { it.tokenIndex == 0 && it.morph == listOf("N-NSF") })
    }

    @Test
    fun repeatedWordOccurrencesAreDistinguishable() {
        val runs = WordRuns.build(
            verse(
                listOf(
                    Token("God", strongs = listOf("G2316"), morph = listOf("N-NSM")),
                    Token("loved", strongs = listOf("G25")),
                    Token("God", strongs = listOf("G2316"), morph = listOf("N-ASM"))
                )
            )
        ).filter { it.text == "God" }
        assertEquals(2, runs.size)
        assertEquals(listOf("N-NSM"), runs[0].morph)
        assertEquals(listOf("N-ASM"), runs[1].morph)
        assertEquals(0, runs[0].tokenIndex)
        assertEquals(2, runs[1].tokenIndex)
    }

    @Test
    fun punctuationNeverBecomesItsOwnRun() {
        val runs = WordRuns.build(verse(null, text = "word , next ; end."))
        assertEquals(listOf("16", "word,", "next;", "end."), runs.map { it.text })
    }

    @Test
    fun emDashJoinedWordsAreSeparatelySelectable() {
        assertEquals(listOf("word—", "word"), WordRuns.splitSurface("word—word"))
        assertEquals(listOf("well-known"), WordRuns.splitSurface("well-known"))
        assertEquals(listOf("a", "b"), WordRuns.splitSurface("a  b"))
    }

    @Test
    fun untaggedVerseSplitsSurfaceWords() {
        val runs = WordRuns.build(verse(null, text = "For God so loved"))
        assertEquals(listOf("16", "For", "God", "so", "loved"), runs.map { it.text })
        assertTrue(runs.all { it.strongs.isEmpty() })
    }
}
