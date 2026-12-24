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
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

class StudyDeskTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val books = listOf(
        Book(43, "John", "John", "NT", "Gospels", 21),
        Book(44, "Acts", "Acts", "NT", "History", 28)
    )

    private fun entry(
        work: String,
        book: Int,
        chapter: Int,
        start: Int,
        end: Int,
        body: String
    ) = CommentaryEntry(work, book, chapter, start, end, body)

    // Catalogue and grouping

    @Test
    fun catalogueGroupsShippedWorksByEraWithAuthorAndDates() {
        val shipped = listOf(
            "geneva", "lightfoot", "matthew-henry", "john-gill",
            "jamieson-fausset-brown", "scofield", "tyndale"
        )
        val groups = StudyDesk.groupedWorks(shipped)
        assertEquals(
            listOf(
                CommentaryEra.REFORMATION,
                CommentaryEra.PURITANS,
                CommentaryEra.EIGHTEENTH_NINETEENTH,
                CommentaryEra.MODERN
            ),
            groups.map { it.era }
        )
        assertEquals(listOf("geneva"), groups.first().works.map { it.id })
        assertEquals(
            listOf("lightfoot", "matthew-henry", "john-gill"),
            groups.first { it.era == CommentaryEra.PURITANS }.works.map { it.id }
        )
        for (info in groups.flatMap { it.works }) {
            assertTrue("${info.id} author", info.author.isNotBlank())
            assertTrue("${info.id} dates", info.dates.isNotBlank())
            assertTrue("${info.id} about", info.about.isNotBlank())
            assertTrue("${info.id} license", info.license.isNotBlank())
            assertTrue("${info.id} source", info.sourceUrl.startsWith("https://"))
            assertTrue("${info.id} attribution", info.attribution.isNotBlank())
        }
        val gill = CommentaryCatalog.work("john-gill")!!
        assertEquals("John Gill", gill.author)
        assertEquals("1697–1771", gill.dates)
        assertEquals(CommentaryEra.PURITANS, gill.era)
        val lightfoot = CommentaryCatalog.work("lightfoot")!!
        assertEquals("1602–1675", lightfoot.dates)
    }

    @Test
    fun unknownWorksAreKeptInOtherGroupAndSortLast() {
        val groups = StudyDesk.groupedWorks(listOf("zeta-work", "tyndale", "alpha-work"))
        assertEquals(listOf(CommentaryEra.MODERN, CommentaryEra.OTHER), groups.map { it.era })
        assertEquals(listOf("alpha-work", "zeta-work"), groups.last().works.map { it.id })
        assertEquals("Alpha Work", StudyDesk.workName("alpha-work"))
        // Catalogue (library) order: Puritans before 19th century before Modern; unknown last.
        assertEquals(
            listOf("lightfoot", "john-gill", "tyndale", "alpha-work"),
            StudyDesk.sortWorks(listOf("lightfoot", "alpha-work", "tyndale", "john-gill"))
        )
        // Reading preference order keeps Tyndale first when choosing a default work.
        assertEquals(
            listOf("tyndale", "john-gill", "lightfoot", "alpha-work"),
            StudyDesk.sortByPreference(listOf("lightfoot", "alpha-work", "tyndale", "john-gill"))
        )
    }

    @Test
    fun tyndaleAttributionKeepsCopyrightAndLicence() {
        val copy = CommentaryCatalog.TYNDALE_ATTRIBUTION
        assertTrue(copy.contains("Tyndale Open Study Notes"))
        assertTrue(copy.contains("Copyright © 2022 by Tyndale House Publishers"))
        assertTrue(copy.contains("CC BY-SA 4.0"))
        assertTrue(copy.contains("https://creativecommons.org/licenses/by-sa/4.0/"))
        assertTrue(copy.contains("https://tyndaleopenresources.com/"))
    }

    // Work selection and ranges

    @Test
    fun pickInitialWorkKeepsRequestedWorkOrPrefersOneCoveringTheVerse() {
        val available = listOf("tyndale", "john-gill", "lightfoot")
        assertEquals(
            "lightfoot",
            StudyDesk.pickInitialWork(available, listOf("john-gill"), "lightfoot")
        )
        assertNull(StudyDesk.pickInitialWork(emptyList(), listOf("john-gill"), "lightfoot"))
        // Not available -> first catalogue-ordered work covering the verse.
        assertEquals(
            "john-gill",
            StudyDesk.pickInitialWork(available, listOf("lightfoot", "john-gill"), "missing")
        )
        // None covering -> first available in catalogue order (Tyndale comes before Gill).
        assertEquals("tyndale", StudyDesk.pickInitialWork(available, emptyList(), null))
        assertEquals("lightfoot", StudyDesk.pickInitialWork(listOf("lightfoot"), emptyList(), null))
    }

    @Test
    fun otherWorksAtVerseSortsByPreferenceAndExcludesCurrent() {
        val works = listOf("john-gill", "tyndale", "lightfoot", "geneva")
        assertEquals(
            listOf("tyndale", "geneva", "john-gill", "lightfoot"),
            StudyDesk.otherWorksAtVerse(works, current = null)
        )
        assertEquals(
            listOf("tyndale", "geneva", "lightfoot"),
            StudyDesk.otherWorksAtVerse(works, current = "john-gill")
        )
        assertTrue(StudyDesk.otherWorksAtVerse(listOf("tyndale"), "tyndale").isEmpty())
    }

    @Test
    fun rangeLabelsReadNaturallyForSingleVersesAndRanges() {
        assertEquals("3:16", StudyDesk.rangeLabel(3, 16, 16))
        assertEquals("3:16–18", StudyDesk.rangeLabel(3, 16, 18))
        assertEquals("3:1–2", StudyDesk.rangeLabel(entry("john-gill", 43, 3, 1, 2, "body")))
        assertEquals("3:5–6", StudyDesk.rangeLabel(CommentaryRangeRef(43, 3, 5, 6)))
        assertEquals("John 3:16", StudyDesk.referenceLabel(books, 43, 3, 16))
        assertEquals("John 3", StudyDesk.chapterLabel(books, 43, 3))
        assertEquals("John 3:1–2", CommentaryRangeRef(43, 3, 1, 2).label(books))
        assertEquals("John 3:5", CommentaryRangeRef(43, 3, 5, 5).label(books))
    }

    @Test
    fun entriesCoveringIncludesBothRangeEnds() {
        val list = listOf(
            entry("work", 43, 3, 1, 2, "first"),
            entry("work", 43, 3, 5, 5, "second"),
            entry("work", 43, 3, 16, 18, "third")
        )
        assertTrue(StudyDesk.coversVerse(list, 1))
        assertTrue(StudyDesk.coversVerse(list, 2))
        assertFalse(StudyDesk.coversVerse(list, 3))
        assertTrue(StudyDesk.coversVerse(list, 17))
        assertFalse(StudyDesk.coversVerse(list, 19))
        assertEquals(listOf("third"), StudyDesk.entriesCovering(list, 18).map { it.body })
        assertTrue(StudyDesk.entriesCovering(list, 4).isEmpty())
    }

    @Test
    fun snippetCollapsesWhitespaceAndShortensLongText() {
        assertEquals("one two three", StudyDesk.plainSnippet("  one\n\ntwo\t three  "))
        assertEquals("one two…", StudyDesk.plainSnippet("one two three", 7))
        assertEquals("", StudyDesk.plainSnippet("anything", 0))
        assertEquals("short", StudyDesk.plainSnippet("short", 200))
    }

    // Recently read works

    @Test
    fun recentRoundTripsAddsDedupesAndCapsTheList() {
        assertTrue(StudyDesk.parseRecent(null).isEmpty())
        assertTrue(StudyDesk.parseRecent("not json").isEmpty())
        assertTrue(StudyDesk.parseRecent("""[{"work":"","book":1,"chapter":1,"verse":1}]""").isEmpty())

        var list = StudyDesk.parseRecent(null)
        for (v in 1..10) {
            list = StudyDesk.addRecent(list, "john-gill", 43, 3, v)
        }
        assertEquals(StudyDesk.MAX_RECENT, list.size)
        assertEquals(10, list.first().verse)
        assertEquals(3, list.last().verse)

        // Same work + passage moves to the front instead of duplicating.
        list = StudyDesk.addRecent(list, "lightfoot", 43, 3, 16)
        list = StudyDesk.addRecent(list, "john-gill", 43, 3, 5)
        assertEquals(RecentCommentary("john-gill", 43, 3, 5), list.first())
        assertEquals(1, list.count { it.work == "john-gill" && it.verse == 5 })
        assertEquals(StudyDesk.MAX_RECENT, list.size)

        val decoded = StudyDesk.parseRecent(StudyDesk.encodeRecent(list))
        assertEquals(list, decoded)
        assertEquals(StudyDesk.MAX_RECENT, decoded.size)

        // Malformed entries are skipped; duplicates are removed on read.
        val repaired = StudyDesk.parseRecent(
            """[{"work":"tyndale","book":43,"chapter":3,"verse":16},
                {"work":"tyndale","book":43,"chapter":3,"verse":16},
                {"work":"tyndale","book":0,"chapter":1,"verse":1}]"""
        )
        assertEquals(listOf(RecentCommentary("tyndale", 43, 3, 16)), repaired)
        assertEquals(
            "John Gill · John 3:5",
            StudyDesk.recentLabel(books, RecentCommentary("john-gill", 43, 3, 5))
        )
    }

    @Test
    fun studyControlsMeet44dpAndUseTheSharedRecentSetting() {
        assertTrue(StudyDesk.MIN_TARGET_DP >= 44)
        assertEquals(8, StudyDesk.MAX_RECENT)
        assertEquals("commentaryRecent", StudyDesk.RECENT_SETTING)
        val request = StudyRequest(43, 3, 16)
        assertNull(request.work)
        assertEquals("lightfoot", StudyRequest(43, 3, 16, "lightfoot").work)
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
                    "CREATE TABLE commentaries(work TEXT, book INT, chapter INT, verse_start INT, " +
                        "verse_end INT, body TEXT)"
                )
                fun row(work: String, book: Int, chapter: Int, start: Int, end: Int, body: String) {
                    st.executeUpdate(
                        "INSERT INTO commentaries VALUES('$work',$book,$chapter,$start,$end,'$body')"
                    )
                }
                row("john-gill", 43, 3, 1, 2, "Regeneration is a work of grace")
                row("john-gill", 43, 3, 5, 6, "John the Baptist was sent")
                row("john-gill", 43, 3, 16, 17, "God so loved the world")
                row("john-gill", 43, 4, 1, 3, "Christ and the Pharisees")
                row("john-gill", 44, 1, 1, 2, "The preface to Theophilus")
                row("lightfoot", 43, 3, 1, 1, "Nicodemus comes by night")
                row("lightfoot", 43, 3, 16, 16, "God so loved the world in Greek")
            }
        }
        return db
    }

    @Test
    fun sqlListsWorksCountsEntriesAndChapterRows() {
        val db = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            val works = query(conn, StudyDesk.worksQuery()) { it.getString(1) }
            assertEquals(listOf("john-gill", "lightfoot"), works)
            val counts = query(conn, StudyDesk.workCountsQuery()) { rs ->
                rs.getString(1) to rs.getInt(2)
            }.toMap()
            assertEquals(mapOf("john-gill" to 5, "lightfoot" to 2), counts)

            fun forWork(work: String, book: Int, chapter: Int, verse: Int) =
                query(conn, StudyDesk.forWorkQuery(work, book, chapter, verse)) { rs ->
                    CommentaryEntry(
                        work = rs.getString(1),
                        book = book,
                        chapter = chapter,
                        verseStart = rs.getInt(2),
                        verseEnd = rs.getInt(3),
                        body = rs.getString(4)
                    )
                }
            val atTwo = forWork("john-gill", 43, 3, 2)
            assertEquals(1, atTwo.size)
            assertEquals(1 to 2, atTwo.single().verseStart to atTwo.single().verseEnd)
            // Verse 3 has no entry even though entries surround it.
            assertTrue(forWork("john-gill", 43, 3, 3).isEmpty())
            // A verse inside a multi-verse range matches too.
            assertEquals(1, forWork("john-gill", 43, 3, 17).size)
            assertEquals("lightfoot", forWork("lightfoot", 43, 3, 16).single().work)

            fun chapterFor(work: String, book: Int, chapter: Int) =
                query(conn, StudyDesk.chapterForWorkQuery(work, book, chapter)) { rs ->
                    CommentaryEntry(
                        work = rs.getString(1),
                        book = book,
                        chapter = chapter,
                        verseStart = rs.getInt(2),
                        verseEnd = rs.getInt(3),
                        body = rs.getString(4)
                    )
                }
            assertEquals(
                listOf(1, 5, 16),
                chapterFor("john-gill", 43, 3).map { it.verseStart }
            )
            assertTrue(chapterFor("lightfoot", 43, 4).isEmpty())
        }
    }

    @Test
    fun sqlNeighboursSkipGapsAndCrossChaptersAndBooks() {
        val db = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            fun neighbors(work: String, book: Int, chapter: Int, verse: Int): CommentaryNeighbors {
                val anchor = query(conn, StudyDesk.anchorQuery(work, book, chapter, verse)) {
                    it.getInt(1)
                }.firstOrNull() ?: verse
                fun pick(direction: NeighborDirection): CommentaryRangeRef? =
                    query(
                        conn,
                        StudyDesk.neighborQuery(work, book, chapter, anchor, direction)
                    ) { rs ->
                        CommentaryRangeRef(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4))
                    }.firstOrNull()
                return CommentaryNeighbors(
                    previous = pick(NeighborDirection.PREVIOUS),
                    next = pick(NeighborDirection.NEXT)
                )
            }

            // Inside an entry, Previous/Next move to the previous/next entry, never itself.
            val atOne = neighbors("john-gill", 43, 3, 1)
            assertNull(atOne.previous)
            assertEquals(CommentaryRangeRef(43, 3, 5, 6), atOne.next)

            val atTwo = neighbors("john-gill", 43, 3, 2)
            assertNull(atTwo.previous)
            assertEquals(CommentaryRangeRef(43, 3, 5, 6), atTwo.next)

            // A gap verse lands on the nearest entries before/after it.
            val gap = neighbors("john-gill", 43, 3, 3)
            assertEquals(CommentaryRangeRef(43, 3, 1, 2), gap.previous)
            assertEquals(CommentaryRangeRef(43, 3, 5, 6), gap.next)

            // Next crosses into the following chapter.
            val atSeventeen = neighbors("john-gill", 43, 3, 17)
            assertEquals(CommentaryRangeRef(43, 3, 5, 6), atSeventeen.previous)
            assertEquals(CommentaryRangeRef(43, 4, 1, 3), atSeventeen.next)

            // Previous crosses back a chapter, and Next crosses into Acts.
            val atChapterFour = neighbors("john-gill", 43, 4, 1)
            assertEquals(CommentaryRangeRef(43, 3, 16, 17), atChapterFour.previous)
            assertEquals(CommentaryRangeRef(44, 1, 1, 2), atChapterFour.next)

            // First and last entries of a work have one-sided neighbours.
            val first = neighbors("john-gill", 44, 1, 1)
            assertEquals(CommentaryRangeRef(43, 4, 1, 3), first.previous)
            assertNull(first.next)

            val last = neighbors("lightfoot", 43, 3, 16)
            assertEquals(CommentaryRangeRef(43, 3, 1, 1), last.previous)
            assertNull(last.next)
            assertNotNull(last.previous)
        }
    }

    @Test
    fun sqlSearchCanBeScopedToOneWorkOrAcrossAllWorks() {
        val db = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            fun search(raw: String, limit: Int, work: String? = null) =
                BibleSearchSql.commentaryQuery(raw, limit, work)?.let { request ->
                    query(conn, request) { rs ->
                        Triple(rs.getString(1), rs.getInt(2), rs.getInt(4))
                    }
                } ?: emptyList()

            val all = search("loved", 10)
            assertEquals(setOf("john-gill", "lightfoot"), all.map { it.first }.toSet())
            val lightfootOnly = search("loved", 10, work = "lightfoot")
            assertEquals(listOf("lightfoot"), lightfootOnly.map { it.first })
            assertTrue(search("loved", 10, work = "unknown").isEmpty())
            assertTrue(search("", 10).isEmpty())
            assertTrue(search("loved", 0).isEmpty())
            // Literal '%' and '_' do not act as SQL wildcards.
            assertTrue(search("%", 10).isEmpty())
        }
    }

    @Test
    fun olderLibraryWithoutCommentariesFallsBackToEmpty() {
        val db = File(temp.root, "old.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
            }
            val works = queryOrFallback(emptyList()) {
                query(conn, StudyDesk.worksQuery()) { it.getString(1) }
            }
            val found = queryOrFallback(emptyList()) {
                query(conn, StudyDesk.forWorkQuery("john-gill", 43, 3, 16)) { it.getString(1) }
            }
            assertTrue(works.isEmpty())
            assertTrue(found.isEmpty())
        }
    }
}
