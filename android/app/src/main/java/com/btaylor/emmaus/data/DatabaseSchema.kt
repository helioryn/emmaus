package com.btaylor.emmaus.data

import android.database.sqlite.SQLiteDatabase
import java.io.IOException

/** The installed library was created by a newer app; migrating backwards would corrupt it. */
class UnsupportedSchemaException(val installed: Int, val supported: Int) : IOException(
    "This Bible library uses schema $installed, but this version of Emmaus supports schema $supported. " +
        "Update the app instead of reinstalling it."
)

/**
 * Versioned migrations for the bundled library database.
 *
 * The version lives in `meta.schema`. The bundled asset also ships a
 * `bible.version` file so the app can compare the installed copy with the
 * library inside the APK. Migrations only touch the read-only library; personal
 * data (notes, highlights, plans) lives in `user.json` and is never rewritten.
 */
object DatabaseSchema {
    /** Baseline schema of the 1.4.0 library. Bump when the schema changes. */
    const val CURRENT = 1
    const val BASELINE = 1

    /**
     * Every opened library/pack connection disables `trusted_schema`, so a
     * crafted database cannot invoke application-defined functions from its
     * schema (views, triggers, CHECK constraints, expression indexes).
     */
    fun disableTrustedSchema(db: SQLiteDatabase) {
        runCatching { db.rawQuery("PRAGMA trusted_schema=OFF", null).close() }
    }

    /**
     * Target version -> migration. Example for a future change:
     *
     *     2 to { db -> db.execSQL("ALTER TABLE verses ADD COLUMN section TEXT") }
     */
    val MIGRATIONS: Map<Int, (SQLiteDatabase) -> Unit> = emptyMap()

    fun readVersion(db: SQLiteDatabase): Int? = runCatching {
        db.rawQuery("SELECT value FROM meta WHERE key='schema'", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0)?.toIntOrNull() else null
        }
    }.getOrNull()

    fun writeVersion(db: SQLiteDatabase, version: Int) {
        db.execSQL(
            "INSERT OR REPLACE INTO meta(key,value) VALUES('schema',?)",
            arrayOf(version.toString())
        )
    }

    /**
     * Applies every migration from [from] to [to] inside one transaction, then
     * records each new version. A failure rolls the whole set back; SQLite's
     * transaction makes this atomic even if the process is killed.
     */
    fun migrate(
        db: SQLiteDatabase,
        from: Int,
        to: Int,
        migrations: Map<Int, (SQLiteDatabase) -> Unit> = MIGRATIONS
    ) {
        require(from >= 0) { "Invalid schema version $from" }
        if (from > to) throw UnsupportedSchemaException(from, to)
        if (from == to) return

        db.beginTransaction()
        try {
            for (version in (from + 1)..to) {
                val step = migrations[version]
                    ?: throw IllegalStateException("No migration defined for schema $version")
                step(db)
                writeVersion(db, version)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
