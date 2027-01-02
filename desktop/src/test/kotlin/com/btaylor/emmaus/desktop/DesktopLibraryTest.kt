package com.btaylor.emmaus.desktop

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopLibraryTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-library-test").toFile().also { tempDirs += it }

    private fun tempHome(): File = tempDir()

    private fun sqliteFile(file: File): File {
        file.parentFile?.mkdirs()
        java.sql.DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("CREATE TABLE chapter_guides (book INTEGER, chapter INTEGER)")
                statement.execute("CREATE TABLE book_guides (book INTEGER)")
                statement.execute("INSERT INTO chapter_guides VALUES (1, 1)")
            }
        }
        return file
    }

    @Test
    fun candidatesFollowDocumentedOrder() {
        val home = tempHome()
        val resources = tempDir()
        val work = tempDir()
        val list = DesktopLibrary.candidates(home, resources.path, work, osName = "Linux")
        assertEquals(File(resources, "bible.db"), list[0])
        assertEquals(File(home, ".local/share/Emmaus/bible.db"), list[1])
        assertEquals(File(home, ".local/share/emmaus/bible.db"), list[2])
        assertEquals(File("/usr/share/emmaus/bible.db"), list[3])
        assertEquals(File(work, "Resources/bible.db"), list[4])
        assertEquals(File(work, "../Resources/bible.db"), list[5])
        assertEquals(File(work, "android/app/src/main/assets/bible.db"), list[6])
    }

    @Test
    fun explicitPathWinsEvenWhenMissing() {
        val home = tempHome()
        val work = tempDir()
        val valid = sqliteFile(File(tempDir(), "picked.db"))
        sqliteFile(File(home, ".local/share/Emmaus/bible.db"))

        val ok = DesktopLibrary.resolve(valid.path, null, home, null, work, osName = "Linux")
        assertEquals(valid, ok.explicit)
        assertEquals(valid, ok.existing)

        val missing = File(tempDir(), "nope.db")
        val bad = DesktopLibrary.resolve(missing.path, valid.path, home, null, work, osName = "Linux")
        assertEquals(missing, bad.explicit)
        assertNull(bad.existing)

        val notLibrary = File(tempDir(), "notes.txt").also { it.writeText("hello") }
        val rejected = DesktopLibrary.resolve(notLibrary.path, null, home, null, work, osName = "Linux")
        assertEquals(notLibrary, rejected.explicit)
        assertNull(rejected.existing)
    }

    @Test
    fun envIsUsedWhenNoArgument() {
        val home = tempHome()
        val work = tempDir()
        val env = sqliteFile(File(tempDir(), "env.db"))
        val resolved = DesktopLibrary.resolve(null, env.path, home, null, work, osName = "Linux")
        assertEquals(env, resolved.explicit)
        assertEquals(env, resolved.existing)
    }

    @Test
    fun lowercaseWorkaroundDirectoryIsAccepted() {
        val home = tempHome()
        val work = tempDir()
        val lower = sqliteFile(File(home, ".local/share/emmaus/bible.db"))
        val resolved = DesktopLibrary.resolve(null, null, home, null, work, osName = "Linux")
        assertNull(resolved.explicit)
        assertEquals(lower, resolved.existing)
    }

    @Test
    fun uppercaseStandardPathBeatsLowercase() {
        val home = tempHome()
        val work = tempDir()
        sqliteFile(File(home, ".local/share/emmaus/bible.db"))
        val standard = sqliteFile(File(home, ".local/share/Emmaus/bible.db"))
        assertEquals(standard, DesktopLibrary.resolve(null, null, home, null, work, osName = "Linux").existing)
    }

    @Test
    fun chosenFileIsRememberedAndSkippedWhenGone() {
        val home = tempHome()
        val work = tempDir()
        val target = File(home, ".local/share/Emmaus/bible.db")
        val chosen = sqliteFile(File(tempDir(), "elsewhere/bible.db"))

        DesktopLibrary.saveChoice(target, chosen)
        assertEquals(chosen, DesktopLibrary.resolve(null, null, home, null, work, osName = "Linux").existing)

        assertTrue(chosen.delete())
        assertNull(DesktopLibrary.resolve(null, null, home, null, work, osName = "Linux").existing)
    }

    @Test
    fun windowsCandidatesUseLocalAppDataAndSkipLinuxOnlyPaths() {
        val home = tempHome()
        val resources = tempDir()
        val work = tempDir()
        val localAppData = tempDir()
        val env = mapOf("LOCALAPPDATA" to localAppData.path)
        val list = DesktopLibrary.candidates(
            home,
            resources.path,
            work,
            osName = "Windows 11",
            env = env
        )
        val standard = File(File(localAppData, "Emmaus"), "bible.db")
        assertEquals(File(resources, "bible.db"), list[0])
        assertEquals(standard, list[1])
        assertFalse(list.contains(File(home, ".local/share/emmaus/bible.db")))
        assertFalse(list.any { it.path == "/usr/share/emmaus/bible.db" })
        assertEquals(File(work, "Resources/bible.db"), list[2])
        assertEquals(File(work, "../Resources/bible.db"), list[3])
        assertEquals(File(work, "android/app/src/main/assets/bible.db"), list[4])
        assertEquals(standard, DesktopLibrary.standardTarget(home, "Windows 11", env))
    }

    @Test
    fun windowsFallsBackToAppDataLocalWhenLocalAppDataIsMissing() {
        val home = tempHome()
        val expected = File(File(File(home, "AppData"), "Local"), "Emmaus/bible.db")
        assertEquals(expected, DesktopLibrary.standardTarget(home, "Windows 10", emptyMap()))
        val list = DesktopLibrary.candidates(home, null, tempDir(), osName = "Windows 10", env = emptyMap())
        assertEquals(expected, list[0])
    }

    @Test
    fun windowsResolvesLibraryAndRemembersChoiceInLocalAppData() {
        val home = tempHome()
        val work = tempDir()
        val localAppData = tempDir()
        val env = mapOf("LOCALAPPDATA" to localAppData.path)
        val target = DesktopLibrary.standardTarget(home, "Windows 11", env)
        sqliteFile(target)
        assertEquals(
            target,
            DesktopLibrary.resolve(null, null, home, null, work, osName = "Windows 11", env = env).existing
        )

        val chosen = sqliteFile(File(tempDir(), "elsewhere/bible.db"))
        assertTrue(target.delete())
        DesktopLibrary.saveChoice(target, chosen)
        assertEquals(
            chosen,
            DesktopLibrary.resolve(null, null, home, null, work, osName = "Windows 11", env = env).existing
        )
        assertTrue(File(File(localAppData, "Emmaus"), "library-path").isFile)
    }

    @Test
    fun macCandidatesUseApplicationSupport() {
        val home = tempHome()
        val work = tempDir()
        val expected = File(home, "Library/Application Support/Emmaus/bible.db")
        assertEquals(expected, DesktopLibrary.standardTarget(home, "Mac OS X", emptyMap()))
        val list = DesktopLibrary.candidates(home, null, work, osName = "Mac OS X", env = emptyMap())
        assertEquals(expected, list[0])
        assertFalse(list.any { it.path.contains(".local/share") })
        assertFalse(list.any { it.path == "/usr/share/emmaus/bible.db" })
    }

    @Test
    fun sqliteHeaderCheck() {
        val dir = tempDir()
        assertFalse(DesktopLibrary.isSqliteDatabase(File(dir, "missing.db")))
        assertFalse(DesktopLibrary.isSqliteDatabase(File(dir, "short.db").also { it.writeText("SQLite") }))
        assertFalse(DesktopLibrary.isSqliteDatabase(File(dir, "text.db").also { it.writeText("not a database at all") }))
        assertTrue(DesktopLibrary.isSqliteDatabase(sqliteFile(File(dir, "ok.db"))))
    }

    @Test
    fun progressLabelShowsMegabytesAndPercent() {
        val total = 200L * 1024 * 1024
        assertEquals("0 MB of 200 MB (0%)", DesktopLibrary.progressLabel(0L, total))
        assertEquals("100 MB of 200 MB (50%)", DesktopLibrary.progressLabel(total / 2, total))
        assertTrue(DesktopLibrary.progressLabel(total, total).endsWith("(100%)"))
        assertEquals("50 MB downloaded", DesktopLibrary.progressLabel(50L * 1024 * 1024, -1L))
    }

    /** SHA-256 of [bytes] as lowercase hex, for local download fixtures. */
    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Starts a one-shot HTTP server that answers any request with [response]. */
    private fun startServer(response: ByteArray): Pair<ServerSocket, Thread> {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val worker = thread(isDaemon = true) {
            server.use { socket ->
                socket.accept().use { client ->
                    val input = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    client.getOutputStream().apply {
                        write(response)
                        flush()
                    }
                }
            }
        }
        return server to worker
    }

    @Test
    fun downloadStreamsToTargetWithProgress() {
        val dir = tempDir()
        val payload = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(4096) { (it % 251).toByte() }
        val header = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
        val (server, worker) = startServer(header.toByteArray(Charsets.US_ASCII) + payload)
        val target = File(dir, "nested/bible.db")
        val seen = mutableListOf<DesktopLibrary.DownloadProgress>()

        val result = DesktopLibrary.download(
            target,
            "http://127.0.0.1:${server.localPort}/bible.db",
            sha256(payload)
        ) { seen += it }
        worker.join(5000)

        assertTrue(result.isSuccess, result.exceptionOrNull()?.toString())
        assertEquals(target.path, result.getOrThrow().path)
        assertEquals(payload.toList(), target.readBytes().toList())
        assertFalse(File(target.parentFile, "bible.db.part").exists())
        assertTrue(seen.isNotEmpty())
        assertEquals(payload.size.toLong(), seen.last().bytes)
        assertEquals(payload.size.toLong(), seen.last().total)
    }

    @Test
    fun downloadRejectsMissingOrMismatchedChecksumPin() {
        val dir = tempDir()
        val payload = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(1024) { (it % 251).toByte() }
        val header = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"

        // A missing pin fails closed before any request is made.
        val missingTarget = File(dir, "missing.db")
        val missing = DesktopLibrary.download(
            missingTarget,
            "http://127.0.0.1:1/bible.db",
            expectedSha256 = ""
        )
        assertTrue(missing.isFailure)
        assertTrue(missing.exceptionOrNull()!!.message.orEmpty().contains("pin"))
        assertFalse(missingTarget.exists())

        // A server payload that does not hash to the pin is rejected and not moved.
        val (server, worker) = startServer(header.toByteArray(Charsets.US_ASCII) + payload)
        val target = File(dir, "mismatch.db")
        val result = DesktopLibrary.download(
            target,
            "http://127.0.0.1:${server.localPort}/bible.db",
            expectedSha256 = "0".repeat(64)
        )
        worker.join(5000)

        assertTrue(result.isFailure)
        assertFalse(target.exists())
        assertFalse(File(dir, "bible.db.part").exists())
        assertTrue(result.exceptionOrNull()!!.message.orEmpty().contains("checksum"))
    }

    @Test
    fun libraryUrlAndChecksumPinMatchExistingAsset() {
        assertEquals(
            "https://github.com/helioryn/emmaus/releases/download/packs-v3/bible.db",
            DesktopLibrary.DOWNLOAD_URL
        )
        assertFalse(DesktopLibrary.DOWNLOAD_URL.contains("/latest/"))
        assertEquals(
            "cc7b37ea8364fdd6980c94e6c59bfb3b155ddaba27be6dc7644234c0db168147",
            DesktopLibrary.BIBLE_DB_SHA256
        )
        assertTrue(Regex("^[0-9a-f]{64}$").matches(DesktopLibrary.BIBLE_DB_SHA256))
    }

    @Test
    fun downloadRejectsContentLengthOrStreamAboveSizeCap() {
        val dir = tempDir()
        val payload = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(256) { 1 }

        // Content-Length above the cap fails before the body is read.
        val header = "HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
        val (server, worker) = startServer(header.toByteArray(Charsets.US_ASCII) + payload)
        val target = File(dir, "capped.db")
        val headerResult = DesktopLibrary.download(
            target,
            "http://127.0.0.1:${server.localPort}/bible.db",
            sha256(payload),
            maxBytes = 64
        )
        worker.join(5000)
        assertTrue(headerResult.isFailure)
        assertTrue(headerResult.exceptionOrNull()!!.message.orEmpty().contains("larger"))
        assertFalse(target.exists())
        assertFalse(File(dir, "bible.db.part").exists())

        // Unknown length still aborts while streaming once the cap is crossed.
        val streamHeader = "HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n"
        val (server2, worker2) = startServer(streamHeader.toByteArray(Charsets.US_ASCII) + payload)
        val target2 = File(dir, "capped-stream.db")
        val streamResult = DesktopLibrary.download(
            target2,
            "http://127.0.0.1:${server2.localPort}/bible.db",
            sha256(payload),
            maxBytes = 64
        )
        worker2.join(5000)
        assertTrue(streamResult.isFailure)
        assertTrue(streamResult.exceptionOrNull()!!.message.orEmpty().contains("larger"))
        assertFalse(target2.exists())
        assertFalse(File(dir, "bible.db.part").exists())
    }

    @Test
    fun downloadRejectsHtmlAndHttpErrors() {
        val dir = tempDir()
        val body = "<html>not found</html>".toByteArray()
        val header = "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        val (server, worker) = startServer(header.toByteArray() + body)
        val target = File(dir, "bible.db")
        val result = DesktopLibrary.download(
            target,
            "http://127.0.0.1:${server.localPort}/bible.db",
            sha256(body)
        )
        worker.join(5000)

        assertTrue(result.isFailure)
        assertFalse(target.exists())
        assertFalse(File(dir, "bible.db.part").exists())

        val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        val (server404, worker404) = startServer(notFound.toByteArray())
        val result404 = DesktopLibrary.download(
            File(dir, "other.db"),
            "http://127.0.0.1:${server404.localPort}/bible.db",
            sha256(ByteArray(0))
        )
        worker404.join(5000)
        assertTrue(result404.isFailure)
        assertNotNull(result404.exceptionOrNull())
        assertTrue(result404.exceptionOrNull()!!.message.orEmpty().contains("404"))
    }
}
