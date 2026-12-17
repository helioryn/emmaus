package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import kotlin.math.max

class BibleSearchSqlTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val greek = "οὕτως γὰρ ἠγάπησεν ὁ θεὸς τὸν κόσμον"
    private val greekDecoy = "ὀνόματι Τιμόθεος, υἱὸς γυναικὸς Ἰουδαίας"
    private val hebrewTarget = "בְּרֵאשִׁית בָּרָא אֱלֹהִים אֵת הַשָּׁמַיִם"
    private val hebrewDecoy = "אלהים רועי בנאות דשא"

    private fun fakeCore(): File {
        val db = File(temp.root, "core.db")
        DriverManager.getConnection("jdbc:sqlite:${db.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate(
                    "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT, " +
                        "PRIMARY KEY(translation,book,chapter,verse)) WITHOUT ROWID"
                )
                st.executeUpdate(
                    "CREATE VIRTUAL TABLE search USING fts4(translation,book,chapter,verse,text, " +
                        "tokenize=unicode61 \"remove_diacritics=1\")"
                )
                st.executeUpdate(
                    "CREATE TABLE commentaries(work TEXT, book INT, chapter INT, verse_start INT, " +
                        "verse_end INT, body TEXT)"
                )
                st.executeUpdate("CREATE TABLE dictionary(id INT, source TEXT, headword TEXT, body TEXT)")
            }
            fun verse(code: String, book: Int, chapter: Int, verse: Int, text: String) {
                conn.prepareStatement(
                    "INSERT INTO verses(translation,book,chapter,verse,text) VALUES(?,?,?,?,?)"
                ).use { ps ->
                    ps.setString(1, code)
                    ps.setInt(2, book)
                    ps.setInt(3, chapter)
                    ps.setInt(4, verse)
                    ps.setString(5, text)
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
            val psalmLove = "I love the LORD, because he has heard my voice."
            val psalmBeloved = "A beloved friend is precious."
            val shepherd = "The LORD is my shepherd; I shall not want."
            val john316 = "For God so loved the world, that he gave his only begotten Son."
            val james13 = "knowing that the testing of your faith produces endurance"
            val james214 = "What good is it, my brothers, if someone says he has faith but does not have works?"
            val james221 = "Was not Abraham our father justified by works when he offered up his son Isaac?"
            val jude3 = "Beloved, while I was eager to write to you about our common salvation."

            verse("KJV", 1, 1, 1, genesis)
            verse("KJV", 19, 1, 1, psalmLove)
            verse("KJV", 19, 1, 2, psalmBeloved)
            verse("KJV", 19, 23, 1, shepherd)
            verse("KJV", 43, 3, 16, john316)
            verse("KJV", 59, 1, 3, james13)
            verse("KJV", 59, 2, 14, james214)
            verse("KJV", 59, 2, 21, james221)
            verse("KJV", 65, 1, 3, jude3)
            verse("LUT", 43, 3, 17, "discount 50% today")
            verse("LUT", 43, 3, 18, "discount 500 only")
            verse("LUT", 43, 3, 19, "code a_b now")
            verse("LUT", 43, 3, 20, "code axb now")
            verse("GRK", 43, 3, 16, greek)
            verse("GRK", 44, 16, 1, greekDecoy)
            verse("TR", 43, 3, 16, greek)
            verse("TR", 44, 16, 1, greekDecoy)
            verse("TR", 44, 16, 2, "θεος αγαπη")
            verse("HEB", 1, 1, 1, hebrewTarget)
            verse("HEB", 19, 23, 2, hebrewDecoy)

            fts("KJV", 1, 1, 1, genesis)
            fts("KJV", 19, 1, 1, psalmLove)
            fts("KJV", 19, 1, 2, psalmBeloved)
            fts("KJV", 19, 23, 1, shepherd)
            fts("KJV", 43, 3, 16, john316)
            fts("KJV", 59, 1, 3, james13)
            fts("KJV", 59, 2, 14, james214)
            fts("KJV", 59, 2, 21, james221)
            fts("KJV", 65, 1, 3, jude3)
            // TR has an FTS row for one plain Greek verse only; the pointed
            // target and literal decoy must still be added by the union.
            fts("TR", 44, 16, 2, "θεος αγαπη")

            conn.createStatement().use { st ->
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
            }
        }
        return db
    }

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

    private fun score(blob: ByteArray?, textLength: Int): Double {
        if (blob == null || blob.size < 8) return 0.0
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.nativeOrder()).asIntBuffer()
        if (buf.limit() < 2) return 0.0
        val phrases = buf.get(0)
        val columns = buf.get(1)
        var i = 2
        var score = 0.0
        for (p in 0 until phrases) {
            for (col in 0 until columns) {
                if (i + 2 >= buf.limit()) return score
                val hits = buf.get(i).toDouble()
                if (hits > 0) score += hits * 8.0 + hits / max(textLength, 1) * 100.0
                i += 3
            }
        }
        return score
    }

    private fun ftsHits(
        conn: Connection,
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200
    ): List<SearchHit> {
        val expression = SearchQuery.ftsExpression(raw) ?: return emptyList()
        val request = BibleSearchSql.fullTextQuery(expression, translation, scope)
        return query(conn, request) { rs ->
            val text = rs.getString(4) ?: ""
            SearchHit(
                book = rs.getInt(1),
                chapter = rs.getInt(2),
                verse = rs.getInt(3),
                text = text,
                snippet = rs.getString(5) ?: text,
                score = score(rs.getBytes(6), text.length)
            )
        }.sortedWith(
            compareByDescending<SearchHit> { it.score }
                .thenBy { it.book }
                .thenBy { it.chapter }
                .thenBy { it.verse }
        ).take(limit)
    }

    private fun literalHits(
        conn: Connection,
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200
    ): List<SearchHit> {
        val terms = BibleSearchSql.literalLikeTerms(raw)
        val request = BibleSearchSql.literalQuery(terms, translation, scope, limit) ?: return emptyList()
        return query(conn, request) { rs ->
            val text = rs.getString(4) ?: ""
            SearchHit(
                book = rs.getInt(1),
                chapter = rs.getInt(2),
                verse = rs.getInt(3),
                text = text,
                snippet = BibleSearchSql.highlight(text, terms),
                score = 1.0
            )
        }
    }

    private fun corpusRows(conn: Connection, translation: String): List<BibleSearchSql.PlainVerse> {
        val out = mutableListOf<BibleSearchSql.PlainVerse>()
        conn.prepareStatement(
            "SELECT book,chapter,verse,text FROM verses WHERE translation=? ORDER BY book,chapter,verse"
        ).use { statement ->
            statement.setString(1, translation)
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    val text = rs.getString(4) ?: ""
                    out += BibleSearchSql.PlainVerse(
                        book = rs.getInt(1),
                        chapter = rs.getInt(2),
                        verse = rs.getInt(3),
                        text = text,
                        plain = SearchQuery.plain(text)
                    )
                }
            }
        }
        return out
    }

    @Test
    fun bookScopeUsesNumericFtsBindingAndKeepsOrSemantics() {
        val core = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${core.absolutePath}").use { conn ->
            // FTS "love"* finds "love" but not the "beloved" token; binding
            // the book as a string used to skip FTS and return both via LIKE.
            val psalmsScope = SearchScope(SearchScopeKind.BOOK, 19)
            val query = BibleSearchSql.fullTextQuery("\"love\"*", "KJV", psalmsScope)
            assertTrue(query.sql.contains("CAST(? AS INTEGER)"))
            assertEquals(listOf("19"), query.args.drop(2))

            val psalmsLove = ftsHits(conn, "love", "KJV", psalmsScope)
            assertEquals(listOf(1 to 1), psalmsLove.map { it.chapter to it.verse })
            assertTrue(psalmsLove.all { it.snippet.contains('⟦') })

            // FTS OR matches either term; literal fallback flattens OR to AND.
            val jamesScope = SearchScope(SearchScopeKind.BOOK, 59)
            val orHits = ftsHits(conn, "faith OR works", "KJV", jamesScope)
            assertEquals(
                setOf(1 to 3, 2 to 14, 2 to 21),
                orHits.map { it.chapter to it.verse }.toSet()
            )
            val andHits = ftsHits(conn, "faith AND works", "KJV", jamesScope)
            assertEquals(listOf(2 to 14), andHits.map { it.chapter to it.verse })
            assertTrue(ftsHits(conn, "faith OR works", "KJV", SearchScope(SearchScopeKind.BOOK, 43)).isEmpty())

            // Book scopes still work in the literal fallback path.
            assertEquals(
                listOf(17, 18),
                literalHits(conn, "discount", "LUT", SearchScope(SearchScopeKind.BOOK, 43)).map { it.verse }
            )
            assertTrue(literalHits(conn, "discount", "LUT", SearchScope(SearchScopeKind.BOOK, 19)).isEmpty())
        }
    }

    @Test
    fun hasVerseQueryFindsOnlyExistingVerses() {
        val core = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${core.absolutePath}").use { conn ->
            fun exists(translation: String, book: Int, chapter: Int, verse: Int): Boolean {
                val rows = query(
                    conn,
                    BibleSearchSql.hasVerseQuery(translation, book, chapter, verse)
                ) { rs -> rs.getInt(1) }
                return rows.isNotEmpty()
            }
            assertTrue(exists("KJV", 43, 3, 16))
            assertTrue(exists("KJV", 65, 1, 3))
            assertFalse(exists("KJV", 43, 3, 99))
            assertFalse(exists("KJV", 65, 1, 99))
        }
    }

    @Test
    fun literalFallbackEscapesWildcardsAndRequiresEveryTerm() {
        val core = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${core.absolutePath}").use { conn ->
            assertEquals(listOf(17), literalHits(conn, "50%", "LUT").map { it.verse })
            assertEquals(listOf(19), literalHits(conn, "a_b", "LUT").map { it.verse })
            assertEquals(listOf(17, 18), literalHits(conn, "discount", "LUT").map { it.verse })
            assertEquals(listOf(17), literalHits(conn, "discount today", "LUT").map { it.verse })
            assertTrue(literalHits(conn, "discount missing", "LUT").isEmpty())
        }
    }

    @Test
    fun diacriticFoldedSearchUnionsLiteralDecoysWithAccentedTargets() {
        val core = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${core.absolutePath}").use { conn ->
            // "Τιμόθεος" contains the unaccented substring "θεος", so the
            // literal LIKE scan finds it; the accented John 3:16 "θεὸς" only
            // matches through accent folding. Both must survive the union.
            val greekVerses = corpusRows(conn, "GRK")
            val folded = BibleSearchSql.foldedHits("θεος", greekVerses, SearchScope.All, 20)
            assertEquals(
                setOf(Triple(43, 3, 16), Triple(44, 16, 1)),
                folded.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            val target = folded.first { it.book == 43 }
            assertTrue(target.text.contains("θεὸς"))
            assertTrue(folded.first { it.book == 44 }.text.contains("Τιμόθεος"))

            val literal = literalHits(conn, "θεος", "GRK")
            assertEquals(
                listOf(Triple(44, 16, 1)),
                literal.map { Triple(it.book, it.chapter, it.verse) }
            )
            val merged = BibleSearchSql.mergeSearchHits(listOf(emptyList(), literal, folded), 20)
            assertEquals(
                setOf(Triple(43, 3, 16), Triple(44, 16, 1)),
                merged.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            assertEquals("union must dedupe verses found by more than one path", 2, merged.size)
            assertTrue(merged.first { it.book == 44 }.snippet.contains('⟦'))
            assertEquals(1, BibleSearchSql.mergeSearchHits(listOf(emptyList(), literal, folded), 1).size)

            // Same class of bug for Hebrew: an unpointed literal decoy must
            // not hide the pointed target.
            val hebrewVerses = corpusRows(conn, "HEB")
            val hebrewFolded = BibleSearchSql.foldedHits("אלהים", hebrewVerses, SearchScope.All, 20)
            assertEquals(
                setOf(Triple(1, 1, 1), Triple(19, 23, 2)),
                hebrewFolded.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            assertTrue(hebrewFolded.first { it.book == 1 }.text.contains("אֱלֹהִים"))
            val hebrewLiteral = literalHits(conn, "אלהים", "HEB")
            val hebrewMerged = BibleSearchSql.mergeSearchHits(
                listOf(emptyList(), hebrewLiteral, hebrewFolded),
                20
            )
            assertEquals(
                setOf(Triple(1, 1, 1), Triple(19, 23, 2)),
                hebrewMerged.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            assertTrue(hebrewMerged.first { it.book == 19 }.snippet.contains('⟦'))

            // Indexed diacritic translation: union FTS, literal and folded hits.
            val trVerses = corpusRows(conn, "TR")
            val trFts = ftsHits(conn, "θεος", "TR")
            val trLiteral = literalHits(conn, "θεος", "TR")
            val trFolded = BibleSearchSql.foldedHits("θεος", trVerses, SearchScope.All, 200)
            val trMerged = BibleSearchSql.mergeSearchHits(listOf(trFts, trLiteral, trFolded), 200)
            assertEquals(
                setOf(Triple(43, 3, 16), Triple(44, 16, 1), Triple(44, 16, 2)),
                trMerged.map { Triple(it.book, it.chapter, it.verse) }.toSet()
            )
            assertEquals("union must dedupe verses found by more than one path", 3, trMerged.size)
            assertEquals(Triple(44, 16, 2), trMerged.first().let { Triple(it.book, it.chapter, it.verse) })
            assertTrue(trMerged.first { it.book == 44 && it.verse == 1 }.snippet.contains('⟦'))
        }
    }

    @Test
    fun commentaryAndDictionaryTokenizeMultiTermQueriesWithEscapedWildcards() {
        val core = fakeCore()
        DriverManager.getConnection("jdbc:sqlite:${core.absolutePath}").use { conn ->
            fun commentary(raw: String): List<Triple<String, Int, Int>> {
                val request = BibleSearchSql.commentaryQuery(raw, 12) ?: return emptyList()
                return query(conn, request) { rs ->
                    Triple(rs.getString(1), rs.getInt(2), rs.getInt(4))
                }
            }
            fun dictionary(raw: String, source: String? = null): List<String> {
                val request = BibleSearchSql.dictionaryQuery(raw, source, 8) ?: return emptyList()
                return query(conn, request) { rs -> rs.getString(3) }
            }

            val commentaryBoth = commentary("love grace")
            assertTrue(commentaryBoth.any { it.first == "MH" && it.second == 43 })
            assertTrue(commentary("love missing").isEmpty())
            assertTrue(commentary("100%").any { it.second == 1 && it.third == 2 })
            assertTrue(commentary("gr_ce").isEmpty())
            assertFalse(commentary("gr_ce").any { it.first == "MH" && it.second == 43 })
            assertEquals(1, commentary("grace_100%").size)

            assertEquals(listOf("Love"), dictionary("love charity"))
            assertTrue(dictionary("love missing").isEmpty())
            assertEquals(listOf("Mercy"), dictionary("love grace"))
            assertTrue(dictionary("gr_ce").isEmpty())
            assertEquals(listOf("Numbers"), dictionary("100%"))
            assertFalse(dictionary("100%").contains("Count"))
            assertTrue(dictionary("").isNotEmpty())
            assertTrue(dictionary("", "Easton").isNotEmpty())
            assertEquals(listOf("Love"), dictionary("", "Smith"))
        }
    }
}
