package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopChapterGuidesTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-chapter-guides-test").toFile().also { tempDirs += it }

    private val books = listOf(
        Book(43, "John", "John", "NT", "Gospels", 21),
        Book(45, "Romans", "Rom", "NT", "Epistles", 16)
    )

    private fun chapterRow(
        book: Int,
        chapter: Int,
        section: String,
        position: Int,
        body: String,
        detail: String? = null,
        source: String = "matthew-henry"
    ) = GuideRow(book, chapter, section, position, body, detail, source)

    // Pure model helpers

    @Test
    fun rangeParsingAndClampingFollowTheStoredDetail() {
        assertEquals(1..17, DesktopChapterGuides.parseRange("1-17"))
        assertEquals(16..16, DesktopChapterGuides.parseRange("16-16"))
        assertNull(DesktopChapterGuides.parseRange(null))
        assertNull(DesktopChapterGuides.parseRange(""))
        assertNull(DesktopChapterGuides.parseRange("17-1"))
        assertNull(DesktopChapterGuides.parseRange("abc"))
        assertNull(DesktopChapterGuides.parseRange("1-2-3"))
        assertNull(DesktopChapterGuides.parseRange("0-3"))

        // Clamped to the chapter's real verse numbers (e.g. John 3 has 36 verses).
        assertEquals(1..36, DesktopChapterGuides.resolveRange(1..99, 36))
        assertEquals(1..36, DesktopChapterGuides.resolveRange(null, 36))
        assertEquals(30..36, DesktopChapterGuides.resolveRange(30..99, 36))
        assertNull(DesktopChapterGuides.resolveRange(1..5, 0))
        assertNull(DesktopChapterGuides.resolveRange(null, 0))
    }

    @Test
    fun passageLabelsUseBookNameChapterAndRange() {
        assertEquals("John 3", DesktopChapterGuides.passageLabel(books, 43, 3, null))
        assertEquals("John 3:16", DesktopChapterGuides.passageLabel(books, 43, 3, 16..16))
        assertEquals("John 3:16–18", DesktopChapterGuides.passageLabel(books, 43, 3, 16..18))
        assertEquals("Romans 5:8", DesktopChapterGuides.passageLabel(books, 45, 5, 8..8))
        assertEquals("99 1:1", DesktopChapterGuides.passageLabel(books, 99, 1, 1..1))
    }

    @Test
    fun outlinePrefixAndQuestionNumbersAreReadable() {
        assertEquals("I. ", DesktopChapterGuides.outlinePrefix("I"))
        assertEquals("", DesktopChapterGuides.outlinePrefix(null))
        assertEquals("", DesktopChapterGuides.outlinePrefix("  "))
        assertEquals(1, DesktopChapterGuides.questionNumber(0))
        assertEquals(5, DesktopChapterGuides.questionNumber(4))
        assertEquals(listOf("one", "two"), DesktopChapterGuides.paragraphs("one\n\ntwo\n\n"))
    }

    @Test
    fun chapterSectionsGroupRowsInOrderAndKeepQuestionsSorted() {
        val rows = listOf(
            chapterRow(43, 3, DesktopChapterGuides.QUESTION, 2, "Third?"),
            chapterRow(43, 3, DesktopChapterGuides.QUESTION, 0, "First?"),
            chapterRow(43, 3, DesktopChapterGuides.WHAT_HAPPENS, 0, "Intro."),
            chapterRow(43, 3, DesktopChapterGuides.OUTLINE, 1, "Second point"),
            chapterRow(43, 3, DesktopChapterGuides.OUTLINE, 0, "First point")
        )
        val sections = DesktopChapterGuides.chapterSections(rows)
        assertEquals(
            listOf(
                DesktopChapterGuides.WHAT_HAPPENS,
                DesktopChapterGuides.OUTLINE,
                DesktopChapterGuides.QUESTION
            ),
            sections.keys.toList()
        )
        assertEquals(listOf("First point", "Second point"), sections.getValue("outline").map { it.body })
        assertEquals(listOf("First?", "Third?"), sections.getValue("question").map { it.body })
        assertTrue(sections.getValue("what_happens").single().body == "Intro.")
        assertTrue(DesktopChapterGuides.hasGuideContent(rows, emptyList()))
        assertTrue(
            DesktopChapterGuides.hasGuideContent(
                emptyList(),
                listOf(BookGuideRow(43, DesktopChapterGuides.CHRIST, 0, "Christ note", null, "hodgkin-christ-scriptures"))
            )
        )
        assertFalse(DesktopChapterGuides.hasGuideContent(emptyList(), emptyList()))
    }

    @Test
    fun attributionsFollowTheFooterOrderAndIncludeOpenbibleOnlyWithConnections() {
        val sources = mapOf(
            "hodgkin-christ-scriptures" to GuideSource(
                "hodgkin-christ-scriptures", "Christ in All the Scriptures", "A. M. Hodgkin",
                "1909", "Public domain",
                "A. M. Hodgkin, Christ in All the Scriptures, 3rd ed. (London: Alfred Holness, 1909), public domain.",
                "https://archive.org/details/christinallscrip00hodguoft"
            )
        )
        val lines = DesktopChapterGuides.attributionsFor(
            sources = sources,
            usedSourceIds = listOf(
                "scofield", "kidder-questions", "matthew-henry", "hodgkin-christ-scriptures"
            ),
            hasConnections = true
        )
        assertEquals(5, lines.size)
        assertEquals(DesktopChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("matthew-henry"), lines[0])
        assertEquals(DesktopChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("kidder-questions"), lines[1])
        assertEquals(DesktopChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("scofield"), lines[2])
        // Table value wins when present (same wording here, tested via a custom value).
        assertEquals(sources.getValue("hodgkin-christ-scriptures").attribution, lines[3])
        assertEquals("Cross references from www.openbible.info (CC BY 4.0).", lines[4])

        // Without Connections the CC BY 4.0 cross-reference line is not shown.
        val chapterOnly = DesktopChapterGuides.attributionsFor(
            sources = emptyMap(),
            usedSourceIds = listOf("matthew-henry", "matthew-henry"),
            hasConnections = false
        )
        assertEquals(listOf(DesktopChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("matthew-henry")), chapterOnly)

        // Unknown source ids are skipped rather than printed raw.
        assertTrue(
            DesktopChapterGuides.attributionsFor(emptyMap(), listOf("mystery-work"), hasConnections = false)
                .isEmpty()
        )
    }

    @Test
    fun customAttributionFromTheLibraryWinsOverTheFallback() {
        val sources = mapOf(
            "matthew-henry" to GuideSource(
                "matthew-henry", "Matthew Henry's Commentary", "Matthew Henry", "1706–1710",
                "Public domain", "Custom attribution line.", "https://example.org"
            )
        )
        assertEquals(
            listOf("Custom attribution line."),
            DesktopChapterGuides.attributionsFor(sources, listOf("matthew-henry"), hasConnections = false)
        )
    }

    @Test
    fun guideControlsMeet42PlusTargetsAndNavigationIsWired() {
        assertTrue(DesktopChapterGuides.MIN_TARGET_DP >= 44)
        assertEquals(6, DesktopChapterGuides.MAX_CONNECTIONS)
        assertEquals("Chapter guides", DesktopScreen.GUIDES.title)
        assertEquals(DesktopMenuId.NAVIGATE, DesktopMenuModel.menuFor(DesktopMenuAction.NAV_GUIDES)?.id)
        assertEquals("Chapter guides", DesktopMenuModel.labelFor(DesktopMenuAction.NAV_GUIDES, speaking = false))
        assertTrue(DesktopScreen.GUIDES in DesktopSidebar.scrollableItems(DesktopScreen.entries))
    }

    // Database queries

    private fun withBible(block: (DesktopBible) -> Unit) {
        val dir = tempDir()
        val db = File(dir, "core.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
                st.executeUpdate(
                    "CREATE TABLE chapter_guides(book INT, chapter INT, section TEXT, position INT, " +
                        "body TEXT, detail TEXT, source TEXT)"
                )
                st.executeUpdate(
                    "CREATE TABLE book_guides(book INT, section TEXT, position INT, body TEXT, detail TEXT, source TEXT)"
                )
                st.executeUpdate(
                    "CREATE TABLE guide_sources(id TEXT PRIMARY KEY, title TEXT, author TEXT, edition TEXT, " +
                        "licence TEXT, attribution TEXT, url TEXT)"
                )
                st.executeUpdate(
                    "CREATE TABLE cross_refs(from_book INT, from_chapter INT, from_verse INT, " +
                        "to_book INT, to_chapter INT, to_verse_start INT, to_verse_end INT, votes INT)"
                )
                st.executeUpdate(
                    "CREATE TABLE books(id INTEGER PRIMARY KEY, name TEXT, short TEXT, testament TEXT, " +
                        "genre TEXT, chapters INT, sort INT)"
                )
                st.executeUpdate(
                    "INSERT INTO books VALUES(43,'John','John','NT','Gospels',21,43)"
                )
                st.executeUpdate(
                    "INSERT INTO chapter_guides VALUES" +
                        "(43,3,'what_happens',0,'In this chapter we have, I. The new birth. II. John''s testimony.',NULL,'matthew-henry')," +
                        "(43,3,'outline',0,'The new birth (Joh 3:1-21).','I','matthew-henry')," +
                        "(43,3,'outline',1,'John''s testimony (Joh 3:22-36).','II','matthew-henry')," +
                        "(43,3,'question',0,'Who came to Jesus by night?','1-2','kidder-questions')," +
                        "(43,3,'question',1,'How can a man be born again?','3-8','kidder-questions')"
                )
                st.executeUpdate(
                    "INSERT INTO book_guides VALUES" +
                        "(43,'christ',0,'John wrote to reveal the Son of God as our Divine Friend.',NULL,'hodgkin-christ-scriptures')," +
                        "(43,'timeline',0,'The date of John''s Gospel falls between A.D. 85 and 90.',NULL,'scofield')"
                )
                st.executeUpdate(
                    "INSERT INTO guide_sources VALUES" +
                        "('matthew-henry','Matthew Henry''s Commentary','Matthew Henry','1706–1710','Public domain'," +
                        "'Matthew Henry, Exposition of the Old and New Testaments (1706–1710), public domain.','https://example.org/mh')," +
                        "('kidder-questions','Questions on the New Testament','Daniel P. Kidder, ed.','1850','Public domain'," +
                        "'Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.','https://example.org/k')"
                )
                // John 3 cross-references: Romans 5:8 (strongest), a same-chapter
                // target that must be excluded, and two smaller targets.
                st.executeUpdate(
                    "INSERT INTO cross_refs VALUES" +
                        "(43,3,16,45,5,8,8,80)," +
                        "(43,3,15,45,5,8,8,60)," +
                        "(43,3,16,43,3,15,15,999)," +
                        "(43,3,17,45,8,32,32,40)," +
                        "(43,3,1,62,4,9,10,30)"
                )
            }
        }
        DesktopBible(db.path, DesktopPackStore(File(dir, "packs"))).use(block)
    }

    @Test
    fun databaseReadsChapterGuidesInOrder() = withBible { bible ->
        val rows = bible.chapterGuides(43, 3)
        assertEquals(5, rows.size)
        val sections = DesktopChapterGuides.chapterSections(rows)
        assertEquals(1, sections.getValue("what_happens").size)
        assertEquals(listOf("I", "II"), sections.getValue("outline").map { it.detail })
        assertEquals(
            listOf("Who came to Jesus by night?", "How can a man be born again?"),
            sections.getValue("question").map { it.body }
        )
        assertEquals(listOf("1-2", "3-8"), sections.getValue("question").map { it.detail })
        assertEquals("kidder-questions", sections.getValue("question").first().source)
        assertTrue(bible.chapterGuides(43, 4).isEmpty())
    }

    @Test
    fun databaseReadsBookGuidesAndAttributionSources() = withBible { bible ->
        val bookRows = bible.bookGuides(43)
        assertEquals(setOf("christ", "timeline"), bookRows.map { it.section }.toSet())
        val christ = bookRows.single { it.section == "christ" }
        assertEquals("hodgkin-christ-scriptures", christ.source)
        assertEquals(0, christ.position)
        assertTrue(christ.body.contains("Divine Friend"))
        val sources = bible.guideSources()
        assertEquals(setOf("matthew-henry", "kidder-questions"), sources.keys)
        assertEquals(
            "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.",
            sources.getValue("kidder-questions").attribution
        )
        assertTrue(bible.bookGuides(44).isEmpty())
        assertTrue(bible.guideSources().isNotEmpty())
    }

    @Test
    fun connectionsSumVotesExcludeSameChapterAndOrderByScore() = withBible { bible ->
        val connections = bible.chapterConnections(43, 3)
        // Same-chapter John 3:15 is excluded even though it has the most votes.
        assertEquals(3, connections.size)
        assertEquals(45, connections[0].book)
        assertEquals(5, connections[0].chapter)
        assertEquals(8, connections[0].verseStart)
        assertEquals(140, connections[0].score)
        assertEquals(40, connections[1].score)
        assertEquals(30, connections[2].score)
        assertEquals(62, connections[2].book)

        // Limit is clamped; an unknown chapter returns nothing.
        assertEquals(1, bible.chapterConnections(43, 3, limit = 1).size)
        assertTrue(bible.chapterConnections(43, 3, limit = 0).size == 1)
        assertTrue(bible.chapterConnections(43, 4).isEmpty())
    }

    @Test
    fun olderLibraryWithoutGuideTablesReturnsEmptyListsInsteadOfCrashing() {
        val dir = tempDir()
        val db = File(dir, "old.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
            }
        }
        DesktopBible(db.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            assertTrue(bible.chapterGuides(43, 3).isEmpty())
            assertTrue(bible.bookGuides(43).isEmpty())
            assertTrue(bible.guideSources().isEmpty())
            assertTrue(bible.chapterConnections(43, 3).isEmpty())
        }
    }
}
