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
        val file: File
    )

    private val directory = File(context.filesDir, "packs")
    private val packs = HashMap<String, Pack>()
    /** Packs are opened on first use, not all at startup. */
    private val connections = HashMap<String, SQLiteDatabase>()

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        directory.mkdirs()
        val found = HashMap<String, Pack>()
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.extension.equals("db", ignoreCase = true)) {
                inspect(file)?.let { found[it.code] = it }
            }
        }
        packs.clear()
        packs.putAll(found)
        val stale = connections.keys.filter { it !in found }
        stale.forEach { code -> connections.remove(code)?.let { runCatching { it.close() } } }
    }

    @Synchronized
    fun database(code: String): SQLiteDatabase? {
        connections[code]?.let { return it }
        val pack = packs[code] ?: return null
        return runCatching {
            SQLiteDatabase.openDatabase(pack.file.path, null, SQLiteDatabase.OPEN_READONLY).also { db ->
                runCatching { db.rawQuery("PRAGMA cache_size=-16384", null).close() }
                runCatching { db.rawQuery("PRAGMA mmap_size=134217728", null).close() }
            }
        }.getOrNull()?.also { connections[code] = it }
    }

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
            return finishInstall(temp, displayName)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    /** Installs a pack already on disk, e.g. one downloaded by PackCatalog. */
    @Synchronized
    fun install(file: File, displayName: String?): String {
        directory.mkdirs()
        val temp = File(directory, ".incoming-${System.nanoTime()}.db")
        try {
            file.copyTo(temp, overwrite = true)
            return finishInstall(temp, displayName)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    private fun finishInstall(temp: File, displayName: String?): String {
        val pack = inspect(temp, requireNameMatch = false) ?: throw IllegalArgumentException(
            "${displayName ?: "That file"} is not an Emmaus translation pack."
        )
        val target = File(directory, "${pack.code}.db")
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        connections.remove(pack.code)?.let { runCatching { it.close() } }
        packs[pack.code] = pack.copy(file = target)
        return pack.code
    }

    @Synchronized
    fun remove(code: String) {
        val pack = packs.remove(code) ?: return
        connections.remove(code)?.let { runCatching { it.close() } }
        pack.file.delete()
    }

    private fun inspect(file: File, requireNameMatch: Boolean = true): Pack? {
        val db = runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull() ?: return null

        return try {
            val schema = queryMeta(db, "schema")
            val code = queryMeta(db, "translation")
            // Installed packs are <CODE>.db; imports can arrive with any name.
            val stem = file.nameWithoutExtension
            if (schema != "1" || code.isNullOrEmpty() || (requireNameMatch && stem != code)) {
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
            if (verses == 0) null else Pack(code, name, file)
        } finally {
            runCatching { db.close() }
        }
    }

    private fun queryMeta(db: SQLiteDatabase, key: String): String? = runCatching {
        db.rawQuery("SELECT value FROM meta WHERE key=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
