package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.SearchQuery
import com.btaylor.emmaus.data.StrongsEntry
import com.btaylor.emmaus.data.Token
import com.btaylor.emmaus.data.TopicEntry
import com.btaylor.emmaus.data.Translation
import com.btaylor.emmaus.data.Verse
import org.json.JSONArray
import java.sql.Connection
import java.sql.DriverManager

/**
 * Read-only access to the same generated library the Mac and Android apps use.
 * This is deliberately a small JDBC layer; the shared models and morphology are
 * compiled from the Android data sources.
 */
class DesktopBible(path: String, val packs: DesktopPackStore = DesktopPackStore()) : AutoCloseable {
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$path")

    init {
        connection.createStatement().use { it.execute("PRAGMA query_only=ON") }
    }

    /** Translations that live in the core database and need no pack. */
    private val coreTranslations: Set<String> by lazy {
        val out = HashSet<String>()
        synchronized(connection) {
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT DISTINCT translation FROM verses").use { rs ->
                    while (rs.next()) rs.getString(1)?.let { out += it }
                }
            }
        }
        out
    }

    /** The pack connection when [code] is installed, otherwise the core database. */
    private fun storeFor(code: String): Connection = packs.database(code) ?: connection

    fun isInstalled(code: String): Boolean =
        packs.isInstalled(code) || coreTranslations.contains(code)

    /** True for a catalogue translation whose pack is not installed. */
    fun needsPack(code: String): Boolean =
        translation(code)?.let { !isInstalled(code) } ?: false

    /** Re-scan the packs folder after an import or removal. */
    fun reloadPacks() {
        packs.reload()
    }

    fun installedPackCodes(): List<String> = packs.installed().map { it.code }

    val translations: List<Translation> by lazy {
        val out = mutableListOf<Translation>()
        connection.prepareStatement(
            "SELECT code,name,short,lang_code,direction,has_strongs,has_red,has_interlinear " +
                "FROM translations WHERE source!='api' ORDER BY sort"
        ).use { statement ->
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    out += Translation(
                        code = rs.getString(1),
                        name = rs.getString(2),
                        short = rs.getString(3),
                        langCode = rs.getString(4),
                        direction = rs.getString(5),
                        hasStrongs = rs.getInt(6) == 1,
                        hasRed = rs.getInt(7) == 1,
                        hasInterlinear = rs.getInt(8) == 1
                    )
                }
            }
        }
        out
    }

    val books: List<Book> by lazy {
        val out = mutableListOf<Book>()
        connection.prepareStatement(
            "SELECT id,name,short,testament,genre,chapters FROM books ORDER BY sort"
        ).use { statement ->
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    out += Book(
                        id = rs.getInt(1),
                        name = rs.getString(2),
                        short = rs.getString(3),
                        testament = rs.getString(4),
                        genre = rs.getString(5) ?: "",
                        chapters = rs.getInt(6)
                    )
                }
            }
        }
        out
    }

    fun translation(code: String): Translation? = translations.firstOrNull { it.code == code }
    fun book(id: Int): Book? = books.firstOrNull { it.id == id }

    fun chapter(translation: String, book: Int, chapter: Int): ChapterData? {
        val store = storeFor(translation)
        val verses = mutableListOf<Verse>()
        synchronized(store) {
            store.prepareStatement(
                "SELECT verse,text,tokens,has_red FROM verses WHERE translation=? AND book=? AND chapter=? ORDER BY verse"
            ).use { statement ->
                statement.setString(1, translation)
                statement.setInt(2, book)
                statement.setInt(3, chapter)
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        verses += Verse(
                            number = rs.getInt(1),
                            text = rs.getString(2) ?: "",
                            tokens = parseTokens(rs.getString(3)),
                            hasRed = rs.getInt(4) == 1
                        )
                    }
                }
            }
        }
        if (verses.isEmpty()) return null
        return ChapterData(translation, book, chapter, verses)
    }

    fun verseText(translation: String, book: Int, chapter: Int, verse: Int): String? {
        val store = storeFor(translation)
        synchronized(store) {
            store.prepareStatement(
                "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?"
            ).use { statement ->
                statement.setString(1, translation)
                statement.setInt(2, book)
                statement.setInt(3, chapter)
                statement.setInt(4, verse)
                statement.executeQuery().use { rs -> if (rs.next()) return rs.getString(1) }
            }
        }
        return null
    }

    fun search(raw: String, translation: String, limit: Int = 200): List<SearchHit> {
        val expression = SearchQuery.ftsExpression(raw) ?: return emptyList()
        val store = storeFor(translation)
        val out = mutableListOf<SearchHit>()
        synchronized(store) {
            val ftsOk = runCatching {
                store.prepareStatement(
                    "SELECT book,chapter,verse,text,snippet(search,'⟦','⟧','…',-1,14) " +
                        "FROM search WHERE search MATCH ? AND translation=? LIMIT ?"
                ).use { statement ->
                    statement.setString(1, expression)
                    statement.setString(2, translation)
                    statement.setInt(3, limit)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            val text = rs.getString(4) ?: ""
                            out += SearchHit(
                                book = rs.getInt(1),
                                chapter = rs.getInt(2),
                                verse = rs.getInt(3),
                                text = text,
                                snippet = rs.getString(5) ?: text,
                                score = 0.0
                            )
                        }
                    }
                }
            }.isSuccess
            if (!ftsOk || out.isEmpty()) {
                // Packs built without an FTS row fall back to a literal scan.
                val like = "%${raw.trim()}%"
                store.prepareStatement(
                    "SELECT book,chapter,verse,text FROM verses WHERE translation=? AND text LIKE ? ORDER BY book,chapter,verse LIMIT ?"
                ).use { statement ->
                    statement.setString(1, translation)
                    statement.setString(2, like)
                    statement.setInt(3, limit)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            val text = rs.getString(4) ?: ""
                            out += SearchHit(rs.getInt(1), rs.getInt(2), rs.getInt(3), text, text, 0.0)
                        }
                    }
                }
            }
        }
        return out.sortedWith(compareBy({ it.book }, { it.chapter }, { it.verse }))
    }

    fun crossReferences(book: Int, chapter: Int, verse: Int, limit: Int = 30): List<CrossRef> {
        val out = mutableListOf<CrossRef>()
        connection.prepareStatement(
            """
            SELECT cr.to_book, cr.to_chapter, cr.to_verse_start, cr.to_verse_end, cr.votes, COALESCE(v.text,'')
            FROM cross_refs cr
            LEFT JOIN verses v ON v.translation='KJV' AND v.book=cr.to_book AND v.chapter=cr.to_chapter AND v.verse=cr.to_verse_start
            WHERE cr.from_book=? AND cr.from_chapter=? AND cr.from_verse=?
            ORDER BY cr.votes DESC LIMIT ?
            """.trimIndent()
        ).use { statement ->
            statement.setInt(1, book)
            statement.setInt(2, chapter)
            statement.setInt(3, verse)
            statement.setInt(4, limit)
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    out += CrossRef(
                        toBook = rs.getInt(1),
                        toChapter = rs.getInt(2),
                        toVerseStart = rs.getInt(3),
                        toVerseEnd = rs.getInt(4),
                        votes = rs.getInt(5),
                        preview = rs.getString(6) ?: ""
                    )
                }
            }
        }
        return out
    }

    fun commentary(book: Int, chapter: Int, verse: Int): List<CommentaryEntry> {
        val out = mutableListOf<CommentaryEntry>()
        connection.prepareStatement(
            "SELECT work,verse_start,verse_end,body FROM commentaries " +
                "WHERE book=? AND chapter=? AND verse_start<=? AND verse_end>=? ORDER BY work,verse_start"
        ).use { statement ->
            statement.setInt(1, book)
            statement.setInt(2, chapter)
            statement.setInt(3, verse)
            statement.setInt(4, verse)
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    out += CommentaryEntry(
                        work = rs.getString(1),
                        book = book,
                        chapter = chapter,
                        verseStart = rs.getInt(2),
                        verseEnd = rs.getInt(3),
                        body = rs.getString(4) ?: ""
                    )
                }
            }
        }
        return out
    }

    fun interlinear(book: Int, chapter: Int, verse: Int): List<InterlinearWord> {
        val out = mutableListOf<InterlinearWord>()
        connection.prepareStatement(
            "SELECT seq,lang,text,translit,gloss,strongs,morph FROM interlinear " +
                "WHERE book=? AND chapter=? AND verse=? ORDER BY seq"
        ).use { statement ->
            statement.setInt(1, book)
            statement.setInt(2, chapter)
            statement.setInt(3, verse)
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    out += InterlinearWord(
                        seq = rs.getInt(1),
                        lang = rs.getString(2),
                        text = rs.getString(3),
                        translit = rs.getString(4),
                        gloss = rs.getString(5),
                        strongs = rs.getString(6) ?: "",
                        morph = rs.getString(7) ?: ""
                    )
                }
            }
        }
        return out
    }

    fun strongs(raw: String): StrongsEntry? {
        val id = normalizeStrong(raw)
        queryStrongs(id)?.let { return it }
        val base = id.replace(Regex("[A-Z]$"), "")
        queryStrongs(base)?.let { return it }
        var found: StrongsEntry? = null
        connection.prepareStatement("SELECT * FROM strongs WHERE id LIKE ? ORDER BY LENGTH(id) LIMIT 1").use { statement ->
            statement.setString(1, "$base%")
            statement.executeQuery().use { rs ->
                if (rs.next()) found = strongsFrom(rs)
            }
        }
        return found
    }

    private fun queryStrongs(id: String): StrongsEntry? {
        connection.prepareStatement("SELECT * FROM strongs WHERE id=?").use { statement ->
            statement.setString(1, id)
            statement.executeQuery().use { rs -> if (rs.next()) return strongsFrom(rs) }
        }
        return null
    }

    private fun strongsFrom(rs: java.sql.ResultSet): StrongsEntry = StrongsEntry(
        id = rs.getString("id") ?: "",
        lang = rs.getString("lang") ?: "",
        lemma = rs.getString("lemma") ?: "",
        translit = rs.getString("translit") ?: "",
        pronounce = rs.getString("pronounce") ?: "",
        derivation = rs.getString("derivation") ?: "",
        definition = rs.getString("definition") ?: "",
        kjvUsage = rs.getString("kjv_usage") ?: "",
        gloss = rs.getString("gloss") ?: "",
        morph = rs.getString("morph") ?: "",
        parent = rs.getString("parent") ?: "",
        extended = rs.getString("extended") ?: ""
    )

    fun morphExpansion(code: String): String? {
        if (code.isBlank()) return null
        connection.prepareStatement("SELECT expansion FROM morph WHERE codes=? LIMIT 1").use { statement ->
            statement.setString(1, code)
            statement.executeQuery().use { rs -> if (rs.next()) return rs.getString(1) }
        }
        return null
    }

    fun normalizeStrong(raw: String): String {
        val s = raw.uppercase().replace("STRONG:", "").trim()
        val m = Regex("^([HG])0*(\\d+)([A-Z]?)$").find(s) ?: return s
        return "${m.groupValues[1]}${m.groupValues[2].toInt()}${m.groupValues[3]}"
    }

    fun dictionarySources(): List<String> {
        val out = mutableListOf<String>()
        connection.createStatement().use { statement ->
            statement.executeQuery("SELECT DISTINCT source FROM dictionary ORDER BY source").use { rs ->
                while (rs.next()) out += rs.getString(1)
            }
        }
        return out
    }

    fun dictionarySearch(query: String, source: String? = null, limit: Int = 200): List<DictionaryEntry> {
        val out = mutableListOf<DictionaryEntry>()
        val sql = buildString {
            append("SELECT id,source,headword,body FROM dictionary WHERE (headword LIKE ? OR body LIKE ?)")
            if (!source.isNullOrBlank()) append(" AND source=?")
            append(" ORDER BY CASE WHEN headword LIKE ? THEN 0 ELSE 1 END, LENGTH(headword), headword LIMIT ?")
        }
        connection.prepareStatement(sql).use { statement ->
            statement.setString(1, "%$query%")
            statement.setString(2, "%$query%")
            var index = 3
            if (!source.isNullOrBlank()) statement.setString(index++, source)
            statement.setString(index++, "$query%")
            statement.setInt(index, limit)
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    out += DictionaryEntry(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4) ?: "")
                }
            }
        }
        return out
    }

    fun topicSections(): List<String> {
        val out = mutableListOf<String>()
        connection.createStatement().use { statement ->
            statement.executeQuery("SELECT DISTINCT section FROM topics ORDER BY section").use { rs ->
                while (rs.next()) out += rs.getString(1)
            }
        }
        return out
    }

    fun topics(section: String, limit: Int = 800): List<TopicEntry> {
        val out = mutableListOf<TopicEntry>()
        connection.prepareStatement("SELECT id,section,subject,entry FROM topics WHERE section=? ORDER BY subject LIMIT ?").use { statement ->
            statement.setString(1, section)
            statement.setInt(2, limit)
            statement.executeQuery().use { rs ->
                while (rs.next()) out += TopicEntry(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4) ?: "")
            }
        }
        return out
    }

    fun topicSearch(query: String, limit: Int = 100): List<TopicEntry> {
        val out = mutableListOf<TopicEntry>()
        connection.prepareStatement(
            "SELECT id,section,subject,entry FROM topics WHERE subject LIKE ? OR entry LIKE ? ORDER BY subject LIMIT ?"
        ).use { statement ->
            statement.setString(1, "%$query%")
            statement.setString(2, "%$query%")
            statement.setInt(3, limit)
            statement.executeQuery().use { rs ->
                while (rs.next()) out += TopicEntry(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4) ?: "")
            }
        }
        return out
    }

    fun credit(code: String): String {
        // Packs usually carry no `translations` table; fall back to the core
        // metadata, but prefer the pack's row when a pack ships one.
        val pack = packs.database(code)
        if (pack != null) {
            val text = synchronized(pack) { runCatching { readCredit(pack, code) }.getOrNull() }
            if (!text.isNullOrBlank()) return text
        }
        return synchronized(connection) { readCredit(connection, code) }
    }

    private fun readCredit(store: Connection, code: String): String {
        store.prepareStatement("SELECT license, attribution FROM translations WHERE code=?").use { statement ->
            statement.setString(1, code)
            statement.executeQuery().use { rs ->
                if (!rs.next()) return ""
                return listOfNotNull(
                    rs.getString(1)?.takeIf { it.isNotBlank() },
                    rs.getString(2)?.takeIf { it.isNotBlank() }
                ).joinToString(". ")
            }
        }
    }

    private fun parseTokens(raw: String?): List<Token>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { index ->
                val o = array.getJSONObject(index)
                Token(
                    text = o.optString("t"),
                    strongs = stringList(o.optJSONArray("s")),
                    morph = stringList(o.optJSONArray("m")),
                    red = o.optInt("r") == 1,
                    italic = o.optInt("i") == 1,
                    heading = o.optInt("h") == 1
                )
            }
        }.getOrNull()
    }

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { array.optString(it).takeIf { s -> s.isNotBlank() } }
    }

    override fun close() {
        runCatching { packs.close() }
        connection.close()
    }
}
