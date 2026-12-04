package com.btaylor.emmaus.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.StatFs
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

class BibleDb(private val context: Context) {
    val packs = PackStore(context)
    @Volatile
    private var coreTranslations: Set<String> = emptySet()

    @Volatile
    private var database: SQLiteDatabase? = null

    private val db: SQLiteDatabase
        get() {
            database?.let { return it }
            synchronized(this) {
                database?.let { return it }
                val opened = openDatabase {}
                database = opened
                return opened
            }
        }

    /**
     * Copies the bundled library out of the APK on first launch and opens it.
     * Call from a background thread; [onProgress] reports 0..1 while unpacking.
     */
    fun prepare(onProgress: (Float) -> Unit = {}): Long {
        val opened = synchronized(this) {
            database ?: openDatabase(onProgress).also { database = it }
        }
        coreTranslations = runCatching {
            val out = HashSet<String>()
            opened.rawQuery("SELECT DISTINCT translation FROM verses", null).use { c ->
                while (c.moveToNext()) c.getString(0)?.let { out += it }
            }
            out
        }.getOrDefault(emptySet())
        packs.reload()
        return opened.path?.let { File(it).length() } ?: 0L
    }

    /** Core translations live in the app database; everything else comes from a pack. */
    private fun storeFor(translation: String): SQLiteDatabase =
        packs.database(translation) ?: db

    fun isInstalled(code: String): Boolean =
        packs.isInstalled(code) || coreTranslations.contains(code)

    fun needsPack(code: String): Boolean =
        translation(code)?.let { !isInstalled(code) } ?: false

    fun installedPackCodes(): List<String> = packs.installed().map { it.code }

    fun reloadPacks() {
        packs.reload()
        synchronized(plainCorpora) { plainCorpora.clear() }
    }

    fun installPack(uri: android.net.Uri, displayName: String?): String = packs.install(uri, displayName)

    fun installPack(file: java.io.File, displayName: String?): String = packs.install(file, displayName)

    fun removePack(code: String) {
        packs.remove(code)
        synchronized(plainCorpora) { plainCorpora.clear() }
    }

    fun isPrepared(): Boolean = database != null

    private class CorruptLibrary : IOException("The installed Bible library is unreadable.")

    /** Keep hot pages cached and memory-map the library on read-only connections. */
    private fun tuneReadOnly(db: SQLiteDatabase) {
        runCatching { db.rawQuery("PRAGMA cache_size=-32768", null).close() }
        runCatching { db.rawQuery("PRAGMA mmap_size=268435456", null).close() }
    }

    private fun openDatabase(onProgress: (Float) -> Unit): SQLiteDatabase {
        // DatabaseSchema.CURRENT must match meta.schema of the bundled library.
        val bundled = DatabaseSchema.CURRENT
        val external = context.getExternalFilesDir(null)?.resolve("bible.db")
        if (external != null && external.exists()) {
            try {
                return prepareLibrary(external, bundled, onProgress, replaceCorrupt = false)
            } catch (e: CorruptLibrary) {
                // An interrupted transfer; the internal copy is authoritative.
                external.delete()
            }
        }
        val internal = File(context.filesDir, "bible.db")
        return prepareLibrary(internal, bundled, onProgress, replaceCorrupt = true)
    }

    private fun prepareLibrary(
        file: File,
        bundled: Int,
        onProgress: (Float) -> Unit,
        replaceCorrupt: Boolean
    ): SQLiteDatabase {
        if (!file.exists()) {
            if (!replaceCorrupt) throw CorruptLibrary()
            installDatabase(file, onProgress)
        }

        var installed = readInstalledVersion(file)
        if (installed == null) {
            if (!replaceCorrupt) throw CorruptLibrary()
            // Corrupt or half-written copy. This replaces the library only; user
            // data lives in user.json and is untouched.
            file.delete()
            installDatabase(file, onProgress)
            installed = readInstalledVersion(file)
                ?: throw IOException("The Bible library could not be verified after copying it.")
        }

        if (installed > bundled) throw UnsupportedSchemaException(installed, bundled)
        if (installed < bundled) {
            migrateLibrary(file, installed, bundled)
        }
        return openReadOnly(file, bundled)
    }

