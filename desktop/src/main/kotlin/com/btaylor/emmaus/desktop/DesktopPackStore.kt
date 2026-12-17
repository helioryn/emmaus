package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.PackCatalog
import com.btaylor.emmaus.data.RemotePack
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Translation packs stored in `~/.local/share/Emmaus/packs`.
 *
 * A pack is a read-only SQLite file with the same `verses` and `search` tables
 * as the core library, plus a `meta` table declaring `schema=1` and its
 * translation code (`<CODE>.db`). Packs are data only; they are never executed.
 *
 * Mirrors the macOS `PackStore` and Android `PackStore` behaviour: validation
 * checks the SQLite header, schema, translation code and verse count; packs are
 * opened lazily on first use and closed when removed or when the store closes.
 */
class DesktopPackStore(val directory: File = defaultDirectory()) : AutoCloseable {
    data class Pack(
        val code: String,
        val name: String,
        val file: File
    )

    class PackException(message: String) : Exception(message)
    class DownloadCancelled : Exception("Download cancelled.")

    private val packs = LinkedHashMap<String, Pack>()

    /** Packs are opened on first use, not all at startup. */
    private val connections = HashMap<String, Connection>()

    init {
        reload()
    }

    @Synchronized
    fun reload() {
        directory.mkdirs()
        val found = LinkedHashMap<String, Pack>()
        directory.listFiles()?.sortedBy { it.name }?.forEach { file ->
            if (file.isFile && file.extension.equals("db", ignoreCase = true)) {
                inspect(file, requireNameMatch = true)?.let { found[it.code] = it }
            }
        }
        packs.clear()
        packs.putAll(found)
        val stale = connections.keys.filter { it !in found }
        stale.forEach { code -> closeConnection(code) }
    }

    @Synchronized
    fun database(code: String): Connection? {
        connections[code]?.let { return it }
        val pack = packs[code] ?: return null
        val opened = runCatching { openReadOnly(pack.file) }.getOrNull() ?: return null
        connections[code] = opened
        return opened
    }

    @Synchronized
    fun isInstalled(code: String): Boolean = packs.containsKey(code)

    @Synchronized
    fun installed(): List<Pack> = packs.values.sortedBy { it.code }

    @Synchronized
    fun codes(): Set<String> = packs.keys.toSet()

    /**
     * Copies a pack file (from an import or a download) into the packs folder
     * after validating it. Returns the installed translation code.
     */
    @Synchronized
    @Throws(PackException::class)
    fun install(source: File, displayName: String? = null): String {
        val label = displayName ?: source.name
        if (!source.isFile) {
            throw PackException("Could not read $label.")
        }
        if (!source.extension.equals("db", ignoreCase = true)) {
            throw PackException("That file is not a database.")
        }
        directory.mkdirs()
        val temp = File(directory, ".incoming-${System.nanoTime()}.db")
        try {
            source.copyTo(temp, overwrite = true)
            return finishInstall(temp, label)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    /**
     * Downloads [pack] through [PackCatalog] (which verifies its SHA-256) and
     * installs it. [onProgress] reports 0..1; [isCancelled] is polled between
     * chunks and aborts the download with [DownloadCancelled].
     */
    fun download(
        pack: RemotePack,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): String {
        directory.mkdirs()
        val temp = File(directory, ".download-${pack.code}-${System.nanoTime()}.db")
        var cancelled = false
        try {
            val downloaded = try {
                PackCatalog.download(pack, temp) { fraction ->
                    if (isCancelled()) {
                        cancelled = true
                        throw java.io.IOException("Download cancelled.")
                    }
                    onProgress(fraction)
                }
            } catch (e: Exception) {
                if (cancelled) throw DownloadCancelled()
                throw e
            }
            return install(downloaded, pack.name)
        } finally {
            temp.delete()
        }
    }

    @Synchronized
    fun remove(code: String) {
        val pack = packs.remove(code) ?: return
        closeConnection(code)
        pack.file.delete()
    }

    @Synchronized
    override fun close() {
        connections.keys.toList().forEach { code -> closeConnection(code) }
    }

    private fun finishInstall(temp: File, label: String): String {
        val pack = inspect(temp, requireNameMatch = false)
            ?: throw PackException("$label is not an Emmaus translation pack.")
        val target = File(directory, "${pack.code}.db")
        // Validate before touching the installed copy; rename keeps a partial
        // file out of the pack set.
        closeConnection(pack.code)
        if (target.exists() && !target.delete()) {
            throw PackException("Could not replace ${pack.code}.db.")
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        packs[pack.code] = pack.copy(file = target)
        return pack.code
    }

    private fun inspect(file: File, requireNameMatch: Boolean = true): Pack? {
        if (!DesktopLibrary.isSqliteDatabase(file)) return null
        val db = runCatching { openReadOnly(file) }.getOrNull() ?: return null
        return try {
            val schema = queryMeta(db, "schema")
            val code = queryMeta(db, "translation")
            val stem = file.nameWithoutExtension
            // Installed packs are <CODE>.db; imports can arrive with any name.
            // Restrict the code so a hostile pack cannot pick a path outside
            // the packs folder.
            if (schema != "1" || code.isNullOrEmpty() || !CODE_PATTERN.matches(code)) {
                return null
            }
            if (requireNameMatch && stem != code) return null

            val name = runCatching {
                db.prepareStatement("SELECT name FROM translations WHERE code=? LIMIT 1").use { statement ->
                    statement.setString(1, code)
                    statement.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: queryMeta(db, "name") ?: code

            val verses = runCatching {
                db.prepareStatement("SELECT COUNT(*) FROM verses WHERE translation=?").use { statement ->
                    statement.setString(1, code)
                    statement.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
                }
            }.getOrDefault(0)
            if (verses == 0) null else Pack(code, name, file)
        } finally {
            runCatching { db.close() }
        }
    }

    private fun queryMeta(db: Connection, key: String): String? = runCatching {
        db.prepareStatement("SELECT value FROM meta WHERE key=?").use { statement ->
            statement.setString(1, key)
            statement.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }.getOrNull()

    private fun openReadOnly(file: File): Connection {
        val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        try {
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA query_only=ON")
                runCatching { statement.execute("PRAGMA cache_size=-16384") }
                runCatching { statement.execute("PRAGMA mmap_size=134217728") }
            }
        } catch (e: Exception) {
            runCatching { connection.close() }
            throw e
        }
        return connection
    }

    private fun closeConnection(code: String) {
        connections.remove(code)?.let { connection ->
            synchronized(connection) { runCatching { connection.close() } }
        }
    }

    companion object {
        private val CODE_PATTERN = Regex("^[A-Z0-9]{2,8}$")

        fun defaultDirectory(home: File = File(System.getProperty("user.home"))): File =
            File(home, ".local/share/Emmaus/packs")
    }
}
