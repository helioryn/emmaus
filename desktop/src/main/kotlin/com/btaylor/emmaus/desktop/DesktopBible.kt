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
import java.sql.SQLException

/**
 * Read-only access to the same generated library the Mac and Android apps use.
 * This is deliberately a small JDBC layer; the shared models and morphology are
 * compiled from the Android data sources.
 *
 * A single SQLite connection is not safe for concurrent statements, so every
 * core query runs under [coreLock], and every pack query runs while
 * [DesktopPackStore.withDatabase] holds the store lock. Pack lookups and use
 * are therefore atomic with remove/reload/install/close, and readers still
 * turn a failed SQL statement into an honest empty/null result.
 */
class DesktopBible(path: String, val packs: DesktopPackStore = DesktopPackStore()) : AutoCloseable {
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$path")
    private val coreLock = Any()

    init {
        connection.createStatement().use { it.execute("PRAGMA query_only=ON") }
    }

    private fun <T> withCore(block: (Connection) -> T): T =
        synchronized(coreLock) { block(connection) }

    private fun <T> catchSql(fallback: T, block: () -> T): T =
        try {
            block()
        } catch (_: SQLException) {
            fallback
        }

    private class QueryResult<T>(val value: T)

    /** Use the installed pack connection for [code] when present, else the core. */
    private fun <T> withReader(code: String, block: (Connection) -> T): T {
        val packResult = packs.withDatabase(code) { packConnection ->
            QueryResult(block(packConnection))
        }
        if (packResult != null) return packResult.value
        return withCore(block)
    }

    /** Translations that live in the core database and need no pack. */
    private val coreTranslations: Set<String> by lazy {
        withCore { store ->
            val out = HashSet<String>()
            store.createStatement().use { statement ->
                statement.executeQuery("SELECT DISTINCT translation FROM verses").use { rs ->
                    while (rs.next()) rs.getString(1)?.let { out += it }
                }
            }
            out
        }
    }

    /** True for a catalogue translation whose pack is not installed. */
    fun needsPack(code: String): Boolean =
        translation(code)?.let { !isInstalled(code) } ?: false

    /** Re-scan the packs folder after an import or removal. */
    fun reloadPacks() {
        packs.reload()
    }

    /** Loads the small core lookups once so startup can do it off the UI thread. */
    fun prewarm() {
        coreTranslations
        translations
        books
    }

    fun isInstalled(code: String): Boolean =
        packs.isInstalled(code) || coreTranslations.contains(code)

