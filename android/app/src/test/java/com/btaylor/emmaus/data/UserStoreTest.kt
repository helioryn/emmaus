package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class UserStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun savedNotesAndSettingsReloadFromDisk() {
        val file = File(temp.root, "user.json")
        val first = UserStore(file)
        first.saveNote(43, 1, 1, "  In the beginning  ")
        first.setSetting("fontSize", "22")

        assertTrue(first.save())
        val second = UserStore(file)

        assertEquals("In the beginning", second.note(43, 1, 1))
        assertEquals("22", second.setting("fontSize"))
        assertNull(second.readError)
        assertNull(second.saveError)
    }

    @Test
    fun unreadableFileIsKeptAsCopyAndReported() {
        val file = File(temp.root, "user.json")
        file.writeText("{not valid json")

        val store = UserStore(file)

        assertNotNull(store.readError)
        assertTrue(store.readError!!.contains("copy was kept"))
        val copies = temp.root.listFiles { f -> f.name.startsWith("user.json.unreadable-") }.orEmpty()
        assertEquals(1, copies.size)
        assertEquals("{not valid json", copies.single().readText())
        assertNull(store.note(43, 1, 1))
    }

    @Test
    fun dismissingReadErrorClearsIt() {
        val file = File(temp.root, "user.json")
        file.writeText("[")
        val store = UserStore(file)

        store.dismissReadError()

        assertNull(store.readError)
    }

    @Test
    fun failedSaveIsReportedAndRetrySucceedsOnceStorageReturns() {
        val dir = File(temp.root, "missing")
        val file = File(dir, "user.json")
        val store = UserStore(file)

        store.saveNote(43, 1, 1, "Kept in memory")

        assertNotNull(store.saveError)
        assertEquals("Kept in memory", store.note(43, 1, 1))

        dir.mkdirs()
        assertTrue(store.retrySave())

        assertNull(store.saveError)
        assertEquals("Kept in memory", UserStore(file).note(43, 1, 1))
    }

    @Test
    fun importRejectsInvalidJsonWithoutTouchingData() {
        val store = UserStore(File(temp.root, "user.json"))
        store.saveNote(43, 1, 1, "Mine")

        assertFalse(store.importJson("definitely not json"))

        assertEquals("Mine", store.note(43, 1, 1))
        assertNull(store.saveError)
    }

    @Test
    fun importRestoresExportedNotes() {
        val source = UserStore(File(temp.root, "source.json"))
        source.saveNote(43, 1, 1, "From backup")
        val backup = source.exportJson()

        val target = UserStore(File(temp.root, "target.json"))

        assertTrue(target.importJson(backup))
        assertEquals("From backup", target.note(43, 1, 1))
    }

    @Test
    fun tagsPersistAndReloadFromDisk() {
        val file = File(temp.root, "user.json")
        val first = UserStore(file)
        first.saveNote(43, 1, 1, "A note")
        assertTrue(first.addTag(43, 1, 1, " Prayer "))
        assertTrue(first.addTag(43, 1, 1, "grace"))

        val second = UserStore(file)

        assertEquals(listOf("grace", "prayer"), second.tags(43, 1, 1))
    }

    @Test
    fun duplicateAndBlankTagsAreIgnored() {
        val store = UserStore(File(temp.root, "user.json"))
        store.addTag(43, 1, 1, "grace")

        assertFalse(store.addTag(43, 1, 1, "GRACE"))
        assertFalse(store.addTag(43, 1, 1, "   "))
        assertEquals(listOf("grace"), store.tags(43, 1, 1))
    }

    @Test
    fun removingTheLastTagForgetsTheVerse() {
        val store = UserStore(File(temp.root, "user.json"))
        store.addTag(43, 1, 1, "grace")

        store.removeTag(43, 1, 1, "grace")

        assertTrue(store.tags(43, 1, 1).isEmpty())
        assertTrue(store.allTags.isEmpty())
    }

    @Test
    fun allTagsAreUniqueAndSorted() {
        val store = UserStore(File(temp.root, "user.json"))
        store.addTag(43, 1, 1, "prayer")
        store.addTag(43, 1, 2, "grace")
        store.addTag(45, 8, 28, "prayer")

        assertEquals(listOf("grace", "prayer"), store.allTags)
    }

    @Test
    fun exportAndImportKeepTags() {
        val source = UserStore(File(temp.root, "source.json"))
        source.saveNote(43, 1, 1, "From backup")
        source.addTag(43, 1, 1, "grace")

        val target = UserStore(File(temp.root, "target.json"))
        assertTrue(target.importJson(source.exportJson()))

        assertEquals(listOf("grace"), target.tags(43, 1, 1))
    }

    @Test
    fun notesMentioningFindsOtherNotesByReference() {
        val store = UserStore(File(temp.root, "user.json"))
        store.saveNote(43, 3, 16, "God so loved the world")
        store.saveNote(45, 5, 8, "Compare John 3:16 with Romans 5:8")
        store.saveNote(43, 3, 17, "Not this one")

        val mentions = store.notesMentioning("John 3:16", 43, 3, 16)

        assertEquals(1, mentions.size)
        assertEquals(45, mentions.single().book)
        assertEquals("Compare John 3:16 with Romans 5:8", mentions.single().body)
    }

    @Test
    fun notesMentioningSkipsShortReferences() {
        val store = UserStore(File(temp.root, "user.json"))
        store.saveNote(43, 3, 16, "God so loved the world")

        assertTrue(store.notesMentioning("Jhn", 1, 1, 1).isEmpty())
    }

    @Test
    fun activityDaysPowerTheRhythmCard() {
        val store = UserStore(File(temp.root, "user.json"))
        val today = LocalDate.now()
        store.activityDays[today.toString()] = 1L
        store.activityDays[today.minusDays(3).toString()] = 1L

        assertEquals(2, store.readingDaysTotal)
        val thisYear = listOf(today, today.minusDays(3)).count { it.year == today.year }
        assertEquals(thisYear, store.readingDaysThisYear)
        assertTrue(store.didRead(today))
        assertFalse(store.didRead(today.minusDays(1)))

        val recent = store.recentActivityDays(4)
        assertEquals(4, recent.size)
        assertEquals(today, recent.last().date)
        assertTrue(recent.last().read)
        assertFalse(recent[recent.size - 2].read)
        assertTrue(recent.first().read)

        assertEquals(0, store.appOpens)
        store.recordAppOpen()
        store.recordAppOpen()
        assertEquals(2, store.appOpens)
    }

    @Test
    fun readingPositionDefaultsToNull() {
        val file = File(temp.root, "user.json")
        val store = UserStore(file)
        assertNull(store.readingPosition(43, 1))
    }

    @Test
    fun readingPositionRoundTripsThroughSetSetting() {
        val file = File(temp.root, "user.json")
        val first = UserStore(file)
        first.setReadingPosition(43, 1, 7, 120)
        assertTrue(first.save())
        val second = UserStore(file)
        assertEquals(7 to 120, second.readingPosition(43, 1))
    }

    @Test
    fun readingPositionSurvivesRestartAndIsPerChapter() {
        val file = File(temp.root, "user.json")
        val store = UserStore(file)
        store.setReadingPosition(1, 1, 3, 40)
        store.setReadingPosition(1, 2, 0, 0)
        assertNull(store.readingPosition(43, 1))
        assertEquals(3 to 40, store.readingPosition(1, 1))
        assertEquals(0 to 0, store.readingPosition(1, 2))
    }
}
