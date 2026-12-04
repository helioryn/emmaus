package com.btaylor.emmaus.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on a device; uses a synthetic pack so no real translation is needed. */
@RunWith(AndroidJUnit4::class)
class PackStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val code = "ZZT"
    private val dir = File(context.filesDir, "packs")

    private fun writePack(): File {
        dir.mkdirs()
        val file = File(dir, "$code.db")
        file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
            db.execSQL("INSERT INTO meta VALUES('schema','1')")
            db.execSQL("INSERT INTO meta VALUES('translation','$code')")
            db.execSQL(
                "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, " +
                    "text TEXT, tokens TEXT, has_red INT DEFAULT 0)"
            )
            db.execSQL("INSERT INTO verses VALUES('$code',1,1,1,'test verse','null',0)")
        }
        return file
    }

    @Test
    fun acceptsAValidPackAndRemovesIt() {
        val file = writePack()
        val store = PackStore(context)
        try {
            assertTrue(store.isInstalled(code))
            assertTrue(store.installed().any { it.code == code })
        } finally {
            store.remove(code)
        }
        assertFalse(File(dir, "$code.db").exists())
        assertFalse(PackStore(context).isInstalled(code))
        file.delete()
    }

    @Test
    fun importsAPackWithAAnyFilename() {
        val importCode = "ZZV"
        val source = File(context.cacheDir, "ARB(1).db")
        source.delete()
        SQLiteDatabase.openOrCreateDatabase(source, null).use { db ->
            db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
            db.execSQL("INSERT INTO meta VALUES('schema','1')")
            db.execSQL("INSERT INTO meta VALUES('translation','$importCode')")
            db.execSQL(
                "CREATE TABLE verses(translation TEXT, book INT, chapter INT, verse INT, " +
                    "text TEXT, tokens TEXT, has_red INT DEFAULT 0)"
            )
            db.execSQL("INSERT INTO verses VALUES('$importCode',1,1,1,'test verse','null',0)")
        }
        val store = PackStore(context)
        try {
            val imported = store.install(Uri.fromFile(source), "ARB(1).db")
            assertEquals(importCode, imported)
            assertTrue(store.isInstalled(importCode))
            assertTrue(File(dir, "$importCode.db").exists())
        } finally {
            store.remove(importCode)
            source.delete()
        }
    }

    @Test
    fun refusesAFileWithoutPackMetadata() {
        dir.mkdirs()
        val file = File(dir, "ZZU.db")
        file.delete()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE verses(translation TEXT, text TEXT)")
        }
        assertFalse(PackStore(context).isInstalled("ZZU"))
        file.delete()
    }
}
