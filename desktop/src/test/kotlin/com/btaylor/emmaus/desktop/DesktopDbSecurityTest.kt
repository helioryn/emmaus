package com.btaylor.emmaus.desktop

import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopDbSecurityTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-db-security").toFile().also { tempDirs += it }

    private fun writeConnection(path: File): Connection =
        DriverManager.getConnection("jdbc:sqlite:${path.absolutePath}")

    private fun sqliteFile(dir: File, name: String, setup: (Connection) -> Unit): File {
        val file = File(dir, name)
        writeConnection(file).use(setup)
        return file
    }

    @Test
    fun coreConnectionIsReadOnlyDisablesTrustedSchemaAndLeavesNoSidecars() {
        val dir = tempDir()
        val core = sqliteFile(dir, "core.db") { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
                st.executeUpdate(
                    "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT)"
                )
                st.executeUpdate("INSERT INTO verses VALUES('KJV',1,1,1,'In the beginning')")
            }
        }

        DesktopBible.openCoreConnection(core.path).use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA trusted_schema").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(0, rs.getInt(1))
                }
                st.executeQuery("PRAGMA query_only").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(1, rs.getInt(1))
                }
            }
            // Writes fail on the read-only core connection.
            assertFailsWith<SQLException> {
                conn.createStatement().use { st ->
                    st.executeUpdate("INSERT INTO verses VALUES('WEB',1,1,1,'nope')")
                }
            }
            assertFailsWith<SQLException> {
                conn.createStatement().use { st -> st.executeUpdate("CREATE TABLE evil(x INT)") }
            }
        }
        assertFalse(File(core.parentFile, "core.db-wal").exists())
        assertFalse(File(core.parentFile, "core.db-shm").exists())

        // A DesktopBible opened on the same file still reads as before.
        DesktopBible(core.path, DesktopPackStore(File(dir, "packs"))).use { bible ->
            assertEquals("In the beginning", bible.verseText("KJV", 1, 1, 1))
        }
        assertFalse(File(core.parentFile, "core.db-wal").exists())
        assertFalse(File(core.parentFile, "core.db-shm").exists())
    }

    @Test
    fun packsDisableTrustedSchemaAndRejectWrites() {
        val dir = tempDir()
        val packsDir = File(dir, "packs").apply { mkdirs() }
        val pack = File(packsDir, "WEB.db")
        writeConnection(pack).use { conn ->
            conn.createStatement().use { st ->
                st.executeUpdate("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
                st.executeUpdate("INSERT INTO meta VALUES('schema','1')")
                st.executeUpdate("INSERT INTO meta VALUES('translation','WEB')")
                st.executeUpdate(
                    "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, text TEXT)"
                )
                st.executeUpdate("INSERT INTO verses VALUES('WEB',1,1,1,'test verse')")
            }
        }

        val store = DesktopPackStore(packsDir)
        try {
            val conn = store.database("WEB")
            assertNotNull(conn)
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA trusted_schema").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(0, rs.getInt(1))
                }
                st.executeQuery("PRAGMA query_only").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(1, rs.getInt(1))
                }
            }
            assertFailsWith<SQLException> {
                conn.createStatement().use { st ->
                    st.executeUpdate("INSERT INTO verses VALUES('WEB',1,1,2,'nope')")
                }
            }
        } finally {
            store.close()
        }
    }
}
