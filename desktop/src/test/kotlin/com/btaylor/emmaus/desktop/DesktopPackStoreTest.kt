package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.RemotePack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import java.sql.DriverManager
import java.sql.SQLException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopPackStoreTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-packs-test").toFile().also { tempDirs += it }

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
                    "CREATE TABLE cross_refs(from_book INT, from_chapter INT, from_verse INT, " +
                        "to_book INT, to_chapter INT, to_verse_start INT, to_verse_end INT, votes INT)"
                )
                st.executeUpdate(
                    "CREATE TABLE commentaries(work TEXT, book INT, chapter INT, verse_start INT, " +
                        "verse_end INT, body TEXT)"
                )
                st.executeUpdate(
                    "CREATE TABLE interlinear(book INT, chapter INT, verse INT, seq INT, lang TEXT, " +
                        "text TEXT, translit TEXT, gloss TEXT, strongs TEXT, morph TEXT)"
                )
                st.executeUpdate(
                    "CREATE TABLE strongs(id TEXT, lang TEXT, lemma TEXT, translit TEXT, pronounce TEXT, " +
                        "derivation TEXT, definition TEXT, kjv_usage TEXT, gloss TEXT, morph TEXT, " +
                        "parent TEXT, extended TEXT)"
                )
                st.executeUpdate("CREATE TABLE morph(codes TEXT, expansion TEXT)")
                st.executeUpdate("CREATE TABLE dictionary(id INT, source TEXT, headword TEXT, body TEXT)")
                st.executeUpdate("CREATE TABLE topics(id INT, section TEXT, subject TEXT, entry TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
                st.executeUpdate(
                    "INSERT INTO translations VALUES('KJV','King James Version','KJV','en','ltr',1,1,0," +
                        "'Public domain','KJV credit','local',1)"
                )
                st.executeUpdate(
                    "INSERT INTO translations VALUES('BSB','Berean Standard Bible','BSB','en','ltr',0,0,0," +
                        "'Public domain','BSB credit','local',2)"
                )
                st.executeUpdate(
                    "INSERT INTO translations VALUES('WEB','World English Bible','WEB','en','ltr',0,0,0," +
                        "'Public domain','WEB credit','local',3)"
                )
                st.executeUpdate("INSERT INTO books VALUES(43,'John','John','NT','Gospel',21,43)")
                st.executeUpdate("INSERT INTO verses VALUES('KJV',43,3,16,'For God so loved the world.','[]',0)")
                st.executeUpdate("INSERT INTO verses VALUES('BSB',43,3,16,'For God so loved the world BSB.','[]',0)")
                st.executeUpdate(
                    "INSERT INTO search(translation,book,chapter,verse,text) " +
                        "VALUES('KJV',43,3,16,'For God so loved the world.')"
                )
                st.executeUpdate(
                    "INSERT INTO search(translation,book,chapter,verse,text) " +
                        "VALUES('BSB',43,3,16,'For God so loved the world BSB.')"
                )
                st.executeUpdate("INSERT INTO cross_refs VALUES(43,3,16,45,5,8,8,10)")
                st.executeUpdate(
                    "INSERT INTO commentaries VALUES('MH',43,3,16,16,'Commentary body')"
                )
                st.executeUpdate(
                    "INSERT INTO interlinear VALUES(43,3,16,1,'greek','αγαπη','agape','love','G25','N-NSF')"
                )
                st.executeUpdate(
                    "INSERT INTO strongs VALUES('G25','greek','αγαπαω','agapao','','','love','','love','','','')"
                )
                st.executeUpdate("INSERT INTO morph VALUES('V-AAI-3S','Aorist active indicative')")
                st.executeUpdate("INSERT INTO dictionary VALUES(1,'Easton','Love','Love body')")
                st.executeUpdate("INSERT INTO topics VALUES(1,'A','Love','Love entry')")
            }
        }
        return db
    }

    private fun fakePack(
        file: File,
        code: String = "WEB",
        schema: String? = "1",
        translation: String? = code,
        verses: Int = 1,
        withSearch: Boolean = true
    ): File {
        file.parentFile?.mkdirs()
        if (file.exists()) file.delete()
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                if (schema != null) {
                    conn.prepareStatement("INSERT INTO meta VALUES('schema',?)").use { ps ->
                        ps.setString(1, schema)
                        ps.executeUpdate()
                    }
                }
                if (translation != null) {
                    conn.prepareStatement("INSERT INTO meta VALUES('translation',?)").use { ps ->
                        ps.setString(1, translation)
                        ps.executeUpdate()
                    }
                }
                st.executeUpdate(
                    "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT, " +
                        "tokens TEXT, has_red INT DEFAULT 0, PRIMARY KEY(translation,book,chapter,verse)) WITHOUT ROWID"
                )
                if (withSearch) {
                    st.executeUpdate(
                        "CREATE VIRTUAL TABLE search USING fts4(translation,book,chapter,verse,text, " +
                            "tokenize=unicode61 \"remove_diacritics=1\")"
                    )
                }
            }
            val rowCode = translation ?: code
            conn.prepareStatement(
                "INSERT INTO verses(translation,book,chapter,verse,text,tokens,has_red) VALUES(?,?,?,?,?,?,0)"
            ).use { insertVerse ->
                val insertSearch = if (withSearch) {
                    conn.prepareStatement(
                        "INSERT INTO search(translation,book,chapter,verse,text) VALUES(?,?,?,?,?)"
                    )
                } else {
                    null
                }
                for (i in 1..verses) {
                    val text = "Pack verse $i from $rowCode with mercy"
                    insertVerse.setString(1, rowCode)
                    insertVerse.setInt(2, 43)
                    insertVerse.setInt(3, 3)
                    insertVerse.setInt(4, i)
                    insertVerse.setString(5, text)
                    insertVerse.setString(6, "[]")
                    insertVerse.executeUpdate()
                    if (insertSearch != null) {
                        insertSearch.setString(1, rowCode)
                        insertSearch.setInt(2, 43)
                        insertSearch.setInt(3, 3)
                        insertSearch.setInt(4, i)
                        insertSearch.setString(5, text)
                        insertSearch.executeUpdate()
                    }
                }
                insertSearch?.close()
            }
        }
        return file
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /**
     * Starts a one-shot HTTP server that answers any request with [body].
     * When [contentLength] is false the response omits Content-Length so the
     * client sees an unknown-length transfer.
     */
    private fun startHttpServer(body: ByteArray, contentLength: Boolean): Pair<ServerSocket, Thread> {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val worker = thread(isDaemon = true, name = "test-pack-server") {
            try {
                server.use { socket ->
                    socket.accept().use { client ->
                        val input = client.getInputStream().bufferedReader()
                        while (true) {
                            val line = input.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val header = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            if (contentLength) append("Content-Length: ${body.size}\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        val output = client.getOutputStream()
                        output.write(header.toByteArray(Charsets.US_ASCII))
                        output.write(body)
                        output.flush()
                    }
                }
            } catch (_: Exception) {
                // The client may disconnect early when a transfer is cancelled.
            }
        }
        return server to worker
    }

    @Test
    fun rejectsInvalidPacksAndAcceptsValidOne() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir)

        val wrongSchema = fakePack(File(dir, "wrong-schema.db"), schema = "2")
        assertFailsWith<DesktopPackStore.PackException> { store.install(wrongSchema) }

        val missingSchema = fakePack(File(dir, "missing-schema.db"), schema = null)
        assertFailsWith<DesktopPackStore.PackException> { store.install(missingSchema) }

        val missingTranslation = fakePack(File(dir, "missing-code.db"), translation = null)
        assertFailsWith<DesktopPackStore.PackException> { store.install(missingTranslation) }

        val emptyTranslation = fakePack(File(dir, "empty-code.db"), translation = "")
        assertFailsWith<DesktopPackStore.PackException> { store.install(emptyTranslation) }

        val pathTrickCode = fakePack(File(dir, "bad-code.db"), translation = "../WEB")
        assertFailsWith<DesktopPackStore.PackException> { store.install(pathTrickCode) }

        val notSqlite = File(dir, "plain.db").apply { writeText("this is not sqlite at all") }
        assertFailsWith<DesktopPackStore.PackException> { store.install(notSqlite) }

        val wrongExtension = File(dir, "pack.txt").apply { writeText("not a db") }
        val extensionError = assertFailsWith<DesktopPackStore.PackException> { store.install(wrongExtension) }
        assertEquals("That file is not a database.", extensionError.message)

        val noVerses = fakePack(File(dir, "no-verses.db"), verses = 0)
        assertFailsWith<DesktopPackStore.PackException> { store.install(noVerses) }

        assertTrue(store.installed().isEmpty())
        assertFalse(File(packsDir, "WEB.db").exists())

        val valid = fakePack(File(dir, "download-with-any-name.db"), code = "WEB")
        assertEquals("WEB", store.install(valid))
        assertTrue(store.isInstalled("WEB"))
        assertTrue(File(packsDir, "WEB.db").isFile)
        assertEquals(listOf("WEB"), store.installed().map { it.code })
        store.close()
    }

    @Test
    fun installRejectsPackWhoseCodeDoesNotMatchExpected() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir)
        val wrong = fakePack(File(dir, "WEB-download.db"), code = "WEB")
        val error = assertFailsWith<DesktopPackStore.PackException> {
            store.install(wrong, "World English Bible", expectedCode = "ASV")
        }
        assertTrue(error.message.orEmpty().contains("ASV"))
        assertFalse(store.isInstalled("WEB"))
        assertFalse(store.isInstalled("ASV"))
        assertFalse(File(packsDir, "WEB.db").exists())
        assertFalse(File(packsDir, "ASV.db").exists())
        assertTrue(packsDir.listFiles()?.none { it.name.startsWith(".incoming-") } ?: true)
        store.close()
    }

    @Test
    fun reloadAcceptsOnlyWellNamedValidPacks() {
        val dir = tempDir()
        val packsDir = File(dir, "packs").apply { mkdirs() }
        fakePack(File(packsDir, "WEB.db"), code = "WEB")
        // The filename must match meta.translation for an installed pack.
        fakePack(File(packsDir, "ASV.db"), code = "WEB")
        File(packsDir, "notes.txt").writeText("ignore")
        File(packsDir, "garbage.db").writeText("not sqlite")

        val store = DesktopPackStore(packsDir)
        assertEquals(listOf("WEB"), store.installed().map { it.code })
        assertTrue(store.isInstalled("WEB"))
        assertFalse(store.isInstalled("ASV"))

        assertNotNull(store.database("WEB"))
        assertTrue(store.remove("WEB"))
        assertFalse(store.isInstalled("WEB"))
        assertFalse(File(packsDir, "WEB.db").exists())
        assertNull(store.database("WEB"))
        store.close()
    }

    @Test
    fun removeReportsFailureAndKeepsPackWhenFileCannotBeDeleted() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir)
        store.install(fakePack(File(dir, "WEB-src.db"), code = "WEB"))
        val file = File(packsDir, "WEB.db")
        assertTrue(file.isFile)
        // Windows has no read-only directory attribute (setWritable on a folder
        // returns false), so the failed-delete branch runs on POSIX only.
        if (packsDir.setWritable(false)) {
            try {
                assertFalse(store.remove("WEB"))
                assertTrue(store.isInstalled("WEB"))
                assertTrue(file.isFile)
                assertNotNull(store.database("WEB"))
            } finally {
                packsDir.setWritable(true)
            }
        }
        assertTrue(store.remove("WEB"))
        assertFalse(store.isInstalled("WEB"))
        assertFalse(file.exists())
        store.close()
    }

    @Test
    fun routesReadsAndSearchToLazyPackConnections() {
        val dir = tempDir()
        val core = fakeCore(dir)
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir)
        DesktopBible(core.path, store).use { bible ->
            assertTrue(bible.isInstalled("KJV"))
            assertTrue(bible.isInstalled("BSB"))
            assertFalse(bible.isInstalled("WEB"))
            assertTrue(bible.needsPack("WEB"))
            assertFalse(bible.needsPack("KJV"))
            assertFalse(bible.needsPack("MISSING"))
            assertNull(bible.chapter("WEB", 43, 3))

            val kjv = bible.chapter("KJV", 43, 3)
            assertNotNull(kjv)
            assertEquals("For God so loved the world.", kjv.verses.single().text)
            assertEquals("For God so loved the world.", bible.verseText("KJV", 43, 3, 16))
            assertTrue(bible.search("loved", "KJV").any { it.verse == 16 })
            assertEquals("Public domain. KJV credit", bible.credit("KJV"))

            assertEquals("WEB", store.install(fakePack(File(dir, "WEB-download.db"), code = "WEB", verses = 2), expectedCode = "WEB"))
            assertTrue(bible.isInstalled("WEB"))
            assertFalse(bible.needsPack("WEB"))
            val web = bible.chapter("WEB", 43, 3)
            assertNotNull(web)
            assertEquals(2, web.verses.size)
            assertEquals("Pack verse 1 from WEB with mercy", web.verses.first().text)
            assertEquals("Pack verse 2 from WEB with mercy", bible.verseText("WEB", 43, 3, 2))
            val hits = bible.search("mercy", "WEB")
            assertEquals(2, hits.size)
            assertTrue(hits.all { it.text.contains("WEB") })
            // Packs have no translations table, so credit comes from the core metadata.
            assertEquals("Public domain. WEB credit", bible.credit("WEB"))

            // A pack without an FTS table still searches through the literal fallback.
            assertEquals(
                "ASV",
                store.install(fakePack(File(dir, "asv-any-name.db"), code = "ASV", withSearch = false))
            )
            val asv = bible.search("mercy", "ASV")
            assertEquals(1, asv.size)
            assertEquals("Pack verse 1 from ASV with mercy", asv.single().text)
            assertEquals("Pack verse 1 from ASV with mercy", bible.chapter("ASV", 43, 3)?.verses?.single()?.text)

            assertTrue(store.remove("WEB"))
            assertNull(store.database("WEB"))
            assertNull(bible.chapter("WEB", 43, 3))
            assertTrue(bible.needsPack("WEB"))
            assertTrue(bible.search("mercy", "WEB").isEmpty())
            assertNotNull(bible.chapter("KJV", 43, 3))
        }
    }

    @Test
    fun concurrentCoreReadsAreSynchronized() {
        val dir = tempDir()
        val core = fakeCore(dir)
        val store = DesktopPackStore(File(dir, "packs"))
        DesktopBible(core.path, store).use { bible ->
            val errors = ConcurrentLinkedQueue<Throwable>()
            val start = CountDownLatch(1)
            val pool = Executors.newFixedThreadPool(8)
            repeat(8) { worker ->
                pool.execute {
                    try {
                        start.await()
                        repeat(25) { iteration ->
                            val code = if ((worker + iteration) % 2 == 0) "KJV" else "BSB"
                            val expectedText =
                                if (code == "BSB") "For God so loved the world BSB." else "For God so loved the world."
                            val chapter = bible.chapter(code, 43, 3)
                            assertNotNull(chapter)
                            assertEquals(expectedText, chapter.verses.single().text)
                            assertEquals(expectedText, bible.verseText(code, 43, 3, 16))
                            assertTrue(bible.search("loved", code).any { it.verse == 16 })
                            assertEquals(1, bible.crossReferences(43, 3, 16).size)
                            assertEquals(1, bible.commentary(43, 3, 16).size)
                            assertEquals(1, bible.interlinear(43, 3, 16).size)
                            assertNotNull(bible.strongs("G0025"))
                            assertEquals("Aorist active indicative", bible.morphExpansion("V-AAI-3S"))
                            assertEquals(listOf("Easton"), bible.dictionarySources())
                            assertTrue(bible.dictionarySearch("Love").isNotEmpty())
                            assertEquals(listOf("A"), bible.topicSections())
                            assertTrue(bible.topics("A").isNotEmpty())
                            assertTrue(bible.topicSearch("Love").isNotEmpty())
                            assertTrue(bible.isInstalled("KJV"))
                            assertNotNull(bible.translation("KJV"))
                            assertNotNull(bible.book(43))
                            assertEquals("Public domain. $code credit", bible.credit(code))
                        }
                    } catch (t: Throwable) {
                        errors += t
                    }
                }
            }
            start.countDown()
            pool.shutdown()
            assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS))
            assertTrue(errors.isEmpty(), errors.joinToString("\n") { it.toString() })
        }
    }

    @Test
    fun rapidCancelledConcurrentSearchesDoNotThrow() = runBlocking {
        val dir = tempDir()
        val core = fakeCore(dir)
        val store = DesktopPackStore(File(dir, "packs"))
        store.install(fakePack(File(dir, "web-src.db"), code = "WEB", verses = 5), expectedCode = "WEB")
        DesktopBible(core.path, store).use { bible ->
            val errors = ConcurrentLinkedQueue<Throwable>()
            val jobs = (1..16).map { worker ->
                launch(Dispatchers.IO) {
                    try {
                        var iteration = 0
                        while (isActive) {
                            val code = when ((worker + iteration) % 3) {
                                0 -> "KJV"
                                1 -> "BSB"
                                else -> "WEB"
                            }
                            val query = if (iteration % 2 == 0) "loved" else "mercy"
                            bible.search(query, code)
                            if (iteration % 5 == 0) bible.chapter(code, 43, 3)
                            iteration++
                            yield()
                        }
                    } catch (_: CancellationException) {
                        // Expected when the rapid search is cancelled.
                    } catch (t: Throwable) {
                        errors += t
                    }
                }
            }
            delay(25)
            jobs.forEach { it.cancel() }
            jobs.joinAll()
            assertTrue(errors.isEmpty(), errors.joinToString("\n") { it.toString() })
            assertTrue(bible.search("loved", "KJV").any { it.verse == 16 })
            assertEquals(5, bible.search("mercy", "WEB").size)
        }
    }

    @Test
    fun removeAndInstallWhileReadingDoesNotThrow() {
        val dir = tempDir()
        val core = fakeCore(dir)
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir)
        val source = fakePack(File(dir, "source-WEB.db"), code = "WEB", verses = 2)
        store.install(source, expectedCode = "WEB")
        DesktopBible(core.path, store).use { bible ->
            val errors = ConcurrentLinkedQueue<Throwable>()
            val stop = AtomicBoolean(false)
            val reader = thread(start = true, name = "pack-reader") {
                while (!stop.get()) {
                    try {
                        val chapter = bible.chapter("WEB", 43, 3)
                        if (chapter != null) assertEquals(2, chapter.verses.size)
                        val hits = bible.search("mercy", "WEB")
                        if (hits.isNotEmpty()) assertEquals(2, hits.size)
                        bible.verseText("WEB", 43, 3, 1)
                        assertEquals("Public domain. WEB credit", bible.credit("WEB"))
                    } catch (t: Throwable) {
                        errors += t
                    }
                }
            }
            repeat(20) {
                assertTrue(store.remove("WEB"))
                assertEquals("WEB", store.install(source, expectedCode = "WEB"))
                store.reload()
            }
            stop.set(true)
            reader.join(10_000)
            assertFalse(reader.isAlive)
            assertTrue(errors.isEmpty(), errors.joinToString("\n") { it.toString() })
            assertEquals(2, bible.chapter("WEB", 43, 3)?.verses?.size)
            assertTrue(bible.isInstalled("WEB"))
        }
    }

    @Test
    fun closedPackConnectionReturnsHonestEmptyState() {
        val dir = tempDir()
        val core = fakeCore(dir)
        val store = DesktopPackStore(File(dir, "packs"))
        store.install(fakePack(File(dir, "web-src.db"), code = "WEB", verses = 2), expectedCode = "WEB")
        DesktopBible(core.path, store).use { bible ->
            val connection = assertNotNull(store.database("WEB"))
            connection.close()
            assertNull(bible.chapter("WEB", 43, 3))
            assertNull(bible.verseText("WEB", 43, 3, 1))
            assertTrue(bible.search("mercy", "WEB").isEmpty())
            assertEquals("Public domain. WEB credit", bible.credit("WEB"))

            assertTrue(store.remove("WEB"))
            assertEquals("WEB", store.install(fakePack(File(dir, "web-again.db"), code = "WEB"), expectedCode = "WEB"))
            assertNotNull(bible.chapter("WEB", 43, 3))
        }
    }

    @Test
    fun searchFallbackEscapesLikeWildcards() {
        val dir = tempDir()
        val core = fakeCore(dir)
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir)
        val source = fakePack(File(dir, "asv-src.db"), code = "ASV", verses = 1, withSearch = false)
        DriverManager.getConnection("jdbc:sqlite:${source.absolutePath}").use { conn ->
            conn.prepareStatement("UPDATE verses SET text=? WHERE translation='ASV' AND verse=1").use { ps ->
                ps.setString(1, "discount 50% today")
                ps.executeUpdate()
            }
            conn.prepareStatement(
                "INSERT INTO verses(translation,book,chapter,verse,text,tokens,has_red) VALUES(?,?,?,?,?,?,0)"
            ).use { insert ->
                listOf(
                    2 to "discount 500 today",
                    3 to "code a_b now",
                    4 to "code axb now"
                ).forEach { (verse, text) ->
                    insert.setString(1, "ASV")
                    insert.setInt(2, 43)
                    insert.setInt(3, 3)
                    insert.setInt(4, verse)
                    insert.setString(5, text)
                    insert.setString(6, "[]")
                    insert.executeUpdate()
                }
            }
        }
        store.install(source, expectedCode = "ASV")
        DesktopBible(core.path, store).use { bible ->
            assertEquals(listOf(1), bible.search("50%", "ASV").map { it.verse })
            assertEquals(listOf(3), bible.search("a_b", "ASV").map { it.verse })
            assertEquals(listOf(1, 2), bible.search("discount", "ASV").map { it.verse })
            // LIKE escaping also protects the dictionary and topic searches.
            assertTrue(bible.dictionarySearch("%").isEmpty())
            assertTrue(bible.topicSearch("_").isEmpty())
        }
    }

    @Test
    fun packConnectionsAreOpenedReadOnly() {
        val dir = tempDir()
        val store = DesktopPackStore(File(dir, "packs"))
        store.install(fakePack(File(dir, "web-src.db"), code = "WEB"), expectedCode = "WEB")
        val connection = assertNotNull(store.database("WEB"))
        assertFailsWith<SQLException> {
            connection.createStatement().use { it.executeUpdate("DELETE FROM verses") }
        }
        val count = connection.createStatement().use { statement ->
            statement.executeQuery("SELECT COUNT(*) FROM verses").use { rs ->
                rs.next()
                rs.getInt(1)
            }
        }
        assertEquals(1, count)
        store.close()
    }

    @Test
    fun downloadVerifiesChecksumInstallsAndReportsProgress() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val payload = fakePack(File(dir, "web-source.db"), code = "WEB", verses = 2).readBytes()
        val pack = RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong(), sha256(payload))
        val (server, worker) = startHttpServer(payload, contentLength = true)
        val store = DesktopPackStore(packsDir)
        try {
            val progress = mutableListOf<Float>()
            val code = store.download(
                pack,
                onProgress = { progress += it },
                baseUrl = "http://127.0.0.1:${server.localPort}/"
            )
            worker.join(5000)
            assertEquals("WEB", code)
            assertTrue(store.isInstalled("WEB"))
            assertTrue(File(packsDir, "WEB.db").isFile)
            assertTrue(progress.isNotEmpty())
            assertEquals(1f, progress.last())
            assertEquals(listOf("WEB.db"), packsDir.listFiles()?.map { it.name }?.sorted())
        } finally {
            store.close()
        }
    }

    @Test
    fun downloadRejectsChecksumMismatchWithoutInstalling() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val payload = fakePack(File(dir, "web-source.db"), code = "WEB").readBytes()
        val pack = RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong(), "0".repeat(64))
        val (server, worker) = startHttpServer(payload, contentLength = true)
        val store = DesktopPackStore(packsDir)
        try {
            val error = assertFailsWith<IOException> {
                store.download(pack, baseUrl = "http://127.0.0.1:${server.localPort}/")
            }
            worker.join(5000)
            assertTrue(error.message.orEmpty().contains("checksum"))
            assertFalse(store.isInstalled("WEB"))
            assertFalse(File(packsDir, "WEB.db").exists())
            assertTrue(packsDir.listFiles()?.isEmpty() ?: true)
        } finally {
            store.close()
        }
    }

    @Test
    fun downloadRejectsPackWithDifferentTranslationCode() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        // The manifest says ASV, but the verified file declares WEB.
        val payload = fakePack(File(dir, "web-source.db"), code = "WEB").readBytes()
        val pack = RemotePack("ASV", "American Standard Version", "ASV.db", payload.size.toLong(), sha256(payload))
        val (server, worker) = startHttpServer(payload, contentLength = true)
        val store = DesktopPackStore(packsDir)
        try {
            val error = assertFailsWith<DesktopPackStore.PackException> {
                store.download(pack, baseUrl = "http://127.0.0.1:${server.localPort}/")
            }
            worker.join(5000)
            assertTrue(error.message.orEmpty().contains("ASV"))
            assertFalse(store.isInstalled("WEB"))
            assertFalse(store.isInstalled("ASV"))
            assertFalse(File(packsDir, "WEB.db").exists())
            assertFalse(File(packsDir, "ASV.db").exists())
            assertTrue(packsDir.listFiles()?.isEmpty() ?: true)
        } finally {
            store.close()
        }
    }

    @Test
    fun rejectsOversizedImportAndDownload() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val store = DesktopPackStore(packsDir, maxPackBytes = 64)
        try {
            val source = fakePack(File(dir, "web-big.db"), code = "WEB")
            assertTrue(source.length() > 64)

            val importError = assertFailsWith<DesktopPackStore.PackException> { store.install(source) }
            assertTrue(importError.message.orEmpty().contains("large"))
            assertTrue(store.installed().isEmpty())

            val payload = source.readBytes()
            val pack = RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong(), sha256(payload))
            val downloadError = assertFailsWith<IOException> {
                store.download(pack, baseUrl = "http://127.0.0.1:1/")
            }
            assertTrue(downloadError.message.orEmpty().contains("large"))
            assertFalse(store.isInstalled("WEB"))
            assertTrue(packsDir.listFiles()?.isEmpty() ?: true)
        } finally {
            store.close()
        }
    }

    @Test
    fun downloadRejectsDeclaredSizeMismatch() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val payload = fakePack(File(dir, "web-source.db"), code = "WEB").readBytes()
        val digest = sha256(payload)
        val store = DesktopPackStore(packsDir)
        try {
            // Manifest size larger than the streamed body: rejected after transfer.
            val (server, worker) = startHttpServer(payload, contentLength = true)
            val largerDeclared = assertFailsWith<IOException> {
                store.download(
                    RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong() + 1, digest),
                    baseUrl = "http://127.0.0.1:${server.localPort}/"
                )
            }
            worker.join(5000)
            assertTrue(largerDeclared.message.orEmpty().contains("size"))
            assertFalse(store.isInstalled("WEB"))
            assertTrue(packsDir.listFiles()?.isEmpty() ?: true)

            // Manifest size smaller than the streamed body: aborted mid-stream.
            val (server2, worker2) = startHttpServer(payload, contentLength = true)
            val smallerDeclared = assertFailsWith<IOException> {
                store.download(
                    RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong() - 1, digest),
                    baseUrl = "http://127.0.0.1:${server2.localPort}/"
                )
            }
            worker2.join(5000)
            assertTrue(smallerDeclared.message.orEmpty().contains("large"))
            assertFalse(store.isInstalled("WEB"))
            assertTrue(packsDir.listFiles()?.isEmpty() ?: true)
        } finally {
            store.close()
        }
    }

    @Test
    fun downloadPollsCancellationDuringUnknownLengthSmallTransfer() {
        val dir = tempDir()
        val packsDir = File(dir, "packs")
        val payload = fakePack(File(dir, "web-source.db"), code = "WEB").readBytes()
        // Unknown length and no progress callback: cancellation must still be
        // polled per chunk rather than waiting for a progress update.
        val pack = RemotePack("WEB", "World English Bible", "WEB.db", 0, sha256(payload))
        val (server, worker) = startHttpServer(payload, contentLength = false)
        val store = DesktopPackStore(packsDir)
        try {
            var checks = 0
            assertFailsWith<DesktopPackStore.DownloadCancelled> {
                store.download(
                    pack,
                    isCancelled = { checks++; checks > 1 },
                    baseUrl = "http://127.0.0.1:${server.localPort}/"
                )
            }
            worker.join(5000)
            assertTrue(checks >= 2)
            assertFalse(store.isInstalled("WEB"))
            assertFalse(File(packsDir, "WEB.db").exists())
            assertTrue(packsDir.listFiles()?.isEmpty() ?: true)
        } finally {
            store.close()
        }
    }
}
