package com.btaylor.emmaus.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HandoutTest {
    private val day = LocalDate.of(2026, 12, 1)

    @Test
    fun includesTextCreditAndDate() {
        val md = Handout.chapter(
            reference = "John 1",
            translationName = "King James Version",
            credit = "Public domain.",
            verses = listOf(1 to "In the beginning was the Word.", 2 to "The same was in the beginning."),
            notes = emptyMap(),
            exportedOn = day
        )
        assertTrue(md.startsWith("# John 1"))
        assertTrue(md.contains("**1** In the beginning was the Word."))
        assertTrue(md.contains("**2** The same was in the beginning."))
        assertTrue(md.contains("Scripture: Public domain."))
        assertTrue(md.endsWith("Prepared with Emmaus on 2026-12-01."))
        assertFalse(md.contains("## Notes"))
    }

    @Test
    fun notesAreListedInVerseOrderWithLineBreaksFlattened() {
        val md = Handout.chapter(
            reference = "John 1",
            translationName = "KJV",
            credit = "",
            verses = listOf(1 to "a", 2 to "b", 3 to "c"),
            notes = mapOf(3 to "Third\nline", 1 to "First"),
            exportedOn = day
        )
        val first = md.indexOf("- **1** First")
        val third = md.indexOf("- **3** Third line")
        assertTrue(first >= 0 && third > first)
        assertFalse(md.contains("Scripture:"))
    }
}