    private fun readInstalledVersion(file: File): Int? {
        if (!file.exists()) return null
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).also(::tuneReadOnly)
            DatabaseSchema.readVersion(db) ?: DatabaseSchema.BASELINE
        } catch (e: Exception) {
            null
        } finally {
            runCatching { db?.close() }
        }
    }

    /** Runs inside one SQLite transaction; a failure rolls back and leaves the old file intact. */
    private fun migrateLibrary(file: File, from: Int, to: Int) {
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        } catch (e: Exception) {
            throw IOException("Could not open the Bible library to migrate it from schema $from.", e)
        }
        try {
            DatabaseSchema.migrate(db, from, to)
        } finally {
            runCatching { db.close() }
        }
        val after = readInstalledVersion(file)
        if (after != to) {
            throw IOException("The library migration ended at schema ${after ?: "unknown"} instead of $to.")
        }
    }

    private fun openReadOnly(file: File, expected: Int): SQLiteDatabase {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).also(::tuneReadOnly)
        try {
            val version = DatabaseSchema.readVersion(db) ?: DatabaseSchema.BASELINE
            if (version > expected) throw UnsupportedSchemaException(version, expected)
            if (version < expected) {
                throw IOException("The Bible library is still on schema $version; expected $expected.")
            }
            db.rawQuery("SELECT COUNT(*) FROM translations", null).use { it.moveToFirst() }
            return db
        } catch (e: Exception) {
            runCatching { db.close() }
            throw e
        }
    }

    /** Writes the asset to a temporary file, then renames, so a kill cannot leave a partial DB. */
    private fun installDatabase(target: File, onProgress: (Float) -> Unit) {
        val parent = target.parentFile ?: throw IOException("No app storage available.")
        parent.mkdirs()

        val assetLength = try {
            context.assets.openFd("bible.db").use { it.length }
        } catch (e: Exception) {
            0L
        }
        val margin = 64L * 1024 * 1024
        val required = (if (assetLength > 0) assetLength else 500L * 1024 * 1024) + margin
        val available = try {
            StatFs(parent.path).availableBytes
        } catch (e: Exception) {
            Long.MAX_VALUE
        }
        if (available < required) {
            val free = available / (1024 * 1024)
            val need = required / (1024 * 1024)
            throw IOException("Emmaus needs about $need MB free to unpack the library; this device has $free MB.")
        }

        val temp = File(parent, "bible.db.tmp")
        if (temp.exists()) temp.delete()

        var total = assetLength
        context.assets.open("bible.db").use { input ->
            if (total <= 0) total = input.available().toLong()
            FileOutputStream(temp).use { output ->
                val buffer = ByteArray(1 shl 20)
                var copied = 0L
                var lastReported = 0f
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    val fraction = if (total > 0) (copied.toFloat() / total).coerceIn(0f, 1f) else 0f
                    if (fraction - lastReported >= 0.01f) {
                        lastReported = fraction
                        onProgress(fraction)
                    }
                }
                output.fd.sync()
            }
        }

        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        onProgress(1f)
    }

    val translations: List<Translation> by lazy {
        val out = mutableListOf<Translation>()
        db.rawQuery(
            "SELECT code,name,short,lang_code,direction,has_strongs,has_red,has_interlinear " +
                "FROM translations WHERE source!='api' ORDER BY sort",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += Translation(
                    code = c.getString(0),
                    name = c.getString(1),
                    short = c.getString(2),
                    langCode = c.getString(3),
                    direction = c.getString(4),
                    hasStrongs = c.getInt(5) == 1,
                    hasRed = c.getInt(6) == 1,
                    hasInterlinear = c.getInt(7) == 1
                )
            }
        }
        out
    }

    val books: List<Book> by lazy {
        val out = mutableListOf<Book>()
        db.rawQuery("SELECT id,name,short,testament,genre,chapters FROM books ORDER BY sort", null).use { c ->
            while (c.moveToNext()) {
                out += Book(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4) ?: "", c.getInt(5))
            }
        }
        out
    }

    fun book(id: Int): Book? = books.firstOrNull { it.id == id }
    fun translation(code: String): Translation? = translations.firstOrNull { it.code == code }

    /** License and attribution text from the library, for handouts and credits. */
    fun credit(code: String): String {
        return runCatching {
            db.rawQuery("SELECT license, attribution FROM translations WHERE code=?", arrayOf(code)).use { c ->
                if (!c.moveToFirst()) return@use ""
                listOfNotNull(c.getString(0)?.takeIf { it.isNotBlank() }, c.getString(1)?.takeIf { it.isNotBlank() })
                    .joinToString(". ")
            }
        }.getOrDefault("")
    }

    fun chapter(translation: String, book: Int, chapter: Int): ChapterData? {
        val verses = mutableListOf<Verse>()
        storeFor(translation).rawQuery(
            "SELECT verse,text,tokens,has_red FROM verses WHERE translation=? AND book=? AND chapter=? ORDER BY verse",
            arrayOf(translation, book.toString(), chapter.toString())
        ).use { c ->
            while (c.moveToNext()) {
                verses += Verse(
                    number = c.getInt(0),
                    text = c.getString(1) ?: "",
                    tokens = parseTokens(if (c.isNull(2)) null else c.getString(2)),
                    hasRed = c.getInt(3) == 1
                )
            }
        }
        if (verses.isEmpty()) return null
        return ChapterData(translation, book, chapter, verses)
    }

    fun verseText(translation: String, book: Int, chapter: Int, verse: Int): String? {
        storeFor(translation).rawQuery(
            "SELECT text FROM verses WHERE translation=? AND book=? AND chapter=? AND verse=?",
            arrayOf(translation, book.toString(), chapter.toString(), verse.toString())
        ).use { c -> if (c.moveToFirst()) return c.getString(0) }
        return null
    }

    private fun parseTokens(raw: String?): List<Token>? {
        if (raw.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Token(
                    text = o.optString("t"),
                    strongs = stringList(o.optJSONArray("s")),
                    morph = stringList(o.optJSONArray("m")),
                    red = o.optInt("r") == 1,
                    italic = o.optInt("i") == 1,
                    heading = o.optInt("h") == 1
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun crossReferences(book: Int, chapter: Int, verse: Int, limit: Int = 40): List<CrossRef> {
        val out = mutableListOf<CrossRef>()
        db.rawQuery(
            """
            SELECT cr.to_book, cr.to_chapter, cr.to_verse_start, cr.to_verse_end, cr.votes, COALESCE(v.text,'')
            FROM cross_refs cr
            LEFT JOIN verses v ON v.translation='KJV' AND v.book=cr.to_book AND v.chapter=cr.to_chapter AND v.verse=cr.to_verse_start
            WHERE cr.from_book=? AND cr.from_chapter=? AND cr.from_verse=?
            ORDER BY cr.votes DESC LIMIT ?
            """.trimIndent(),
            arrayOf(book.toString(), chapter.toString(), verse.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += CrossRef(
                    toBook = c.getInt(0),
                    toChapter = c.getInt(1),
                    toVerseStart = c.getInt(2),
                    toVerseEnd = c.getInt(3),
                    votes = c.getInt(4),
                    preview = c.getString(5) ?: ""
                )
            }
        }
        return out
    }

    fun commentary(book: Int, chapter: Int, verse: Int): List<CommentaryEntry> {
        val out = mutableListOf<CommentaryEntry>()
        db.rawQuery(
            """
            SELECT work,verse_start,verse_end,body FROM commentaries
            WHERE book=? AND chapter=? AND verse_start<=? AND verse_end>=?
            ORDER BY work, verse_start
            """.trimIndent(),
            arrayOf(book.toString(), chapter.toString(), verse.toString(), verse.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += CommentaryEntry(
                    work = c.getString(0),
                    book = book,
                    chapter = chapter,
                    verseStart = c.getInt(1),
                    verseEnd = c.getInt(2),
                    body = c.getString(3) ?: ""
                )
            }
        }
        return out
    }

    /** Commentary entries whose body mentions [query], for the one search box. */
    fun searchCommentary(query: String, limit: Int = 12): List<CommentaryEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val out = mutableListOf<CommentaryEntry>()
        db.rawQuery(
            """
            SELECT work,book,chapter,verse_start,verse_end,body FROM commentaries
            WHERE body LIKE ? ORDER BY book,chapter,verse_start LIMIT ?
            """.trimIndent(),
            arrayOf("%$trimmed%", limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += CommentaryEntry(
                    work = c.getString(0),
                    book = c.getInt(1),
                    chapter = c.getInt(2),
                    verseStart = c.getInt(3),
                    verseEnd = c.getInt(4),
                    body = c.getString(5) ?: ""
                )
            }
        }
        return out
    }

    fun interlinear(book: Int, chapter: Int, verse: Int): List<InterlinearWord> {
        val out = mutableListOf<InterlinearWord>()
        db.rawQuery(
            "SELECT seq,lang,text,translit,gloss,strongs,morph FROM interlinear WHERE book=? AND chapter=? AND verse=? ORDER BY seq",
            arrayOf(book.toString(), chapter.toString(), verse.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += InterlinearWord(
                    seq = c.getInt(0),
                    lang = c.getString(1),
                    text = c.getString(2),
                    translit = c.getString(3),
                    gloss = c.getString(4),
                    strongs = c.getString(5) ?: "",
                    morph = c.getString(6) ?: ""
                )
            }
        }
        return out
    }

    /** English glosses for every word of a chapter, grouped by verse. */
    fun chapterGlosses(book: Int, chapter: Int): Map<Int, List<String>> {
        val out = mutableMapOf<Int, MutableList<String>>()
        db.rawQuery(
            "SELECT verse, gloss FROM interlinear WHERE book=? AND chapter=? ORDER BY verse, seq",
            arrayOf(book.toString(), chapter.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val gloss = c.getString(1) ?: continue
                if (gloss.isEmpty()) continue
                out.getOrPut(c.getInt(0)) { mutableListOf() } += gloss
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
        db.rawQuery("SELECT * FROM strongs WHERE id LIKE ? ORDER BY LENGTH(id) LIMIT 1", arrayOf("$base%")).use { c ->
            if (c.moveToFirst()) found = strongsFromCursor(c)
        }
        return found
    }

    fun strongsFamily(raw: String): List<StrongsEntry> {
        val base = normalizeStrong(raw).replace(Regex("[A-Z]$"), "")
        val out = mutableListOf<StrongsEntry>()
        db.rawQuery("SELECT * FROM strongs WHERE id=? OR parent=? ORDER BY id", arrayOf(base, base)).use { c ->
            while (c.moveToNext()) out += strongsFromCursor(c)
        }
        return out
    }

    private fun queryStrongs(id: String): StrongsEntry? {
        db.rawQuery("SELECT * FROM strongs WHERE id=?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) return strongsFromCursor(c)
        }
        return null
    }

    private fun strongsFromCursor(c: android.database.Cursor): StrongsEntry {
        fun col(name: String): String = c.getString(c.getColumnIndexOrThrow(name)) ?: ""
        return StrongsEntry(
            id = col("id"),
            lang = col("lang"),
            lemma = col("lemma"),
            translit = col("translit"),
            pronounce = col("pronounce"),
            derivation = col("derivation"),
            definition = col("definition"),
            kjvUsage = col("kjv_usage"),
            gloss = col("gloss"),
            morph = col("morph"),
            parent = col("parent"),
            extended = col("extended")
        )
    }

    fun searchStrongs(query: String, limit: Int = 60): List<StrongsEntry> {
        val terms = StrongsSearch.terms(query)
        if (terms.isEmpty()) return emptyList()
        val columns = listOf("id", "lemma", "translit", "gloss", "kjv_usage", "definition")
        val predicates = terms.flatMap { _ -> columns.map { "$it LIKE ?" } }
        val args = terms.flatMap { term -> columns.map { "%$term%" } }.toMutableList()
        args += "600"
        val out = mutableListOf<StrongsEntry>()
        db.rawQuery(
            "SELECT * FROM strongs WHERE ${predicates.joinToString(" OR ")} LIMIT ?",
            args.toTypedArray()
        ).use { c -> while (c.moveToNext()) out += strongsFromCursor(c) }
        return StrongsSearch.ranked(out, query, limit)
    }

    fun occurrences(strongsId: String, limit: Int = 500): List<Occurrence> {
        val out = mutableListOf<Occurrence>()
        db.rawQuery(
            "SELECT book,chapter,verse,form,morph FROM occurrences WHERE strongs=? ORDER BY book,chapter,verse LIMIT ?",
            arrayOf(strongsId, limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out += Occurrence(c.getInt(0), c.getInt(1), c.getInt(2), c.getString(3) ?: "", c.getString(4) ?: "")
            }
        }
        return out
    }

    fun occurrenceCount(strongsId: String): Int {
        db.rawQuery("SELECT COUNT(*) FROM occurrences WHERE strongs=?", arrayOf(strongsId)).use { c ->
            if (c.moveToFirst()) return c.getInt(0)
        }
        return 0
    }

    /**
     * Every occurrence matching a parsing pattern ("V-A__%"), optionally within
     * one book, de-duplicated by verse and code.
     */
    fun morphologicalOccurrences(pattern: String, book: Int?, limit: Int = 200): List<Occurrence> {
        val out = mutableListOf<Occurrence>()
        val seen = mutableSetOf<String>()
        val sql = if (book != null) {
            "SELECT book,chapter,verse,form,morph FROM occurrences WHERE morph LIKE ? AND book=? ORDER BY book,chapter,verse LIMIT ?"
        } else {
            "SELECT book,chapter,verse,form,morph FROM occurrences WHERE morph LIKE ? ORDER BY book,chapter,verse LIMIT ?"
        }
        val args = if (book != null) {
            arrayOf(pattern, book.toString(), (limit * 3).toString())
        } else {
            arrayOf(pattern, (limit * 3).toString())
        }
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext() && out.size < limit) {
                val occurrence = Occurrence(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    verse = c.getInt(2),
                    form = c.getString(3) ?: "",
                    morph = c.getString(4) ?: ""
                )
                val key = "${occurrence.book}-${occurrence.chapter}-${occurrence.verse}-${occurrence.morph}"
                if (seen.add(key)) out += occurrence
            }
        }
        return out
    }

    /** The "Function=Verb; Tense=Aorist; ..." gloss for a Greek or Hebrew morph code. */
    fun morphExpansion(code: String): String? {
        val clean = code.trim()
        if (clean.isEmpty()) return null
        db.rawQuery("SELECT expansion FROM morph WHERE codes=? LIMIT 1", arrayOf(clean)).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return null
    }

    fun search(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200
    ): List<SearchHit> {
        val expr = SearchQuery.ftsExpression(raw) ?: return emptyList()
        val store = storeFor(translation)
        val scopeSql = when (scope.kind) {
            SearchScopeKind.ALL -> ""
            SearchScopeKind.OLD -> " AND book<=39"
            SearchScopeKind.NEW -> " AND book>=40"
            SearchScopeKind.BOOK -> " AND book=?"
        }
        val args = if (scope.kind == SearchScopeKind.BOOK) {
            arrayOf(expr, translation, (scope.book ?: 0).toString())
        } else {
            arrayOf(expr, translation)
        }
        val out = mutableListOf<SearchHit>()
        store.rawQuery(
            """
            SELECT book,chapter,verse,text,
                   snippet(search,'⟦','⟧','…',-1,14) AS snip,
                   matchinfo(search,'pcx') AS mi
            FROM search WHERE search MATCH ? AND translation=?$scopeSql
            LIMIT 350
            """.trimIndent(),
            args
        ).use { c ->
            val miIndex = c.getColumnIndexOrThrow("mi")
            while (c.moveToNext()) {
                val text = c.getString(3) ?: ""
                val mi = if (c.isNull(miIndex)) null else c.getBlob(miIndex)
                out += SearchHit(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    verse = c.getInt(2),
                    text = text,
                    snippet = c.getString(4) ?: text,
                    score = score(mi, text.length)
                )
            }
        }
        if (out.isEmpty()) {
            // Translations imported from eBible.org are not in the FTS index.
            return literalSearch(raw, translation, scope, limit, store)
        }
        return out.sortedWith(compareByDescending<SearchHit> { it.score }.thenBy { it.book }.thenBy { it.chapter }.thenBy { it.verse })
            .take(limit)
    }

    /** Plain substring search for translations the FTS index does not cover. */
    private fun literalSearch(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int,
        store: SQLiteDatabase
    ): List<SearchHit> {
        var terms = SearchQuery.literalTerms(raw)
        if (terms.isEmpty()) SearchQuery.sanitize(raw, allowSpaces = true)?.let { terms = listOf(it) }
        if (terms.isEmpty()) return emptyList()

        val where = StringBuilder("translation=?")
        val args = mutableListOf<String>(translation)
        for (term in terms.take(8)) {
            where.append(" AND text LIKE ? ESCAPE '\\'")
            args += "%${escapeLike(term)}%"
        }
        when (scope.kind) {
            SearchScopeKind.ALL -> Unit
            SearchScopeKind.OLD -> where.append(" AND book<=39")
            SearchScopeKind.NEW -> where.append(" AND book>=40")
            SearchScopeKind.BOOK -> {
                where.append(" AND book=?")
                args += (scope.book ?: 0).toString()
            }
        }
        args += limit.toString()

        val out = mutableListOf<SearchHit>()
        store.rawQuery(
            "SELECT book,chapter,verse,text FROM verses WHERE $where ORDER BY book,chapter,verse LIMIT ?",
            args.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                val text = c.getString(3) ?: ""
                out += SearchHit(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    verse = c.getInt(2),
                    text = text,
                    snippet = highlight(text, terms),
                    score = 1.0
                )
            }
        }
        if (out.isEmpty() && usesDiacritics(translation)) {
            return normalizedSearch(raw, translation, scope, limit, store)
        }
        return out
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

    private val plainCorpora = HashMap<String, List<PlainVerse>>()

    /** Folded verses for one translation, built once and kept in memory. */
    private fun plainCorpus(code: String, store: SQLiteDatabase): List<PlainVerse> {
        synchronized(plainCorpora) { plainCorpora[code] }?.let { return it }
        val out = ArrayList<PlainVerse>()
        store.rawQuery(
            "SELECT book,chapter,verse,text FROM verses WHERE translation=? ORDER BY book,chapter,verse",
            arrayOf(code)
        ).use { c ->
            while (c.moveToNext()) {
                val text = c.getString(3) ?: ""
                out += PlainVerse(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    verse = c.getInt(2),
                    text = text,
                    plain = SearchQuery.plain(text)
                )
            }
        }
        synchronized(plainCorpora) { plainCorpora[code] = out }
        return out
    }

    /** Matches an unpointed query against pointed Hebrew, Greek or Arabic. */
    private fun normalizedSearch(
        raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        store: SQLiteDatabase
    ): List<SearchHit> {
        var needles = SearchQuery.literalTerms(raw)
            .map { SearchQuery.plain(it) }
            .filter { it.isNotEmpty() }
        if (needles.isEmpty()) {
            val phrase = SearchQuery.plain(raw)
            if (phrase.isNotEmpty()) needles = listOf(phrase)
        }
        if (needles.isEmpty()) return emptyList()

        val out = mutableListOf<SearchHit>()
        for (verse in plainCorpus(translation, store)) {
            if (scope.matches(verse.book) && needles.all { verse.plain.contains(it) }) {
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

    private fun escapeLike(term: String): String = term
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    private fun highlight(text: String, terms: List<String>): String {
        var out = text
        for (term in terms) {
            if (term.isEmpty()) continue
            out = Regex(Regex.escape(term), RegexOption.IGNORE_CASE).replace(out) { "⟦${it.value}⟧" }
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

    fun dictionarySearch(query: String, source: String? = null, limit: Int = 80): List<DictionaryEntry> {
        val q = "%$query%"
        val args = mutableListOf(q, q)
        var sql = "SELECT id,source,headword,body FROM dictionary WHERE (headword LIKE ? OR body LIKE ?)"
        if (!source.isNullOrBlank()) {
            sql += " AND source=?"
            args += source
        }
        sql += " ORDER BY CASE WHEN headword LIKE ? THEN 0 ELSE 1 END, LENGTH(headword), headword LIMIT ?"
        args += "$query%"
        args += limit.toString()
        val out = mutableListOf<DictionaryEntry>()
        db.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) out += DictionaryEntry(c.getInt(0), c.getString(1), c.getString(2), c.getString(3) ?: "")
        }
        return out
    }

    fun dictionarySources(): List<String> {
        val out = mutableListOf<String>()
        db.rawQuery("SELECT DISTINCT source FROM dictionary ORDER BY source", null).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    fun topicSections(): List<String> {
        val out = mutableListOf<String>()
        db.rawQuery("SELECT DISTINCT section FROM topics ORDER BY section", null).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    fun topics(section: String, limit: Int = 800): List<TopicEntry> {
        val out = mutableListOf<TopicEntry>()
        db.rawQuery("SELECT id,section,subject,entry FROM topics WHERE section=? ORDER BY subject LIMIT ?",
            arrayOf(section, limit.toString())).use { c ->
            while (c.moveToNext()) out += TopicEntry(c.getInt(0), c.getString(1), c.getString(2), c.getString(3) ?: "")
        }
        return out
    }

    fun topicSearch(query: String, limit: Int = 100): List<TopicEntry> {
        val q = "%$query%"
        val out = mutableListOf<TopicEntry>()
        db.rawQuery("SELECT id,section,subject,entry FROM topics WHERE subject LIKE ? OR entry LIKE ? ORDER BY subject LIMIT ?",
            arrayOf(q, q, limit.toString())).use { c ->
            while (c.moveToNext()) out += TopicEntry(c.getInt(0), c.getString(1), c.getString(2), c.getString(3) ?: "")
        }
        return out
    }

    fun normalizeStrong(raw: String): String {
        val s = raw.uppercase().replace("STRONG:", "").trim()
        val m = Regex("^([HG])0*(\\d+)([A-Z]?)$").find(s) ?: return s
        return "${m.groupValues[1]}${m.groupValues[2].toInt()}${m.groupValues[3]}"
    }

    fun bookName(id: Int): String = book(id)?.name ?: "Book $id"
}
