package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.CommentaryCatalog
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CommentaryEra
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopStudyTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-study-desk-test").toFile().also { tempDirs += it }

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
        val groups = DesktopCommentary.groupedWorks(shipped)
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
            assertTrue(info.author.isNotBlank(), "${info.id} author")
            assertTrue(info.dates.isNotBlank(), "${info.id} dates")
            assertTrue(info.about.isNotBlank(), "${info.id} about")
            assertTrue(info.license.isNotBlank(), "${info.id} license")
            assertTrue(info.sourceUrl.startsWith("https://"), "${info.id} source")
            assertTrue(info.attribution.isNotBlank(), "${info.id} attribution")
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
        val groups = DesktopCommentary.groupedWorks(listOf("zeta-work", "tyndale", "alpha-work"))
        assertEquals(listOf(CommentaryEra.MODERN, CommentaryEra.OTHER), groups.map { it.era })
        assertEquals(listOf("alpha-work", "zeta-work"), groups.last().works.map { it.id })
        assertEquals("Alpha Work", DesktopCommentary.workName("alpha-work"))
        // Catalogue (library) order: Puritans before 19th century before Modern; unknown last.
        assertEquals(
            listOf("lightfoot", "john-gill", "tyndale", "alpha-work"),
            DesktopCommentary.sortWorks(listOf("lightfoot", "alpha-work", "tyndale", "john-gill"))
        )
        // Reading preference order keeps Tyndale first when choosing a default work.
        assertEquals(
            listOf("tyndale", "john-gill", "lightfoot", "alpha-work"),
            DesktopCommentary.sortByPreference(listOf("lightfoot", "alpha-work", "tyndale", "john-gill"))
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
            DesktopCommentary.pickInitialWork(available, listOf("john-gill"), "lightfoot")
        )
        assertNull(DesktopCommentary.pickInitialWork(emptyList(), listOf("john-gill"), "lightfoot"))
        // Not available -> first catalogue-ordered work covering the verse.
        assertEquals(
            "john-gill",
            DesktopCommentary.pickInitialWork(available, listOf("lightfoot", "john-gill"), "missing")
        )
        // None covering -> first available in catalogue order (Tyndale comes before Gill).
        assertEquals(
            "tyndale",
            DesktopCommentary.pickInitialWork(available, emptyList(), null)
        )
        assertEquals(
            "lightfoot",
            DesktopCommentary.pickInitialWork(listOf("lightfoot"), emptyList(), null)
        )
    }

    @Test
    fun rangeLabelsReadNaturallyForSingleVersesAndRanges() {
        assertEquals("3:16", DesktopCommentary.rangeLabel(3, 16, 16))
        assertEquals("3:16–18", DesktopCommentary.rangeLabel(3, 16, 18))
        assertEquals(
            "3:1–2",
            DesktopCommentary.rangeLabel(entry("john-gill", 43, 3, 1, 2, "body"))
        )
        assertEquals(
            "3:5–6",
            DesktopCommentary.rangeLabel(CommentaryRangeRef(43, 3, 5, 6))
        )
        assertEquals(
            "John 3:16",
            DesktopCommentary.referenceLabel(books, 43, 3, 16)
        )
        assertEquals("John 3", DesktopCommentary.chapterLabel(books, 43, 3))
    }

    @Test
    fun entriesCoveringIncludesBothRangeEnds() {
        val list = listOf(
            entry("work", 43, 3, 1, 2, "first"),
            entry("work", 43, 3, 5, 5, "second"),
            entry("work", 43, 3, 16, 18, "third")
        )
        assertTrue(DesktopCommentary.coversVerse(list, 1))
        assertTrue(DesktopCommentary.coversVerse(list, 2))
        assertFalse(DesktopCommentary.coversVerse(list, 3))
        assertTrue(DesktopCommentary.coversVerse(list, 17))
        assertFalse(DesktopCommentary.coversVerse(list, 19))
        assertEquals(listOf("third"), DesktopCommentary.entriesCovering(list, 18).map { it.body })
        assertTrue(DesktopCommentary.entriesCovering(list, 4).isEmpty())
    }

    @Test
    fun snippetCollapsesWhitespaceAndShortensLongText() {
        assertEquals("one two three", DesktopCommentary.plainSnippet("  one\n\ntwo\t three  "))
        assertEquals("one two…", DesktopCommentary.plainSnippet("one two three", 7))
        assertEquals("", DesktopCommentary.plainSnippet("anything", 0))
        assertEquals("short", DesktopCommentary.plainSnippet("short", 200))
    }

    // Recently read works

    @Test
    fun recentRoundTripsAddsDedupesAndCapsTheList() {
        val empty = DesktopCommentary.parseRecent(null)
        assertTrue(empty.isEmpty())
        assertTrue(DesktopCommentary.parseRecent("not json").isEmpty())
        assertTrue(DesktopCommentary.parseRecent("""[{"work":"","book":1,"chapter":1,"verse":1}]""").isEmpty())

        var list = DesktopCommentary.parseRecent(null)
        for (v in 1..10) {
            list = DesktopCommentary.addRecent(list, "john-gill", 43, 3, v)
        }
        assertEquals(DesktopCommentary.MAX_RECENT, list.size)
        assertEquals(10, list.first().verse)
        assertEquals(3, list.last().verse)

        // Same work + passage moves to the front instead of duplicating.
        list = DesktopCommentary.addRecent(list, "lightfoot", 43, 3, 16)
        list = DesktopCommentary.addRecent(list, "john-gill", 43, 3, 5)
        assertEquals(RecentCommentary("john-gill", 43, 3, 5), list.first())
        assertEquals(1, list.count { it.work == "john-gill" && it.verse == 5 })
        assertEquals(DesktopCommentary.MAX_RECENT, list.size)

        val decoded = DesktopCommentary.parseRecent(DesktopCommentary.encodeRecent(list))
        assertEquals(list, decoded)
        assertEquals(DesktopCommentary.MAX_RECENT, decoded.size)

        // Malformed entries are skipped; duplicates are removed on read.
        val repaired = DesktopCommentary.parseRecent(
            """[{"work":"tyndale","book":43,"chapter":3,"verse":16},
                {"work":"tyndale","book":43,"chapter":3,"verse":16},
                {"work":"tyndale","book":0,"chapter":1,"verse":1}]"""
        )
        assertEquals(listOf(RecentCommentary("tyndale", 43, 3, 16)), repaired)
        assertEquals(
            "John Gill · John 3:5",
            DesktopCommentary.recentLabel(books, RecentCommentary("john-gill", 43, 3, 5))
        )
    }

    @Test
    fun enterSubmitHelperOnlyFiresOnEnterKeyDown() {
        assertTrue(DesktopCommentary.shouldSubmitOnEnter(isKeyDown = true, isEnter = true))
        assertFalse(DesktopCommentary.shouldSubmitOnEnter(isKeyDown = false, isEnter = true))
        assertFalse(DesktopCommentary.shouldSubmitOnEnter(isKeyDown = true, isEnter = false))
        assertFalse(DesktopCommentary.shouldSubmitOnEnter(isKeyDown = false, isEnter = false))
    }

    @Test
    fun studyControlsMeetThe44dpTargetAndNavigationIsWired() {
        assertTrue(DesktopCommentary.MIN_TARGET_DP >= 44)
        assertEquals("Study desk", DesktopScreen.STUDY.title)
        assertEquals(DesktopMenuId.NAVIGATE, DesktopMenuModel.menuFor(DesktopMenuAction.NAV_STUDY)?.id)
        assertEquals("Study desk", DesktopMenuModel.labelFor(DesktopMenuAction.NAV_STUDY, speaking = false))
        assertTrue(DesktopScreen.STUDY in DesktopSidebar.scrollableItems(DesktopScreen.entries))
    }

    // Database queries

    private fun fakeCore(dir: File): File {
        val db = File(dir, "core.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("CREATE TABLE commentaries(work TEXT, book INT, chapter INT, verse_start INT, verse_end INT, body TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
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

    private fun withBible(block: (DesktopBible) -> Unit) {
        val dir = tempDir()
        val db = fakeCore(dir)
        DesktopBible(db.path, DesktopPackStore(File(dir, "packs"))).use(block)
    }

    @Test
    fun databaseListsWorksCountsEntriesAndChapterRows() = withBible { bible ->
        assertEquals(listOf("john-gill", "lightfoot"), bible.commentaryWorks())
        assertEquals(mapOf("john-gill" to 5, "lightfoot" to 2), bible.commentaryWorkCounts())

        val atTwo = bible.commentaryForWork("john-gill", 43, 3, 2)
        assertEquals(1, atTwo.size)
        assertEquals(1 to 2, atTwo.single().verseStart to atTwo.single().verseEnd)
        // Verse 3 has no entry even though entries surround it.
        assertTrue(bible.commentaryForWork("john-gill", 43, 3, 3).isEmpty())
        // A verse inside a multi-verse range matches too.
        assertEquals(1, bible.commentaryForWork("john-gill", 43, 3, 17).size)
        assertEquals("lightfoot", bible.commentaryForWork("lightfoot", 43, 3, 16).single().work)

        val chapter = bible.commentaryChapterForWork("john-gill", 43, 3)
        assertEquals(listOf(1, 5, 16), chapter.map { it.verseStart })
        assertTrue(bible.commentaryChapterForWork("lightfoot", 43, 4).isEmpty())

        val allAtTwo = bible.commentary(43, 3, 2)
        assertEquals(listOf("john-gill"), allAtTwo.map { it.work })
    }

    @Test
    fun neighboursSkipGapsAndCrossChaptersAndBooks() = withBible { bible ->
        // Inside an entry, Previous/Next move to the previous/next entry, never itself.
        val atOne = bible.commentaryNeighbors("john-gill", 43, 3, 1)
        assertNull(atOne.previous)
        assertEquals(CommentaryRangeRef(43, 3, 5, 6), atOne.next)

        val atTwo = bible.commentaryNeighbors("john-gill", 43, 3, 2)
        assertNull(atTwo.previous)
        assertEquals(CommentaryRangeRef(43, 3, 5, 6), atTwo.next)

        // A gap verse lands on the nearest entries before/after it.
        val gap = bible.commentaryNeighbors("john-gill", 43, 3, 3)
        assertEquals(CommentaryRangeRef(43, 3, 1, 2), gap.previous)
        assertEquals(CommentaryRangeRef(43, 3, 5, 6), gap.next)

        // Next crosses into the following chapter.
        val atSeventeen = bible.commentaryNeighbors("john-gill", 43, 3, 17)
        assertEquals(CommentaryRangeRef(43, 3, 5, 6), atSeventeen.previous)
        assertEquals(CommentaryRangeRef(43, 4, 1, 3), atSeventeen.next)

        // Previous crosses back a chapter, and Next crosses into Acts.
        val atChapterFour = bible.commentaryNeighbors("john-gill", 43, 4, 1)
        assertEquals(CommentaryRangeRef(43, 3, 16, 17), atChapterFour.previous)
        assertEquals(CommentaryRangeRef(44, 1, 1, 2), atChapterFour.next)

        // First and last entries of a work have one-sided neighbours.
        val first = bible.commentaryNeighbors("john-gill", 44, 1, 1)
        assertEquals(CommentaryRangeRef(43, 4, 1, 3), first.previous)
        assertNull(first.next)

        val last = bible.commentaryNeighbors("lightfoot", 43, 3, 16)
        assertEquals(CommentaryRangeRef(43, 3, 1, 1), last.previous)
        assertNull(last.next)
        assertNotNull(last.previous)
    }

    @Test
    fun searchCanBeScopedToOneWorkOrAcrossAllWorks() = withBible { bible ->
        val all = bible.searchCommentary("loved", limit = 10)
        assertEquals(setOf("john-gill", "lightfoot"), all.map { it.work }.toSet())
        val lightfootOnly = bible.searchCommentary("loved", limit = 10, work = "lightfoot")
        assertEquals(listOf("lightfoot"), lightfootOnly.map { it.work })
        val none = bible.searchCommentary("loved", limit = 10, work = "unknown")
        assertTrue(none.isEmpty())
        assertTrue(bible.searchCommentary("", limit = 10).isEmpty())
        assertTrue(bible.searchCommentary("loved", limit = 0).isEmpty())
        // Literal '%' and '_' do not act as SQL wildcards.
        assertTrue(bible.searchCommentary("%", limit = 10).isEmpty())
    }
}
