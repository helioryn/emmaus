package com.btaylor.emmaus.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File

/**
 * Translation packs stored in `filesDir/packs`. A pack is a SQLite file with the
 * same `verses` and `search` schema as the core, plus a `meta` table declaring
 * `schema=1` and its translation code. Packs are data only.
 */
class PackStore(private val context: Context) {
    data class Pack(
        val code: String,
        val name: String,
        val file: File,
        val db: SQLiteDatabase
    )

    private val directory = File(context.filesDir, "packs")
    private val packs = HashMap<String, Pack>()

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        directory.mkdirs()
        val found = HashMap<String, Pack>()
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.extension.equals("db", ignoreCase = true)) {
                open(file)?.let { found[it.code] = it }
            }
        }
        packs.clear()
        packs.putAll(found)
    }

    @Synchronized
    fun database(code: String): SQLiteDatabase? = packs[code]?.db

    @Synchronized
    fun isInstalled(code: String): Boolean = packs.containsKey(code)

    @Synchronized
    fun installed(): List<Pack> = packs.values.sortedBy { it.code }

    @Synchronized
    fun codes(): Set<String> = packs.keys.toSet()

    /** Copies a pack chosen through the system file picker, validating before use. */
    @Synchronized
    fun install(uri: Uri, displayName: String?): String {
        directory.mkdirs()
        val temp = File(directory, ".incoming-${System.nanoTime()}.db")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output, 1 shl 20) }
            } ?: throw IllegalStateException("Could not read the selected file.")

            val pack = open(temp) ?: throw IllegalArgumentException(
                "${displayName ?: "That file"} is not an Emmaus translation pack."
            )
            val target = File(directory, "${pack.code}.db")
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            packs[pack.code] = pack.copy(file = target)
            return pack.code
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    @Synchronized
    fun remove(code: String) {
        val pack = packs.remove(code) ?: return
        runCatching { pack.db.close() }
        pack.file.delete()
    }

    private fun open(file: File): Pack? {
        val db = runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull() ?: return null

        val schema = queryMeta(db, "schema")
        val code = queryMeta(db, "translation")
        val stem = file.nameWithoutExtension
        if (schema != "1" || code.isNullOrEmpty() || stem != code) {
            db.close()
            return null
        }

        val name = runCatching {
            db.rawQuery("SELECT name FROM translations WHERE code=? LIMIT 1", arrayOf(code)).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: queryMeta(db, "name") ?: code

        val verses = runCatching {
            db.rawQuery("SELECT COUNT(*) FROM verses WHERE translation=?", arrayOf(code)).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }.getOrDefault(0)

        if (verses == 0) {
            db.close()
            return null
        }
        return Pack(code, name, file, db)
    }

    private fun queryMeta(db: SQLiteDatabase, key: String): String? = runCatching {
        db.rawQuery("SELECT value FROM meta WHERE key=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
