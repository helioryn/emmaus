package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

class ChapterGuidesTest {
    @get:Rule
    val temp = TemporaryFolder()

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
        assertEquals(1..17, ChapterGuides.parseRange("1-17"))
        assertEquals(16..16, ChapterGuides.parseRange("16-16"))
        assertNull(ChapterGuides.parseRange(null))
        assertNull(ChapterGuides.parseRange(""))
        assertNull(ChapterGuides.parseRange("17-1"))
        assertNull(ChapterGuides.parseRange("abc"))
        assertNull(ChapterGuides.parseRange("1-2-3"))
        assertNull(ChapterGuides.parseRange("0-3"))

        // Clamped to the chapter's real verse numbers (e.g. John 3 has 36 verses).
        assertEquals(1..36, ChapterGuides.resolveRange(1..99, 36))
        assertEquals(1..36, ChapterGuides.resolveRange(null, 36))
        assertEquals(30..36, ChapterGuides.resolveRange(30..99, 36))
        assertNull(ChapterGuides.resolveRange(1..5, 0))
        assertNull(ChapterGuides.resolveRange(null, 0))
    }

    @Test
    fun passageLabelsUseBookNameChapterAndRange() {
        assertEquals("John 3", ChapterGuides.passageLabel(books, 43, 3, null))
        assertEquals("John 3:16", ChapterGuides.passageLabel(books, 43, 3, 16..16))
        assertEquals("John 3:16–18", ChapterGuides.passageLabel(books, 43, 3, 16..18))
        assertEquals("Romans 5:8", ChapterGuides.passageLabel(books, 45, 5, 8..8))
        assertEquals("99 1:1", ChapterGuides.passageLabel(books, 99, 1, 1..1))
    }

    @Test
    fun outlinePrefixAndQuestionNumbersAreReadable() {
        assertEquals("I. ", ChapterGuides.outlinePrefix("I"))
        assertEquals("", ChapterGuides.outlinePrefix(null))
        assertEquals("", ChapterGuides.outlinePrefix("  "))
        assertEquals(1, ChapterGuides.questionNumber(0))
        assertEquals(5, ChapterGuides.questionNumber(4))
        assertEquals(listOf("one", "two"), ChapterGuides.paragraphs("one\n\ntwo\n\n"))
    }

    @Test
    fun chapterSectionsGroupRowsInOrderAndKeepQuestionsSorted() {
        val rows = listOf(
            chapterRow(43, 3, ChapterGuides.QUESTION, 2, "Third?"),
            chapterRow(43, 3, ChapterGuides.QUESTION, 0, "First?"),
            chapterRow(43, 3, ChapterGuides.WHAT_HAPPENS, 0, "Intro."),
            chapterRow(43, 3, ChapterGuides.OUTLINE, 1, "Second point"),
            chapterRow(43, 3, ChapterGuides.OUTLINE, 0, "First point")
        )
        val sections = ChapterGuides.chapterSections(rows)
        assertEquals(
            listOf(
                ChapterGuides.WHAT_HAPPENS,
                ChapterGuides.OUTLINE,
                ChapterGuides.QUESTION
            ),
            sections.keys.toList()
        )
        assertEquals(listOf("First point", "Second point"), sections.getValue("outline").map { it.body })
        assertEquals(listOf("First?", "Third?"), sections.getValue("question").map { it.body })
        assertEquals("Intro.", sections.getValue("what_happens").single().body)
        assertTrue(ChapterGuides.hasGuideContent(rows, emptyList()))
        assertTrue(
            ChapterGuides.hasGuideContent(
                emptyList(),
                listOf(
                    BookGuideRow(
                        43,
                        ChapterGuides.CHRIST,
                        0,
                        "Christ note",
                        null,
                        "hodgkin-christ-scriptures"
                    )
                )
            )
        )
        assertFalse(ChapterGuides.hasGuideContent(emptyList(), emptyList()))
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
        val lines = ChapterGuides.attributionsFor(
            sources = sources,
            usedSourceIds = listOf(
                "scofield", "kidder-questions", "matthew-henry", "hodgkin-christ-scriptures"
            ),
            hasConnections = true
        )
        assertEquals(5, lines.size)
        assertEquals(ChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("matthew-henry"), lines[0])
        assertEquals(ChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("kidder-questions"), lines[1])
        assertEquals(ChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("scofield"), lines[2])
        assertEquals(sources.getValue("hodgkin-christ-scriptures").attribution, lines[3])
        assertEquals("Cross references from www.openbible.info (CC BY 4.0).", lines[4])

        // Without Connections the CC BY 4.0 cross-reference line is not shown.
        val chapterOnly = ChapterGuides.attributionsFor(
            sources = emptyMap(),
            usedSourceIds = listOf("matthew-henry", "matthew-henry"),
            hasConnections = false
        )
        assertEquals(listOf(ChapterGuides.DEFAULT_ATTRIBUTIONS.getValue("matthew-henry")), chapterOnly)

        // Unknown source ids are skipped rather than printed raw.
        assertTrue(
            ChapterGuides.attributionsFor(emptyMap(), listOf("mystery-work"), hasConnections = false)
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
            ChapterGuides.attributionsFor(sources, listOf("matthew-henry"), hasConnections = false)
        )
    }

    @Test
    fun connectionRangesNormaliseAndKeepReaderTargets() {
        assertEquals(8..8, ChapterGuides.connectionRange(GuideConnection(45, 5, 8, 8, 140)))
        assertEquals(8..10, ChapterGuides.connectionRange(GuideConnection(45, 5, 8, 10, 20)))
        assertEquals(8..10, ChapterGuides.connectionRange(GuideConnection(45, 5, 10, 8, 20)))
        assertEquals(8, ChapterGuides.connectionRange(GuideConnection(45, 5, 8, 10, 20)).first)
    }

    @Test
    fun guideControlsMeet44dpTargetAndMatchDesktopConstants() {
        assertTrue(ChapterGuides.MIN_TARGET_DP >= 44)
        assertEquals(6, ChapterGuides.MAX_CONNECTIONS)
        assertEquals(
            listOf("what_happens", "outline", "question"),
            ChapterGuides.SECTION_ORDER
        )
    }

    // Database queries

    private fun <T> query(
        conn: Connection,
        request: BibleSearchSql.Query,
        read: (ResultSet) -> T
    ): List<T> {
        val out = mutableListOf<T>()
        conn.prepareStatement(request.sql).use { statement ->
            request.args.forEachIndexed { index, arg -> statement.setString(index + 1, arg) }
            statement.executeQuery().use { rs ->
                while (rs.next()) out += read(rs)
            }
        }
        return out
    }

    private fun fakeCore(): File {
        val db = File(temp.root, "core.db")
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
        return db
    }

    @Test
    fun sqlReadsChapterGuidesInOrder() {
        val db = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            val rows = query(conn, ChapterGuides.chapterRowsQuery(43, 3)) { rs ->
                GuideRow(
                    book = rs.getInt(1),
                    chapter = rs.getInt(2),
                    section = rs.getString(3),
                    position = rs.getInt(4),
                    body = rs.getString(5),
                    detail = rs.getString(6),
                    source = rs.getString(7)
                )
            }
            assertEquals(5, rows.size)
            val sections = ChapterGuides.chapterSections(rows)
            assertEquals(1, sections.getValue("what_happens").size)
            assertEquals(listOf("I", "II"), sections.getValue("outline").map { it.detail })
            assertEquals(
                listOf("Who came to Jesus by night?", "How can a man be born again?"),
                sections.getValue("question").map { it.body }
            )
            assertEquals(listOf("1-2", "3-8"), sections.getValue("question").map { it.detail })
            assertEquals("kidder-questions", sections.getValue("question").first().source)
            assertTrue(query(conn, ChapterGuides.chapterRowsQuery(43, 4)) { it.getInt(1) }.isEmpty())
        }
    }

    @Test
    fun sqlReadsBookGuidesAndAttributionSources() {
        val db = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            val bookRows = query(conn, ChapterGuides.bookRowsQuery(43)) { rs ->
                BookGuideRow(
                    book = rs.getInt(1),
                    section = rs.getString(2),
                    position = rs.getInt(3),
                    body = rs.getString(4),
                    detail = rs.getString(5),
                    source = rs.getString(6)
                )
            }
            assertEquals(setOf("christ", "timeline"), bookRows.map { it.section }.toSet())
            val christ = bookRows.single { it.section == "christ" }
            assertEquals("hodgkin-christ-scriptures", christ.source)
            assertEquals(0, christ.position)
            assertTrue(christ.body.contains("Divine Friend"))

            val sources = query(conn, ChapterGuides.sourceRowsQuery()) { rs ->
                GuideSource(
                    id = rs.getString(1),
                    title = rs.getString(2),
                    author = rs.getString(3),
                    edition = rs.getString(4),
                    licence = rs.getString(5),
                    attribution = rs.getString(6),
                    url = rs.getString(7)
                )
            }.associateBy { it.id }
            assertEquals(setOf("matthew-henry", "kidder-questions"), sources.keys)
            assertEquals(
                "Daniel P. Kidder (ed.), Questions on the New Testament (New York: Lane & Scott, 1850), public domain.",
                sources.getValue("kidder-questions").attribution
            )
            assertTrue(query(conn, ChapterGuides.bookRowsQuery(44)) { it.getString(2) }.isEmpty())
        }
    }

    @Test
    fun sqlConnectionsSumVotesExcludeSameChapterAndOrderByScore() {
        val db = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            fun connections(limit: Int) = query(conn, ChapterGuides.connectionsQuery(43, 3, limit)) { rs ->
                GuideConnection(
                    book = rs.getInt(1),
                    chapter = rs.getInt(2),
                    verseStart = rs.getInt(3),
                    verseEnd = rs.getInt(4),
                    score = rs.getInt(5)
                )
            }
            val all = connections(ChapterGuides.MAX_CONNECTIONS)
            // Same-chapter John 3:15 is excluded even though it has the most votes.
            assertEquals(3, all.size)
            assertEquals(45, all[0].book)
            assertEquals(5, all[0].chapter)
            assertEquals(8, all[0].verseStart)
            assertEquals(140, all[0].score)
            assertEquals(40, all[1].score)
            assertEquals(30, all[2].score)
            assertEquals(62, all[2].book)

            assertEquals(1, connections(1).size)
            assertEquals(1, connections(0).size)
            assertEquals(3, connections(999).size)
            assertTrue(query(conn, ChapterGuides.connectionsQuery(43, 4, 6)) { it.getInt(1) }.isEmpty())
        }
    }

    @Test
    fun olderLibraryWithoutGuideTablesFallsBackToEmpty() {
        val db = File(temp.root, "old.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
            }
            val chapters = queryOrFallback(emptyList()) {
                query(conn, ChapterGuides.chapterRowsQuery(43, 3)) { it.getInt(1) }
            }
            val books = queryOrFallback(emptyList()) {
                query(conn, ChapterGuides.bookRowsQuery(43)) { it.getString(2) }
            }
            val sources = queryOrFallback(emptyMap()) {
                query(conn, ChapterGuides.sourceRowsQuery()) { it.getString(1) }
                    .associateWith { "" }
            }
            val connections = queryOrFallback(emptyList()) {
                query(conn, ChapterGuides.connectionsQuery(43, 3)) { it.getInt(1) }
            }
            assertTrue(chapters.isEmpty())
            assertTrue(books.isEmpty())
            assertTrue(sources.isEmpty())
            assertTrue(connections.isEmpty())
        }
    }
}
