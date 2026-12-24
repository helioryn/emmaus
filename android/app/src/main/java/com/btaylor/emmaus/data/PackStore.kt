package com.btaylor.emmaus.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.IOException

/**
 * Validation shared by pack installs. The pack's `meta.translation` becomes a
 * filename stem under the packs folder, so it is restricted to the same
 * uppercase code shape as the desktop store and the resolved target must stay
 * strictly inside the packs directory.
 */
internal object PackInstallPolicy {
    private val CODE_PATTERN = Regex("^[A-Z0-9]{2,8}$")

    fun isValidCode(code: String): Boolean = CODE_PATTERN.matches(code)

    /**
     * Resolves `<directory>/<code>.db`, or returns null when [code] is invalid
     * or the canonical target would leave [directory] (for example `../bible`).
     */
    fun destinationFor(directory: File, code: String): File? {
        if (!isValidCode(code)) return null
        val base = directory.canonicalFile
        val target = File(base, "$code.db").canonicalFile
        return target.takeIf { it.parentFile == base }
    }

    /** Downloads must match the catalogue entry they were requested for. */
    fun requireExpectedCode(expectedCode: String?, actualCode: String, label: String) {
        if (expectedCode != null && actualCode != expectedCode) {
            throw IllegalArgumentException(
                "$label contains the $actualCode translation, but $expectedCode was expected."
            )
        }
    }
}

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
                DatabaseSchema.disableTrustedSchema(db)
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
    fun install(uri: Uri, displayName: String?, expectedCode: String? = null): String {
        directory.mkdirs()
        val temp = File(directory, ".incoming-${System.nanoTime()}.db")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> copyPackLimited(input, output) }
            } ?: throw IllegalStateException("Could not read the selected file.")
            return finishInstall(temp, displayName, expectedCode)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    /** Installs a pack already on disk, e.g. one downloaded by PackCatalog. */
    @Synchronized
    fun install(file: File, displayName: String?, expectedCode: String? = null): String {
        directory.mkdirs()
        val temp = File(directory, ".incoming-${System.nanoTime()}.db")
        try {
            if (file.length() > PackCatalog.MAX_PACK_BYTES) {
                throw IOException("That file is larger than the allowed pack size.")
            }
            file.inputStream().use { input ->
                temp.outputStream().use { output -> copyPackLimited(input, output) }
            }
            return finishInstall(temp, displayName, expectedCode)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    private fun finishInstall(temp: File, displayName: String?, expectedCode: String? = null): String {
        val label = displayName ?: "That file"
        val pack = inspect(temp, requireNameMatch = false)
            ?: throw IllegalArgumentException("$label is not an Emmaus translation pack.")
        PackInstallPolicy.requireExpectedCode(expectedCode, pack.code, label)
        val target = PackInstallPolicy.destinationFor(directory, pack.code)
            ?: throw IllegalArgumentException("$label would be installed outside the packs folder.")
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
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).also {
                DatabaseSchema.disableTrustedSchema(it)
            }
        }.getOrNull() ?: return null

        return try {
            val schema = queryMeta(db, "schema")
            val code = queryMeta(db, "translation")
            // Installed packs are <CODE>.db; imports can arrive with any name.
            // Restrict the code so a hostile pack cannot pick a path outside
            // the packs folder.
            val stem = file.nameWithoutExtension
            if (schema != "1" || code.isNullOrEmpty() || !PackInstallPolicy.isValidCode(code)) {
                return null
            }
            if (requireNameMatch && stem != code) return null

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
