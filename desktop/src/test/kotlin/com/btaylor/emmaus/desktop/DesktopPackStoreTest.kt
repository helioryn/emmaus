package com.btaylor.emmaus.desktop

import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopPackStoreTest {
    private fun tempDir(): File = Files.createTempDirectory("emmaus-packs-test").toFile()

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
        store.remove("WEB")
        assertFalse(store.isInstalled("WEB"))
        assertFalse(File(packsDir, "WEB.db").exists())
        assertNull(store.database("WEB"))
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

            assertEquals("WEB", store.install(fakePack(File(dir, "WEB-download.db"), code = "WEB", verses = 2)))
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

            store.remove("WEB")
            assertNull(store.database("WEB"))
            assertNull(bible.chapter("WEB", 43, 3))
            assertTrue(bible.needsPack("WEB"))
            assertNotNull(bible.chapter("KJV", 43, 3))
        }
    }
}
