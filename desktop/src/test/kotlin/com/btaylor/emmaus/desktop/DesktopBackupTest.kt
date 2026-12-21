package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.TrailLocation
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopBackupTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(name: String = "user.json"): File {
        val dir = Files.createTempDirectory("emmaus-desktop-backup-test").toFile().also { tempDirs += it }
        return File(dir, name)
    }

    private val books = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Poetry", 150),
        Book(43, "John", "John", "NT", "Gospel", 21)
    )

    private fun populatedSource(): Pair<File, DesktopUserStore> {
        val file = tempFile()
        file.writeText(
            """
            {
              "events": {"wordStudies": 2},
              "customUnknown": {"nested": [1, 2, 3]}
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        store.saveNoteWithTags(43, 3, 16, "For God so loved the world", listOf("love", "grace"))
        store.setHighlight(43, 3, 16, 2)
        store.setBookmark(19, 23, 1, true)
        store.recordRead(43, 3)
        store.setPlanDay("bible-year", 1, true)
        store.setSetting("theme", "night")
        store.setSetting("translation", "KJV")
        store.setSetting("apiKey", "do-not-export")
        store.followLocation(TrailLocation(43, 3, 16))
        store.addSearchHistory("love")
        store.saveSermon(Sermon(title = "Grace", reference = "John 3:16", bigIdea = "Love"))
        store.setPathStop(GuidedPaths.all.first().id, 0, true)
        store.refreshMilestones(books)
        return file to store
    }

    @Test
    fun exportJsonHasAndroidShapedKeysAndFiltersSecretSettings() {
        val (_, store) = populatedSource()
        val exported = store.exportJson()
        val root = JSONObject(exported)
        val expectedKeys = setOf(
            "notes", "noteTimes", "highlights", "bookmarks", "noteTags",
            "history", "activityDays", "translationsUsed", "planDays",
            "threads", "activeThreadId", "milestones", "milestoneSeen",
            "pathProgress", "settings", "searchHistory", "sermons"
        )
        for (key in expectedKeys) assertTrue(root.has(key), "missing key $key")
        assertEquals("For God so loved the world", root.getJSONObject("notes").getString("43-3-16"))
        assertEquals(2, root.getJSONObject("highlights").getInt("43-3-16"))
        assertTrue(root.getJSONObject("bookmarks").getBoolean("19-23-1"))
        assertEquals("bible-year:1", root.getJSONObject("planDays").keys().asSequence().single())
        assertEquals("grace", root.getJSONObject("noteTags").getJSONArray("43-3-16").getString(0))
        assertEquals("Grace", root.getJSONArray("sermons").getJSONObject(0).getString("title"))
        assertEquals("night", root.getJSONObject("settings").getString("theme"))
        assertFalse(root.getJSONObject("settings").has("apiKey"))
        assertTrue(root.has("events"))
        assertTrue(root.has("customUnknown"))
        assertTrue(exported.contains("\n  \"notes\""), "backup is pretty-printed")
    }

    @Test
    fun importReplacesDataKeepsSafetyBackupAndPreservesUnknownKeys() {
        val (_, source) = populatedSource()
        val backupText = source.exportJson()

        val targetFile = tempFile()
        targetFile.writeText(
            """
            {
              "currentOnly": {"v": 1},
              "notes": {"1-1-1": "Old note"}
            }
            """.trimIndent()
        )
        val target = DesktopUserStore(targetFile)
        assertEquals("Old note", target.note(1, 1, 1))

        val result = target.importJson(backupText)
        assertTrue(result.ok, result.message)
        val safety = assertNotNull(result.safetyBackup)
        assertTrue(safety.exists())
        assertTrue(safety.name.startsWith("user.json.pre-import-"))
        val old = JSONObject(safety.readText())
        assertEquals("Old note", old.getJSONObject("notes").getString("1-1-1"))

        assertEquals("For God so loved the world", target.note(43, 3, 16))
        assertNull(target.note(1, 1, 1))
        assertEquals(listOf("grace", "love"), target.tags(43, 3, 16))
        assertEquals(2, target.highlight(43, 3, 16))
        assertTrue(target.isBookmarked(19, 23, 1))
        assertTrue(target.isPlanDayDone("bible-year", 1))
        assertEquals("night", target.setting("theme"))
        assertEquals("KJV", target.setting("translation"))
        assertEquals("", target.setting("apiKey"))
        assertEquals("love", target.recentSearches().single())
        assertEquals("Grace", target.sermon(target.sermons.single().id)?.title)
        assertEquals(1, target.history.size)
        assertTrue(target.isPathStopDone(GuidedPaths.all.first().id, 0))
        assertEquals("t", target.activeThread?.id?.take(1))
        assertEquals(1, target.threads.size)

        // Reopened from disk, same data and unknown keys from both files survive.
        val reopened = DesktopUserStore(targetFile)
        assertNull(reopened.readError)
        assertEquals("For God so loved the world", reopened.note(43, 3, 16))
        assertEquals("Grace", reopened.sermons.single().title)
        val root = JSONObject(targetFile.readText())
        assertEquals(2, root.getJSONObject("events").getInt("wordStudies"))
        assertEquals(3, root.getJSONObject("customUnknown").getJSONArray("nested").length())
        assertEquals(1, root.getJSONObject("currentOnly").getInt("v"))
        assertFalse(root.getJSONObject("settings").has("apiKey"))
        // Unknown current keys keep surviving later saves.
        reopened.setSetting("theme", "sepia")
        val rewritten = JSONObject(targetFile.readText())
        assertEquals(1, rewritten.getJSONObject("currentOnly").getInt("v"))
        assertEquals(2, rewritten.getJSONObject("events").getInt("wordStudies"))
    }

    @Test
    fun importIntoMissingFileNeedsNoSafetyBackup() {
        val file = tempFile("fresh.json")
        val store = DesktopUserStore(file)
        assertNull(store.readError)
        val result = store.importJson("""{"notes":{"43-3-16":"Imported"}}""")
        assertTrue(result.ok, result.message)
        assertNull(result.safetyBackup)
        assertEquals("Backup imported.", result.message)
        assertEquals("Imported", store.note(43, 3, 16))
        assertEquals("Imported", DesktopUserStore(file).note(43, 3, 16))
    }

    @Test
    fun corruptAndInvalidImportsNeverDestroyExistingData() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "Keep me")
        store.setBookmark(19, 23, 1, true)
        val before = file.readText()

        val invalids = listOf(
            "" to "empty",
            "   " to "empty",
            "{ not json" to "not valid JSON",
            "[]" to "not valid JSON",
            """{"foo":1}""" to "does not look like an Emmaus backup",
            """{"notes":"oops"}""" to "\"notes\" should be an object",
            """{"planDays":[]}""" to "\"planDays\" should be an object",
            """{"sermons":{}}""" to "\"sermons\" should be a list",
            """{"threads":"oops"}""" to "\"threads\" should be a list",
            """{"activeThreadId":42}""" to "\"activeThreadId\" should be text",
            """{"notes":{"43-3-16":"Replaced"},"bookmarks":"oops"}""" to "\"bookmarks\" should be an object"
        )
        for ((text, fragment) in invalids) {
            val result = store.importJson(text)
            assertFalse(result.ok, "expected invalid: $text")
            assertTrue(result.message.contains(fragment), "message was: ${result.message}")
            assertNull(result.safetyBackup)
            assertEquals(before, file.readText())
            assertEquals("Keep me", store.note(43, 3, 16))
            assertTrue(store.isBookmarked(19, 23, 1))
        }
        val safetyCopies = file.parentFile.listFiles().orEmpty()
            .filter { it.name.contains(".pre-import-") }
        assertTrue(safetyCopies.isEmpty(), "invalid imports should not write backups: $safetyCopies")
    }

    @Test
    fun partialImportReplacesKnownSectionsAndKeepsUnknownKeys() {
        val file = tempFile()
        file.writeText("""{"currentOnly":{"v":1},"notes":{"1-1-1":"Old"}}""")
        val store = DesktopUserStore(file)
        store.setBookmark(19, 23, 1, true)
        store.setHighlight(1, 1, 1, 0)
        store.setPlanDay("bible-year", 1, true)
        store.setSetting("theme", "night")

        val result = store.importJson(
            """{"notes":{"43-3-16":"Imported"},"backupUnknown":[1,2],"events":{"wordStudies":4}}"""
        )
        assertTrue(result.ok, result.message)
        assertEquals("Imported", store.note(43, 3, 16))
        assertNull(store.note(1, 1, 1))
        assertFalse(store.isBookmarked(19, 23, 1))
        assertNull(store.highlight(1, 1, 1))
        assertFalse(store.isPlanDayDone("bible-year", 1))
        assertEquals("", store.setting("theme"))
        val root = JSONObject(file.readText())
        assertTrue(root.has("backupUnknown"))
        assertEquals(4, root.getJSONObject("events").getInt("wordStudies"))
        assertEquals(1, root.getJSONObject("currentOnly").getInt("v"))
    }

    @Test
    fun importingOverCorruptFileKeepsCorruptCopyAndClearsReadError() {
        val file = tempFile()
        file.writeText("{ broken")
        val store = DesktopUserStore(file)
        assertNotNull(store.readError)
        val corruptCopy = file.parentFile.listFiles().orEmpty()
            .firstOrNull { it.name.startsWith("user.json.unreadable-") }
        assertNotNull(corruptCopy)
        assertEquals("{ broken", corruptCopy.readText())

        val result = store.importJson("""{"notes":{"43-3-16":"Restored"}}""")
        assertTrue(result.ok, result.message)
        assertNull(store.readError)
        assertNull(store.saveError)
        assertEquals("Restored", store.note(43, 3, 16))
        val safety = assertNotNull(result.safetyBackup)
        val safetyJson = JSONObject(safety.readText())
        assertEquals(0, safetyJson.getJSONObject("notes").length())
        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertEquals("Restored", reopened.note(43, 3, 16))
    }

    @Test
    fun safetyCopySerialisesUnsavedInMemoryEdits() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "Saved on disk")
        val diskBefore = file.readText()
        val parent = file.absoluteFile.parentFile!!
        if (parent.setWritable(false)) {
            try {
                store.saveNote(43, 3, 16, "Edited only in memory")
                assertNotNull(store.saveError)
            } finally {
                parent.setWritable(true)
            }
            assertEquals(diskBefore, file.readText())
        } else {
            // Windows has no read-only directory attribute (setWritable on a
            // folder returns false); keep an unsaved edit in memory instead.
            store.notes["43-3-16"] = "Edited only in memory"
        }

        val result = store.importJson("""{"notes":{"43-3-16":"From backup"}}""")
        assertTrue(result.ok, result.message)
        val safety = assertNotNull(result.safetyBackup)
        val safetyJson = JSONObject(safety.readText())
        assertEquals(
            "Edited only in memory",
            safetyJson.getJSONObject("notes").getString("43-3-16")
        )
        assertEquals("From backup", store.note(43, 3, 16))
    }

    @Test
    fun safetyCopyIsWrittenWhenOnlyMemoryHasDataAndNoFileExistsYet() {
        val file = tempFile("fresh.json")
        val store = DesktopUserStore(file)
        store.notes["43-3-16"] = "In memory"
        store.noteTimes["43-3-16"] = 1L
        assertFalse(file.exists())

        val result = store.importJson("""{"notes":{"43-3-16":"Imported"}}""")
        assertTrue(result.ok, result.message)
        val safety = assertNotNull(result.safetyBackup)
        assertTrue(safety.exists())
        assertEquals(
            "In memory",
            JSONObject(safety.readText()).getJSONObject("notes").getString("43-3-16")
        )
        assertEquals("Imported", store.note(43, 3, 16))
    }

    @Test
    fun safetyBackupFailureAbortsWithoutChangingData() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.saveNote(43, 3, 16, "Old")
        val before = file.readText()
        val parent = file.absoluteFile.parentFile!!
        // POSIX only: Windows has no read-only directory attribute, so
        // setWritable(false) on a folder returns false and cannot force a
        // failed safety-copy write here.
        if (!parent.setWritable(false)) return
        try {
            val result = store.importJson("""{"notes":{"43-3-16":"Should not land"}}""")
            assertFalse(result.ok)
            assertTrue(result.message.contains("safety copy"), result.message)
            assertEquals(before, file.readText())
            assertEquals("Old", store.note(43, 3, 16))
        } finally {
            parent.setWritable(true)
        }
    }

    @Test
    fun parseSummaryAndExportableSettings() {
        val (_, store) = populatedSource()
        val parsed = DesktopBackup.parse(store.exportJson())
        if (parsed !is BackupParse.Valid) throw AssertionError("$parsed")
        val summary = parsed.summary
        assertEquals(1, summary.notes)
        assertEquals(1, summary.highlights)
        assertEquals(1, summary.bookmarks)
        assertEquals(1, summary.planDays)
        assertEquals(1, summary.sermons)
        assertEquals(1, summary.threads)
        assertEquals(1, summary.history)
        assertTrue(summary.line().contains("1 note, 1 highlight, 1 bookmark, 1 plan day, 1 sermon, 1 thread"))

        assertEquals(
            mapOf("theme" to "night", "safeKey" to "ok"),
            DesktopBackup.exportableSettings(
                mapOf(
                    "theme" to "night",
                    "apiKey" to "x",
                    "client-secret" to "x",
                    "AccessToken" to "x",
                    "dbPassword" to "x",
                    "safeKey" to "ok"
                )
            )
        )
        assertEquals(
            "Emmaus-backup-2026-12-17.json",
            DesktopBackup.fileName(LocalDate.of(2026, 12, 17))
        )
        assertEquals(
            "user.json.pre-import-123",
            DesktopBackup.safetyBackup(File("/tmp/data/user.json"), 123L).name
        )
    }
}
