package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.refLabel
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopNotesTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-notes-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(43, "John", "John", "NT", "Gospel", 21),
        Book(45, "Romans", "Romans", "NT", "Epistle", 16)
    )

    private fun label(note: BookNote): String =
        refLabel(books.firstOrNull { it.id == note.book }, note.chapter, note.verse)

    @Test
    fun notesHighlightsBookmarksPersistInAndroidShapedJson() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "  For God so loved the world  ")
        assertTrue(store.addTag(43, 3, 16, "  LOVE "))
        assertFalse(store.addTag(43, 3, 16, "love"))
        assertTrue(store.addTag(43, 3, 16, "grace"))
        store.setHighlight(43, 3, 16, 2)
        store.toggleBookmark(43, 3, 16)
        store.recordRead(43, 3)
        store.setSetting("journeyView", "garden")
        store.addSearchHistory("love")

        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertNull(reopened.saveError)
        assertEquals("For God so loved the world", reopened.note(43, 3, 16))
        assertTrue((reopened.noteTimes["43-3-16"] ?: 0L) > 0L)
        assertEquals(listOf("grace", "love"), reopened.tags(43, 3, 16))
        assertEquals(listOf("grace", "love"), reopened.allTags)
        assertEquals(2, reopened.highlight(43, 3, 16))
        assertTrue(reopened.isBookmarked(43, 3, 16))
        assertEquals("garden", reopened.setting("journeyView"))
        assertEquals(listOf("love"), reopened.recentSearches())
        assertTrue("43-3" in reopened.history)
        assertFalse(File(file.parentFile, "user.json.tmp").exists())

        val json = JSONObject(file.readText())
        assertEquals("For God so loved the world", json.getJSONObject("notes").getString("43-3-16"))
        assertTrue(json.getJSONObject("noteTimes").getLong("43-3-16") > 0L)
        assertEquals(2, json.getJSONObject("highlights").getInt("43-3-16"))
        assertTrue(json.getJSONObject("bookmarks").getBoolean("43-3-16"))
        val tags = json.getJSONObject("noteTags").getJSONArray("43-3-16")
        assertEquals(listOf("grace", "love"), (0 until tags.length()).map { tags.getString(it) })
    }

    @Test
    fun loadsAndroidUserJsonAndOlderDesktopJson() {
        val file = tempFile()
        file.writeText(
            """
            {
              "notes": {"43-3-16": "Android note"},
              "noteTimes": {"43-3-16": 1700000000000},
              "highlights": {"45-5-8": 1},
              "bookmarks": {"19-23-1": true},
              "noteTags": {"43-3-16": ["Grace", " cross ", "grace", ""]},
              "settings": {"translation": "KJV"},
              "history": {"43-3": 1700000000000},
              "searchHistory": ["psalm 23"],
              "threads": [],
              "pathProgress": {"road:0": true}
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        assertNull(store.readError)
        assertEquals("Android note", store.note(43, 3, 16))
        assertEquals(1700000000000L, store.noteTimes["43-3-16"])
        assertEquals(1, store.highlight(45, 5, 8))
        assertTrue(store.isBookmarked(19, 23, 1))
        assertEquals(listOf("cross", "grace"), store.tags(43, 3, 16))
        assertEquals("KJV", store.setting("translation"))
        assertEquals(listOf("psalm 23"), store.recentSearches())
        assertTrue(store.isPathStopDone("road", 0))

        val oldFile = tempFile()
        oldFile.writeText(
            """
            {
              "settings": {"journeyView": "garden"},
              "searchHistory": ["grace"],
              "activityDays": {"2026-12-17": 1}
            }
            """.trimIndent()
        )
        val old = DesktopUserStore(oldFile)
        assertNull(old.readError)
        assertTrue(old.notes.isEmpty())
        assertTrue(old.highlights.isEmpty())
        assertTrue(old.bookmarks.isEmpty())
        assertEquals("garden", old.setting("journeyView"))
        assertEquals(listOf("grace"), old.recentSearches())
        assertEquals(1, old.readingDaysTotal)
    }

    @Test
    fun corruptJsonKeepsCopyAndStartsFresh() {
        val file = tempFile()
        file.writeText("{ this is not json")
        val store = DesktopUserStore(file)
        assertNotNull(store.readError)
        assertTrue(store.notes.isEmpty())
        val copies = file.parentFile.listFiles()
            .orEmpty()
            .filter { it.name.startsWith("user.json.unreadable-") }
        assertEquals(1, copies.size)
        assertEquals("{ this is not json", copies.single().readText())

        store.saveNote(43, 3, 16, "Fresh note")
        assertNull(store.saveError)
        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertEquals("Fresh note", reopened.note(43, 3, 16))
    }

    @Test
    fun notesCrudAndTagsSurviveClearedBody() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "first")
        val firstTime = store.noteTimes["43-3-16"]
        assertNotNull(firstTime)
        store.saveNote(43, 3, 16, "second")
        assertEquals("second", store.note(43, 3, 16))
        assertTrue((store.noteTimes["43-3-16"] ?: 0L) >= firstTime)

        store.addTag(43, 3, 16, "grace")
        store.addTag(43, 3, 16, "love")
        store.saveNote(43, 3, 16, "   ")
        assertNull(store.note(43, 3, 16))
        assertNull(store.noteTimes["43-3-16"])
        assertEquals(listOf("grace", "love"), store.tags(43, 3, 16))
        assertTrue(store.notes.isEmpty())

        store.setTags(43, 3, 16, listOf("Faith", " faith ", "Hope", ""))
        assertEquals(listOf("faith", "hope"), store.tags(43, 3, 16))
        store.removeTag(43, 3, 16, "faith")
        assertEquals(listOf("hope"), store.tags(43, 3, 16))
        store.removeTag(43, 3, 16, "hope")
        assertTrue(store.tags(43, 3, 16).isEmpty())
        assertTrue(store.allTags.isEmpty())

        store.setTags(43, 3, 16, listOf("a", "b"))
        store.saveNote(43, 3, 16, "kept")
        store.deleteNote(43, 3, 16)
        assertNull(store.note(43, 3, 16))
        assertEquals(listOf("a", "b"), DesktopUserStore(file).tags(43, 3, 16))
    }

    @Test
    fun highlightsAndBookmarksCrudPersist() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.setHighlight(43, 3, 16, 0)
        assertEquals(0, store.highlight(43, 3, 16))
        store.setHighlight(43, 3, 16, 4)
        assertEquals(4, store.highlight(43, 3, 16))
        assertEquals(4, DesktopUserStore(file).highlight(43, 3, 16))

        store.setHighlight(43, 3, 16, null)
        assertNull(store.highlight(43, 3, 16))
        assertNull(DesktopUserStore(file).highlight(43, 3, 16))

        store.setBookmark(43, 3, 16, true)
        assertTrue(store.isBookmarked(43, 3, 16))
        assertTrue(DesktopUserStore(file).isBookmarked(43, 3, 16))
        assertFalse(store.toggleBookmark(43, 3, 16))
        assertFalse(store.isBookmarked(43, 3, 16))
        assertTrue(store.toggleBookmark(43, 3, 16))
        assertTrue(store.chapterHasMarks(43, 3))
        store.setBookmark(43, 3, 16, false)
        assertFalse(store.chapterHasMarks(43, 3))
    }

    @Test
    fun noteSearchAndBacklinksUseSharedSemantics() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "God loved the world; see John 3:16.")
        store.saveNote(45, 5, 8, "Christ died for us; John 3:16 again.")
        store.saveNote(45, 5, 9, "Short")

        assertEquals(1, store.notesMatching("loved").size)
        assertEquals("God loved the world; see John 3:16.", store.notesMatching("loved").single().body)
        assertTrue(store.notesMatching("l").isEmpty())

        val mentions = store.notesMentioning("John 3:16", 43, 3, 16)
        assertEquals(1, mentions.size)
        assertEquals(45, mentions.single().book)
        assertEquals(5, mentions.single().chapter)
        assertEquals(8, mentions.single().verse)
        assertTrue(store.notesMentioning("Jo", 43, 3, 16).isEmpty())

        for (i in 1..6) store.saveNote(43, 3, 20 + i, "Another mention of John 3:16")
        assertEquals(5, store.notesMentioning("John 3:16", 43, 3, 16, limit = 5).size)
        assertEquals(7, store.notesMentioning("John 3:16", 43, 3, 16, limit = 20).size)
        assertEquals(7, store.mentionCount("John 3:16", 43, 3, 16))
        assertEquals(7, store.notesMentioning("John 3:16", 43, 3, 16, limit = Int.MAX_VALUE).size)
    }

    @Test
    fun saveNoteWithTagsIncludesPendingTagAndNormalizesUnicode() {
        assertEquals(listOf("grace", "étude"), DesktopVerseActions.mergePendingTag(listOf("grace"), "  ÉTUDE "))
        assertEquals(listOf("grace"), DesktopVerseActions.mergePendingTag(listOf("grace"), "  GRACE "))
        assertEquals(listOf("grace"), DesktopVerseActions.mergePendingTag(listOf("grace"), "   "))

        val file = tempFile()
        val store = DesktopUserStore(file)
        val tags = DesktopVerseActions.mergePendingTag(emptyList(), "  ÉTUDE ")
        store.saveNoteWithTags(43, 3, 16, "Body", tags)
        val reopened = DesktopUserStore(file)
        assertEquals("Body", reopened.note(43, 3, 16))
        assertEquals(listOf("étude"), reopened.tags(43, 3, 16))
        assertFalse(reopened.addTag(43, 3, 16, "ÉTUDE"))
        assertTrue(reopened.addTag(43, 3, 16, "ΑΓΑΠΗ"))
        assertEquals(listOf("étude", "αγαπη"), reopened.tags(43, 3, 16))

        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(listOf("iman"), DesktopVerseActions.mergePendingTag(emptyList(), "  IMAN "))
            val turkishFile = tempFile()
            val turkish = DesktopUserStore(turkishFile)
            turkish.setTags(43, 3, 16, listOf("IMAN"))
            assertEquals(listOf("iman"), turkish.tags(43, 3, 16))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun invalidHighlightIndicesIgnoredOnLoadAndSet() {
        val file = tempFile()
        file.writeText(
            """
            {"highlights": {"43-3-16": 99, "43-3-17": 2, "43-3-18": -1}}
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        assertNull(store.highlight(43, 3, 16))
        assertEquals(2, store.highlight(43, 3, 17))
        assertNull(store.highlight(43, 3, 18))

        store.setHighlight(43, 3, 17, 99)
        assertEquals(2, store.highlight(43, 3, 17))
        store.setHighlight(43, 3, 16, -1)
        assertNull(store.highlight(43, 3, 16))
        store.setHighlight(43, 3, 16, 4)
        assertEquals(4, store.highlight(43, 3, 16))

        val saved = JSONObject(file.readText()).getJSONObject("highlights")
        assertEquals(4, saved.getInt("43-3-16"))
        assertEquals(2, saved.getInt("43-3-17"))
        assertFalse(saved.has("43-3-18"))
    }

    @Test
    fun preservesUnknownTopLevelKeysWhenSaving() {
        val file = tempFile()
        file.writeText(
            """
            {
              "notes": {},
              "planDays": {"psalms90:0": 123},
              "sermons": [{"id": "s1", "title": "x"}],
              "events": {"wordStudies": 2},
              "custom": {"nested": [1, 2, 3]}
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "New")
        store.addTag(43, 3, 16, "grace")
        store.setHighlight(43, 3, 16, 2)
        store.setBookmark(43, 3, 16, true)

        val json = JSONObject(file.readText())
        assertEquals(123L, json.getJSONObject("planDays").getLong("psalms90:0"))
        assertEquals("s1", json.getJSONArray("sermons").getJSONObject(0).getString("id"))
        assertEquals(2, json.getJSONObject("events").getInt("wordStudies"))
        assertEquals(3, json.getJSONObject("custom").getJSONArray("nested").length())
        assertEquals("New", json.getJSONObject("notes").getString("43-3-16"))

        val reopened = DesktopUserStore(file)
        reopened.setSetting("theme", "night")
        val again = JSONObject(file.readText())
        assertEquals(123L, again.getJSONObject("planDays").getLong("psalms90:0"))
        assertEquals(2, again.getJSONObject("events").getInt("wordStudies"))
    }

    @Test
    fun storageNoticePriorityAndDismissSemantics() {
        assertNull(DesktopStorageNotice.from(null, null))
        val read = DesktopStorageNotice.from("read failed", null)
        assertEquals(StorageNoticeAction.DISMISS_READ_ERROR, read?.action)
        val save = DesktopStorageNotice.from("read failed", "save failed")
        assertEquals("save failed", save?.message)
        assertEquals(StorageNoticeAction.RETRY, save?.action)

        val file = tempFile()
        file.writeText("{bad")
        val store = DesktopUserStore(file)
        assertNotNull(store.readError)
        assertEquals(
            StorageNoticeAction.DISMISS_READ_ERROR,
            DesktopStorageNotice.from(store.readError, store.saveError)?.action
        )
        store.dismissReadError()
        assertNull(store.readError)
        assertNull(DesktopStorageNotice.from(store.readError, store.saveError))
    }

    @Test
    fun saveErrorSetThenRetrySucceeds() {
        val dir = Files.createTempDirectory("emmaus-desktop-save-error").toFile().also { tempDirs += it }
        val blocker = File(dir, "blocker")
        blocker.writeText("not a folder")
        val file = File(blocker, "user.json")
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "Keep me")
        assertNotNull(store.saveError)
        assertEquals("Keep me", store.note(43, 3, 16))
        assertEquals(
            StorageNoticeAction.RETRY,
            DesktopStorageNotice.from(store.readError, store.saveError)?.action
        )

        blocker.delete()
        assertTrue(blocker.mkdirs())
        assertTrue(store.retrySave())
        assertNull(store.saveError)
        assertEquals("Keep me", DesktopUserStore(file).note(43, 3, 16))
    }

    @Test
    fun notebookSearchFiltersNotesTagsAndReferencesAndResolvesJumps() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "For God so loved")
        store.addTag(43, 3, 16, "grace")
        store.saveNote(45, 5, 8, "While we were yet sinners")

        val notes = store.notesInBookAll()
        fun filtered(query: String, tag: String? = null): List<BookNote> {
            val parsed = NotebookSearch.parseReference(query, books)
            return notes.filter { note ->
                val tagged = tag == null || store.tags(note.book, note.chapter, note.verse).contains(tag)
                tagged && NotebookSearch.noteMatches(note, label(note), query, parsed)
            }
        }

        assertEquals(1, filtered("loved").size)
        assertEquals(1, filtered("john3:16").size)
        assertEquals(1, filtered("John 3:16").size)
        assertEquals(1, filtered("Romans 5").size)
        assertEquals(1, filtered("Romans 5:8").size)
        assertTrue(filtered("John 3:99").isEmpty())
        assertTrue(filtered("zzz").isEmpty())
        assertEquals(1, filtered("", "grace").size)
        assertTrue(filtered("", "peace").isEmpty())

        assertEquals(Triple(43, 3, 16), store.parseKey("43-3-16"))
        assertNull(store.parseKey("bad-key"))
        val jump = NotebookSearch.parseReference("John 3:16", books)
        assertEquals(Triple(43, 3, 16), jump)
        val chapterJump = NotebookSearch.parseReference("Romans 5", books)
        assertEquals(Triple(45, 5, 0), chapterJump)

        assertEquals(
            listOf("19-1-1", "43-3-2", "43-3-16", "45-5-8"),
            NotebookSearch.sortedKeys(store, listOf("45-5-8", "43-3-16", "43-3-2", "19-1-1"))
        )
    }

    @Test
    fun milestonesUseRealNotesHighlightsAndBookmarksCounts() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.updateBooks(books)
        store.recordRead(43, 3)
        store.refreshMilestones(books)
        assertFalse("first_note" in store.earnedMilestoneIds())
        assertEquals(0, store.snapshot(books).notes)

        store.saveNote(43, 3, 16, "A note")
        assertTrue("first_note" in store.earnedMilestoneIds())
        assertTrue(store.celebrationQueue.any { it.id == "first_note" })
        assertEquals(1, store.snapshot(books).notes)

        store.setHighlight(43, 3, 16, 1)
        assertTrue("first_highlight" in store.earnedMilestoneIds())
        assertEquals(1, store.snapshot(books).highlights)

        store.toggleBookmark(43, 3, 16)
        assertTrue("first_bookmark" in store.earnedMilestoneIds())
        assertEquals(1, store.snapshot(books).bookmarks)

        for (i in 1..10) store.saveNote(43, 4, i, "note $i")
        assertTrue("scribe_10" in store.earnedMilestoneIds())
        store.deleteNote(43, 4, 1)
        assertEquals(10, store.snapshot(books).notes)
    }

    @Test
    fun copyTextAndHighlightPaletteMatchAndroid() {
        assertEquals(
            "John 3:16 · Berean Standard Bible\nFor God so loved the world",
            DesktopVerseActions.copyText("John 3:16", "Berean Standard Bible", "For God so loved the world")
        )
        assertEquals(DesktopHighlights.COUNT, DesktopHighlights.colors(false).size)
        assertEquals(DesktopHighlights.COUNT, DesktopHighlights.colors(true).size)
        assertEquals(listOf("amber", "rose", "sage", "sky", "lilac"), DesktopHighlights.names)
        assertNull(DesktopHighlights.color(false, null))
        assertNull(DesktopHighlights.color(false, 99))
        assertNull(DesktopHighlights.color(true, -1))
        assertEquals(DesktopHighlights.light[2], DesktopHighlights.color(false, 2))
        assertEquals(DesktopHighlights.dark.last(), DesktopHighlights.color(true, 4))
        assertEquals("sage", DesktopHighlights.name(2))
    }
}
