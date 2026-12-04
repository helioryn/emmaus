package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSearchTest {

    private fun note(verse: Int, body: String, updated: Long = 0L) =
        BookNote(book = 43, chapter = 1, verse = verse, body = body, updated = updated)

    private val notes = listOf(
        note(1, "The Word was with God", updated = 30),
        note(2, "Grace and truth came through Jesus", updated = 20),
        note(3, "A trail of grace from John to Genesis", updated = 10)
    )

    @Test
    fun matchesTheBodyIgnoringCase() {
        val hits = NoteSearch.matching(notes, "JESUS")
        assertEquals(listOf(2), hits.map { it.verse })
    }

    @Test
    fun ignoresAOneLetterQuery() {
        assertTrue(NoteSearch.matching(notes, "a").isEmpty())
    }

    @Test
    fun ignoresAWhitespaceOnlyQuery() {
        assertTrue(NoteSearch.matching(notes, "   ").isEmpty())
    }

    @Test
    fun keepsTheOrderItWasGiven() {
        val hits = NoteSearch.matching(notes, "grace")
        assertEquals(listOf(2, 3), hits.map { it.verse })
    }

    @Test
    fun honorsTheLimit() {
        assertEquals(1, NoteSearch.matching(notes, "grace", limit = 1).size)
    }
}
