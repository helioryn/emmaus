package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.PackCatalog
import com.btaylor.emmaus.data.RemotePack
import org.sqlite.SQLiteConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.sql.Connection

/**
 * Translation packs stored in the desktop app-data directory's `packs` folder
 * (`~/.local/share/Emmaus/packs` on Linux, `%LOCALAPPDATA%\Emmaus\packs` on
 * Windows).
 *
 * A pack is a read-only SQLite file with the same `verses` and `search` tables
 * as the core library, plus a `meta` table declaring `schema=1` and its
 * translation code (`<CODE>.db`). Packs are data only; they are never executed.
 *
 * Mirrors the macOS `PackStore` and Android `PackStore` behaviour: validation
 * checks the SQLite header, schema, translation code and verse presence; packs
 * are opened lazily on first use and closed when removed or when the store
 * closes.
 */
class DesktopPackStore(
    val directory: File = defaultDirectory(),
    private val maxPackBytes: Long = PackCatalog.MAX_PACK_BYTES
) : AutoCloseable {
    init {
        require(maxPackBytes > 0) { "maxPackBytes must be positive" }
    }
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
        DesktopPlatform.restrictDirectory(directory)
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

    /**
     * Runs [block] with [code]'s open connection while holding the store lock,
     * so a concurrent remove/reload/install/close cannot close it mid-query.
     * Returns null when [code] is not installed.
     */
    @Synchronized
    fun <T> withDatabase(code: String, block: (Connection) -> T): T? {
        val connection = database(code) ?: return null
        return block(connection)
    }

    @Synchronized
    fun isInstalled(code: String): Boolean = packs.containsKey(code)

    @Synchronized
    fun installed(): List<Pack> = packs.values.sortedBy { it.code }

    @Synchronized
    fun codes(): Set<String> = packs.keys.toSet()

    /**
     * Copies a pack file (from an import or a download) into the packs folder
     * after validating it. Returns the installed translation code. When
     * [expectedCode] is given (downloads), the pack's `meta.translation` must
     * match it.
     */
    @Synchronized
    @Throws(PackException::class)
    fun install(source: File, displayName: String? = null, expectedCode: String? = null): String {
        val label = displayName ?: source.name
        if (!source.isFile) {
            throw PackException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_read, label)
            )
        }
        if (!source.extension.equals("db", ignoreCase = true)) {
            throw PackException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_not_db)
            )
        }
        if (source.length() > maxPackBytes) {
            throw PackException(
                        DesktopStrings.text(DesktopStringKeys.desktop_packs_err_too_large)
                    )
        }
        directory.mkdirs()
        DesktopPlatform.restrictDirectory(directory)
        val temp = File(directory, ".incoming-${System.nanoTime()}.db")
        try {
            if (!temp.exists()) temp.createNewFile()
            DesktopPlatform.restrictFile(temp)
            copyLimited(source, temp)
            return finishInstall(temp, label, expectedCode)
        } catch (e: Exception) {
            temp.delete()
            throw e
        }
    }

    /**
     * Downloads [pack] after verifying its SHA-256 and installs it. [onProgress]
     * reports 0..1; [isCancelled] is polled before the request and between
     * chunks, so cancelling also works for small or unknown-length transfers.
     */
    fun download(
        pack: RemotePack,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
        baseUrl: String = packBaseUrl()
    ): String {
        if (isCancelled()) throw DownloadCancelled()
        if (pack.bytes > maxPackBytes) {
            throw IOException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_download_too_large)
            )
        }
        directory.mkdirs()
        DesktopPlatform.restrictDirectory(directory)
        val temp = File(directory, ".download-${pack.code}-${System.nanoTime()}.db")
        try {
            if (!temp.exists()) temp.createNewFile()
            DesktopPlatform.restrictFile(temp)
            downloadVerified(pack, temp, packDownloadUrl(pack, baseUrl), onProgress, isCancelled)
            return install(temp, pack.name, expectedCode = pack.code)
        } catch (e: DownloadCancelled) {
            throw e
        } catch (e: Exception) {
            if (isCancelled()) throw DownloadCancelled()
            throw e
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    @Synchronized
    fun remove(code: String): Boolean {
        val pack = packs[code] ?: return false
        closeConnection(code)
        val deleted = runCatching { pack.file.delete() }.getOrDefault(false)
        if (!deleted && pack.file.exists()) return false
        packs.remove(code)
        return true
    }

    @Synchronized
    override fun close() {
        connections.keys.toList().forEach { code -> closeConnection(code) }
    }

    private fun finishInstall(temp: File, label: String, expectedCode: String? = null): String {
        val pack = inspect(temp, requireNameMatch = false)
            ?: throw PackException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_not_pack, label)
            )
        if (expectedCode != null && pack.code != expectedCode) {
            throw PackException(
                DesktopStrings.text(
                    DesktopStringKeys.desktop_packs_err_wrong_code,
                    label,
                    pack.code,
                    expectedCode
                )
            )
        }
        val target = File(directory, "${pack.code}.db")
        // Validate before touching the installed copy; rename keeps a partial
        // file out of the pack set.
        closeConnection(pack.code)
        if (target.exists() && !target.delete()) {
            throw PackException(
                DesktopStrings.text(
                    DesktopStringKeys.desktop_packs_err_replace,
                    "${pack.code}.db"
                )
            )
        }
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        DesktopPlatform.restrictFile(target)
        packs[pack.code] = pack.copy(file = target)
        return pack.code
    }

    /** Streams [source] into [target], refusing a pack above [maxPackBytes]. */
    private fun copyLimited(source: File, target: File) {
        val limit = minOf(maxPackBytes, PackCatalog.MAX_PACK_BYTES)
        source.inputStream().use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    copied += read
                    if (copied > limit) throw PackException(
                        DesktopStrings.text(DesktopStringKeys.desktop_packs_err_too_large)
                    )
                    output.write(buffer, 0, read)
                }
            }
        }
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

            val hasVerses = runCatching {
                db.prepareStatement("SELECT 1 FROM verses WHERE translation=? LIMIT 1").use { statement ->
                    statement.setString(1, code)
                    statement.executeQuery().use { rs -> rs.next() }
                }
            }.getOrDefault(false)
            if (!hasVerses) null else Pack(code, name, file)
        } finally {
            try {
                db.close()
            } catch (_: Exception) {
                // Best effort when validation fails.
            }
        }
    }

    private fun queryMeta(db: Connection, key: String): String? = runCatching {
        db.prepareStatement("SELECT value FROM meta WHERE key=?").use { statement ->
            statement.setString(1, key)
            statement.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }.getOrNull()

    private fun openReadOnly(file: File): Connection {
        val config = SQLiteConfig().apply { setReadOnly(true) }
        val connection = config.createConnection("jdbc:sqlite:${file.absolutePath}")
        try {
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA trusted_schema=OFF")
                statement.execute("PRAGMA query_only=ON")
                try {
                    statement.execute("PRAGMA cache_size=-16384")
                } catch (_: Exception) {
                    // Optional tuning pragma.
                }
                try {
                    statement.execute("PRAGMA mmap_size=134217728")
                } catch (_: Exception) {
                    // Optional tuning pragma.
                }
            }
        } catch (e: Exception) {
            try {
                connection.close()
            } catch (_: Exception) {
                // Keep the original failure.
            }
            throw e
        }
        return connection
    }

    private fun closeConnection(code: String) {
        connections.remove(code)?.let { connection ->
            synchronized(connection) {
                try {
                    connection.close()
                } catch (_: Exception) {
                    // Connection may already be closed.
                }
            }
        }
    }

    /**
     * Streams the pack to [target] with a per-chunk cancellation check and a
     * SHA-256 check before returning. [url] is built from the catalogue's
     * release folder so the manifest and assets stay on the same release.
     */
    private fun downloadVerified(
        pack: RemotePack,
        target: File,
        url: String,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ) {
        val limit = if (pack.bytes > 0) minOf(maxPackBytes, PackCatalog.MAX_PACK_BYTES, pack.bytes) else minOf(maxPackBytes, PackCatalog.MAX_PACK_BYTES)
        if (pack.bytes > limit) throw IOException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_download_too_large)
            )
        val conn = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            val status = conn.responseCode
            if (status !in 200..299) {
                throw IOException(
                    DesktopStrings.text(DesktopStringKeys.desktop_packs_err_http, status)
                )
            }
            val contentLength = conn.contentLengthLong
            if (contentLength > limit) throw IOException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_download_too_large)
            )
            val total = contentLength.takeIf { it > 0 } ?: pack.bytes
            target.parentFile?.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            var last = 0f
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        if (isCancelled()) throw DownloadCancelled()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > limit) throw IOException(
                DesktopStrings.text(DesktopStringKeys.desktop_packs_err_download_too_large)
            )
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        if (total > 0) {
                            val fraction = (copied.toFloat() / total).coerceIn(0f, 1f)
                            if (fraction - last >= 0.02f) {
                                last = fraction
                                onProgress(fraction)
                            }
                        }
                    }
                }
            }
            if (isCancelled()) throw DownloadCancelled()
            if (copied == 0L) {
                throw IOException(DesktopStrings.text(DesktopStringKeys.desktop_packs_err_empty))
            }
            if (pack.bytes > 0 && copied != pack.bytes) {
                throw IOException(
                    DesktopStrings.text(DesktopStringKeys.desktop_packs_err_size_mismatch)
                )
            }
            val expected = pack.sha256.trim()
            if (!SHA256_PATTERN.matches(expected)) {
                throw IOException(
                    DesktopStrings.text(DesktopStringKeys.desktop_packs_err_manifest_checksum)
                )
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) {
                throw IOException(
                    DesktopStrings.text(DesktopStringKeys.desktop_packs_err_checksum_mismatch)
                )
            }
            onProgress(1f)
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private val CODE_PATTERN = Regex("^[A-Z0-9]{2,8}$")
        private val SHA256_PATTERN = Regex("^[0-9a-fA-F]{64}$")

        private fun packBaseUrl(): String =
            PackCatalog.MANIFEST_URL.substringBeforeLast('/') + "/"

        private fun packDownloadUrl(pack: RemotePack, baseUrl: String): String =
            baseUrl.trimEnd('/') + "/" + pack.file

        fun defaultDirectory(
            home: File = File(System.getProperty("user.home")),
            osName: String = DesktopPlatform.currentOsName(),
            env: Map<String, String> = System.getenv()
        ): File = File(DesktopPlatform.appDataDirectory(osName, env, home), "packs")
    }
}
