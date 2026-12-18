package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SermonBuilder
import com.btaylor.emmaus.data.SermonPoint
import com.btaylor.emmaus.data.SermonTemplate
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSermonsTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-desktop-sermons-test").toFile().also { tempDirs += it }

    private fun tempFile(): File = File(tempDir(), "user.json")

    // Templates and outline shape

    @Test
    fun templatesListTheSevenShapesWithDistinctPrompts() {
        val templates = DesktopSermons.TEMPLATES
        assertEquals(7, templates.size)
        assertEquals(
            listOf("expository", "topical", "narrative", "textual", "easter", "advent", "funeral"),
            templates.map { it.rawValue }
        )
        assertEquals(templates.size, templates.map { it.title }.toSet().size)
        assertEquals(templates.size, templates.map { it.summary }.toSet().size)
        assertEquals(templates.size, templates.map { it.bigIdeaPrompt }.toSet().size)
        assertEquals(templates.size, templates.map { it.fallenPrompt }.toSet().size)
        assertEquals(templates.size, templates.map { it.christPrompt }.toSet().size)

        assertEquals(3, SermonTemplate.EXPOSITORY.points.size)
        assertEquals(4, SermonTemplate.FUNERAL.points.size)
        assertTrue(SermonTemplate.FUNERAL.points.any { it.first == "Commendation" })
        for (template in templates) {
            assertTrue(template.points.isNotEmpty(), template.rawValue)
            assertTrue(template.points.all { it.first.isNotBlank() && it.second.isNotBlank() })
        }
    }

    @Test
    fun scaffoldUsesTemplateShapeAndDate() {
        val date = LocalDate.of(2026, 12, 24)
        val sermon = SermonTemplate.EXPOSITORY.scaffold("John 15:1-11", date)
        assertEquals("expository", sermon.template)
        assertEquals("John 15:1-11", sermon.reference)
        assertEquals("2026-12-24", sermon.dateISO)
        assertEquals("draft", sermon.status)
        assertEquals(3, sermon.points.size)
        assertEquals("The text in context", sermon.points.first().heading)
        assertEquals(
            SermonTemplate.EXPOSITORY.points.map { it.first },
            sermon.points.map { it.heading }
        )

        for (template in DesktopSermons.TEMPLATES) {
            val fresh = template.scaffold(date = date)
            assertEquals(template.rawValue, fresh.template)
            assertEquals(template.points.size, fresh.points.size)
            assertEquals(template, DesktopSermons.templateOf(fresh))
            assertEquals("Untitled sermon", fresh.displayTitle)
        }
    }

    @Test
    fun outlineHelpersAddRemoveReorderAndIgnoreInvalidIndexes() {
        val base = SermonTemplate.EXPOSITORY.scaffold(date = LocalDate.of(2026, 1, 1))
        val added = DesktopSermons.withPointAdded(base)
        assertEquals(base.points.size + 1, added.points.size)
        assertEquals("", added.points.last().heading)
        assertEquals(base.points, added.points.dropLast(1))

        val movedUp = DesktopSermons.withPointMoved(added, 1, -1)
        assertEquals(added.points[1], movedUp.points[0])
        assertEquals(added.points[0], movedUp.points[1])
        assertEquals(added.points.size, movedUp.points.size)

        val movedDown = DesktopSermons.withPointMoved(added, 0, 1)
        assertEquals(added.points[0], movedDown.points[1])
        assertEquals(added.points[1], movedDown.points[0])

        val first = added.points.first()
        assertTrue(DesktopSermons.withPointMoved(added, 0, -1) === added)
        val lastIndex = added.points.lastIndex
        assertTrue(DesktopSermons.withPointMoved(added, lastIndex, 1) === added)
        assertTrue(DesktopSermons.withPointMoved(added, 99, 1) === added)
        assertTrue(DesktopSermons.withPointMoved(added, 0, 0) === added)

        val updated = DesktopSermons.withPointUpdated(added, 0, first.copy(notes = "New notes"))
        assertEquals("New notes", updated.points.first().notes)
        assertEquals(first.heading, updated.points.first().heading)
        assertTrue(DesktopSermons.withPointUpdated(added, -1, first) === added)
        assertTrue(DesktopSermons.withPointUpdated(added, 99, first) === added)

        val removed = DesktopSermons.withPointRemoved(added, 1)
        assertEquals(added.points.size - 1, removed.points.size)
        assertEquals(added.points[0], removed.points[0])
        assertEquals(added.points[2], removed.points[1])
        assertTrue(DesktopSermons.withPointRemoved(added, 99) === added)
    }

    // Word count and speaking time

    @Test
    fun wordCountAndSpeakingTimeMatchTheSharedModel() {
        val sermon = Sermon(
            title = "One two",
            bigIdea = "three four five",
            points = listOf(SermonPoint(heading = "six", notes = "seven eight"))
        )
        assertEquals(8 to 1, DesktopSermons.wordStats(sermon))
        assertEquals(SermonBuilder.wordStats(sermon), DesktopSermons.wordStats(sermon))

        val large = Sermon(
            title = "Abide",
            bigIdea = List(260) { "word" }.joinToString(" "),
            points = listOf(
                SermonPoint(heading = "One", notes = List(130) { "word" }.joinToString(" "))
            )
        )
        assertEquals(392 to 3, DesktopSermons.wordStats(large))
        assertEquals(DesktopSermons.wordStats(large), DesktopSermons.wordStats(large.copy()))

        // Empty and whitespace-only drafts still show a one-minute floor.
        assertEquals(0 to 1, DesktopSermons.wordStats(Sermon()))
        assertEquals(0 to 1, DesktopSermons.wordStats(Sermon(title = "   ")))

        // Only the fields Android/macOS count contribute.
        val uncounted = Sermon(
            title = "Two words",
            reference = "John 15:1-11",
            context = "not counted",
            fallenCondition = "not counted",
            christConnection = "not counted",
            audience = "not counted",
            response = "not counted",
            points = listOf(SermonPoint(heading = "H", reference = "R", notes = "", transition = "not counted"))
        )
        assertEquals(3 to 1, DesktopSermons.wordStats(uncounted))
    }

    // CRUD and persistence

    @Test
    fun sermonCrudPersistsRoundTripAndKeepsAndroidFieldNames() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertNull(store.readError)
        assertTrue(store.sermons.isEmpty())

        val original = SermonTemplate.FUNERAL.scaffold("Psalm 23", LocalDate.of(2026, 12, 20)).copy(
            title = "At the graveside",
            series = "Hope",
            context = "A family in grief",
            observation = "The shepherd leads",
            interpretation = "Through the valley",
            bigIdea = "He is with us in the dark.",
            fallenCondition = "Death feels like absence.",
            christConnection = "The risen shepherd keeps his own.",
            audience = "The family this week",
            introduction = "We gather with sorrow and hope.",
            points = listOf(
                SermonPoint(heading = "The promise", reference = "Psalm 23:1", notes = "He leads.", transition = "But there is a valley."),
                SermonPoint(heading = "The grief", reference = "Psalm 23:4", notes = "Name the loss.", transition = "And yet."),
                SermonPoint(heading = "The hope", reference = "Psalm 23:6", notes = "Dwell in the house.", transition = ""),
                SermonPoint(heading = "Commendation", reference = "", notes = "Entrust them to God.", transition = "")
            ),
            illustration = "A shepherd carrying a lamb",
            application = "Rest in the shepherd this week.",
            conclusion = "He goes with us all the way.",
            response = "Trust him and follow.",
            prayer = "Shepherd us, Lord.",
            notes = "Study notes here",
            status = "ready"
        )
        val saved = store.saveSermon(original)
        assertTrue(saved.updated > 0.0)
        assertEquals(1, store.sermons.size)
        assertEquals(saved, store.sermon(saved.id))
        assertEquals(1, store.snapshot().sermons)

        // Editing keeps the same id and replaces the stored entry.
        val edited = store.saveSermon(saved.copy(title = "At the graveside, revised", notes = "Revised notes"))
        assertEquals(1, store.sermons.size)
        assertEquals(saved.id, edited.id)
        assertEquals("At the graveside, revised", store.sermons.single().title)

        // Duplicate gets a fresh id, copies content and points, and is saved.
        val copy = assertNotNull(store.duplicateSermon(edited.id))
        assertNotEquals(edited.id, copy.id)
        assertEquals("At the graveside, revised (copy)", copy.title)
        assertEquals(2, store.sermons.size)
        assertEquals(edited.points.map { it.heading }, copy.points.map { it.heading })
        assertTrue(copy.points.zip(edited.points).all { (a, b) -> a.id != b.id })
        assertEquals(2, store.snapshot().sermons)
        assertNull(store.duplicateSermon("missing"))

        // Round-trip from disk preserves every field.
        val reopened = DesktopUserStore(file)
        assertNull(reopened.readError)
        assertEquals(2, reopened.sermons.size)
        val restored = assertNotNull(reopened.sermon(edited.id))
        assertEquals(edited.copy(updated = restored.updated), restored)
        assertEquals(edited.title, restored.title)
        assertEquals(edited.series, restored.series)
        assertEquals(edited.dateISO, restored.dateISO)
        assertEquals(edited.template, restored.template)
        assertEquals(edited.reference, restored.reference)
        assertEquals(edited.context, restored.context)
        assertEquals(edited.observation, restored.observation)
        assertEquals(edited.interpretation, restored.interpretation)
        assertEquals(edited.bigIdea, restored.bigIdea)
        assertEquals(edited.fallenCondition, restored.fallenCondition)
        assertEquals(edited.christConnection, restored.christConnection)
        assertEquals(edited.audience, restored.audience)
        assertEquals(edited.introduction, restored.introduction)
        assertEquals(edited.points, restored.points)
        assertEquals(edited.illustration, restored.illustration)
        assertEquals(edited.application, restored.application)
        assertEquals(edited.conclusion, restored.conclusion)
        assertEquals(edited.response, restored.response)
        assertEquals(edited.prayer, restored.prayer)
        assertEquals(edited.notes, restored.notes)
        assertEquals(edited.status, restored.status)
        assertNotNull(reopened.sermon(copy.id))

        // The on-disk JSON uses Android's `sermons` array and field names.
        val json = JSONObject(file.readText())
        val array = json.getJSONArray("sermons")
        assertEquals(2, array.length())
        val item = (0 until array.length())
            .map { array.getJSONObject(it) }
            .first { it.getString("id") == edited.id }
        assertEquals(edited.title, item.getString("title"))
        assertEquals(edited.dateISO, item.getString("dateISO"))
        assertEquals(edited.template, item.getString("template"))
        assertEquals(edited.bigIdea, item.getString("bigIdea"))
        assertEquals(edited.fallenCondition, item.getString("fallenCondition"))
        assertEquals(edited.christConnection, item.getString("christConnection"))
        assertEquals(edited.points.size, item.getJSONArray("points").length())
        assertEquals("The promise", item.getJSONArray("points").getJSONObject(0).getString("heading"))
        assertEquals("But there is a valley.", item.getJSONArray("points").getJSONObject(0).getString("transition"))
        assertTrue(item.has("updated"))

        // Deleting removes only that sermon and persists.
        reopened.deleteSermon(edited.id)
        assertEquals(1, reopened.sermons.size)
        assertNull(reopened.sermon(edited.id))
        val afterDelete = DesktopUserStore(file)
        assertEquals(1, afterDelete.sermons.size)
        assertEquals(copy.id, afterDelete.sermons.single().id)
        reopened.deleteSermon("missing")
        assertEquals(1, reopened.sermons.size)
    }

    @Test
    fun readsAndroidShapeAndPreservesUnknownTopLevelKeys() {
        val file = tempFile()
        file.writeText(
            """
            {
              "events": {"wordStudies": 2},
              "customUnknown": {"nested": [1, 2, 3]},
              "sermons": [
                {
                  "id": "android-1",
                  "title": "From Android",
                  "series": "Series",
                  "dateISO": "2026-12-20",
                  "template": "easter",
                  "reference": "John 20:1-10",
                  "context": "c",
                  "observation": "o",
                  "interpretation": "i",
                  "bigIdea": "b",
                  "fallenCondition": "f",
                  "christConnection": "ch",
                  "audience": "a",
                  "introduction": "in",
                  "points": [
                    {"id": "p1", "heading": "H", "reference": "R", "notes": "N", "transition": "T"}
                  ],
                  "illustration": "il",
                  "application": "ap",
                  "conclusion": "co",
                  "response": "re",
                  "prayer": "pr",
                  "notes": "no",
                  "status": "ready",
                  "updated": 123.5
                }
              ]
            }
            """.trimIndent()
        )
        val store = DesktopUserStore(file)
        assertNull(store.readError)
        val loaded = assertNotNull(store.sermon("android-1"))
        assertEquals("From Android", loaded.title)
        assertEquals("easter", loaded.template)
        assertEquals("ready", loaded.status)
        assertEquals(123.5, loaded.updated)
        assertEquals(listOf(SermonPoint("p1", "H", "R", "N", "T")), loaded.points)

        // Saving new data rewrites sermons in Android shape and keeps unknown keys verbatim.
        store.saveSermon(Sermon(title = "Second", reference = "John 1:1"))
        val json = JSONObject(file.readText())
        assertEquals(2, json.getJSONObject("events").getInt("wordStudies"))
        assertEquals(3, json.getJSONObject("customUnknown").getJSONArray("nested").length())
        val array = json.getJSONArray("sermons")
        assertEquals(2, array.length())
        val android = (0 until array.length())
            .map { array.getJSONObject(it) }
            .first { it.getString("id") == "android-1" }
        assertEquals("From Android", android.getString("title"))
        assertEquals("easter", android.getString("template"))
        assertEquals("H", android.getJSONArray("points").getJSONObject(0).getString("heading"))
        assertEquals(123.5, android.getDouble("updated"))

        val reopened = DesktopUserStore(file)
        assertEquals(2, reopened.sermons.size)
        assertNotNull(reopened.sermon("android-1"))
    }

    @Test
    fun missingAndCorruptSermonDataIsHandledSafely() {
        // Missing file.
        val missing = DesktopUserStore(tempFile())
        assertNull(missing.readError)
        assertTrue(missing.sermons.isEmpty())
        assertNull(missing.sermon("nope"))

        // Valid JSON with a wrong-shaped sermons value and malformed entries.
        val wrongShape = tempFile()
        wrongShape.writeText(
            """
            {
              "sermons": "not an array",
              "events": {"kept": 1}
            }
            """.trimIndent()
        )
        val wrongStore = DesktopUserStore(wrongShape)
        assertNull(wrongStore.readError)
        assertTrue(wrongStore.sermons.isEmpty())
        wrongStore.setSetting("theme", "night")
        val rewritten = JSONObject(wrongShape.readText())
        assertTrue(rewritten.getJSONArray("sermons").length() == 0)
        assertEquals(1, rewritten.getJSONObject("events").getInt("kept"))

        val mixed = tempFile()
        mixed.writeText(
            """
            {
              "sermons": [
                null,
                42,
                {"title": "missing id"},
                {"id": "good", "title": "Kept", "points": [{"heading": "No point id"}, {"id": "p2", "heading": "H"}]},
                {"id": "bad-points", "title": "Points string", "points": "oops", "updated": "nope"}
              ]
            }
            """.trimIndent()
        )
        val mixedStore = DesktopUserStore(mixed)
        assertNull(mixedStore.readError)
        assertEquals(2, mixedStore.sermons.size)
        val good = assertNotNull(mixedStore.sermon("good"))
        assertEquals("Kept", good.title)
        assertEquals(2, good.points.size)
        assertEquals("No point id", good.points.first().heading)
        assertTrue(good.points.first().id.isNotBlank())
        val badPoints = assertNotNull(mixedStore.sermon("bad-points"))
        assertTrue(badPoints.points.isEmpty())
        assertEquals(0.0, badPoints.updated)

        // Unparseable JSON uses the existing backup/report path and starts fresh.
        val corrupt = tempFile()
        corrupt.writeText("{ definitely not json")
        val corruptStore = DesktopUserStore(corrupt)
        assertNotNull(corruptStore.readError)
        assertTrue(corruptStore.sermons.isEmpty())
        val backup = corrupt.parentFile.listFiles().orEmpty()
            .firstOrNull { it.name.startsWith("user.json.unreadable-") }
        assertNotNull(backup)
        corruptStore.saveSermon(Sermon(title = "Fresh"))
        assertEquals("Fresh", DesktopUserStore(corrupt).sermons.single().title)
    }

    @Test
    fun needsSaveIgnoresTimestampAndFlagsActualEdits() {
        val stored = Sermon(
            id = "s1",
            title = "Grace",
            bigIdea = "Love",
            points = listOf(SermonPoint(id = "p1", heading = "One")),
            updated = 100.0
        )
        // Opening and closing the same sermon, even with an older draft copy,
        // must not count as an edit just because `updated` moved.
        assertFalse(DesktopSermons.needsSave(stored.copy(updated = 50.0), stored))
        assertFalse(DesktopSermons.needsSave(stored, stored))
        assertTrue(DesktopSermons.needsSave(stored.copy(title = "Grace!"), stored))
        assertTrue(DesktopSermons.needsSave(stored.copy(points = emptyList()), stored))
        assertTrue(DesktopSermons.needsSave(stored, null))
    }

    @Test
    fun sermonCountFeedsMilestoneSnapshot() {
        val store = DesktopUserStore(tempFile())
        val books = listOf(
            Book(1, "Genesis", "Gen", "OT", "Law", 50),
            Book(43, "John", "John", "NT", "Gospel", 21)
        )
        assertEquals(0, store.snapshot(books).sermons)
        store.refreshMilestones(books)
        assertFalse("first_sermon" in store.earnedMilestoneIds())

        store.saveSermon(Sermon(title = "First"))
        assertEquals(1, store.snapshot(books).sermons)
        store.refreshMilestones(books)
        assertTrue("first_sermon" in store.earnedMilestoneIds())

        store.saveSermon(Sermon(title = "Second"))
        store.saveSermon(Sermon(title = "Third"))
        assertEquals(3, store.snapshot(books).sermons)
        store.refreshMilestones(books)
        assertTrue("three_sermons" in store.earnedMilestoneIds())

        val first = store.sermons.first()
        store.deleteSermon(first.id)
        assertEquals(2, store.snapshot(books).sermons)
    }

    // Markdown export

    @Test
    fun markdownMatchesTheSharedLayoutAndSkipsEmptySections() {
        val sermon = Sermon(
            title = "The true vine",
            series = "Abide",
            dateISO = "2026-12-20",
            reference = "John 15:1-11",
            bigIdea = "Stay in Christ.",
            fallenCondition = "We would rather produce than abide.",
            christConnection = "Christ is the vine we failed to be.",
            introduction = "Where do we begin?",
            illustration = "A branch cut from the tree.",
            application = "Abide this week.",
            audience = "The tired worker.",
            response = "Come to him.",
            conclusion = "Fruit follows abiding.",
            prayer = "Keep us, Lord.",
            context = "The upper room.",
            observation = "Repeated words: abide.",
            interpretation = "Union with Christ.",
            notes = "Study notes.",
            points = listOf(
                SermonPoint(
                    heading = "The vine",
                    reference = "John 15:1",
                    notes = "He is the vine.",
                    transition = "But a vine is only as good as its branches."
                ),
                SermonPoint(heading = "", notes = "A branch bears fruit.")
            )
        )
        val md = DesktopSermons.markdown(sermon, "BSB")
        assertTrue(md.startsWith("# The true vine\n\n"))
        assertTrue(md.contains("*Abide*\n\n"))
        assertTrue(md.contains("**Text:** John 15:1-11 · BSB\n\n"))
        assertTrue(md.contains("**Date:** 2026-12-20\n\n"))
        assertTrue(md.contains("## Big idea\n\nStay in Christ.\n\n"))
        assertTrue(md.contains("## Fallen condition\n\nWe would rather produce than abide.\n\n"))
        assertTrue(md.contains("## Christ connection\n\nChrist is the vine we failed to be.\n\n"))
        assertTrue(md.contains("## Outline\n\n### 1. The vine\n\n*John 15:1*\n\nHe is the vine.\n\n*But a vine is only as good as its branches.*\n\n### 2. Point 2\n\nA branch bears fruit.\n\n"))
        assertTrue(md.contains("## Introduction\n\nWhere do we begin?"))
        assertTrue(md.contains("## Illustration\n\nA branch cut from the tree."))
        assertTrue(md.contains("## Application\n\nAbide this week."))
        assertTrue(md.contains("## Response\n\nCome to him."))
        assertTrue(md.contains("## Conclusion\n\nFruit follows abiding."))
        assertTrue(md.contains("## Prayer\n\nKeep us, Lord."))
        assertTrue(md.contains("## For this hearer\n\nThe tired worker."))
        assertTrue(md.contains("## Study: context\n\nThe upper room."))
        assertTrue(md.contains("## Study: observations\n\nRepeated words: abide."))
        assertTrue(md.contains("## Study: interpretation\n\nUnion with Christ."))
        assertTrue(md.contains("## Study notes\n\nStudy notes."))
        // Deterministic and matches the shared builder for ordinary text.
        assertEquals(md, DesktopSermons.markdown(sermon, "BSB"))
        assertEquals(SermonBuilder.markdown(sermon, "BSB"), md)

        val empty = Sermon()
        val emptyMd = DesktopSermons.markdown(empty, "BSB")
        assertEquals("# Untitled sermon\n\n", emptyMd)
        assertFalse(emptyMd.contains("## Outline"))
        assertFalse(emptyMd.contains("## Prayer"))
        assertFalse(emptyMd.contains("**Text:**"))
        assertFalse(emptyMd.contains("**Date:**"))

        // Blank translation falls back instead of leaving a dangling separator.
        val withRef = Sermon(title = "Ref only", reference = "John 3:16")
        assertTrue(DesktopSermons.markdown(withRef, "  ").contains("**Text:** John 3:16 · the Bible\n\n"))
    }

    @Test
    fun markdownEscapesStructuralFieldsAndKeepsBodyText() {
        val sermon = Sermon(
            title = "Rock *&* Roll\n# Not a heading",
            series = "*Abide* _now_",
            dateISO = "2026-12-20\n**sneaky**",
            reference = "John 15:1-4",
            bigIdea = "Keep *this* markdown as written.",
            points = listOf(
                SermonPoint(
                    heading = "## Sneaky <tag>",
                    reference = "John 15:*1*",
                    notes = "Body *emphasis* stays.",
                    transition = "Line one\nLine two"
                )
            )
        )
        val md = DesktopSermons.markdown(sermon, "B*S*B")
        assertTrue(md.startsWith("# Rock \\*&\\* Roll \\# Not a heading\n\n"))
        assertFalse(md.contains("# Rock *&* Roll"))
        assertTrue(md.contains("*\\*Abide\\* \\_now\\_*\n\n"))
        assertTrue(md.contains("**Date:** 2026-12-20 \\*\\*sneaky\\*\\*\n\n"))
        assertTrue(md.contains("**Text:** John 15:1-4 · B\\*S\\*B\n\n"))
        assertTrue(md.contains("## Big idea\n\nKeep *this* markdown as written.\n\n"))
        assertTrue(md.contains("### 1. \\#\\# Sneaky \\<tag\\>\n\n"))
        assertTrue(md.contains("*John 15:\\*1\\**\n\n"))
        assertTrue(md.contains("Body *emphasis* stays.\n\n"))
        assertTrue(md.contains("*Line one Line two*\n\n"))
        assertEquals(md, DesktopSermons.markdown(sermon, "B*S*B"))
    }

    @Test
    fun exportFileNameSanitizesUnsafeCharactersAndFallsBack() {
        assertEquals("Sermon.md", DesktopSermons.exportFileName(""))
        assertEquals("Sermon.md", DesktopSermons.exportFileName("   "))
        assertEquals("Sermon.md", DesktopSermons.exportFileName("..."))
        assertEquals("The True Vine.md", DesktopSermons.exportFileName("The True Vine"))
        assertEquals(
            "The True Vine.md",
            DesktopSermons.exportFileName("  The True Vine  ")
        )
        val unsafe = DesktopSermons.exportFileName("A/B\\C:D*E?F\"G<H>I|J\nK")
        assertEquals("A B C D E F G H I J K.md", unsafe)
        assertFalse(unsafe.contains('/'))
        assertFalse(unsafe.contains('\\'))
        assertFalse(unsafe.contains('\n'))
        assertTrue(unsafe.endsWith(".md"))

        val long = DesktopSermons.exportFileName("word ".repeat(60))
        assertTrue(long.length <= 83, "filename should be bounded: ${long.length}")
        assertTrue(long.endsWith(".md"))
    }

    @Test
    fun exportValidationAndWritingReportClearErrors() {
        assertEquals("Choose where to save the Markdown file.", DesktopSermons.exportError(null))
        assertEquals("Choose where to save the Markdown file.", DesktopSermons.exportError(File("")))

        val dir = tempDir()
        assertEquals(
            "That path is a folder. Choose a file name ending in .md.",
            DesktopSermons.exportError(dir)
        )
        assertEquals(
            "That path is a folder. Choose a file name ending in .md.",
            DesktopSermons.exportError(File("/"))
        )
        val missingFolder = File(dir, "missing").resolve("out.md")
        assertEquals(
            "The folder does not exist: ${File(dir, "missing").absolutePath}",
            DesktopSermons.exportError(missingFolder)
        )
        val fileAsParent = File(dir, "not-a-folder").also { it.writeText("x") }
        assertEquals(
            "That folder path is not a folder: ${fileAsParent.absolutePath}",
            DesktopSermons.exportError(File(fileAsParent, "out.md"))
        )
        assertNull(DesktopSermons.exportError(File(dir, "out.md")))

        val sermon = Sermon(title = "Grace & Peace", bigIdea = "Grace — and peace.")
        val target = File(dir, "export.md")
        assertNull(DesktopSermons.exportToFile(sermon, "BSB", target))
        val written = target.readText(Charsets.UTF_8)
        assertEquals(DesktopSermons.markdown(sermon, "BSB"), written)
        assertTrue(written.contains("Grace — and peace."))

        // Failures return a message instead of throwing.
        val failed = DesktopSermons.writeMarkdown("body", dir)
        assertEquals("That path is a folder. Choose a file name ending in .md.", failed)
    }
}
