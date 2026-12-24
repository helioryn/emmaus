package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.SermonNoteEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSermonNotesTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-desktop-sermon-notes-test").toFile().also { tempDirs += it }

    private fun tempFile(): File = File(tempDir(), "user.json")

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(43, "John", "John", "NT", "Gospel", 21),
        Book(45, "Romans", "Romans", "NT", "Epistle", 16)
    )

    private fun sampleNote(id: String = "n1") = SermonNote(
        id = id,
        title = "The true vine",
        series = "Abide",
        preacher = "Pastor Ada",
        church = "Grace Chapel",
        dateISO = "2026-12-24",
        entries = listOf(
            SermonNoteEntry(id = "e1", kind = SermonNotes.KIND_POINT, text = "Stay in the vine", created = 1),
            SermonNoteEntry(id = "e2", kind = SermonNotes.KIND_NOTE, text = "Read John 15:1-11", created = 2)
        ),
        photos = listOf("/home/ada/slide.jpg"),
        updated = 12.0
    )

    @Test
    fun storePersistsSermonNotesAndPreservesUnknownKeys() {
        val file = tempFile()
        file.writeText(
            """
            {
              "memoryVerses": {"43-3-16": {"book": 43}},
              "customDesktopKey": {"nested": [1, 2, 3]}
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        val saved = store.saveSermonNote(sampleNote())
        assertTrue(saved.updated > 0.0)
        assertEquals(1, store.sermonNotes.size)

        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertEquals("The true vine", reopened.sermonNotes.single().title)
        assertEquals(2, reopened.sermonNotes.single().entries.size)
        assertEquals(listOf("/home/ada/slide.jpg"), reopened.sermonNotes.single().photos)
        assertTrue(reopened.exportJson().contains("customDesktopKey"))
        assertTrue(reopened.exportJson().contains("memoryVerses"))
        assertEquals("The true vine", reopened.sermonNotes.first().title)

        reopened.deleteSermonNote(sampleNote().id)
        assertTrue(reopened.sermonNotes.isEmpty())
        assertEquals(0, DesktopUserStore(file).sermonNotes.size)
    }

    @Test
    fun backupIncludesSermonNotesAndRoundTripsThem() {
        val source = DesktopUserStore(tempFile())
        source.saveSermonNote(sampleNote("n1"))
        source.saveSermonNote(sampleNote("n2").copy(title = "Second"))
        val exported = JSONObject(source.exportJson())
        assertTrue(exported.has("sermonNotes"))
        assertEquals(2, exported.getJSONArray("sermonNotes").length())

        val parsed = DesktopBackup.parse(source.exportJson())
        assertTrue(parsed is BackupParse.Valid)
        val summary = parsed.summary
        assertEquals(2, summary.sermonNotes)
        assertTrue(summary.line().contains("2 sermon notes"))
        assertTrue(summary.line().contains("0 sermons,"))

        val target = DesktopUserStore(tempFile())
        val result = target.importJson(source.exportJson())
        assertTrue(result.ok, result.message)
        assertEquals(2, target.sermonNotes.size)
        assertTrue(target.sermonNotes.any { it.title == "Second" })

        // A non-list sermonNotes is rejected as an invalid backup.
        val bad = DesktopBackup.parse("""{"sermonNotes": {"not": "a list"}, "notes": {}}""")
        assertTrue(bad is BackupParse.Invalid)

        // Unknown keys from a backup are kept after import.
        val unknown = JSONObject()
        unknown.put("sermonNotes", SermonNotes.toJsonArray(listOf(sampleNote("n3"))))
        unknown.put("desktopOnlyKey", "kept")
        val merged = DesktopUserStore(tempFile())
        assertTrue(merged.importJson(unknown.toString()).ok)
        val after = JSONObject(merged.exportJson())
        assertEquals("kept", after.getString("desktopOnlyKey"))
        assertEquals(1, after.getJSONArray("sermonNotes").length())
    }

    @Test
    fun markdownAndJsonExportsWriteAtomicallyAndValidatePaths() {
        val dir = tempDir()
        val note = sampleNote()
        val mdFile = File(dir, DesktopSermonNotes.markdownFileName(note))
        assertTrue(mdFile.name.endsWith(".md"))
        assertTrue(mdFile.name.contains("The true vine"))
        assertNull(DesktopSermonNotes.writeMarkdown(note, books, mdFile))
        val md = mdFile.readText()
        assertTrue(md.startsWith("# The true vine"))
        assertTrue(md.contains("## Main points\n\n1. Stay in the vine"))
        assertTrue(md.contains("Read John 15:1–11"))

        val jsonFile = File(dir, DesktopSermonNotes.jsonFileName(note))
        assertTrue(jsonFile.name.endsWith(".json"))
        assertNull(DesktopSermonNotes.writeJson(note, jsonFile))
        val root = JSONObject(jsonFile.readText())
        assertEquals("The true vine", root.getString("title"))
        assertEquals(2, root.getJSONArray("entries").length())

        // Export validation mirrors the existing exports.
        assertNotNull(DesktopSermonNotes.writeMarkdown(note, books, File(dir, "missing/sub/file.md")))
        assertNotNull(DesktopSermonNotes.writeJson(note, File(dir, "a-folder").also { it.mkdir() }))
        assertEquals("Sermon note.md", DesktopSermonNotes.markdownFileName(SermonNote()))
        assertFalse(DesktopSermonNotes.markdownFileName(SermonNote(title = "../../etc/passwd")).contains("/"))
    }

    @Test
    fun photosAreCopiedLocallyAndOnlyOwnedCopiesAreRemoved() {
        val root = tempDir()
        val store = DesktopUserStore(File(root, "user.json"))
        val source = File(root, "slide.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val imported = DesktopSermonNotes.importPhoto(source, store)
        assertNotNull(imported)
        val copied = File(imported)
        assertTrue(copied.isFile)
        assertTrue(copied.absolutePath.startsWith(File(root, "sermon-photos").absolutePath))

        // Non-image files are refused.
        val text = File(root, "notes.txt").apply { writeText("hello") }
        assertNull(DesktopSermonNotes.importPhoto(text, store))
        assertNull(DesktopSermonNotes.importPhoto(File(root, "missing.jpg"), store))

        // Removing the attachment deletes the owned copy but never external files.
        assertTrue(DesktopSermonNotes.removeOwnedPhoto(imported, store))
        assertFalse(copied.exists())
        assertTrue(source.exists())
        assertFalse(DesktopSermonNotes.removeOwnedPhoto(source.absolutePath, store))
        assertTrue(source.exists())
    }

    @Test
    fun sharedModelHelpersWorkThroughTheSyncedCopy() {
        val note = SermonNotes.addEntry(SermonNote(title = "Sunday"), SermonNotes.KIND_POINT, "* Grace is free", now = 1)
            .let { SermonNotes.addEntry(it, SermonNotes.KIND_NOTE, "See john 3:16-18", now = 2) }
        assertEquals(SermonNotes.KIND_POINT, note.entries.first().kind)
        assertEquals("Grace is free", note.entries.first().text)
        val range = SermonNotes.chips("Read John 3:16 today", books, null).single()
        assertEquals(
            "Read John 3:16–18 today",
            SermonNotes.setChipRange("Read John 3:16 today", range.start, range.end, range.reference, 18, books, null)
        )
        val backlinks = SermonNotes.backlinks(listOf(note), books)
        assertEquals(listOf("Sunday"), backlinks["43-3-16"])
        assertEquals(listOf("Sunday"), backlinks["43-3-18"])
    }
}
