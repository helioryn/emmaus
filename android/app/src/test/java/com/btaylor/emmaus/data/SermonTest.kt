package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class SermonTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun scaffoldUsesTheTemplateShape() {
        val sermon = SermonTemplate.EXPOSITORY.scaffold("John 15:1-11", LocalDate.of(2026, 12, 24))
        assertEquals("expository", sermon.template)
        assertEquals("John 15:1-11", sermon.reference)
        assertEquals("2026-12-24", sermon.dateISO)
        assertEquals(3, sermon.points.size)
        assertEquals("The text in context", sermon.points.first().heading)
    }

    @Test
    fun wordStatsCountTheWholeDraft() {
        val sermon = Sermon(
            title = "One two",
            bigIdea = "three four five",
            points = listOf(SermonPoint(heading = "six", notes = "seven eight"))
        )
        assertEquals(8 to 1, SermonBuilder.wordStats(sermon))
    }

    @Test
    fun markdownCarriesTheSectionsAndOutline() {
        val sermon = Sermon(
            title = "The true vine",
            reference = "John 15:1-11",
            bigIdea = "Stay in Christ.",
            points = listOf(
                SermonPoint(heading = "The vine", reference = "John 15:1", notes = "He is the vine."),
                SermonPoint(heading = "", notes = "A branch bears fruit.")
            )
        )
        val md = SermonBuilder.markdown(sermon, "BSB")
        assertTrue(md.startsWith("# The true vine"))
        assertTrue(md.contains("**Text:** John 15:1-11 · BSB"))
        assertTrue(md.contains("## Big idea\n\nStay in Christ."))
        assertTrue(md.contains("### 1. The vine"))
        assertTrue(md.contains("### 2. Point 2"))
    }

    @Test
    fun jsonRoundTripsEveryField() {
        val original = SermonTemplate.FUNERAL.scaffold("Psalm 23").copy(
            title = "At the graveside",
            series = "Hope",
            context = "A family in grief",
            status = "ready",
            updated = 42.0
        )
        val restored = SermonBuilder.fromJson(SermonBuilder.toJson(original))
        assertNotNull(restored)
        assertEquals(original, restored)
    }

    @Test
    fun sermonsPersistAndReloadFromDisk() {
        val file = File(temp.root, "user.json")
        val first = UserStore(file)
        val saved = first.saveSermon(Sermon(title = "First", reference = "John 1:1"))
        assertTrue(saved.updated > 0)

        val second = UserStore(file)

        assertEquals(1, second.sermons.size)
        assertEquals("First", second.sermons.single().title)
        assertEquals("John 1:1", second.sermons.single().reference)
    }

    @Test
    fun deleteRemovesTheSermon() {
        val store = UserStore(File(temp.root, "user.json"))
        val sermon = store.saveSermon(Sermon(title = "Delete me"))
        store.deleteSermon(sermon.id)
        assertTrue(store.sermons.isEmpty())
    }

    @Test
    fun exportAndImportKeepSermons() {
        val source = UserStore(File(temp.root, "source.json"))
        source.saveSermon(Sermon(title = "From backup", bigIdea = "Grace"))
        val target = UserStore(File(temp.root, "target.json"))

        assertTrue(target.importJson(source.exportJson()))

        assertEquals(1, target.sermons.size)
        assertEquals("From backup", target.sermons.single().title)
    }
}
