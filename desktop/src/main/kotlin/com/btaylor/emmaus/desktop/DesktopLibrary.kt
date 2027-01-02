package com.btaylor.emmaus.desktop

import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration

/**
 * Finds and downloads the Emmaus Bible library (`bible.db`).
 *
 * The path/lookup logic is pure and unit-tested; [download] is a small HTTPS
 * GET with redirects, progress reported as bytes arrive, a pinned SHA-256 check
 * and a SQLite header check before the file is moved into place.
 */
object DesktopLibrary {
    const val DOWNLOAD_URL =
        "https://github.com/helioryn/emmaus/releases/download/v1.3.0/bible.db"
    const val FILE_NAME = "bible.db"

    /**
     * SHA-256 of the rebuilt `bible.db` asset (327,544,832 bytes, with 78
     * translations, ten commentary works and chapter-guide tables). Publish this
     * exact file as the v1.3.0 asset before distributing a build with this pin.
     *
     * The core library is downloaded over the network, so like packs it fails
     * closed when this pin is missing or does not match. When `bible.db` is
     * rebuilt and published on a new release, update both [DOWNLOAD_URL] and
     * this pin in the same change (see `docs/PACKS.md`, Release checklist).
     */
    const val BIBLE_DB_SHA256 =
        "07dab549aec1490292bdadeeb1d3fa632a31a7406a1233ccba2f05e300530bb1"
    private val SHA256_PATTERN = Regex("^[0-9a-fA-F]{64}$")
    /** Hard cap for a library download; the compact core is about 312 MB. */
    const val MAX_LIBRARY_BYTES: Long = 512L * 1024 * 1024
    // Earlier published libraries: v1.1.2 is 238,071,808 bytes (227 MB) and the
    // packs-v2 rebuild is 213,872,640 bytes (204 MB). The rebuilt 1.3.0
    // library with 78 translations, ten commentary works, and chapter guides is
    // 327,544,832 bytes (312 MB / 327 MB).
    const val APPROX_BYTES: Long = 327_544_832L
    const val APPROX_LABEL = "312 MB"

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
        DesktopPlatform.restrictDirectory(directory)
        try {
            val file = File(directory, CHOICE_FILE_NAME)
            if (!file.exists()) file.createNewFile()
            DesktopPlatform.restrictFile(file)
            file.writeText(chosen.absolutePath)
            DesktopPlatform.restrictFile(file)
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
        // A pre-guides library (no chapter_guides table) is stale: skipping
        // it sends the user to first-run, which downloads the current
        // library, instead of silently keeping empty chapter guides
        // forever. Explicit paths above are respected as-is.
        val existing = candidates(home, resourcesDir, workingDir, osName, env)
            .firstOrNull { isSqliteDatabase(it) && hasGuideTables(it) }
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

    /** True when [file] contains chapter-guide rows (current library). */
    fun hasGuideTables(file: File): Boolean = runCatching {
        java.sql.DriverManager.getConnection(
            "jdbc:sqlite:file:${file.absolutePath}?mode=ro"
        ).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(
                    "SELECT (SELECT COUNT(*) FROM chapter_guides) + " +
                        "(SELECT COUNT(*) FROM book_guides)"
                ).use { rs -> rs.next() && rs.getInt(1) > 0 }
            }
        }
    }.getOrDefault(false)

    private fun formatMegabytes(bytes: Long): String =
        DesktopStrings.megabytes(bytes, fractionDigits = 0)

    /** Human progress line, e.g. `45 MB of 200 MB (20%)`. */
    fun progressLabel(bytes: Long, total: Long): String {
        val downloaded = formatMegabytes(bytes)
        if (total <= 0L) {
            return DesktopStrings.text(DesktopStringKeys.desktop_first_run_progress_downloaded, downloaded)
        }
        val percent = ((bytes.toDouble() / total.toDouble()) * 100.0).coerceIn(0.0, 100.0).toInt()
        return DesktopStrings.text(
            DesktopStringKeys.desktop_first_run_progress,
            downloaded,
            formatMegabytes(total),
            percent
        )
    }

    /**
     * Stream [url] (the official release's `bible.db`) into [target] via a
     * temporary sibling file. The target is replaced only after the download
     * completes, matches [expectedSha256] and starts with the SQLite header.
     * A missing or malformed pin fails closed before any network request.
     * Returns the target path, or failure with a human-readable message.
     */
    fun download(
        target: File,
        url: String = DOWNLOAD_URL,
        expectedSha256: String = BIBLE_DB_SHA256,
        maxBytes: Long = MAX_LIBRARY_BYTES,
        onProgress: (DownloadProgress) -> Unit = {}
    ): Result<File> = runCatching {
        val expected = expectedSha256.trim()
        if (!SHA256_PATTERN.matches(expected)) {
            throw IllegalStateException(
                DesktopStrings.text(DesktopStringKeys.desktop_library_err_checksum_pin)
            )
        }
        val destination = target.absoluteFile
        val directory = destination.parentFile ?: throw IllegalStateException(
            DesktopStrings.text(DesktopStringKeys.desktop_library_err_no_folder, destination.toString())
        )
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IllegalStateException(
                DesktopStrings.text(DesktopStringKeys.desktop_library_err_create_dir, directory.toString())
            )
        }
        DesktopPlatform.restrictDirectory(directory)
        val temp = File(directory, "$FILE_NAME.part")
        try {
            if (!temp.exists()) temp.createNewFile()
            DesktopPlatform.restrictFile(temp)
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
                throw IllegalStateException(
                    DesktopStrings.text(DesktopStringKeys.desktop_library_err_http, status)
                )
            }
            val total = response.headers().firstValueAsLong("Content-Length").orElse(-1L)
            if (total > maxBytes) {
                response.body().close()
                throw IllegalStateException(
                    DesktopStrings.text(DesktopStringKeys.desktop_library_err_too_large)
                )
            }
            var downloaded = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            response.body().use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        downloaded += read
                        if (downloaded > maxBytes) {
                            throw IllegalStateException(
                    DesktopStrings.text(DesktopStringKeys.desktop_library_err_too_large)
                )
                        }
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        onProgress(DownloadProgress(downloaded, total))
                    }
                }
            }
            if (downloaded == 0L) {
                throw IllegalStateException(
                    DesktopStrings.text(DesktopStringKeys.desktop_library_err_empty)
                )
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) {
                throw IllegalStateException(
                    DesktopStrings.text(DesktopStringKeys.desktop_library_err_checksum)
                )
            }
            if (!isSqliteDatabase(temp)) {
                throw IllegalStateException(
                    DesktopStrings.text(DesktopStringKeys.desktop_library_err_not_library)
                )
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
            DesktopPlatform.restrictFile(destination)
            destination
        } catch (error: Throwable) {
            temp.delete()
            throw error
        }
    }
}
