package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.Occurrence
import com.btaylor.emmaus.data.SearchCorrection
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.SearchOutcome
import com.btaylor.emmaus.data.SearchQuery
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind
import com.btaylor.emmaus.data.StrongsEntry
import com.btaylor.emmaus.data.StrongsSearch
import com.btaylor.emmaus.data.Token
import com.btaylor.emmaus.data.TopicEntry
import com.btaylor.emmaus.data.Translation
import com.btaylor.emmaus.data.Verse
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
    private val connection: Connection = openCoreConnection(path)
    private val coreLock = Any()
    private val plainLock = Any()
    private val plainCorpora = HashMap<String, List<PlainVerse>>()
    private val vocabLock = Any()
    private val vocabularies = HashMap<String, Map<String, Int>>()

    private fun <T> withCore(block: (Connection) -> T): T =
        synchronized(coreLock) { block(connection) }

    private fun <T> catchSql(fallback: T, block: () -> T): T =
        try {
            block()
        } catch (e: SQLException) {
            // Never silent: a missing table on an old library must be
            // visible, not indistinguishable from genuine no-coverage.
            System.err.println("Emmaus library query failed, using fallback: ${e.message}")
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
        synchronized(plainLock) { plainCorpora.clear() }
        synchronized(vocabLock) { vocabularies.clear() }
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

    /** True when [verse] exists in [book] [chapter] of [translation]. */
    fun hasVerse(translation: String, book: Int, chapter: Int, verse: Int): Boolean = catchSql(false) {
        withReader(translation) { store ->
            store.prepareStatement(
                "SELECT 1 FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=? LIMIT 1"
            ).use { statement ->
                statement.setString(1, translation)
                statement.setInt(2, book)
                statement.setInt(3, chapter)
                statement.setInt(4, verse)
                statement.executeQuery().use { rs -> rs.next() }
            }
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

    /**
     * Search one translation within [scope] (All, Old Testament, New Testament
     * or one book). FTS hits are ranked by relevance; translations without an
     * FTS index (and packs built without `search`) fall back to a literal scan,
     * with folded Hebrew/Greek/Arabic matching as a last resort. For diacritic
     * languages folded matches are unioned with FTS and literal hits so an
     * unaccented query never hides pointed targets or literal matches. [isActive]
     * is polled between rows so a cancelled coroutine stops promptly, and every
     * query runs under the T-050 core/pack locks.
     */
    fun search(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200,
        isActive: () -> Boolean = { true }
    ): List<SearchHit> = searchWithOutcome(raw, translation, scope, limit, isActive).hits

    /**
     * Exact/prefix search first; when it finds nothing, retries plain words
     * with the closest vocabulary spelling and reports the corrected query.
     */
    fun searchWithOutcome(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200,
        isActive: () -> Boolean = { true }
    ): SearchOutcome {
        if (limit <= 0 || raw.isBlank()) return SearchOutcome(emptyList())
        val exact = searchExact(raw, translation, scope, limit, isActive)
        if (exact.isNotEmpty()) return SearchOutcome(exact)
        val corrected = correctedQuery(raw, translation, isActive) ?: return SearchOutcome(emptyList())
        val hits = searchExact(corrected, translation, scope, limit, isActive)
        return SearchOutcome(hits, corrected)
    }

    /** Returns the best typo correction for [raw] in [translation], or null. */
    fun correctedQuery(raw: String, translation: String, isActive: () -> Boolean = { true }): String? {
        if (raw.isBlank()) return null
        checkActive(isActive)
        return SearchCorrection.correctedQuery(raw, vocabulary(translation, isActive))
    }

    private fun vocabulary(code: String, isActive: () -> Boolean): Map<String, Int> {
        synchronized(vocabLock) { vocabularies[code] }?.let { return it }
        val texts = catchSql(emptyList()) {
            val out = ArrayList<String>()
            withReader(code) { store ->
                store.prepareStatement("SELECT text FROM verses WHERE translation=?").use { statement ->
                    statement.setString(1, code)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            checkActive(isActive)
                            rs.getString(1)?.let { out += it }
                        }
                    }
                }
            }
            out
        }
        val built = SearchCorrection.buildVocabulary(texts)
        if (built.isNotEmpty()) synchronized(vocabLock) { vocabularies[code] = built }
        return built
    }

    /** Literal/FTS search with no typo fallback. */
    fun searchExact(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200,
        isActive: () -> Boolean = { true }
    ): List<SearchHit> {
        val expression = SearchQuery.ftsExpression(raw) ?: return emptyList()
        if (limit <= 0) return emptyList()
        checkActive(isActive)
        return catchSql(emptyList()) {
            val fts = fullTextSearch(expression, translation, scope, limit, isActive)
            if (usesDiacritics(translation)) {
                // Accent-insensitive matching is a superset of a literal scan:
                // union FTS, literal and folded hits so an indexed diacritic
                // translation cannot hide a pointed target behind an FTS hit,
                // and an unaccented query still finds both pointed targets and
                // any literal substring matches.
                checkActive(isActive)
                val literal = literalSearch(raw, translation, scope, limit, isActive)
                checkActive(isActive)
                val normalized = normalizedSearch(raw, translation, scope, limit, isActive)
                mergeSearchHits(listOf(fts, literal, normalized), limit)
            } else if (fts.isNotEmpty()) {
                fts
            } else {
                checkActive(isActive)
                literalSearch(raw, translation, scope, limit, isActive)
            }
        }
    }

    private fun fullTextSearch(
        expression: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        isActive: () -> Boolean
    ): List<SearchHit> {
        val out = mutableListOf<SearchHit>()
        val args = mutableListOf<Any>(expression, translation)
        val sql = StringBuilder(
            "SELECT book,chapter,verse,text,snippet(search,'⟦','⟧','…',-1,14), matchinfo(search,'pcx') " +
                "FROM search WHERE search MATCH ? AND translation=?"
        )
        appendScope(sql, scope, args)
        // Fetch enough candidates to rank by relevance and still able to page
        // past the old 200-result ceiling. Paging re-runs the query with a
        // larger window (same behaviour as macOS and Android). Caveat: ranking
        // is computed only over this fetched window, not the whole corpus, so
        // results beyond the window are reached on later pages and a very
        // deep result set may order differently than a full-corpus ranking.
        val fetch = maxOf(limit + 1, 400)
        sql.append(" LIMIT ?")
        args += fetch
        val ok = try {
            withReader(translation) { store ->
                store.prepareStatement(sql.toString()).use { statement ->
                    bindArgs(statement, args)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            checkActive(isActive)
                            val text = rs.getString(4) ?: ""
                            out += SearchHit(
                                book = rs.getInt(1),
                                chapter = rs.getInt(2),
                                verse = rs.getInt(3),
                                text = text,
                                snippet = rs.getString(5) ?: text,
                                score = matchInfoScore(rs.getBytes(6), text.length)
                            )
                        }
                    }
                }
            }
            true
        } catch (_: SQLException) {
            false
        }
        if (!ok) {
            out.clear()
            return emptyList()
        }
        return out.sortedWith(
            compareByDescending<SearchHit> { it.score }
                .thenBy { it.book }
                .thenBy { it.chapter }
                .thenBy { it.verse }
        ).take(limit)
    }

    private fun literalSearch(
        raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        isActive: () -> Boolean
    ): List<SearchHit> {
        val terms = literalLikeTerms(raw)
        if (terms.isEmpty()) return emptyList()
        val sql = StringBuilder("SELECT book,chapter,verse,text FROM verses WHERE translation=?")
        val args = mutableListOf<Any>(translation)
        for (term in terms.take(8)) {
            sql.append(" AND text LIKE ? ESCAPE '\\'")
            args += "%${escapeLike(term)}%"
        }
        appendScope(sql, scope, args)
        sql.append(" ORDER BY book,chapter,verse LIMIT ?")
        args += limit
        val out = mutableListOf<SearchHit>()
        withReader(translation) { store ->
            store.prepareStatement(sql.toString()).use { statement ->
                bindArgs(statement, args)
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        checkActive(isActive)
                        val text = rs.getString(4) ?: ""
                        out += SearchHit(
                            book = rs.getInt(1),
                            chapter = rs.getInt(2),
                            verse = rs.getInt(3),
                            text = text,
                            snippet = highlight(text, terms),
                            score = 1.0
                        )
                    }
                }
            }
        }
        return out
    }

    /**
     * Binds SQLite values with their real types. The FTS `book` column stores
     * integers, so binding it as a string makes `book=?` match nothing and
     * silently drops FTS book scopes to the literal scan.
     */
    private fun bindArgs(statement: java.sql.PreparedStatement, args: List<Any>) {
        args.forEachIndexed { index, value ->
            when (value) {
                is Int -> statement.setInt(index + 1, value)
                is Long -> statement.setLong(index + 1, value)
                is String -> statement.setString(index + 1, value)
                else -> statement.setObject(index + 1, value)
            }
        }
    }

    private fun appendScope(sql: StringBuilder, scope: SearchScope, args: MutableList<Any>) {
        when (scope.kind) {
            SearchScopeKind.ALL -> Unit
            SearchScopeKind.OLD -> sql.append(" AND book<=39")
            SearchScopeKind.NEW -> sql.append(" AND book>=40")
            SearchScopeKind.BOOK -> {
                sql.append(" AND book=?")
                args += (scope.book ?: 0)
            }
        }
    }

    /**
     * Unions hit lists in priority order (FTS relevance hits first, then
     * literal, then folded matches), deduplicating by verse. The first hit for
     * a verse keeps its score and position, but a snippet with ⟦ ⟧ markers is
     * preferred when another list has one. The union is re-sorted by score and
     * then canonically so merging never disturbs FTS ranking.
     */
    private fun mergeSearchHits(groups: List<List<SearchHit>>, limit: Int): List<SearchHit> {
        val merged = LinkedHashMap<String, SearchHit>()
        for (hits in groups) {
            for (hit in hits) {
                val key = "${hit.book}-${hit.chapter}-${hit.verse}"
                val existing = merged[key]
                merged[key] = when {
                    existing == null -> hit
                    existing.snippet.contains('⟦') -> existing
                    hit.snippet.contains('⟦') -> existing.copy(snippet = hit.snippet)
                    else -> existing
                }
            }
        }
        return merged.values
            .sortedWith(
                compareByDescending<SearchHit> { it.score }
                    .thenBy { it.book }
                    .thenBy { it.chapter }
                    .thenBy { it.verse }
            )
            .take(limit)
    }

    /**
     * Literal terms for the LIKE fallback. Unlike the FTS expression, this
     * keeps punctuation such as `%` and `_` as literal characters (they are
     * escaped for LIKE), so "50%" finds "50%" and not "500".
     */
    private fun literalLikeTerms(raw: String): List<String> {
        val terms = SearchQuery.tokenize(raw).mapNotNull { token ->
            when (token) {
                is SearchQuery.Token.Word -> token.text.trim().takeIf { it.isNotEmpty() }
                is SearchQuery.Token.Phrase -> token.text.trim().takeIf { it.isNotEmpty() }
                is SearchQuery.Token.Op -> null
            }
        }.distinct()
        if (terms.isNotEmpty()) return terms
        return SearchQuery.sanitize(raw, allowSpaces = true)?.let { listOf(it) } ?: emptyList()
    }

    private fun highlight(text: String, terms: List<String>): String {
        var out = text
        for (term in terms) {
            if (term.isEmpty()) continue
            out = Regex(Regex.escape(term), RegexOption.IGNORE_CASE).replace(out) { "⟦${it.value}⟧" }
        }
        return out
    }

    /** matchinfo('pcx') gives phrase/column hit counts for relevance ranking. */
    private fun matchInfoScore(blob: ByteArray?, textLength: Int): Double {
        if (blob == null || blob.size < 8) return 0.0
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.nativeOrder()).asIntBuffer()
        if (buf.limit() < 2) return 0.0
        val phrases = buf.get(0)
        val columns = buf.get(1)
        var index = 2
        var score = 0.0
        for (p in 0 until phrases) {
            for (col in 0 until columns) {
                if (index + 2 >= buf.limit()) return score
                val hits = buf.get(index).toDouble()
                if (hits > 0) score += hits * 8.0 + hits / maxOf(textLength, 1) * 100.0
                index += 3
            }
        }
        return score
    }

    /** Languages whose bundled text is written with points or accents. */
    private val diacriticLanguages = setOf("he", "grc", "el", "ar")

    private fun usesDiacritics(code: String): Boolean =
        translation(code)?.langCode in diacriticLanguages

    private data class PlainVerse(
        val book: Int,
        val chapter: Int,
        val verse: Int,
        val text: String,
        val plain: String
    )

    /** Folded verses for one translation, built once and kept in memory. */
    private fun plainCorpus(code: String, isActive: () -> Boolean): List<PlainVerse> {
        synchronized(plainLock) { plainCorpora[code] }?.let { return it }
        checkActive(isActive)
        val built = withReader(code) { store ->
            val out = ArrayList<PlainVerse>()
            store.prepareStatement(
                "SELECT book,chapter,verse,text FROM verses WHERE translation=? ORDER BY book,chapter,verse"
            ).use { statement ->
                statement.setString(1, code)
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        checkActive(isActive)
                        val text = rs.getString(4) ?: ""
                        out += PlainVerse(
                            book = rs.getInt(1),
                            chapter = rs.getInt(2),
                            verse = rs.getInt(3),
                            text = text,
                            plain = SearchQuery.plain(text)
                        )
                    }
                }
            }
            out
        }
        synchronized(plainLock) { plainCorpora[code] = built }
        return built
    }

    /** Matches an unpointed query against pointed Hebrew, Greek or Arabic. */
    private fun normalizedSearch(
        raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        isActive: () -> Boolean
    ): List<SearchHit> {
        var needles = literalLikeTerms(raw).map { SearchQuery.plain(it) }.filter { it.isNotEmpty() }
        if (needles.isEmpty()) {
            val phrase = SearchQuery.plain(raw)
            if (phrase.isNotEmpty()) needles = listOf(phrase)
        }
        if (needles.isEmpty()) return emptyList()
        val out = mutableListOf<SearchHit>()
        for (verse in plainCorpus(translation, isActive)) {
            checkActive(isActive)
            if (!scope.matches(verse.book)) continue
            if (needles.all { verse.plain.contains(it) }) {
                out += SearchHit(
                    book = verse.book,
                    chapter = verse.chapter,
                    verse = verse.verse,
                    text = verse.text,
                    snippet = verse.text,
                    score = 1.0
                )
                if (out.size >= limit) break
            }
        }
        return out
    }

    private fun checkActive(isActive: () -> Boolean) {
        if (!isActive()) throw CancellationException("Search cancelled")
    }

    /**
     * Commentary entries whose body mentions every term in [query], for the
     * one search box. Uses the same tokenizing AND semantics as the verse
     * literal fallback, with LIKE wildcards escaped.
     */
    fun searchCommentary(query: String, limit: Int = 12, work: String? = null): List<CommentaryEntry> =
        catchSql(emptyList()) {
            val terms = literalLikeTerms(query)
            if (terms.isEmpty()) return@catchSql emptyList()
            if (limit <= 0) return@catchSql emptyList()
            val out = mutableListOf<CommentaryEntry>()
            val sql = buildString {
                append("SELECT work,book,chapter,verse_start,verse_end,body FROM commentaries WHERE ")
                if (work != null) append("work = ? AND ")
                append(terms.take(8).joinToString(" AND ") { "body LIKE ? ESCAPE '\\'" })
                append(" ORDER BY book,chapter,verse_start LIMIT ?")
            }
            withCore { store ->
                store.prepareStatement(sql).use { statement ->
                    var index = 1
                    if (work != null) statement.setString(index++, work)
                    terms.take(8).forEach { term ->
                        statement.setString(index++, "%${escapeLike(term)}%")
                    }
                    statement.setInt(index, limit)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            out += CommentaryEntry(
                                work = rs.getString(1) ?: "",
                                book = rs.getInt(2),
                                chapter = rs.getInt(3),
                                verseStart = rs.getInt(4),
                                verseEnd = rs.getInt(5),
                                body = rs.getString(6) ?: ""
                            )
                        }
                    }
                }
            }
            out
        }

    /**
     * Chapter-level guide rows (What happens, Outline, Questions) for one
     * chapter. Missing tables on an older library return an empty list so the
     * screen can show its honest empty state.
     */
    fun chapterGuides(book: Int, chapter: Int): List<GuideRow> = catchSql(emptyList()) {
        val out = mutableListOf<GuideRow>()
        withCore { store ->
            store.prepareStatement(
                "SELECT book,chapter,section,position,body,detail,source FROM chapter_guides " +
                    "WHERE book=? AND chapter=? ORDER BY section,position"
            ).use { statement ->
                statement.setInt(1, book)
                statement.setInt(2, chapter)
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        out += GuideRow(
                            book = rs.getInt(1),
                            chapter = rs.getInt(2),
                            section = rs.getString(3) ?: "",
                            position = rs.getInt(4),
                            body = rs.getString(5) ?: "",
                            detail = rs.getString(6),
                            source = rs.getString(7) ?: ""
                        )
                    }
                }
            }
        }
        out
    }

    /** True when this library actually contains chapter-guide rows. */
    fun guidesAvailable(): Boolean = catchSql(false) {
        withCore { store ->
            store.createStatement().use { statement ->
                statement.executeQuery(
                    "SELECT (SELECT COUNT(*) FROM chapter_guides) + " +
                        "(SELECT COUNT(*) FROM book_guides)"
                ).use { rs -> rs.next() && rs.getInt(1) > 0 }
            }
        }
    }

    /** Book-level guide rows (Christ in this book, Timeline). */
    fun bookGuides(book: Int): List<BookGuideRow> = catchSql(emptyList()) {
        val out = mutableListOf<BookGuideRow>()
        withCore { store ->
            store.prepareStatement(
                "SELECT book,section,position,body,detail,source FROM book_guides " +
                    "WHERE book=? ORDER BY section,position"
            ).use { statement ->
                statement.setInt(1, book)
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        out += BookGuideRow(
                            book = rs.getInt(1),
                            section = rs.getString(2) ?: "",
                            position = rs.getInt(3),
                            body = rs.getString(4) ?: "",
                            detail = rs.getString(5),
                            source = rs.getString(6) ?: ""
                        )
                    }
                }
            }
        }
        out
    }

    /** Attribution rows for the chapter-guide sources. */
    fun guideSources(): Map<String, GuideSource> = catchSql(emptyMap()) {
        val out = linkedMapOf<String, GuideSource>()
        withCore { store ->
            store.prepareStatement(
                "SELECT id,title,author,edition,licence,attribution,url FROM guide_sources ORDER BY id"
            ).use { statement ->
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        val id = rs.getString(1) ?: continue
                        out[id] = GuideSource(
                            id = id,
                            title = rs.getString(2) ?: "",
                            author = rs.getString(3) ?: "",
                            edition = rs.getString(4) ?: "",
                            licence = rs.getString(5) ?: "",
                            attribution = rs.getString(6) ?: "",
                            url = rs.getString(7) ?: ""
                        )
                    }
                }
            }
        }
        out
    }

    /**
     * Top cross-reference targets for a chapter (Connections), excluding targets
     * inside the chapter itself. Ordered by summed votes, then reference.
     */
    fun chapterConnections(book: Int, chapter: Int, limit: Int = DesktopChapterGuides.MAX_CONNECTIONS): List<GuideConnection> =
        catchSql(emptyList()) {
            val capped = limit.coerceIn(1, 20)
            val out = mutableListOf<GuideConnection>()
            withCore { store ->
                store.prepareStatement(
                    "SELECT to_book,to_chapter,to_verse_start,to_verse_end,SUM(votes) AS score " +
                        "FROM cross_refs WHERE from_book=? AND from_chapter=? " +
                        "AND NOT (to_book=? AND to_chapter=?) " +
                        "GROUP BY to_book,to_chapter,to_verse_start,to_verse_end " +
                        "ORDER BY score DESC, to_book, to_chapter, to_verse_start LIMIT ?"
                ).use { statement ->
                    statement.setInt(1, book)
                    statement.setInt(2, chapter)
                    statement.setInt(3, book)
                    statement.setInt(4, chapter)
                    statement.setInt(5, capped)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            out += GuideConnection(
                                book = rs.getInt(1),
                                chapter = rs.getInt(2),
                                verseStart = rs.getInt(3),
                                verseEnd = rs.getInt(4),
                                score = rs.getInt(5)
                            )
                        }
                    }
                }
            }
            out
        }

    /** Commentary works that have at least one row in the library. */
    fun commentaryWorks(): List<String> = catchSql(emptyList()) {
        val out = mutableListOf<String>()
        withCore { store ->
            store.prepareStatement("SELECT DISTINCT work FROM commentaries ORDER BY work").use { statement ->
                statement.executeQuery().use { rs ->
                    while (rs.next()) rs.getString(1)?.takeIf { it.isNotBlank() }?.let { out += it }
                }
            }
        }
        out
    }

    /** Entry count per commentary work, for the library rows. */
    fun commentaryWorkCounts(): Map<String, Int> = catchSql(emptyMap()) {
        val out = linkedMapOf<String, Int>()
        withCore { store ->
            store.prepareStatement("SELECT work, COUNT(*) FROM commentaries GROUP BY work").use { statement ->
                statement.executeQuery().use { rs ->
                    while (rs.next()) {
                        val work = rs.getString(1) ?: continue
                        out[work] = rs.getInt(2)
                    }
                }
            }
        }
        out
    }

    /** One work's entries covering [verse]. */
    fun commentaryForWork(work: String, book: Int, chapter: Int, verse: Int): List<CommentaryEntry> =
        catchSql(emptyList()) {
            val out = mutableListOf<CommentaryEntry>()
            withCore { store ->
                store.prepareStatement(
                    "SELECT work,verse_start,verse_end,body FROM commentaries " +
                        "WHERE work=? AND book=? AND chapter=? AND verse_start<=? AND verse_end>=? " +
                        "ORDER BY verse_start"
                ).use { statement ->
                    statement.setString(1, work)
                    statement.setInt(2, book)
                    statement.setInt(3, chapter)
                    statement.setInt(4, verse)
                    statement.setInt(5, verse)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            out += CommentaryEntry(
                                work = rs.getString(1) ?: work,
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

    /** All entries of one work in a chapter, for the chapter overview. */
    fun commentaryChapterForWork(work: String, book: Int, chapter: Int): List<CommentaryEntry> =
        catchSql(emptyList()) {
            val out = mutableListOf<CommentaryEntry>()
            withCore { store ->
                store.prepareStatement(
                    "SELECT work,verse_start,verse_end,body FROM commentaries " +
                        "WHERE work=? AND book=? AND chapter=? ORDER BY verse_start"
                ).use { statement ->
                    statement.setString(1, work)
                    statement.setInt(2, book)
                    statement.setInt(3, chapter)
                    statement.executeQuery().use { rs ->
                        while (rs.next()) {
                            out += CommentaryEntry(
                                work = rs.getString(1) ?: work,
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

    /**
     * Previous and next commentary entries of [work] around [verse]. When an
     * entry's range covers [verse], navigation moves to the entry before/after
     * that one; otherwise to the nearest entry before/after the verse. This is
     * the "previous/next verse with commentary" step across chapters and books.
     */
    fun commentaryNeighbors(work: String, book: Int, chapter: Int, verse: Int): CommentaryNeighbors =
        catchSql(CommentaryNeighbors(null, null)) {
            withCore { store ->
                val anchor = store.prepareStatement(
                    "SELECT verse_start FROM commentaries " +
                        "WHERE work=? AND book=? AND chapter=? AND verse_start<=? AND verse_end>=? " +
                        "ORDER BY verse_start LIMIT 1"
                ).use { statement ->
                    statement.setString(1, work)
                    statement.setInt(2, book)
                    statement.setInt(3, chapter)
                    statement.setInt(4, verse)
                    statement.setInt(5, verse)
                    statement.executeQuery().use { rs ->
                        if (rs.next()) rs.getInt(1) else null
                    }
                } ?: verse

                fun pick(orderDesc: Boolean): CommentaryRangeRef? {
                    val comparator = if (orderDesc) "<" else ">"
                    val order = if (orderDesc) "DESC" else "ASC"
                    val sql = "SELECT book,chapter,verse_start,verse_end FROM commentaries " +
                        "WHERE work=? AND (book $comparator ? OR (book = ? AND (chapter $comparator ? " +
                        "OR (chapter = ? AND verse_start $comparator ?)))) " +
                        "ORDER BY book $order, chapter $order, verse_start $order LIMIT 1"
                    return store.prepareStatement(sql).use { statement ->
                        statement.setString(1, work)
                        statement.setInt(2, book)
                        statement.setInt(3, book)
                        statement.setInt(4, chapter)
                        statement.setInt(5, chapter)
                        statement.setInt(6, anchor)
                        statement.executeQuery().use { rs ->
                            if (rs.next()) {
                                CommentaryRangeRef(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4))
                            } else {
                                null
                            }
                        }
                    }
                }

                CommentaryNeighbors(previous = pick(orderDesc = true), next = pick(orderDesc = false))
            }
        }

    /** Lexicon search ranked by [StrongsSearch] (gloss/usage before definitions). */
    fun searchStrongs(query: String, limit: Int = 60): List<StrongsEntry> =
        catchSql(emptyList()) {
            val terms = StrongsSearch.terms(query)
            if (terms.isEmpty()) return@catchSql emptyList()
            val columns = listOf("id", "lemma", "translit", "gloss", "kjv_usage", "definition")
            val predicates = terms.flatMap { _ ->
                columns.map { "$it LIKE ? ESCAPE '\\'" }
            }.joinToString(" OR ")
            val out = mutableListOf<StrongsEntry>()
            withCore { store ->
                store.prepareStatement("SELECT * FROM strongs WHERE $predicates LIMIT ?").use { statement ->
                    var index = 1
                    for (term in terms) {
                        for (column in columns) {
                            statement.setString(index++, "%${escapeLike(term)}%")
                        }
                    }
                    statement.setInt(index, 600)
                    statement.executeQuery().use { rs ->
                        while (rs.next() && out.size < 600) out += strongsFrom(rs)
                    }
                }
            }
            StrongsSearch.ranked(out, query, limit)
        }

    /** Every occurrence matching a parsing pattern ("V-A__%"), optionally one book. */
    fun morphologicalOccurrences(pattern: String, book: Int? = null, limit: Int = 200): List<Occurrence> =
        catchSql(emptyList()) {
            val out = mutableListOf<Occurrence>()
            val seen = mutableSetOf<String>()
            val sql = if (book != null) {
                "SELECT book,chapter,verse,form,morph FROM occurrences WHERE morph LIKE ? AND book=? " +
                    "ORDER BY book,chapter,verse LIMIT ?"
            } else {
                "SELECT book,chapter,verse,form,morph FROM occurrences WHERE morph LIKE ? " +
                    "ORDER BY book,chapter,verse LIMIT ?"
            }
            withCore { store ->
                store.prepareStatement(sql).use { statement ->
                    statement.setString(1, pattern)
                    var index = 2
                    if (book != null) statement.setInt(index++, book)
                    statement.setInt(index, limit * 3)
                    statement.executeQuery().use { rs ->
                        while (rs.next() && out.size < limit) {
                            val occurrence = Occurrence(
                                book = rs.getInt(1),
                                chapter = rs.getInt(2),
                                verse = rs.getInt(3),
                                form = rs.getString(4) ?: "",
                                morph = rs.getString(5) ?: ""
                            )
                            val key = "${occurrence.book}-${occurrence.chapter}-${occurrence.verse}-${occurrence.morph}"
                            if (seen.add(key)) out += occurrence
                        }
                    }
                }
            }
            out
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

    /**
     * Dictionary entries matching every term in [query] (terms may match the
     * headword or body), with LIKE wildcards escaped. A blank query still
     * lists entries alphabetically for the Dictionary screen.
     */
    fun dictionarySearch(query: String, source: String? = null, limit: Int = 200): List<DictionaryEntry> =
        catchSql(emptyList()) {
            val terms = if (query.isBlank()) {
                listOf("")
            } else {
                literalLikeTerms(query).ifEmpty { return@catchSql emptyList() }
            }
            val out = mutableListOf<DictionaryEntry>()
            val sql = buildString {
                append("SELECT id,source,headword,body FROM dictionary WHERE ")
                append(
                    terms.take(8).joinToString(" AND ") {
                        "(headword LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')"
                    }
                )
                if (!source.isNullOrBlank()) append(" AND source=?")
                append(" ORDER BY CASE WHEN headword LIKE ? ESCAPE '\\' THEN 0 ELSE 1 END, " +
                    "LENGTH(headword), headword LIMIT ?")
            }
            withCore { store ->
                store.prepareStatement(sql).use { statement ->
                    var index = 1
                    for (term in terms.take(8)) {
                        val pattern = "%${escapeLike(term)}%"
                        statement.setString(index++, pattern)
                        statement.setString(index++, pattern)
                    }
                    if (!source.isNullOrBlank()) statement.setString(index++, source)
                    statement.setString(index, "${escapeLike(terms.first())}%")
                    statement.setInt(index + 1, limit)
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
        /**
         * Opens the core library read-only through a SQLite `mode=ro` URI so
         * it can never write and SQLite does not create `-wal`/`-shm` sidecars
         * beside the installed library. `trusted_schema=OFF` keeps schema
         * objects from invoking application-defined functions; `query_only`
         * is kept as a second read-only layer.
         */
        internal fun openCoreConnection(path: String): Connection {
            val url = if (path == ":memory:") {
                "jdbc:sqlite::memory:"
            } else {
                val uri = java.io.File(path).absoluteFile.toURI().toString()
                "jdbc:sqlite:$uri?mode=ro"
            }
            val connection = DriverManager.getConnection(url)
            try {
                connection.createStatement().use {
                    it.execute("PRAGMA trusted_schema=OFF")
                    it.execute("PRAGMA query_only=ON")
                }
            } catch (e: Exception) {
                try {
                    connection.close()
                } catch (_: Exception) {
                    // Keep the original failure.
                }
                throw e
            }
            return connection
        }

        private fun escapeLike(value: String): String = buildString(value.length) {
            for (ch in value) {
                if (ch == '\\' || ch == '%' || ch == '_') append('\\')
                append(ch)
            }
        }
    }
}
