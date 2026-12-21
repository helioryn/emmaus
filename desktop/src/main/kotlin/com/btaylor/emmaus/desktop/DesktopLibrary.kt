package com.btaylor.emmaus.desktop

import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration

/**
 * Finds and downloads the Emmaus Bible library (`bible.db`).
 *
 * The path/lookup logic is pure and unit-tested; [download] is a small HTTPS
 * GET with redirects, progress reported as bytes arrive, and a SQLite header
 * check before the file is moved into place.
 */
object DesktopLibrary {
    const val DOWNLOAD_URL = "https://github.com/helioryn/emmaus/releases/latest/download/bible.db"
    const val FILE_NAME = "bible.db"
    // v1.1.2's published library is 238,071,808 bytes (227 MB); the compact
    // core rebuilt for packs-v2 is 213,872,640 bytes (204 MB).
    const val APPROX_BYTES: Long = 238_000_000L
    const val APPROX_LABEL = "204–227 MB"

    private const val SQLITE_HEADER = "SQLite format 3\u0000"
    private const val CHOICE_FILE_NAME = "library-path"

    data class Resolution(val explicit: File?, val existing: File?)

    data class DownloadProgress(val bytes: Long, val total: Long) {
        val fraction: Float?
            get() = if (total > 0L) (bytes.toDouble() / total.toDouble()).coerceIn(0.0, 1.0).toFloat() else null
    }

    /**
     * Standard destination for a downloaded library: `bible.db` inside the
     * per-user app-data directory (`~/.local/share/Emmaus` on Linux,
     * `%LOCALAPPDATA%\Emmaus` on Windows).
     */
    fun standardTarget(
        home: File,
        osName: String = DesktopPlatform.currentOsName(),
        env: Map<String, String> = System.getenv()
    ): File = File(DesktopPlatform.appDataDirectory(osName, env, home), FILE_NAME)

    /** Records a file picked with "Choose file…" so later launches find it too. */
    fun saveChoice(target: File, chosen: File) {
        val directory = target.absoluteFile.parentFile ?: return
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) return
        try {
            File(directory, CHOICE_FILE_NAME).writeText(chosen.absolutePath)
        } catch (_: Exception) {
            // Remembering the choice is a convenience; the current session still uses it.
        }
    }

    private fun savedChoice(appData: File, workingDir: File): File? {
        val raw = runCatching { File(appData, CHOICE_FILE_NAME).readText().trim() }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return File(raw).let { if (it.isAbsolute) it else File(workingDir, raw) }
    }

    /**
     * Candidate library locations in lookup order. On Linux the lowercase
     * `~/.local/share/emmaus/bible.db` and `/usr/share/emmaus/bible.db` are
     * accepted as well, so the workaround used before the first-run flow
     * existed keeps working; Windows and macOS use their app-data directory.
     */
    fun candidates(
        home: File,
        resourcesDir: String? = System.getProperty("compose.application.resources.dir"),
        workingDir: File = File("."),
        osName: String = DesktopPlatform.currentOsName(),
        env: Map<String, String> = System.getenv()
    ): List<File> {
        val platform = DesktopPlatform.os(osName)
        val appData = DesktopPlatform.appDataDirectory(osName, env, home)
        return listOfNotNull(
            resourcesDir?.takeIf { it.isNotBlank() }?.let { File(it, FILE_NAME) },
            savedChoice(appData, workingDir),
            File(appData, FILE_NAME),
            if (platform == DesktopPlatform.Os.LINUX) {
                File(DesktopPlatform.linuxLegacyAppDataDirectory(home), FILE_NAME)
            } else {
                null
            },
            if (platform == DesktopPlatform.Os.LINUX) File("/usr/share/emmaus/$FILE_NAME") else null,
            File(workingDir, "Resources/$FILE_NAME"),
            File(workingDir, "../Resources/$FILE_NAME"),
            File(workingDir, "android/app/src/main/assets/$FILE_NAME")
        )
    }

    /**
     * Resolution order: `--db=` argument, then `EMMAUS_DB`, then [candidates].
     * An explicit path wins even when it is missing or not a library, so the
     * first-run screen can say which path was asked for.
     */
    fun resolve(
        explicitPath: String?,
        envPath: String?,
        home: File = File(System.getProperty("user.home")),
        resourcesDir: String? = System.getProperty("compose.application.resources.dir"),
        workingDir: File = File("."),
        osName: String = DesktopPlatform.currentOsName(),
        env: Map<String, String> = System.getenv()
    ): Resolution {
        val raw = explicitPath?.takeIf { it.isNotBlank() } ?: envPath?.takeIf { it.isNotBlank() }
        if (raw != null) {
            val file = File(raw).let { if (it.isAbsolute) it else File(workingDir, raw) }
            return Resolution(file, file.takeIf { isSqliteDatabase(it) })
        }
        val existing = candidates(home, resourcesDir, workingDir, osName, env)
            .firstOrNull { isSqliteDatabase(it) }
        return Resolution(null, existing)
    }

    /** True when [file] is a SQLite 3 database (the library starts with a 16-byte header). */
    fun isSqliteDatabase(file: File): Boolean {
        if (!file.isFile || file.length() < 16L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(16)
                val read = input.read(header)
                read == 16 && String(header, Charsets.US_ASCII) == SQLITE_HEADER
            }
        }.getOrDefault(false)
    }

    private fun formatMegabytes(bytes: Long): String =
        String.format("%.0f MB", bytes.toDouble() / (1024.0 * 1024.0))

    /** Human progress line, e.g. `45 MB of 200 MB (20%)`. */
    fun progressLabel(bytes: Long, total: Long): String {
        val downloaded = formatMegabytes(bytes)
        if (total <= 0L) return "$downloaded downloaded"
        val percent = ((bytes.toDouble() / total.toDouble()) * 100.0).coerceIn(0.0, 100.0).toInt()
        return "$downloaded of ${formatMegabytes(total)} ($percent%)"
    }

    /**
     * Stream [url] (the official release's `bible.db`) into [target] via a
     * temporary sibling file. The target is replaced only after the download
     * completes and starts with the SQLite header. Returns the target path, or
     * failure with a human-readable message.
     */
    fun download(
        target: File,
        url: String = DOWNLOAD_URL,
        onProgress: (DownloadProgress) -> Unit = {}
    ): Result<File> = runCatching {
        val destination = target.absoluteFile
        val directory = destination.parentFile ?: throw IllegalStateException("No folder for $destination")
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IllegalStateException("Could not create $directory")
        }
        val temp = File(directory, "$FILE_NAME.part")
        try {
            val request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(30))
                .header("User-Agent", "Emmaus-Desktop")
                .GET()
                .build()
            val client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
            val status = response.statusCode()
            if (status !in 200..299) {
                response.body().close()
                throw IllegalStateException("Download failed: the server answered HTTP $status.")
            }
            val total = response.headers().firstValueAsLong("Content-Length").orElse(-1L)
            var downloaded = 0L
            response.body().use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(DownloadProgress(downloaded, total))
                    }
                }
            }
            if (downloaded == 0L) throw IllegalStateException("The download was empty.")
            if (!isSqliteDatabase(temp)) {
                throw IllegalStateException("The downloaded file is not an Emmaus Bible library.")
            }
            try {
                Files.move(
                    temp.toPath(),
                    destination.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            destination
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }
}
