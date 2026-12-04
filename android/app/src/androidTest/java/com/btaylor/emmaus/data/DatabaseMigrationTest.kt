package com.btaylor.emmaus.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Exercises the migration runner against real SQLite files. Production has no
 * migrations yet (schema 1); the tests inject version 2 steps to prove the
 * transaction, rollback and version-recording behaviour.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var dir: File
    private val open = mutableListOf<SQLiteDatabase>()

    @Before
    fun setUp() {
        dir = File(context.cacheDir, "migration-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        open.forEach { runCatching { it.close() } }
        dir.deleteRecursively()
    }

    private fun database(name: String = "library.db", schema: Int? = 1): File {
        val file = File(dir, name)
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        open += db
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        if (schema != null) db.execSQL("INSERT INTO meta VALUES('schema','$schema')")
        db.execSQL("CREATE TABLE payload(id INTEGER PRIMARY KEY, value TEXT)")
        db.execSQL("INSERT INTO payload(value) VALUES('kept')")
        return file
    }

    private fun reopen(file: File): SQLiteDatabase {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
        open += db
        return db
    }

    private fun hasTable(db: SQLiteDatabase, name: String): Boolean =
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
            arrayOf(name)
        ).use { it.moveToFirst() }

    private fun payload(db: SQLiteDatabase): String =
        db.rawQuery("SELECT value FROM payload", null).use {
            it.moveToFirst(); it.getString(0)
        }

    private val addTableV2: Map<Int, (SQLiteDatabase) -> Unit> = mapOf(
        2 to { db -> db.execSQL("CREATE TABLE added(x INTEGER)") }
    )

    @Test
    fun freshDatabaseIsCurrentAndUntouched() {
        val file = database(schema = 1)
        val db = reopen(file)
        assertEquals(1, DatabaseSchema.readVersion(db))
        DatabaseSchema.migrate(db, 1, 1)
        assertEquals("kept", payload(db))
        assertEquals(1, DatabaseSchema.readVersion(db))
    }

    @Test
    fun migratesFromCurrentSchemaInOrder() {
        val file = database(schema = 1)
        val db = reopen(file)
        DatabaseSchema.migrate(db, 1, 2, addTableV2)
        assertEquals(2, DatabaseSchema.readVersion(db))
        assertTrue(hasTable(db, "added"))
        assertEquals("kept", payload(db))
    }

    @Test
    fun missingMigrationFailsAndRollsBack() {
        val file = database(schema = 1)
        val db = reopen(file)
        val error = assertThrows(IllegalStateException::class.java) {
            DatabaseSchema.migrate(db, 1, 2, emptyMap())
        }
        assertTrue(error.message!!.contains("No migration"))
        assertEquals(1, DatabaseSchema.readVersion(db))
        assertEquals("kept", payload(db))
    }

    @Test
    fun failedMigrationRollsBackAndSurvivesReopen() {
        val file = database(schema = 1)
        val db = reopen(file)
        val failing: Map<Int, (SQLiteDatabase) -> Unit> = mapOf(
            2 to { step ->
                step.execSQL("CREATE TABLE partial(x INTEGER)")
                error("boom")
            }
        )
        assertThrows(IllegalStateException::class.java) {
            DatabaseSchema.migrate(db, 1, 2, failing)
        }
        assertEquals(1, DatabaseSchema.readVersion(db))
        assertFalse(hasTable(db, "partial"))
        assertEquals("kept", payload(db))

        // Simulates the process dying during a migration: reopening sees the
        // pre-transaction state, with no partial table and the old version.
        db.close()
        val reopened = reopen(file)
        assertEquals(1, DatabaseSchema.readVersion(reopened))
        assertFalse(hasTable(reopened, "partial"))
        assertEquals("kept", payload(reopened))
    }

    @Test
    fun newerSchemaIsRejectedWithoutTouchingData() {
        val file = database(schema = 2)
        val db = reopen(file)
        assertThrows(UnsupportedSchemaException::class.java) {
            DatabaseSchema.migrate(db, 2, 1)
        }
        assertEquals(2, DatabaseSchema.readVersion(db))
        assertEquals("kept", payload(db))
    }

    @Test
    fun missingVersionReadsAsNull() {
        val file = database(schema = null)
        val db = reopen(file)
        assertNull(DatabaseSchema.readVersion(db))
    }

    @Test
    fun userDataIsNotTouchedByLibraryMigration() {
        val userFile = File(context.filesDir, "user.json")
        val backup = if (userFile.exists()) userFile.readText() else null
        try {
            userFile.writeText("""{"notes":{"43-1-1":"keep this"}}""")
            val file = database(schema = 1)
            val db = reopen(file)
            DatabaseSchema.migrate(db, 1, 2, addTableV2)
            assertEquals("""{"notes":{"43-1-1":"keep this"}}""", userFile.readText())
        } finally {
            if (backup != null) userFile.writeText(backup) else userFile.delete()
        }
    }
}
