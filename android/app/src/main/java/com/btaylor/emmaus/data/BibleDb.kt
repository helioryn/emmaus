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
        synchronized(vocabularies) { vocabularies.clear() }
    }

    fun installPack(uri: android.net.Uri, displayName: String?, expectedCode: String? = null): String =
        packs.install(uri, displayName, expectedCode)

    fun installPack(file: java.io.File, displayName: String?, expectedCode: String? = null): String =
        packs.install(file, displayName, expectedCode)

    fun removePack(code: String) {
        packs.remove(code)
        synchronized(plainCorpora) { plainCorpora.clear() }
        synchronized(vocabularies) { vocabularies.clear() }
    }

    fun isPrepared(): Boolean = database != null

    /** Keep hot pages cached, memory-map the library and disable trusted schema on read-only connections. */
    private fun tuneReadOnly(db: SQLiteDatabase) {
        DatabaseSchema.disableTrustedSchema(db)
        runCatching { db.rawQuery("PRAGMA cache_size=-32768", null).close() }
        runCatching { db.rawQuery("PRAGMA mmap_size=268435456", null).close() }
    }

    private fun openDatabase(onProgress: (Float) -> Unit): SQLiteDatabase {
        // DatabaseSchema.CURRENT must match meta.schema of the bundled library.
        val bundled = DatabaseSchema.CURRENT
        // Only the app-private filesDir copy is trusted. The old
        // getExternalFilesDir() preference accepted a file from shared external
        // storage with only a schema-version check, so a replaced file could
        // inject arbitrary data; the library is unpacked from the APK asset.
        val internal = File(context.filesDir, "bible.db")
        return prepareLibrary(internal, bundled, onProgress)
    }

    /** SHA-256 stamp of the library inside the APK, if this build ships one. */
    private fun bundledLibraryStamp(): String? = runCatching {
        context.assets.open("bible.version").bufferedReader().use { it.readText() }
            .trim().ifBlank { null }
    }.getOrNull()

    private fun stampFile(): File = File(context.filesDir, "bible.version")

    private fun installedLibraryStamp(): String? = runCatching {
        stampFile().takeIf { it.exists() }?.readText()?.trim()?.ifBlank { null }
    }.getOrNull()

    private fun recordLibraryStamp() {
        val stamp = bundledLibraryStamp() ?: return
        runCatching { stampFile().writeText(stamp) }
    }

    private fun prepareLibrary(
        file: File,
        bundled: Int,
        onProgress: (Float) -> Unit
    ): SQLiteDatabase {
        // Refresh the installed library when the bundled one changed, even
        // if the schema version did not: content (chapter guides,
        // commentaries, translations) ships without schema bumps, and a
        // stale copy otherwise survives every app update forever. Personal
        // data lives in user.json and is untouched.
        val existingVersion = if (file.exists()) readInstalledVersion(file) else null
        if (existingVersion != null && existingVersion > bundled) {
            throw UnsupportedSchemaException(existingVersion, bundled)
        }
        if (LibraryStamp.needsRefresh(file.exists(), installedLibraryStamp(), bundledLibraryStamp())) {
            if (file.exists()) file.delete()
            installDatabase(file, onProgress)
            recordLibraryStamp()
        }

        var installed = readInstalledVersion(file)
        if (installed == null) {
            // Corrupt or half-written copy. This replaces the library only; user
            // data lives in user.json and is untouched.
            file.delete()
            installDatabase(file, onProgress)
            recordLibraryStamp()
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
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).also {
                DatabaseSchema.disableTrustedSchema(it)
            }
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

    /** True when [verse] exists in [book] [chapter] of [translation]. */
    fun hasVerse(translation: String, book: Int, chapter: Int, verse: Int): Boolean {
        val request = BibleSearchSql.hasVerseQuery(translation, book, chapter, verse)
        storeFor(translation).rawQuery(request.sql, request.args).use { c -> return c.moveToFirst() }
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

    fun commentary(book: Int, chapter: Int, verse: Int): List<CommentaryEntry> =
        queryOrFallback(emptyList()) {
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
            out
        }

    /**
     * Commentary entries whose body mentions every term in [query], for the
     * one search box and the Study desk. Uses tokenizing AND semantics with
     * LIKE wildcards escaped. Pass [work] to search only one commentary work.
     */
    fun searchCommentary(query: String, limit: Int = 12, work: String? = null): List<CommentaryEntry> {
        val request = BibleSearchSql.commentaryQuery(query, limit, work) ?: return emptyList()
        val out = mutableListOf<CommentaryEntry>()
        db.rawQuery(request.sql, request.args).use { c ->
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

    /** Commentary works that have at least one row in the library. */
    fun commentaryWorks(): List<String> = queryOrFallback(emptyList()) {
        val out = mutableListOf<String>()
        val request = StudyDesk.worksQuery()
        db.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.takeIf { it.isNotBlank() }?.let { out += it }
            }
        }
        out
    }

    /** Entry count per commentary work, for the library rows. */
    fun commentaryWorkCounts(): Map<String, Int> = queryOrFallback(emptyMap()) {
        val out = linkedMapOf<String, Int>()
        val request = StudyDesk.workCountsQuery()
        db.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                val work = c.getString(0) ?: continue
                out[work] = c.getInt(1)
            }
        }
        out
    }

    /** One work's entries covering [verse]. */
    fun commentaryForWork(work: String, book: Int, chapter: Int, verse: Int): List<CommentaryEntry> =
        queryOrFallback(emptyList()) {
            val out = mutableListOf<CommentaryEntry>()
            val request = StudyDesk.forWorkQuery(work, book, chapter, verse)
            db.rawQuery(request.sql, request.args).use { c ->
                while (c.moveToNext()) {
                    out += CommentaryEntry(
                        work = c.getString(0) ?: work,
                        book = book,
                        chapter = chapter,
                        verseStart = c.getInt(1),
                        verseEnd = c.getInt(2),
                        body = c.getString(3) ?: ""
                    )
                }
            }
            out
        }

    /** All entries of one work in a chapter, for the chapter overview. */
    fun commentaryChapterForWork(work: String, book: Int, chapter: Int): List<CommentaryEntry> =
        queryOrFallback(emptyList()) {
            val out = mutableListOf<CommentaryEntry>()
            val request = StudyDesk.chapterForWorkQuery(work, book, chapter)
            db.rawQuery(request.sql, request.args).use { c ->
                while (c.moveToNext()) {
                    out += CommentaryEntry(
                        work = c.getString(0) ?: work,
                        book = book,
                        chapter = chapter,
                        verseStart = c.getInt(1),
                        verseEnd = c.getInt(2),
                        body = c.getString(3) ?: ""
                    )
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
        queryOrFallback(CommentaryNeighbors(null, null)) {
            val anchorRequest = StudyDesk.anchorQuery(work, book, chapter, verse)
            val anchor = db.rawQuery(anchorRequest.sql, anchorRequest.args).use { c ->
                if (c.moveToFirst()) c.getInt(0) else null
            } ?: verse

            fun pick(direction: NeighborDirection): CommentaryRangeRef? {
                val request = StudyDesk.neighborQuery(work, book, chapter, anchor, direction)
                return db.rawQuery(request.sql, request.args).use { c ->
                    if (c.moveToFirst()) {
                        CommentaryRangeRef(
                            book = c.getInt(0),
                            chapter = c.getInt(1),
                            verseStart = c.getInt(2),
                            verseEnd = c.getInt(3)
                        )
                    } else {
                        null
                    }
                }
            }

            CommentaryNeighbors(
                previous = pick(NeighborDirection.PREVIOUS),
                next = pick(NeighborDirection.NEXT)
            )
        }

    /**
     * Chapter-level guide rows (What happens, Outline, Questions) for one
     * chapter. Missing tables on an older library return an empty list so the
     * screen can show its honest empty state.
     */
    fun chapterGuides(book: Int, chapter: Int): List<GuideRow> = queryOrFallback(emptyList()) {
        val out = mutableListOf<GuideRow>()
        val request = ChapterGuides.chapterRowsQuery(book, chapter)
        db.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                out += GuideRow(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    section = c.getString(2) ?: "",
                    position = c.getInt(3),
                    body = c.getString(4) ?: "",
                    detail = c.getString(5),
                    source = c.getString(6) ?: ""
                )
            }
        }
        out
    }

    /** Book-level guide rows (Christ in this book, Timeline). */
    fun bookGuides(book: Int): List<BookGuideRow> = queryOrFallback(emptyList()) {
        val out = mutableListOf<BookGuideRow>()
        val request = ChapterGuides.bookRowsQuery(book)
        db.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                out += BookGuideRow(
                    book = c.getInt(0),
                    section = c.getString(1) ?: "",
                    position = c.getInt(2),
                    body = c.getString(3) ?: "",
                    detail = c.getString(4),
                    source = c.getString(5) ?: ""
                )
            }
        }
        out
    }

    /** Attribution rows for the chapter-guide sources. */
    fun guideSources(): Map<String, GuideSource> = queryOrFallback(emptyMap()) {
        val out = linkedMapOf<String, GuideSource>()
        val request = ChapterGuides.sourceRowsQuery()
        db.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                out[id] = GuideSource(
                    id = id,
                    title = c.getString(1) ?: "",
                    author = c.getString(2) ?: "",
                    edition = c.getString(3) ?: "",
                    licence = c.getString(4) ?: "",
                    attribution = c.getString(5) ?: "",
                    url = c.getString(6) ?: ""
                )
            }
        }
        out
    }

    /**
     * True when this library actually contains chapter-guide rows. Lets the
     * guides screen distinguish "library too old / tables missing" from
     * "no source coverage for this chapter" instead of one misleading
     * empty state for both.
     */
    fun guidesAvailable(): Boolean = queryOrFallback(false) {
        db.rawQuery(
            "SELECT (SELECT COUNT(*) FROM chapter_guides) + " +
                "(SELECT COUNT(*) FROM book_guides)",
            null
        ).use { c -> c.moveToFirst() && c.getInt(0) > 0 }
    }

    /**
     * Top cross-reference targets for a chapter (Connections), excluding targets
     * inside the chapter itself. Ordered by summed votes, then reference.
     */
    fun chapterConnections(
        book: Int,
        chapter: Int,
        limit: Int = ChapterGuides.MAX_CONNECTIONS
    ): List<GuideConnection> = queryOrFallback(emptyList()) {
        val out = mutableListOf<GuideConnection>()
        val request = ChapterGuides.connectionsQuery(book, chapter, limit)
        db.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                out += GuideConnection(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    verseStart = c.getInt(2),
                    verseEnd = c.getInt(3),
                    score = c.getInt(4)
                )
            }
        }
        out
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

    /**
     * Exact Strong's entry for [raw], or its suffix-stripped base entry.
     * Never a prefix guess: a deliberately selected word must show that
     * word's entry or honestly show none, not a different word that
     * happens to share an ID prefix.
     */
    fun strongs(raw: String): StrongsEntry? {
        val id = normalizeStrong(raw)
        queryStrongs(id)?.let { return it }
        val base = id.replace(Regex("[A-Z]$"), "")
        if (base != id) queryStrongs(base)?.let { return it }
        return null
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
        val predicates = terms.flatMap { _ -> columns.map { "$it LIKE ? ESCAPE '\\'" } }
        val args = terms.flatMap { term ->
            columns.map { "%${BibleSearchSql.escapeLike(term)}%" }
        }.toMutableList()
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

    /**
     * Search one translation within [scope] (All, Old Testament, New Testament
     * or one book). FTS hits are ranked by relevance; translations without an
     * FTS index fall back to a literal scan. For diacritic languages folded
     * matches are unioned with FTS and literal hits so an unaccented query
     * never hides pointed targets or literal matches.
     */
    fun search(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200
    ): List<SearchHit> = searchWithOutcome(raw, translation, scope, limit).hits

    /**
     * Exact/prefix search first; when it finds nothing, retries plain words
     * with the closest vocabulary spelling and reports the corrected query.
     */
    fun searchWithOutcome(
        raw: String,
        translation: String,
        scope: SearchScope = SearchScope.All,
        limit: Int = 200
    ): SearchOutcome {
        if (limit <= 0) return SearchOutcome(emptyList())
        val exact = searchExact(raw, translation, scope, limit)
        if (exact.isNotEmpty() || raw.isBlank()) return SearchOutcome(exact)
        val store = storeFor(translation)
        val corrected = SearchCorrection.correctedQuery(raw, vocabulary(translation, store))
            ?: return SearchOutcome(emptyList())
        val hits = searchExact(corrected, translation, scope, limit)
        return SearchOutcome(hits, corrected)
    }

    private fun searchExact(
        raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int
    ): List<SearchHit> {
        val expr = SearchQuery.ftsExpression(raw) ?: return emptyList()
        val store = storeFor(translation)
        val fts = fullTextSearch(expr, translation, scope, limit, store)
        if (usesDiacritics(translation)) {
            val literal = literalSearch(raw, translation, scope, limit, store)
            val normalized = normalizedSearch(raw, translation, scope, limit, store)
            return BibleSearchSql.mergeSearchHits(listOf(fts, literal, normalized), limit)
        }
        if (fts.isNotEmpty()) return fts
        // Translations imported from eBible.org are not in the FTS index.
        return literalSearch(raw, translation, scope, limit, store)
    }

    private fun vocabulary(code: String, store: SQLiteDatabase): Map<String, Int> {
        synchronized(vocabularies) { vocabularies[code] }?.let { return it }
        val texts = ArrayList<String>()
        store.rawQuery("SELECT text FROM verses WHERE translation=?", arrayOf(code)).use { c ->
            while (c.moveToNext()) c.getString(0)?.let { texts += it }
        }
        val built = SearchCorrection.buildVocabulary(texts)
        synchronized(vocabularies) { vocabularies[code] = built }
        return built
    }

    private fun fullTextSearch(
        expression: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        store: SQLiteDatabase
    ): List<SearchHit> {
        val request = BibleSearchSql.fullTextQuery(expression, translation, scope)
        val out = mutableListOf<SearchHit>()
        store.rawQuery(request.sql, request.args).use { c ->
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
                    score = score(mi, text.length),
                    translation = translation
                )
            }
        }
        return out.sortedWith(
            compareByDescending<SearchHit> { it.score }
                .thenBy { it.book }
                .thenBy { it.chapter }
                .thenBy { it.verse }
        ).take(limit)
    }

    /** Plain substring search for translations the FTS index does not cover. */
    private fun literalSearch(
        raw: String,
        translation: String,
        scope: SearchScope,
        limit: Int,
        store: SQLiteDatabase
    ): List<SearchHit> {
        val terms = BibleSearchSql.literalLikeTerms(raw)
        val request = BibleSearchSql.literalQuery(terms, translation, scope, limit) ?: return emptyList()
        val out = mutableListOf<SearchHit>()
        store.rawQuery(request.sql, request.args).use { c ->
            while (c.moveToNext()) {
                val text = c.getString(3) ?: ""
                out += SearchHit(
                    book = c.getInt(0),
                    chapter = c.getInt(1),
                    verse = c.getInt(2),
                    text = text,
                    snippet = BibleSearchSql.highlight(text, terms),
                    score = 1.0,
                    translation = translation
                )
            }
        }
        return out
    }

    /** Languages whose bundled text is written with points or accents. */
    private val diacriticLanguages = setOf("he", "grc", "el", "ar")

    private fun usesDiacritics(code: String): Boolean =
        translation(code)?.langCode in diacriticLanguages

    private val plainCorpora = HashMap<String, List<BibleSearchSql.PlainVerse>>()
    private val vocabularies = HashMap<String, Map<String, Int>>()

    /** Folded verses for one translation, built once and kept in memory. */
    private fun plainCorpus(code: String, store: SQLiteDatabase): List<BibleSearchSql.PlainVerse> {
        synchronized(plainCorpora) { plainCorpora[code] }?.let { return it }
        val out = ArrayList<BibleSearchSql.PlainVerse>()
        store.rawQuery(
            "SELECT book,chapter,verse,text FROM verses WHERE translation=? ORDER BY book,chapter,verse",
            arrayOf(code)
        ).use { c ->
            while (c.moveToNext()) {
                val text = c.getString(3) ?: ""
                out += BibleSearchSql.PlainVerse(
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
    ): List<SearchHit> =
        BibleSearchSql.foldedHits(raw, plainCorpus(translation, store), scope, limit, translation)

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

    /**
     * Dictionary entries matching every term in [query] (terms may match the
     * headword or body), with LIKE wildcards escaped. A blank query still
     * lists entries alphabetically for the Dictionary screen.
     */
    fun dictionarySearch(query: String, source: String? = null, limit: Int = 80): List<DictionaryEntry> {
        val request = BibleSearchSql.dictionaryQuery(query, source, limit) ?: return emptyList()
        val out = mutableListOf<DictionaryEntry>()
        db.rawQuery(request.sql, request.args).use { c ->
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
