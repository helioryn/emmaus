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
        Book(31, "Obadiah", "Obad", "OT", "Minor Prophets", 1),
        Book(43, "John", "John", "NT", "Gospels", 21),
        Book(44, "Acts", "Acts", "NT", "History", 28),
        Book(57, "Philemon", "Phlm", "NT", "Pauline Epistles", 1),
        Book(59, "James", "Jas", "NT", "General Epistles", 5),
        Book(62, "1 John", "1 John", "NT", "General Epistles", 5),
        Book(63, "2 John", "2 John", "NT", "General Epistles", 1),
        Book(64, "3 John", "3 John", "NT", "General Epistles", 1),
        Book(65, "Jude", "Jude", "NT", "General Epistles", 1)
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
                translation("TR", "Textus Receptus", "TR", "grc", 8)
                st.executeUpdate("INSERT INTO books VALUES(1,'Genesis','Gen','OT','Law',50,1)")
                st.executeUpdate("INSERT INTO books VALUES(19,'Psalms','Ps','OT','Wisdom',150,19)")
                st.executeUpdate("INSERT INTO books VALUES(31,'Obadiah','Obad','OT','Minor Prophets',1,31)")
                st.executeUpdate("INSERT INTO books VALUES(43,'John','John','NT','Gospels',21,43)")
                st.executeUpdate("INSERT INTO books VALUES(44,'Acts','Acts','NT','History',28,44)")
                st.executeUpdate("INSERT INTO books VALUES(57,'Philemon','Phlm','NT','Pauline Epistles',1,57)")
                st.executeUpdate("INSERT INTO books VALUES(59,'James','Jas','NT','General Epistles',5,59)")
                st.executeUpdate("INSERT INTO books VALUES(62,'1 John','1 John','NT','Epistles',5,62)")
                st.executeUpdate("INSERT INTO books VALUES(63,'2 John','2 John','NT','Epistles',1,63)")
                st.executeUpdate("INSERT INTO books VALUES(64,'3 John','3 John','NT','Epistles',1,64)")
                st.executeUpdate("INSERT INTO books VALUES(65,'Jude','Jude','NT','Epistles',1,65)")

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
                val psalmLove = "I love the LORD, because he has heard my voice."
                val psalmBeloved = "A beloved friend is precious."
                val john316 = "For God so loved the world, that he gave his only begotten Son."
                val john317 = "For God sent not his Son into the world to condemn the world."
                val bsb316 = "For God so loved the world, that he gave his one and only Son."
                val greek = "οὕτως γὰρ ἠγάπησεν ὁ θεὸς τὸν κόσμον"
                val greekDecoy = "ὀνόματι Τιμόθεος, υἱὸς γυναικὸς Ἰουδαίας"
                val hebrew = "יְהוָה רֹעִי לֹא אֶחְסָר"
                val hebrewTarget = "בְּרֵאשִׁית בָּרָא אֱלֹהִים אֵת הַשָּׁמַיִם"
                val hebrewDecoy = "אלהים רועי בנאות דשא"
                val luther = "Denn also hat Gott die Welt geliebt."
                val jude3 = "Beloved, while I was eager to write to you about our common salvation, " +
                    "I found it necessary to write appealing to you to contend for the faith."

                verse("KJV", 1, 1, 1, genesis)
                verse("KJV", 19, 1, 1, psalmLove)
                verse("KJV", 19, 1, 2, psalmBeloved)
                verse("KJV", 19, 23, 1, shepherd)
                verse("KJV", 43, 3, 16, john316)
                verse("KJV", 43, 3, 17, john317)
                verse("KJV", 59, 1, 3, "knowing that the testing of your faith produces endurance")
                verse(
                    "KJV", 59, 2, 14,
                    "What good is it, my brothers, if someone says he has faith but does not have works?"
                )
                verse(
                    "KJV", 59, 2, 21,
                    "Was not Abraham our father justified by works when he offered up his son Isaac?"
                )
                verse("KJV", 65, 1, 3, jude3)
                verse("BSB", 43, 3, 16, bsb316)
                verse("GRK", 43, 3, 16, greek)
                verse("GRK", 44, 16, 1, greekDecoy)
                // TR has an FTS index, but it misses a pointed target and a
                // literal decoy that the folded/literal scans must still add.
                verse("TR", 43, 3, 16, greek)
                verse("TR", 44, 16, 1, greekDecoy)
                verse("TR", 44, 16, 2, "θεος αγαπη")
                verse("HEB", 19, 23, 1, hebrew)
                verse("HEB", 1, 1, 1, hebrewTarget)
                verse("HEB", 19, 23, 2, hebrewDecoy)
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
                fts("KJV", 19, 1, 1, psalmLove)
                fts("KJV", 19, 1, 2, psalmBeloved)
                fts("KJV", 19, 23, 1, shepherd)
                fts("KJV", 43, 3, 16, john316)
                fts("KJV", 43, 3, 17, john317)
                fts("KJV", 59, 1, 3, "knowing that the testing of your faith produces endurance")
                fts(
                    "KJV", 59, 2, 14,
                    "What good is it, my brothers, if someone says he has faith but does not have works?"
                )
                fts(
                    "KJV", 59, 2, 21,
                    "Was not Abraham our father justified by works when he offered up his son Isaac?"
                )
                fts("KJV", 65, 1, 3, jude3)
                fts("BSB", 43, 3, 16, bsb316)
                fts("TR", 44, 16, 2, "θεος αγαπη")

                st.executeUpdate(
                    "INSERT INTO commentaries VALUES('MH',43,3,16,16,'Commentary body about love and grace')"
                )
                st.executeUpdate(
                    "INSERT INTO commentaries VALUES('MH',1,1,1,1,'Commentary body about creation')"
                )
                st.executeUpdate(
                    "INSERT INTO commentaries VALUES('MH',1,1,2,2,'Commentary mentions 100% grace_100% literally')"
                )
                st.executeUpdate("INSERT INTO dictionary VALUES(1,'Easton','Love','Love body about charity')")
                st.executeUpdate("INSERT INTO dictionary VALUES(2,'Smith','Love','Smith love entry')")
                st.executeUpdate("INSERT INTO dictionary VALUES(3,'Easton','Grace','Grace body')")
                st.executeUpdate(
                    "INSERT INTO dictionary VALUES(4,'Easton','Mercy','Mercy body about love and grace')"
                )
                st.executeUpdate(
                    "INSERT INTO dictionary VALUES(5,'Easton','Numbers','100% literal mark and 1000 reasons')"
                )
                st.executeUpdate("INSERT INTO dictionary VALUES(6,'Easton','Count','1000 reasons only')")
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
            assertTrue(bible.search("loved", "KJV", SearchScope(SearchScopeKind.OLD)).none { it.book == 43 })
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
            assertTrue(results.hits.any { it.translation == "KJV" })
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
    fun typoSearchFallsBackToCorrectedQueryAndHighlights() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val typo = DesktopSearchEngine.search(
                bible,
                "begining",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertNull(typo.error)
            assertEquals("beginning", typo.correctedQuery)
            val hit = typo.hits.single { it.translation == "KJV" && it.hit.book == 1 }
            assertEquals(1, hit.hit.chapter)
            assertEquals(1, hit.hit.verse)
            assertTrue(hit.hit.snippet.contains("⟦beginning⟧"))
            assertTrue(hit.hit.text.contains("beginning"))

            // A valid word is not rewritten and reports no correction.
            val exact = DesktopSearchEngine.search(
                bible,
                "beginning",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertNull(exact.correctedQuery)
            assertEquals(listOf(1), exact.hits.map { it.hit.book })

            // Multi-word queries correct only the misspelled plain word.
            val multi = DesktopSearchEngine.search(
                bible,
                "beginning creatd",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertEquals("beginning created", multi.correctedQuery)
            assertEquals(listOf(1), multi.hits.map { it.hit.book })
            assertTrue(multi.hits.all { it.hit.snippet.contains("⟦") })

            // ASV has no FTS rows, exercising the literal fallback.
            val literal = DesktopSearchEngine.search(
                bible,
                "merci",
                mode = SearchTranslationMode.Only("ASV")
            )
            assertEquals("mercy", literal.correctedQuery)
            assertTrue(literal.hits.isNotEmpty())
            assertTrue(literal.hits.all { it.hit.snippet.contains("⟦Mercy⟧") })
        }
    }

    @Test
    fun phrasesStrongsAndReferencesStayUncorrected() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val phrase = DesktopSearchEngine.search(
                bible,
                "\"in the begining\"",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertNull(phrase.correctedQuery)
            assertTrue(phrase.hits.isEmpty())

            val strongs = DesktopSearchEngine.search(
                bible,
                "G0025",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertNull(strongs.correctedQuery)
            assertEquals(listOf("G25"), strongs.strongs.map { it.id })

            val reference = DesktopSearchEngine.search(
                bible,
                "John 3:16",
                mode = SearchTranslationMode.Only("KJV")
            )
            assertNull(reference.correctedQuery)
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
            assertTrue(bible.searchCommentary("zzz%").isEmpty())
            assertTrue(bible.dictionarySearch("zzz%").isEmpty())
        }
    }

    @Test
    fun diacriticFoldedSearchUnionsLiteralDecoysWithAccentedTargets() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            // "Τιμόθεος" contains the unaccented substring "θεος", so the
            // literal LIKE scan finds it; the accented John 3:16 "θεὸς" only
            // matches through accent folding. Both must survive the union.
            val greekHits = bible.search("θεος", "GRK")
            assertEquals(
                setOf(Triple(43, 3, 16), Triple(44, 16, 1)),
                greekHits.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            val greekTarget = greekHits.first { it.book == 43 }
            assertTrue(greekTarget.text.contains("θεὸς"))
            val greekDecoy = greekHits.first { it.book == 44 }
            assertTrue(greekDecoy.text.contains("Τιμόθεος"))

            val greekAccented = bible.search("θεὸς", "GRK")
            assertTrue(greekAccented.any { it.book == 43 && it.chapter == 3 && it.verse == 16 })

            // Same class of bug for Hebrew: an unpointed literal decoy must
            // not hide the pointed target.
            val hebrewHits = bible.search("אלהים", "HEB")
            assertEquals(
                setOf(Triple(1, 1, 1), Triple(19, 23, 2)),
                hebrewHits.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            assertTrue(hebrewHits.first { it.book == 1 }.text.contains("אֱלֹהִים"))
            assertTrue(hebrewHits.first { it.book == 19 }.text.contains("אלהים"))

            val jehovah = bible.search("יהוה", "HEB")
            assertEquals(1, jehovah.size)
            assertEquals(19, jehovah.single().book)
            assertTrue(bible.search("יהוה", "HEB", SearchScope(SearchScopeKind.NEW)).isEmpty())

            // A real term in an indexed translation still uses FTS with highlights.
            val ftsHits = bible.search("loved", "BSB")
            assertTrue(ftsHits.isNotEmpty())
            assertTrue(ftsHits.all { it.snippet.contains('⟦') })
        }
    }

    @Test
    fun indexedDiacriticSearchUnionsFtsLiteralAndFoldedMatches() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val hits = bible.search("θεος", "TR")
            assertEquals(
                setOf(Triple(43, 3, 16), Triple(44, 16, 1), Triple(44, 16, 2)),
                hits.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            assertEquals(3, hits.size, "union must dedupe verses found by more than one path")
            // FTS hit keeps its relevance rank ahead of score-1 literal/folded extras.
            assertEquals(Triple(44, 16, 2), hits.first().let { Triple(it.book, it.chapter, it.verse) })
            // The literal decoy gets its highlight even when folding also finds it.
            assertTrue(hits.first { it.book == 44 && it.verse == 1 }.snippet.contains('⟦'))
        }
    }

    @Test
    fun bookScopeUsesFtsTypedBindingAndKeepsOrSemantics() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            // FTS "love"* finds "love" but not the "beloved" token; the old
            // string-bound book parameter skipped FTS and returned both.
            val psalmsLove = bible.search("love", "KJV", SearchScope(SearchScopeKind.BOOK, 19))
            assertEquals(listOf(1 to 1), psalmsLove.map { it.chapter to it.verse })
            assertTrue(psalmsLove.all { it.snippet.contains('⟦') })

            // FTS OR matches either term; literal fallback flattens OR to AND.
            val jamesScope = SearchScope(SearchScopeKind.BOOK, 59)
            val orHits = bible.search("faith OR works", "KJV", jamesScope)
            assertEquals(
                setOf(1 to 3, 2 to 14, 2 to 21),
                orHits.map { it.chapter to it.verse }.toSet()
            )
            val andHits = bible.search("faith AND works", "KJV", jamesScope)
            assertEquals(listOf(2 to 14), andHits.map { it.chapter to it.verse })
            assertTrue(bible.search("faith OR works", "KJV", SearchScope(SearchScopeKind.BOOK, 43)).isEmpty())

            // Book scopes still work in the literal fallback path.
            assertEquals(
                listOf(17, 18),
                bible.search("discount", "LUT", SearchScope(SearchScopeKind.BOOK, 43)).map { it.verse }
            )
            assertTrue(bible.search("discount", "LUT", SearchScope(SearchScopeKind.BOOK, 19)).isEmpty())
        }
    }

    @Test
    fun commentaryAndDictionaryTokenizeMultiTermQueriesWithEscapedWildcards() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            val commentary = bible.searchCommentary("love grace")
            assertTrue(commentary.any { it.work == "MH" && it.book == 43 })
            assertTrue(bible.searchCommentary("love missing").isEmpty())

            assertTrue(bible.searchCommentary("100%").any { it.book == 1 && it.verseStart == 2 })
            assertTrue(bible.searchCommentary("gr_ce").isEmpty())
            assertFalse(bible.searchCommentary("gr_ce").any { it.body.contains("grace") })
            assertEquals(1, bible.searchCommentary("grace_100%").size)

            val dictionary = bible.dictionarySearch("love charity")
            assertEquals(listOf("Love"), dictionary.map { it.headword })
            assertTrue(bible.dictionarySearch("love missing").isEmpty())
            assertEquals(listOf("Mercy"), bible.dictionarySearch("love grace").map { it.headword })
            assertTrue(bible.dictionarySearch("gr_ce").isEmpty())
            val percent = bible.dictionarySearch("100%")
            assertEquals(listOf("Numbers"), percent.map { it.headword })
            assertFalse(percent.any { it.headword == "Count" })
            assertTrue(bible.dictionarySearch("").isNotEmpty())
        }
    }

    @Test
    fun singleChapterReferencesMapToChapterOneVerse() {
        assertEquals(SearchReference(65, 1, 3), DesktopReferenceParser.parse("Jude 3", sampleBooks))
        assertEquals(SearchReference(65, 1, 3), DesktopReferenceParser.parse("Jude 1:3", sampleBooks))
        assertEquals(SearchReference(31, 1, 4), DesktopReferenceParser.parse("Obad 4", sampleBooks))
        assertEquals(SearchReference(57, 1, 6), DesktopReferenceParser.parse("Phlm 6", sampleBooks))
        assertEquals(SearchReference(63, 1, 5), DesktopReferenceParser.parse("2 John 5", sampleBooks))
        assertEquals(SearchReference(64, 1, 2), DesktopReferenceParser.parse("3 John 2", sampleBooks))
        assertEquals("Jude 1:3", SearchReference(65, 1, 3).label(sampleBooks))
    }

    @Test
    fun outOfRangeVerseIsDroppedBeforeHistory() {
        val dir = tempDir()
        val core = fakeCore(dir)
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            assertTrue(bible.hasVerse("KJV", 43, 3, 16))
            assertFalse(bible.hasVerse("KJV", 43, 3, 99))

            val books = bible.books
            val valid = assertNotNull(DesktopReferenceParser.parse("John 3:16", books))
            assertEquals(valid, DesktopSearchEngine.validatedReference(bible, "KJV", valid))

            val invalid = assertNotNull(DesktopReferenceParser.parse("John 3:99", books))
            val sanitized = DesktopSearchEngine.validatedReference(bible, "KJV", invalid)
            assertEquals(SearchReference(43, 3, null), sanitized)

            val jude3 = assertNotNull(DesktopReferenceParser.parse("Jude 3", books))
            assertEquals(SearchReference(65, 1, 3), jude3)
            assertEquals(jude3, DesktopSearchEngine.validatedReference(bible, "KJV", jude3))

            val jude99 = assertNotNull(DesktopReferenceParser.parse("Jude 99", books))
            assertEquals(SearchReference(65, 1, null), DesktopSearchEngine.validatedReference(bible, "KJV", jude99))

            val history = PassageHistory().apply { start(PassageHistory.Entry(43, 1, null)) }
            history.push(PassageHistory.Entry(sanitized.book, sanitized.chapter, sanitized.verse))
            assertEquals(PassageHistory.Entry(43, 3, null), history.current)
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
