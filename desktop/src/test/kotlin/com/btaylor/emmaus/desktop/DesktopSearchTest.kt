package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.PassageHistory
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind
import kotlinx.coroutines.CancellationException
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSearchTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-search-test").toFile().also { tempDirs += it }

    private val sampleBooks = listOf(
        Book(1, "Genesis", "Gen", "OT", "Law", 50),
        Book(19, "Psalms", "Ps", "OT", "Wisdom", 150),
        Book(43, "John", "John", "NT", "Gospels", 21),
        Book(62, "1 John", "1 John", "NT", "Epistles", 5)
    )

    private fun fakeCore(dir: File): File {
        val db = File(dir, "core.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate(
                    "CREATE TABLE translations(code TEXT PRIMARY KEY, name TEXT, short TEXT, " +
                        "lang_code TEXT, direction TEXT, has_strongs INT DEFAULT 0, has_red INT DEFAULT 0, " +
                        "has_interlinear INT DEFAULT 0, license TEXT, attribution TEXT, source TEXT, sort INT)"
                )
                st.executeUpdate(
                    "CREATE TABLE books(id INTEGER PRIMARY KEY, name TEXT, short TEXT, testament TEXT, " +
                        "genre TEXT, chapters INT, sort INT)"
                )
                st.executeUpdate(
                    "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT, " +
                        "tokens TEXT, has_red INT DEFAULT 0, PRIMARY KEY(translation,book,chapter,verse)) WITHOUT ROWID"
                )
                st.executeUpdate(
                    "CREATE VIRTUAL TABLE search USING fts4(translation,book,chapter,verse,text, " +
                        "tokenize=unicode61 \"remove_diacritics=1\")"
                )
                st.executeUpdate(
                    "CREATE TABLE commentaries(work TEXT, book INT, chapter INT, verse_start INT, " +
                        "verse_end INT, body TEXT)"
                )
                st.executeUpdate(
                    "CREATE TABLE strongs(id TEXT, lang TEXT, lemma TEXT, translit TEXT, pronounce TEXT, " +
                        "derivation TEXT, definition TEXT, kjv_usage TEXT, gloss TEXT, morph TEXT, " +
                        "parent TEXT, extended TEXT)"
                )
                st.executeUpdate("CREATE TABLE morph(codes TEXT, expansion TEXT)")
                st.executeUpdate("CREATE TABLE dictionary(id INT, source TEXT, headword TEXT, body TEXT)")
                st.executeUpdate(
                    "CREATE TABLE occurrences(strongs TEXT, book INT, chapter INT, verse INT, form TEXT, morph TEXT)"
                )
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
                fun translation(
                    code: String,
                    name: String,
                    short: String,
                    lang: String,
                    sort: Int
                ) {
                    st.executeUpdate(
                        "INSERT INTO translations VALUES('$code','$name','$short','$lang','ltr',0,0,0," +
                            "'Public domain','$code credit','local',$sort)"
                    )
                }
                translation("KJV", "King James Version", "KJV", "en", 1)
                translation("BSB", "Berean Standard Bible", "BSB", "en", 2)
                translation("WEB", "World English Bible", "WEB", "en", 3)
                translation("ASV", "American Standard Version", "ASV", "en", 4)
                translation("LUT", "Luther 1912", "LUT", "de", 5)
                translation("GRK", "Greek New Testament", "GRK", "grc", 6)
                translation("HEB", "Hebrew Bible", "HEB", "he", 7)
                st.executeUpdate("INSERT INTO books VALUES(1,'Genesis','Gen','OT','Law',50,1)")
                st.executeUpdate("INSERT INTO books VALUES(19,'Psalms','Ps','OT','Wisdom',150,19)")
                st.executeUpdate("INSERT INTO books VALUES(43,'John','John','NT','Gospels',21,43)")
                st.executeUpdate("INSERT INTO books VALUES(62,'1 John','1 John','NT','Epistles',5,62)")

                fun verse(code: String, book: Int, chapter: Int, verse: Int, text: String) {
                    conn.prepareStatement(
                        "INSERT INTO verses(translation,book,chapter,verse,text,tokens,has_red) VALUES(?,?,?,?,?,?,0)"
                    ).use { ps ->
                        ps.setString(1, code)
                        ps.setInt(2, book)
                        ps.setInt(3, chapter)
                        ps.setInt(4, verse)
                        ps.setString(5, text)
                        ps.setString(6, "[]")
                        ps.executeUpdate()
                    }
                }
                fun fts(code: String, book: Int, chapter: Int, verse: Int, text: String) {
                    conn.prepareStatement(
                        "INSERT INTO search(translation,book,chapter,verse,text) VALUES(?,?,?,?,?)"
                    ).use { ps ->
                        ps.setString(1, code)
                        ps.setInt(2, book)
                        ps.setInt(3, chapter)
                        ps.setInt(4, verse)
                        ps.setString(5, text)
                        ps.executeUpdate()
                    }
                }

                val genesis = "In the beginning God created the heavens and the earth."
                val shepherd = "The LORD is my shepherd; I shall not want."
                val john316 = "For God so loved the world, that he gave his only begotten Son."
                val john317 = "For God sent not his Son into the world to condemn the world."
                val bsb316 = "For God so loved the world, that he gave his one and only Son."
                val greek = "οὕτως γὰρ ἠγάπησεν ὁ θεὸς τὸν κόσμον"
                val hebrew = "יְהוָה רֹעִי לֹא אֶחְסָר"
                val luther = "Denn also hat Gott die Welt geliebt."

                verse("KJV", 1, 1, 1, genesis)
                verse("KJV", 19, 23, 1, shepherd)
                verse("KJV", 43, 3, 16, john316)
                verse("KJV", 43, 3, 17, john317)
                verse("BSB", 43, 3, 16, bsb316)
                verse("GRK", 43, 3, 16, greek)
                verse("HEB", 19, 23, 1, hebrew)
                verse("LUT", 43, 3, 16, luther)
                verse("LUT", 43, 3, 17, "discount 50% today")
                verse("LUT", 43, 3, 18, "discount 500 only")
                verse("LUT", 43, 3, 19, "code a_b now")
                verse("LUT", 43, 3, 20, "code axb now")

                // ASV has no FTS rows: 210 literal-fallback verses for paging tests.
                conn.autoCommit = false
                for (i in 1..210) verse("ASV", 43, 3, i, "Mercy verse $i")
                conn.commit()
                conn.autoCommit = true

                fts("KJV", 1, 1, 1, genesis)
                fts("KJV", 19, 23, 1, shepherd)
                fts("KJV", 43, 3, 16, john316)
                fts("KJV", 43, 3, 17, john317)
                fts("BSB", 43, 3, 16, bsb316)

                st.executeUpdate(
                    "INSERT INTO commentaries VALUES('MH',43,3,16,16,'Commentary body about love and grace')"
                )
                st.executeUpdate(
                    "INSERT INTO commentaries VALUES('MH',1,1,1,1,'Commentary body about creation')"
                )
                st.executeUpdate("INSERT INTO dictionary VALUES(1,'Easton','Love','Love body about charity')")
                st.executeUpdate("INSERT INTO dictionary VALUES(2,'Smith','Love','Smith love entry')")
                st.executeUpdate("INSERT INTO dictionary VALUES(3,'Easton','Grace','Grace body')")
                st.executeUpdate(
                    "INSERT INTO strongs VALUES('G25','greek','αγαπαω','agapao','ag-ap-ah-o','','to love','loved','love','','','')"
                )
                st.executeUpdate(
                    "INSERT INTO strongs VALUES('G26','greek','αγαπη','agape','ag-ah-pay','','love','love','love','','','')"
                )
                st.executeUpdate(
                    "INSERT INTO strongs VALUES('H430','hebrew','אלהים','elohim','el-o-heem','','God','God','God','','','')"
                )
                st.executeUpdate("INSERT INTO morph VALUES('V-AAI-3S','Function=Verb; Tense=Aorist; Voice=Active; Mood=Indicative')")
                st.executeUpdate("INSERT INTO occurrences VALUES('G25',43,3,16,'ἠγάπησεν','V-AAI-3S')")
            }
        }
        return db
    }

    private fun fakePack(file: File, code: String, text: String): File {
        file.parentFile?.mkdirs()
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
                st.executeUpdate("INSERT INTO meta VALUES('translation','$code')")
                st.executeUpdate(
                    "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT, " +
                        "tokens TEXT, has_red INT DEFAULT 0, PRIMARY KEY(translation,book,chapter,verse)) WITHOUT ROWID"
                )
                st.executeUpdate(
                    "CREATE VIRTUAL TABLE search USING fts4(translation,book,chapter,verse,text, " +
                        "tokenize=unicode61 \"remove_diacritics=1\")"
                )
            }
            conn.prepareStatement(
                "INSERT INTO verses VALUES(?,43,3,16,?, '[]',0)"
            ).use { ps ->
                ps.setString(1, code)
                ps.setString(2, text)
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "INSERT INTO search(translation,book,chapter,verse,text) VALUES(?,43,3,16,?)"
            ).use { ps ->
                ps.setString(1, code)
                ps.setString(2, text)
                ps.executeUpdate()
            }
        }
        return file
    }

    @Test
    fun referenceParserAcceptsCommonFormsAndRejectsNonsense() {
        assertEquals(SearchReference(43, 3, 16), DesktopReferenceParser.parse("John 3:16", sampleBooks))
        assertEquals(SearchReference(43, 3, 16), DesktopReferenceParser.parse("  john   3 : 16 ", sampleBooks))
        assertEquals(SearchReference(43, 3, 16), DesktopReferenceParser.parse("John 3.16", sampleBooks))
        assertEquals(SearchReference(43, 3, 16), DesktopReferenceParser.parse("Jn 3:16", sampleBooks))
        assertEquals(SearchReference(62, 2, 3), DesktopReferenceParser.parse("1 John 2:3", sampleBooks))
        assertEquals(SearchReference(62, 2, 3), DesktopReferenceParser.parse("1john 2:3", sampleBooks))
        assertEquals(SearchReference(19, 23, null), DesktopReferenceParser.parse("Ps 23", sampleBooks))
        assertEquals(SearchReference(19, 23, 1), DesktopReferenceParser.parse("Psalm 23:1", sampleBooks))
        assertEquals(SearchReference(19, 23, 1), DesktopReferenceParser.parse("psa 23:1-6", sampleBooks))
        assertEquals(SearchReference(1, 1, 1), DesktopReferenceParser.parse("Gen. 1:1", sampleBooks))
        assertEquals(SearchReference(1, 1, 1), DesktopReferenceParser.parse("genesis 1:1", sampleBooks))

        assertNull(DesktopReferenceParser.parse("", sampleBooks))
        assertNull(DesktopReferenceParser.parse("John", sampleBooks))
        assertNull(DesktopReferenceParser.parse("3:16", sampleBooks))
        assertNull(DesktopReferenceParser.parse("John 0:1", sampleBooks))
        assertNull(DesktopReferenceParser.parse("John 3:0", sampleBooks))
        assertNull(DesktopReferenceParser.parse("John 99:1", sampleBooks))
        assertNull(DesktopReferenceParser.parse("love", sampleBooks))
        assertNull(DesktopReferenceParser.parse("AND", sampleBooks))
    }

    @Test
    fun referenceLabelsAndStrongsDetection() {
        val john = sampleBooks.first { it.id == 43 }
        val psalms = sampleBooks.first { it.id == 19 }
        assertEquals("John 3:16", DesktopReferenceParser.label(john, 3, 16))
        assertEquals("Psalms 23", DesktopReferenceParser.label(psalms, 23, null))
        assertEquals("Book 4", DesktopReferenceParser.label(null, 4, null))
        assertTrue(DesktopReferenceParser.looksLikeStrongs("G26"))
        assertTrue(DesktopReferenceParser.looksLikeStrongs("h0430"))
        assertTrue(DesktopReferenceParser.looksLikeStrongs("G 0025"))
        assertFalse(DesktopReferenceParser.looksLikeStrongs("love"))
        assertFalse(DesktopReferenceParser.looksLikeStrongs("John 3:16"))
    }

    @Test
    fun scopesFilterAcrossTestamentsAndBooks() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            assertEquals(listOf(1), bible.search("beginning", "KJV").map { it.book })
            assertEquals(listOf(1), bible.search("beginning", "KJV", SearchScope(SearchScopeKind.OLD)).map { it.book })
            assertTrue(bible.search("beginning", "KJV", SearchScope(SearchScopeKind.NEW)).isEmpty())
            assertTrue(bible.search("beginning", "KJV", SearchScope(SearchScopeKind.BOOK, 43)).isEmpty())

            val psalm = bible.search("shepherd", "KJV", SearchScope(SearchScopeKind.BOOK, 19))
            assertEquals(listOf(19), psalm.map { it.book })
            assertTrue(bible.search("shepherd", "KJV", SearchScope(SearchScopeKind.NEW)).isEmpty())

            val newTestament = bible.search("loved", "KJV", SearchScope(SearchScopeKind.NEW))
            assertTrue(newTestament.any { it.book == 43 && it.chapter == 3 && it.verse == 16 })
            assertTrue(bible.search("loved", "KJV", SearchScope(SearchScopeKind.OLD)).isEmpty())
            assertTrue(newTestament.all { it.snippet.contains('⟦') })
        }
    }

    @Test
    fun oneBoxSearchReturnsVersesCommentaryDictionaryAndStrongs() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val results = DesktopSearchEngine.search(
                bible,
                "love",
                SearchScope.All,
                SearchTranslationMode.AllInstalled
            )
            assertNull(results.error)
            assertTrue(results.hits.any { it.translation == "KJV" && it.hit.book == 43 })
            assertTrue(results.commentary.any { it.work == "MH" && it.book == 43 })
            assertTrue(results.dictionary.any { it.headword == "Love" })
            assertTrue(results.strongs.any { it.id == "G25" || it.id == "G26" })
            assertTrue(results.totalCount > 0)
            assertFalse(results.isEmpty)

            val direct = DesktopSearchEngine.search(
                bible,
                "G0025",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertEquals(listOf("G25"), direct.strongs.map { it.id })

            assertEquals(1, bible.morphologicalOccurrences("V-AAI-3S").size)
            assertEquals("verb, aorist, active, indicative", com.btaylor.emmaus.data.Morphology.greek("V-AAI-3S", bible.morphExpansion("V-AAI-3S")))
        }
    }

    @Test
    fun wholeLibrarySearchMergesInstalledTranslationsAndRoutesPacks() {
        val dir = tempDir()
        val core = fakeCore(dir)
        val store = DesktopPackStore(File(dir, "packs"))
        DesktopBible(core.path, store).use { bible ->
            assertFalse(bible.isInstalled("WEB"))
            assertTrue(bible.needsPack("WEB"))

            val missing = DesktopSearchEngine.search(
                bible,
                "loved",
                mode = SearchTranslationMode.Only("WEB")
            )
            val missingError = assertNotNull(missing.error)
            assertTrue(missingError.contains("not installed"))
            assertTrue(missing.hits.isEmpty())

            val before = DesktopSearchEngine.search(bible, "loved")
            assertTrue(before.hits.any { it.translation == "KJV" })
            assertTrue(before.hits.any { it.translation == "BSB" })
            assertFalse(before.hits.any { it.translation == "WEB" })

            val source = fakePack(File(dir, "web-source.db"), "WEB", "World English Bible says God loved the world")
            assertEquals("WEB", store.install(source, expectedCode = "WEB"))
            assertTrue(bible.isInstalled("WEB"))
            assertFalse(bible.needsPack("WEB"))

            val after = DesktopSearchEngine.search(bible, "loved")
            assertTrue(after.hits.any { it.translation == "WEB" })
            assertTrue(after.hits.filter { it.translation == "WEB" }.all { it.hit.verse == 16 })

            val onlyWeb = DesktopSearchEngine.search(bible, "loved", mode = SearchTranslationMode.Only("WEB"))
            assertNull(onlyWeb.error)
            assertTrue(onlyWeb.hits.isNotEmpty())
            assertTrue(onlyWeb.hits.all { it.translation == "WEB" })

            // Luther is in the core without FTS rows: literal fallback still works.
            val luther = bible.search("geliebt", "LUT")
            assertEquals(1, luther.size)
            assertTrue(luther.single().snippet.contains("⟦geliebt⟧"))

            assertTrue(store.remove("WEB"))
            val removed = DesktopSearchEngine.search(bible, "loved", mode = SearchTranslationMode.Only("WEB"))
            assertNotNull(removed.error)
            assertTrue(removed.hits.isEmpty())
            assertFalse(DesktopSearchEngine.search(bible, "loved").hits.any { it.translation == "WEB" })
        }
    }

    @Test
    fun loadMorePagesPastTwoHundredAndReportsTruncation() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val all = bible.search("mercy", "ASV", limit = 203)
            assertEquals(203, all.size)
            assertEquals(1, all.first().verse)

            val firstPage = DesktopSearchEngine.search(
                bible,
                "mercy",
                mode = SearchTranslationMode.Only("ASV"),
                limit = DesktopSearchEngine.DEFAULT_LIMIT
            )
            assertEquals(200, firstPage.hits.size)
            assertTrue(firstPage.truncated)

            val nextPage = DesktopSearchEngine.search(
                bible,
                "mercy",
                mode = SearchTranslationMode.Only("ASV"),
                limit = DesktopSearchEngine.DEFAULT_LIMIT + DesktopSearchEngine.PAGE_STEP
            )
            assertEquals(210, nextPage.hits.size)
            assertFalse(nextPage.truncated)
        }
    }

    @Test
    fun literalFallbackEscapesWildcardsAndRequiresEveryTerm() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            assertEquals(listOf(17), bible.search("50%", "LUT").map { it.verse })
            assertEquals(listOf(19), bible.search("a_b", "LUT").map { it.verse })
            assertEquals(listOf(17, 18), bible.search("discount", "LUT").map { it.verse })
            assertEquals(listOf(17), bible.search("discount today", "LUT").map { it.verse })
            assertTrue(bible.search("discount missing", "LUT").isEmpty())
            assertTrue(bible.searchCommentary("100%").isEmpty())
            assertTrue(bible.dictionarySearch("%").isEmpty())
        }
    }

    @Test
    fun diacriticFoldedSearchMatchesUnpointedGreekAndHebrew() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val greekHits = bible.search("θεος", "GRK")
            assertEquals(1, greekHits.size)
            assertEquals(43, greekHits.single().book)
            assertEquals(16, greekHits.single().verse)
            assertTrue(greekHits.single().text.contains("θεὸς"))

            val hebrewHits = bible.search("יהוה", "HEB")
            assertEquals(1, hebrewHits.size)
            assertEquals(19, hebrewHits.single().book)
            assertTrue(bible.search("יהוה", "HEB", SearchScope(SearchScopeKind.NEW)).isEmpty())

            // A real term in an indexed translation still uses FTS with highlights.
            val ftsHits = bible.search("loved", "BSB")
            assertTrue(ftsHits.isNotEmpty())
            assertTrue(ftsHits.all { it.snippet.contains('⟦') })
        }
    }

    @Test
    fun cancellationStopsSearchPromptly() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            assertFailsWith<CancellationException> {
                bible.search("loved", "KJV", isActive = { false })
            }
            assertFailsWith<CancellationException> {
                DesktopSearchEngine.search(bible, "loved", isActive = { false })
            }
            // Cancelling partway through a large literal scan must also stop it.
            val checks = AtomicInteger(0)
            assertFailsWith<CancellationException> {
                DesktopSearchEngine.search(
                    bible,
                    "mercy",
                    mode = SearchTranslationMode.Only("ASV"),
                    limit = 500,
                    isActive = { checks.incrementAndGet() <= 5 }
                )
            }
            assertTrue(checks.get() >= 5)
            // The bible is still usable after a cancelled search.
            assertTrue(bible.search("loved", "KJV").isNotEmpty())
        }
    }

    @Test
    fun translationModeRoundTripsStoredSetting() {
        assertEquals(SearchTranslationMode.AllInstalled, SearchTranslationMode.parse(null))
        assertEquals(SearchTranslationMode.AllInstalled, SearchTranslationMode.parse(""))
        assertEquals(SearchTranslationMode.AllInstalled, SearchTranslationMode.parse("ALL"))
        assertEquals(SearchTranslationMode.Only("KJV"), SearchTranslationMode.parse("KJV"))
        assertEquals("all", SearchTranslationMode.AllInstalled.storageValue())
        assertEquals("WEB", SearchTranslationMode.Only("WEB").storageValue())
    }

    @Test
    fun passageHistoryBackForwardAndDropForward() {
        val history = PassageHistory(limit = 4)
        history.start(PassageHistory.Entry(43, 1, null))
        history.push(PassageHistory.Entry(43, 3, 16))
        history.push(PassageHistory.Entry(19, 23, 1))
        assertTrue(history.canGoBack)
        assertFalse(history.canGoForward)
        assertEquals(PassageHistory.Entry(43, 3, 16), history.back())
        assertTrue(history.canGoForward)
        assertEquals(PassageHistory.Entry(19, 23, 1), history.forward())

        history.back()
        history.push(PassageHistory.Entry(1, 1, 1))
        assertFalse(history.canGoForward)
        assertEquals(PassageHistory.Entry(1, 1, 1), history.current)
        // The same entry twice is collapsed.
        history.push(PassageHistory.Entry(1, 1, 1))
        assertEquals(3, history.size)
    }
}
