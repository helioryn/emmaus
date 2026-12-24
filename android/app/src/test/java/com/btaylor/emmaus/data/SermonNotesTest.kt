package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SermonNotesTest {
    @get:Rule
    val temp = TemporaryFolder()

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

    // A tiny library stub: John 3 has 36 verses, Romans 8 has 39, Jude has 25.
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
    fun prefixShortcutsSetTheEntryKind() {
        assertEquals(SermonNotes.KIND_POINT to "Stay in Christ", SermonNotes.parsePrefix("* Stay in Christ"))
        assertEquals(SermonNotes.KIND_TODO to "Call the family", SermonNotes.parsePrefix("[ ] Call the family"))
        assertEquals(SermonNotes.KIND_TODO to "Read Psalm 23", SermonNotes.parsePrefix("[] Read Psalm 23"))
        assertEquals(SermonNotes.KIND_QUESTION to "Why now?", SermonNotes.parsePrefix("? Why now?"))
        assertEquals(SermonNotes.KIND_PRAYER to "For the sick", SermonNotes.parsePrefix("! For the sick"))
        assertEquals(null to "Plain note", SermonNotes.parsePrefix("Plain note"))
        // A bare symbol without the space stays ordinary text.
        assertEquals(null to "*emphasis*", SermonNotes.parsePrefix("*emphasis*"))

        val note = SermonNote()
        val added = SermonNotes.addEntry(note, SermonNotes.KIND_NOTE, "* Grace is free", now = 100)
        assertEquals(1, added.entries.size)
        assertEquals(SermonNotes.KIND_POINT, added.entries.single().kind)
        assertEquals("Grace is free", added.entries.single().text)
        assertEquals(100L, added.entries.single().created)
        // Blank entries are ignored.
        assertEquals(added, SermonNotes.addEntry(added, SermonNotes.KIND_TODO, "   ", now = 200))
    }

    @Test
    fun entryHelpersRemoveUpdateKindAndPhotos() {
        val base = SermonNotes.addEntry(SermonNote(title = "Sunday"), SermonNotes.KIND_TODO, "Call Bob")
            .let { SermonNotes.addEntry(it, SermonNotes.KIND_NOTE, "Grace in John 3:16", now = 5) }
        val first = base.entries.first()
        val kind = SermonNotes.setEntryKind(base, first.id, SermonNotes.KIND_PRAYER)
        assertEquals(SermonNotes.KIND_PRAYER, kind.entries.first().kind)
        assertEquals(SermonNotes.KIND_NOTE, kind.entries.last().kind)

        val edited = SermonNotes.updateEntry(kind, first.id, "Call Bob tonight")
        assertEquals("Call Bob tonight", edited.entries.first().text)

        val removed = SermonNotes.removeEntry(edited, first.id)
        assertEquals(1, removed.entries.size)

        val withPhoto = SermonNotes.addPhoto(SermonNote(), "/tmp/slide.jpg")
        assertEquals(listOf("/tmp/slide.jpg"), withPhoto.photos)
        assertEquals(withPhoto, SermonNotes.addPhoto(withPhoto, "/tmp/slide.jpg"))
        assertEquals(emptyList<String>(), SermonNotes.removePhoto(withPhoto, "/tmp/slide.jpg").photos)

        assertTrue(SermonNotes.needsSave(withPhoto, null))
        assertFalse(SermonNotes.needsSave(withPhoto.copy(updated = 10.0), withPhoto))
        assertTrue(SermonNotes.needsSave(withPhoto.copy(title = "Changed"), withPhoto))
    }

    @Test
    fun scannerFindsReferencesAndLeavesInvalidOnesAsText() {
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
        assertEquals("Romans 8:1", second.label)
        assertEquals(SermonSegment.Text(" today"), segments[4])

        // Lowercase book names and common abbreviations become chips too.
        val lowercase = SermonNotes.chips("read ps 23 and 1 cor 13:4-7", books)
        assertEquals(listOf("Psalms 23", "1 Corinthians 13:4–7"), lowercase.map { it.label })

        // Single-chapter books: "Jude 3" means Jude 1:3.
        val jude = SermonNotes.chips("Jude 3", books).single()
        assertEquals(SermonVerseRef(65, 1, 3, null), jude.reference)

        // Multi-word book name.
        assertEquals("Song of Solomon 2:1", SermonNotes.chips("Song of Solomon 2:1", books).single().label)

        // Ordinary prose with numbers is not treated as a reference.
        assertTrue(SermonNotes.chips("I am 6 years old and read 3 books", books).isEmpty())
        assertTrue(SermonNotes.chips("we waited 2 days", books).isEmpty())

        // Out-of-range chapters, missing verses, backwards or huge ranges stay plain text.
        assertTrue(SermonNotes.chips("John 99:1", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:999", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:16-999", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:18-16", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3:1-50", books, hasVerse).isEmpty())
        // Cross-chapter ranges and chapter ranges are left as plain text rather than split oddly.
        assertTrue(SermonNotes.chips("John 3:16-4:2", books, hasVerse).isEmpty())
        assertTrue(SermonNotes.chips("John 3-4", books, hasVerse).isEmpty())
    }

    @Test
    fun normalizeRewritesOnlyValidReferences() {
        assertEquals(
            "Read John 3:16–18 and Romans 8:1",
            SermonNotes.normalizeReferences("Read john 3:16-18 and rom 8:1", books, hasVerse)
        )
        assertEquals(
            "John 99:1 stays as typed",
            SermonNotes.normalizeReferences("John 99:1 stays as typed", books, hasVerse)
        )
        assertEquals(
            "John 3:999 stays as typed",
            SermonNotes.normalizeReferences("John 3:999 stays as typed", books, hasVerse)
        )
    }

    @Test
    fun hintExplainsWhyAReferenceDidNotBecomeAChip() {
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
        // Ambiguous ordinary words are not references at all.
        assertNull(SermonNotes.referenceHint("I am 6", books, hasVerse))
        // A chapter that exists is fine even without hasVerse checking.
        assertNull(SermonNotes.referenceHint("Ps 23", books, hasVerse))
    }

    @Test
    fun chipRangeCanBeAdjustedAndValidated() {
        val text = "Read John 3:16 today"
        val chip = SermonNotes.chips(text, books, hasVerse).single()
        val extended = SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 18, books, hasVerse)
        assertEquals("Read John 3:16–18 today", extended)
        val back = SermonNotes.chips(extended.orEmpty(), books, hasVerse).single()
        assertEquals("Read John 3:16 today", SermonNotes.setChipRange(extended!!, back.start, back.end, back.reference, null, books, hasVerse))
        val same = SermonNotes.chips(extended, books, hasVerse).single()
        assertEquals("Read John 3:16 today", SermonNotes.setChipRange(extended, same.start, same.end, same.reference, 16, books, hasVerse))

        // Invalid ranges are refused.
        assertNull(SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 15, books, hasVerse))
        assertNull(SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 36 + 1, books, hasVerse))
        assertNull(SermonNotes.setChipRange(text, chip.start, chip.end, chip.reference, 999, books, hasVerse))
        assertNull(SermonNotes.setChipRange(text, -1, chip.end, chip.reference, 18, books, hasVerse))
    }

    @Test
    fun jsonRoundTripAndParseArrayAreSafe() {
        val original = SermonNotes.addEntry(
            SermonNote(
                id = "n1",
                title = "The true vine",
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

        // Malformed and blank entries are skipped; unknown kinds fall back to a note.
        val obj = SermonNotes.toJson(original)
        val entries = obj.getJSONArray("entries")
        entries.put(JSONObject().put("id", "blank").put("kind", "bogus").put("text", "   "))
        entries.put(JSONObject().put("id", "x").put("kind", "nonsense").put("text", "Still kept"))
        val parsed = SermonNotes.fromJson(obj)
        assertNotNull(parsed)
        assertEquals(3, parsed!!.entries.size)
        assertEquals(SermonNotes.KIND_NOTE, parsed.entries.last().kind)

        // Array parsing skips junk and de-duplicates by id (newest edit wins).
        val array = JSONArray()
        array.put(SermonNotes.toJson(original))
        array.put(SermonNotes.toJson(original.copy(title = "Updated title", updated = 50.0)))
        array.put(JSONObject().put("title", "no id"))
        array.put("not an object")
        val parsedArray = SermonNotes.parseArray(array)
        assertEquals(1, parsedArray.size)
        assertEquals("Updated title", parsedArray.single().title)
        assertTrue(SermonNotes.parseArray(null).isEmpty())
    }

    @Test
    fun markdownExportGroupsByKindAndEscapesTheTitle() {
        val note = SermonNote(
            title = "The *true* vine",
            series = "Abide",
            preacher = "Pastor Ada",
            church = "Grace Chapel",
            dateISO = "2026-12-24",
            entries = listOf(
                SermonNoteEntry(id = "1", kind = SermonNotes.KIND_POINT, text = "Stay in the vine"),
                SermonNoteEntry(id = "2", kind = SermonNotes.KIND_NOTE, text = "Read john 3:16-18\nand rest"),
                SermonNoteEntry(id = "3", kind = SermonNotes.KIND_TODO, text = "Call the family"),
                SermonNoteEntry(id = "4", kind = SermonNotes.KIND_QUESTION, text = "What does fruit mean?"),
                SermonNoteEntry(id = "5", kind = SermonNotes.KIND_PRAYER, text = "For the sick")
            ),
            photos = listOf("/home/ada/slide.jpg")
        )
        val md = SermonNotes.markdown(note, books)
        assertTrue(md.startsWith("# The \\*true\\* vine\n"))
        assertTrue(md.contains("*Abide*"))
        assertTrue(md.contains("**Pastor Ada · Grace Chapel**"))
        assertTrue(md.contains("**Date:** 2026-12-24"))
        assertTrue(md.contains("## Main points\n\n1. Stay in the vine"))
        assertTrue(md.contains("## Notes\n\nRead John 3:16–18\nand rest"))
        assertTrue(md.contains("## To-dos\n\n- [ ] Call the family"))
        assertTrue(md.contains("## Questions\n\n- What does fruit mean?"))
        assertTrue(md.contains("## Prayers\n\n- For the sick"))
        assertTrue(md.contains("## Photos\n\n- /home/ada/slide.jpg"))
        assertTrue(md.endsWith("\n"))

        val empty = SermonNotes.markdown(SermonNote(), books)
        assertEquals("# Untitled sermon note\n", empty)
    }

    @Test
    fun referencedVersesBacklinksDatesAndTags() {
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

        val refs = SermonNotes.referencedVerses(first, books)
        assertEquals(listOf("John 3:16–18", "John 3:16", "Psalms 23"), refs.map { it.second })

        val links = SermonNotes.backlinks(listOf(first, second, older), books)
        assertEquals(listOf("Abide"), links["43-3-16"])
        assertEquals(listOf("Abide"), links["43-3-18"])
        // Chapter-only references do not claim a single verse's Notebook backlink.
        assertNull(links["19-23-1"])
        assertEquals(listOf("Second"), links["45-8-1"])

        val grouped = SermonNotes.groupByDate(listOf(first, second, older))
        assertEquals(listOf("2026-12-24", "2026-12-10"), grouped.map { it.first })
        assertEquals(listOf("b", "a"), grouped.first().second.map { it.id })

        assertEquals(listOf("Ada", "Ben"), SermonNotes.tagValues(listOf(first, second), "preacher"))
        assertEquals(listOf("Vine"), SermonNotes.tagValues(listOf(first, second), "series"))
        assertTrue(SermonNotes.hasTag(first, "church", "grace"))
        assertFalse(SermonNotes.hasTag(older, "series", "Vine"))
    }

    @Test
    fun userStorePersistsSermonNotesAndPreservesUnknownKeys() {
        val file = File(temp.root, "user.json")
        file.writeText(
            """
            {
              "memoryVerses": {"43-3-16": {"book": 43, "chapter": 3, "verse": 16}},
              "customDesktopKey": {"nested": [1, 2, 3]}
            }
            """.trimIndent()
        )
        val store = UserStore(file)
        val saved = store.saveSermonNote(
            SermonNotes.addEntry(SermonNote(title = "Sunday", dateISO = "2026-12-24"), SermonNotes.KIND_NOTE, "John 3:16")
        )
        assertTrue(saved.updated > 0)

        // Saving from Android keeps desktop keys it does not use itself.
        val stored = JSONObject(file.readText())
        assertTrue(stored.has("memoryVerses"))
        assertTrue(stored.has("customDesktopKey"))
        assertTrue(stored.has("sermonNotes"))

        val reopened = UserStore(file)
        assertEquals(1, reopened.sermonNotes.size)
        assertEquals("Sunday", reopened.sermonNotes.single().title)
        assertEquals("John 3:16", reopened.sermonNotes.single().entries.single().text)

        val exported = JSONObject(reopened.exportJson())
        assertEquals("Sunday", exported.getJSONArray("sermonNotes").getJSONObject(0).getString("title"))
        assertTrue(exported.has("memoryVerses"))
        assertTrue(exported.has("customDesktopKey"))

        // Importing a backup restores notes and still keeps unknown keys.
        val backup = JSONObject()
        backup.put("sermonNotes", SermonNotes.toJsonArray(listOf(SermonNote(id = "imp", title = "Imported"))))
        backup.put("anotherUnknown", "kept")
        assertTrue(reopened.importJson(backup.toString()))
        assertEquals(listOf("Imported"), reopened.sermonNotes.map { it.title })
        val afterImport = JSONObject(file.readText())
        assertTrue(afterImport.has("anotherUnknown"))
        assertTrue(afterImport.has("memoryVerses"))

        reopened.deleteSermonNote("imp")
        assertTrue(reopened.sermonNotes.isEmpty())
    }
}
