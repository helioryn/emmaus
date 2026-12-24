package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNoteEntry
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.SermonReferenceIssue
import com.btaylor.emmaus.data.SermonSegment
import com.btaylor.emmaus.data.SermonVerseRef
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Exercises the shared [SermonNotes] model through its desktop-synced copy. */
class DesktopSermonNotesModelTest {
    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(22, "Song of Solomon", "Song", "OT", "Poetry", 8),
        Book(30, "Amos", "Am", "OT", "Prophets", 9),
        Book(43, "John", "John", "NT", "Gospel", 21),
        Book(45, "Romans", "Rom", "NT", "Epistle", 16),
        Book(46, "1 Corinthians", "1 Cor", "NT", "Epistle", 16),
        Book(65, "Jude", "Jude", "NT", "Epistle", 1)
    )

    private val hasVerse: (Int, Int, Int) -> Boolean = { book, chapter, verse ->
        when {
            book == 43 && chapter == 3 -> verse in 1..36
            book == 45 && chapter == 8 -> verse in 1..39
            book == 65 && chapter == 1 -> verse in 1..25
            book == 46 && chapter == 13 -> verse in 1..13
            book == 19 && chapter == 23 -> verse in 1..6
            else -> false
        }
    }

    @Test
    fun prefixesSetKindsAndBlankEntriesAreIgnored() {
        assertEquals(SermonNotes.KIND_POINT to "Stay in Christ", SermonNotes.parsePrefix("* Stay in Christ"))
        assertEquals(SermonNotes.KIND_TODO to "Call the family", SermonNotes.parsePrefix("[ ] Call the family"))
        assertEquals(SermonNotes.KIND_TODO to "Read Psalm 23", SermonNotes.parsePrefix("- [ ] Read Psalm 23"))
        assertEquals(SermonNotes.KIND_QUESTION to "Why now?", SermonNotes.parsePrefix("? Why now?"))
        assertEquals(SermonNotes.KIND_PRAYER to "For the sick", SermonNotes.parsePrefix("! For the sick"))
        assertEquals(null to "Plain note", SermonNotes.parsePrefix("Plain note"))
        assertEquals(null to "*emphasis*", SermonNotes.parsePrefix("*emphasis*"))

        val added = SermonNotes.addEntry(SermonNote(), SermonNotes.KIND_NOTE, "* Grace is free", now = 100)
        assertEquals(SermonNotes.KIND_POINT, added.entries.single().kind)
        assertEquals("Grace is free", added.entries.single().text)
        assertEquals(100L, added.entries.single().created)
        assertEquals(added, SermonNotes.addEntry(added, SermonNotes.KIND_TODO, "   ", now = 200))
    }

    @Test
    fun scannerFindsReferencesAndRejectsInvalidOnes() {
        val text = "Grace in John 3:16-18 and Rom 8:1 today"
        val segments = SermonNotes.splitSegments(text, books, hasVerse)
        assertEquals(5, segments.size)
        assertEquals(SermonSegment.Text("Grace in "), segments[0])
        val first = segments[1] as SermonSegment.Chip
        assertEquals(SermonVerseRef(43, 3, 16, 18), first.reference)
        assertEquals("John 3:16–18", first.label)
        assertEquals("John 3:16-18", text.substring(first.start, first.end))
        assertEquals(SermonSegment.Text(" and "), segments[2])
        val second = segments[3] as SermonSegment.Chip
        assertEquals(SermonVerseRef(45, 8, 1, null), second.reference)
        assertEquals(SermonSegment.Text(" today"), segments[4])

        assertEquals(
            listOf("Psalms 23", "1 Corinthians 13:4–7"),
            SermonNotes.chips("read ps 23 and 1 cor 13:4-7", books).map { it.label }
        )
        assertEquals(
            SermonVerseRef(65, 1, 3, null),
            SermonNotes.chips("Jude 3", books).single().reference
        )
        assertEquals(
            "Song of Solomon 2:1",
            SermonNotes.chips("Song of Solomon 2:1", books).single().label
        )
        assertTrue(SermonNotes.chips("I am 6 years old and read 3 books", books).isEmpty())
        assertTrue(SermonNotes.chips("we waited 2 days", books).isEmpty())
        assertTrue(SermonNotes.chips("John 99:1", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:999", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:16-999", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:18-16", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:16-4:2", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3-4", books, hasVerse).isEmpty())
    }

    @Test
    fun normalizeAndHintsMatchTheScanner() {
        assertEquals(
            "Read John 3:16–18 and Romans 8:1",
            SermonNotes.normalizeReferences("Read john 3:16-18 and rom 8:1", books, hasVerse)
        )
        assertEquals(
            "John 99:1 stays as typed",
            SermonNotes.normalizeReferences("John 99:1 stays as typed", books, hasVerse)
        )
        assertNull(SermonNotes.referenceHint("", books, hasVerse))
        assertNull(SermonNotes.referenceHint("just some words", books, hasVerse))
        assertNull(SermonNotes.referenceHint("John 3:16-18", books, hasVerse))
        assertEquals(
            SermonReferenceIssue.BAD_CHAPTER,
            SermonNotes.referenceHint("Read John 99:1", books, hasVerse)
        )
        assertEquals(
            SermonReferenceIssue.MISSING_VERSE,
            SermonNotes.referenceHint("John 3:999", books, hasVerse)
        )
        assertEquals(
            SermonReferenceIssue.BAD_RANGE,
            SermonNotes.referenceHint("John 3:18-16", books, hasVerse)
        )
        assertEquals(
            SermonReferenceIssue.BAD_RANGE,
            SermonNotes.referenceHint("John 3:1-51", books, hasVerse)
        )
        assertNull(SermonNotes.referenceHint("I am 6", books, hasVerse))
        assertNull(SermonNotes.referenceHint("Ps 23", books, hasVerse))
    }

    @Test
    fun chipRangesCanBeAdjustedAndValidated() {
        val text = "Read John 3:16 today"
        val chip = SermonNotes.chips(text, books, hasVerse).single()
        val extended = SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 18, books, hasVerse)
        assertEquals("Read John 3:16–18 today", extended)
        assertNotNull(extended)
        val back = SermonNotes.chips(extended, books, hasVerse).single()
        assertEquals(
            "Read John 3:16 today",
            SermonNotes.setChipRange(extended, back.start, back.end, back.reference, null, books, hasVerse)
        )
        val same = SermonNotes.chips(extended, books, hasVerse).single()
        assertEquals(
            "Read John 3:16 today",
            SermonNotes.setChipRange(extended, same.start, same.end, same.reference, 16, books, hasVerse)
        )
        assertNull(SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 15, books, hasVerse))
        assertNull(SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 37, books, hasVerse))
        assertNull(SermonNotes.setChipRange(text, -1, chip.end, chip.reference, 18, books, hasVerse))
    }

    @Test
    fun jsonAndMarkdownRoundTrip() {
        val original = SermonNotes.addEntry(
            SermonNote(
                id = "n1",
                title = "The *true* vine",
                series = "Abide",
                preacher = "Pastor Ada",
                church = "Grace Chapel",
                dateISO = "2026-12-24",
                photos = listOf("/data/slide.jpg"),
                updated = 42.0
            ),
            SermonNotes.KIND_POINT,
            "Stay in the vine",
            now = 7
        ).let { SermonNotes.addEntry(it, SermonNotes.KIND_NOTE, "John 15:1-11", now = 8) }
        val restored = SermonNotes.fromJson(SermonNotes.toJson(original))
        assertNotNull(restored)
        assertEquals(original, restored)

        val obj = SermonNotes.toJson(original)
        val entries = obj.getJSONArray("entries")
        entries.put(JSONObject().put("id", "blank").put("kind", "bogus").put("text", "   "))
        entries.put(JSONObject().put("id", "x").put("kind", "nonsense").put("text", "Still kept"))
        val parsed = SermonNotes.fromJson(obj)
        assertNotNull(parsed)
        assertEquals(3, parsed.entries.size)
        assertEquals(SermonNotes.KIND_NOTE, parsed.entries.last().kind)

        val array = JSONArray()
        array.put(SermonNotes.toJson(original))
        array.put(SermonNotes.toJson(original.copy(title = "Updated title", updated = 50.0)))
        array.put(JSONObject().put("title", "no id"))
        val parsedArray = SermonNotes.parseArray(array)
        assertEquals(1, parsedArray.size)
        assertEquals("Updated title", parsedArray.single().title)

        val md = SermonNotes.markdown(original, books)
        assertTrue(md.startsWith("# The \\*true\\* vine\n"))
        assertTrue(md.contains("*Abide*"))
        assertTrue(md.contains("**Pastor Ada · Grace Chapel**"))
        assertTrue(md.contains("**Date:** 2026-12-24"))
        assertTrue(md.contains("## Main points\n\n1. Stay in the vine"))
        assertTrue(md.contains("## Notes\n\nJohn 15:1–11"))
        assertTrue(md.contains("## Photos\n\n- /data/slide.jpg"))
        assertEquals("# Untitled sermon note\n", SermonNotes.markdown(SermonNote(), books))
    }

    @Test
    fun backlinksDatesAndTags() {
        val first = SermonNote(
            id = "a",
            title = "Abide",
            series = "Vine",
            preacher = "Ada",
            church = "Grace",
            dateISO = "2026-12-24",
            entries = listOf(
                SermonNoteEntry(id = "1", kind = SermonNotes.KIND_NOTE, text = "John 3:16-18 and John 3:16"),
                SermonNoteEntry(id = "2", kind = SermonNotes.KIND_NOTE, text = "Ps 23")
            ),
            updated = 10.0
        )
        val second = SermonNote(
            id = "b",
            title = "Second",
            series = "Vine",
            preacher = "Ben",
            church = "Grace",
            dateISO = "2026-12-24",
            entries = listOf(SermonNoteEntry(id = "3", kind = SermonNotes.KIND_NOTE, text = "Romans 8:1")),
            updated = 20.0
        )
        val older = SermonNote(id = "c", title = "Older", dateISO = "2026-12-10", updated = 5.0)

        assertEquals(
            listOf("John 3:16–18", "John 3:16", "Psalms 23"),
            SermonNotes.referencedVerses(first, books).map { it.second }
        )
        val links = SermonNotes.backlinks(listOf(first, second, older), books)
        assertEquals(listOf("Abide"), links["43-3-16"])
        assertEquals(listOf("Abide"), links["43-3-18"])
        // Chapter-only references are chips but do not claim a single verse's Notebook backlink.
        assertNull(links["19-23-1"])
        assertEquals(listOf("Second"), links["45-8-1"])

        val grouped = SermonNotes.groupByDate(listOf(first, second, older))
        assertEquals(listOf("2026-12-24", "2026-12-10"), grouped.map { it.first })
        assertEquals(listOf("b", "a"), grouped.first().second.map { it.id })
        assertEquals(listOf("Ada", "Ben"), SermonNotes.tagValues(listOf(first, second), "preacher"))
        assertTrue(SermonNotes.hasTag(first, "church", "grace"))
        assertFalse(SermonNotes.hasTag(older, "series", "Vine"))
    }
}
