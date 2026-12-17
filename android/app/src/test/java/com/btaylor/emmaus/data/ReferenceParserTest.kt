package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceParserTest {

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Wisdom", 150),
        Book(31, "Obadiah", "Obad", "OT", "Minor Prophets", 1),
        Book(43, "John", "John", "NT", "Gospels", 21),
        Book(44, "Acts", "Acts", "NT", "History", 28),
        Book(57, "Philemon", "Phlm", "NT", "Pauline Epistles", 1),
        Book(59, "James", "Jas", "NT", "General Epistles", 5),
        Book(62, "1 John", "1 John", "NT", "General Epistles", 5),
        Book(63, "2 John", "2 John", "NT", "General Epistles", 1),
        Book(64, "3 John", "3 John", "NT", "General Epistles", 1),
        Book(65, "Jude", "Jude", "NT", "General Epistles", 1)
    )

    @Test
    fun acceptsCommonFormsAndRejectsNonsense() {
        assertEquals(ParsedReference(43, 3, 16), ReferenceParser.parse("John 3:16", books))
        assertEquals(ParsedReference(43, 3, 16), ReferenceParser.parse("  john   3 : 16 ", books))
        assertEquals(ParsedReference(43, 3, 16), ReferenceParser.parse("John 3.16", books))
        assertEquals(ParsedReference(43, 3, 16), ReferenceParser.parse("Jn 3:16", books))
        assertEquals(ParsedReference(62, 2, 3), ReferenceParser.parse("1 John 2:3", books))
        assertEquals(ParsedReference(62, 2, 3), ReferenceParser.parse("1john 2:3", books))
        assertEquals(ParsedReference(19, 23, null), ReferenceParser.parse("Ps 23", books))
        assertEquals(ParsedReference(19, 23, 1), ReferenceParser.parse("Psalm 23:1", books))
        assertEquals(ParsedReference(1, 1, 1), ReferenceParser.parse("Gen. 1:1", books))
        assertEquals(ParsedReference(1, 1, 1), ReferenceParser.parse("genesis 1:1", books))

        assertNull(ReferenceParser.parse("", books))
        assertNull(ReferenceParser.parse("John", books))
        assertNull(ReferenceParser.parse("3:16", books))
        assertNull(ReferenceParser.parse("John 0:1", books))
        assertNull(ReferenceParser.parse("John 3:0", books))
        assertNull(ReferenceParser.parse("John 99:1", books))
        assertNull(ReferenceParser.parse("love", books))
        assertNull(ReferenceParser.parse("AND", books))
    }

    @Test
    fun singleChapterReferencesMapToChapterOneVerse() {
        assertEquals(ParsedReference(65, 1, 3), ReferenceParser.parse("Jude 3", books))
        assertEquals(ParsedReference(65, 1, 3), ReferenceParser.parse("Jude 1:3", books))
        assertEquals(ParsedReference(31, 1, 4), ReferenceParser.parse("Obad 4", books))
        assertEquals(ParsedReference(57, 1, 6), ReferenceParser.parse("Phlm 6", books))
        assertEquals(ParsedReference(63, 1, 5), ReferenceParser.parse("2 John 5", books))
        assertEquals(ParsedReference(64, 1, 2), ReferenceParser.parse("3 John 2", books))
    }

    @Test
    fun outOfRangeVerseIsDroppedBeforeHistory() {
        val existing = setOf(
            Triple(43, 3, 16),
            Triple(65, 1, 3)
        )
        val hasVerse: (Int, Int, Int) -> Boolean = { book, chapter, verse ->
            Triple(book, chapter, verse) in existing
        }

        val valid = ReferenceParser.parse("John 3:16", books)!!
        assertEquals(valid, ReferenceParser.validated(valid, hasVerse))

        val missing = ReferenceParser.parse("John 3:99", books)!!
        val sanitized = ReferenceParser.validated(missing, hasVerse)
        assertEquals(ParsedReference(43, 3, null), sanitized)

        val jude3 = ReferenceParser.parse("Jude 3", books)!!
        assertEquals(ParsedReference(65, 1, 3), jude3)
        assertEquals(jude3, ReferenceParser.validated(jude3, hasVerse))

        val jude99 = ReferenceParser.parse("Jude 99", books)!!
        assertEquals(ParsedReference(65, 1, 99), jude99)
        assertEquals(ParsedReference(65, 1, null), ReferenceParser.validated(jude99, hasVerse))

        val history = PassageHistory().apply { start(PassageHistory.Entry(43, 1, null)) }
        history.push(PassageHistory.Entry(sanitized.book, sanitized.chapter, sanitized.verse))
        assertEquals(PassageHistory.Entry(43, 3, null), history.current)
        assertTrue(history.canGoBack)
    }
}