    val translations: List<Translation> by lazy {
        withCore { store ->
            val out = mutableListOf<Translation>()
            store.prepareStatement(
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
    }

    val books: List<Book> by lazy {
        withCore { store ->
            val out = mutableListOf<Book>()
            store.prepareStatement(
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
    }

    fun translation(code: String): Translation? = translations.firstOrNull { it.code == code }
    fun book(id: Int): Book? = books.firstOrNull { it.id == id }

    fun chapter(translation: String, book: Int, chapter: Int): ChapterData? = catchSql(null) {
        withReader(translation) { store ->
            val verses = mutableListOf<Verse>()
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
            if (verses.isEmpty()) null else ChapterData(translation, book, chapter, verses)
        }
    }

    fun verseText(translation: String, book: Int, chapter: Int, verse: Int): String? = catchSql(null) {
        withReader(translation) { store ->
            store.prepareStatement(
                "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?"
            ).use { statement ->
                statement.setString(1, translation)
                statement.setInt(2, book)
                statement.setInt(3, chapter)
                statement.setInt(4, verse)
                statement.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }
        }
    }

    fun search(raw: String, translation: String, limit: Int = 200): List<SearchHit> {
        val expression = SearchQuery.ftsExpression(raw) ?: return emptyList()
        return catchSql(emptyList()) {
            withReader(translation) { store ->
                val out = mutableListOf<SearchHit>()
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
                    // A failed FTS query may have produced partial rows; clear
                    // them before the literal scan. Packs built without an FTS
                    // row fall back to a literal scan here as well.
                    out.clear()
                    val like = "%${escapeLike(raw.trim())}%"
                    store.prepareStatement(
                        "SELECT book,chapter,verse,text FROM verses " +
                            "WHERE translation=? AND text LIKE ? ESCAPE '\\' " +
                            "ORDER BY book,chapter,verse LIMIT ?"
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
                out.sortedWith(compareBy({ it.book }, { it.chapter }, { it.verse }))
            }
        }
    }

    fun crossReferences(book: Int, chapter: Int, verse: Int, limit: Int = 30): List<CrossRef> =
        catchSql(emptyList()) {
            val out = mutableListOf<CrossRef>()
            withCore { store ->
                store.prepareStatement(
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
            }
            out
        }

    fun commentary(book: Int, chapter: Int, verse: Int): List<CommentaryEntry> =
        catchSql(emptyList()) {
            val out = mutableListOf<CommentaryEntry>()
            withCore { store ->
                store.prepareStatement(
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
            }
            out
        }

    fun interlinear(book: Int, chapter: Int, verse: Int): List<InterlinearWord> =
        catchSql(emptyList()) {
            val out = mutableListOf<InterlinearWord>()
            withCore { store ->
                store.prepareStatement(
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
            }
            out
        }

    fun strongs(raw: String): StrongsEntry? = catchSql(null) {
        val id = normalizeStrong(raw)
        withCore { store ->
            queryStrongs(store, id)?.let { return@withCore it }
            val base = id.replace(Regex("[A-Z]$"), "")
            queryStrongs(store, base)?.let { return@withCore it }
            var found: StrongsEntry? = null
            store.prepareStatement(
                "SELECT * FROM strongs WHERE id LIKE ? ESCAPE '\\' ORDER BY LENGTH(id) LIMIT 1"
            ).use { statement ->
                statement.setString(1, "${escapeLike(base)}%")
                statement.executeQuery().use { rs ->
                    if (rs.next()) found = strongsFrom(rs)
                }
            }
            found
        }
    }

    private fun queryStrongs(store: Connection, id: String): StrongsEntry? {
        store.prepareStatement("SELECT * FROM strongs WHERE id=?").use { statement ->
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
        return catchSql(null) {
            withCore { store ->
                store.prepareStatement("SELECT expansion FROM morph WHERE codes=? LIMIT 1").use { statement ->
                    statement.setString(1, code)
                    statement.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
                }
            }
        }
    }

    fun normalizeStrong(raw: String): String {
        val s = raw.uppercase().replace("STRONG:", "").trim()
        val m = Regex("^([HG])0*(\\d+)([A-Z]?)$").find(s) ?: return s
        return "${m.groupValues[1]}${m.groupValues[2].toInt()}${m.groupValues[3]}"
    }

    fun dictionarySources(): List<String> = catchSql(emptyList()) {
        val out = mutableListOf<String>()
        withCore { store ->
            store.createStatement().use { statement ->
                statement.executeQuery("SELECT DISTINCT source FROM dictionary ORDER BY source").use { rs ->
                    while (rs.next()) out += rs.getString(1)
                }
            }
        }
        out
    }

    fun dictionarySearch(query: String, source: String? = null, limit: Int = 200): List<DictionaryEntry> =
        catchSql(emptyList()) {
            val out = mutableListOf<DictionaryEntry>()
            val escaped = escapeLike(query)
            val sql = buildString {
                append("SELECT id,source,headword,body FROM dictionary " +
                    "WHERE (headword LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')")
                if (!source.isNullOrBlank()) append(" AND source=?")
                append(" ORDER BY CASE WHEN headword LIKE ? ESCAPE '\\' THEN 0 ELSE 1 END, " +
                    "LENGTH(headword), headword LIMIT ?")
            }
            withCore { store ->
                store.prepareStatement(sql).use { statement ->
                    statement.setString(1, "%$escaped%")
                    statement.setString(2, "%$escaped%")
                    var index = 3
                    if (!source.isNullOrBlank()) statement.setString(index++, source)
                    statement.setString(index++, "$escaped%")
                    statement.setInt(index, limit)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            out += DictionaryEntry(
                                rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4) ?: ""
                            )
                        }
                    }
                }
            }
            out
        }

    fun topicSections(): List<String> = catchSql(emptyList()) {
        val out = mutableListOf<String>()
        withCore { store ->
            store.createStatement().use { statement ->
                statement.executeQuery("SELECT DISTINCT section FROM topics ORDER BY section").use { rs ->
                    while (rs.next()) out += rs.getString(1)
                }
            }
        }
        out
    }

    fun topics(section: String, limit: Int = 800): List<TopicEntry> = catchSql(emptyList()) {
        val out = mutableListOf<TopicEntry>()
        withCore { store ->
            store.prepareStatement("SELECT id,section,subject,entry FROM topics WHERE section=? ORDER BY subject LIMIT ?").use { statement ->
                statement.setString(1, section)
                statement.setInt(2, limit)
                statement.executeQuery().use { rs ->
                    while (rs.next()) out += TopicEntry(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4) ?: "")
                }
            }
        }
        out
    }

    fun topicSearch(query: String, limit: Int = 100): List<TopicEntry> = catchSql(emptyList()) {
        val out = mutableListOf<TopicEntry>()
        val escaped = escapeLike(query)
        withCore { store ->
            store.prepareStatement(
                "SELECT id,section,subject,entry FROM topics " +
                    "WHERE subject LIKE ? ESCAPE '\\' OR entry LIKE ? ESCAPE '\\' ORDER BY subject LIMIT ?"
            ).use { statement ->
                statement.setString(1, "%$escaped%")
                statement.setString(2, "%$escaped%")
                statement.setInt(3, limit)
                statement.executeQuery().use { rs ->
                    while (rs.next()) out += TopicEntry(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4) ?: "")
                }
            }
        }
        out
    }

    fun credit(code: String): String {
        // Packs usually carry no `translations` table; fall back to the core
        // metadata, but prefer the pack's row when a pack ships one.
        val packCredit = packs.withDatabase(code) { pack ->
            runCatching { readCredit(pack, code) }.getOrNull()
        }
        if (!packCredit.isNullOrBlank()) return packCredit
        return catchSql("") { withCore { readCredit(it, code) } }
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
        try {
            packs.close()
        } catch (_: Exception) {
            // Best effort while shutting down.
        }
        synchronized(coreLock) {
            try {
                connection.close()
            } catch (_: Exception) {
                // Best effort while shutting down.
            }
        }
    }

    companion object {
        private fun escapeLike(value: String): String = buildString(value.length) {
            for (ch in value) {
                if (ch == '\\' || ch == '%' || ch == '_') append('\\')
                append(ch)
            }
        }
    }
}
