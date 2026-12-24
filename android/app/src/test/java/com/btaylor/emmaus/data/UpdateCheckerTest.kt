package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.concurrent.thread

class UpdateCheckerTest {

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(UpdateChecker.isNewer("1.4.1", "1.4.0"))
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("2.0", "1.99.99"))
        assertFalse(UpdateChecker.isNewer("1.4.1", "1.4.1"))
        assertFalse(UpdateChecker.isNewer("1.4.0", "1.4.1"))
    }

    @Test
    fun parsesTheAndroidReleaseAndPrefersTheFullApk() {
        val json = """
            {
              "tag_name": "v1.5.0-android",
              "body": "Changes",
              "assets": [
                {"name":"Emmaus-1.5.0-core.apk","size":10,"browser_download_url":"https://example/core.apk","digest":"sha256:bbb"},
                {"name":"Emmaus-1.5.0.apk","size":20,"browser_download_url":"https://example/full.apk","digest":"sha256:aaa"}
              ]
            }
        """.trimIndent()
        val update = UpdateChecker.parseRelease(json)!!
        assertEquals("1.5.0", update.version)
        assertEquals("https://example/full.apk", update.apkUrl)
        assertEquals(20, update.apkBytes)
        assertEquals("aaa", update.sha256)
        assertEquals("Changes", update.notes)
    }

    @Test
    fun parsesAVersionTagWithoutTheAndroidSuffix() {
        val json = """
            {
              "tag_name": "v1.0.0",
              "body": "First release",
              "assets": [
                {"name":"Emmaus-1.0.0.apk","size":76,"browser_download_url":"https://example/app.apk"}
              ]
            }
        """.trimIndent()
        val update = UpdateChecker.parseRelease(json)!!
        assertEquals("1.0.0", update.version)
        assertEquals("https://example/app.apk", update.apkUrl)
    }

    @Test
    fun ignoresThePacksRelease() {
        val json = """{"tag_name":"packs-v2","assets":[{"name":"WEB.db"}]}"""
        assertNull(UpdateChecker.parseRelease(json))
    }

    @Test
    fun ignoresOtherPlatformReleases() {
        val json = """{"tag_name":"v1.5.0-macos","assets":[{"name":"Emmaus.dmg"}]}"""
        assertNull(UpdateChecker.parseRelease(json))
    }

    @Test
    fun ignoresReleasesWithoutAnApk() {
        val json = """{"tag_name":"v1.5.0-android","assets":[{"name":"notes.txt"}]}"""
        assertNull(UpdateChecker.parseRelease(json))
    }

    private fun update(sha256: String?): AvailableUpdate = AvailableUpdate(
        version = "1.5.0",
        notes = "Changes",
        apkUrl = "http://127.0.0.1:1/app.apk",
        apkBytes = 20,
        sha256 = sha256
    )

    @Test
    fun rejectsAnUpdateWithoutAFullSha256Digest() {
        val missing = assertThrows(IOException::class.java) {
            UpdateChecker.requireSha256(update(null))
        }
        assertTrue(missing.message.orEmpty().contains("SHA-256"))
        assertThrows(IOException::class.java) { UpdateChecker.requireSha256(update("")) }
        assertThrows(IOException::class.java) { UpdateChecker.requireSha256(update("sha256:abc")) }
        assertThrows(IOException::class.java) { UpdateChecker.requireSha256(update("nothex".repeat(10))) }
        assertEquals("a".repeat(64), UpdateChecker.requireSha256(update("A".repeat(64))))
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Starts a one-shot HTTP server that answers any request with [payload]. */
    private fun serveOnce(payload: ByteArray): ServerSocket {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            server.use { socket ->
                socket.accept().use { client ->
                    val input = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    client.getOutputStream().apply {
                        write(
                            ("HTTP/1.1 200 OK\r\nContent-Length: ${payload.size}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                        )
                        write(payload)
                        flush()
                    }
                }
            }
        }
        return server
    }

    @Test
    fun downloadFailsClosedOnMissingOrMismatchedDigestAndAcceptsMatching() {
        val dir = Files.createTempDirectory("emmaus-update-test").toFile()
        try {
            val payload = "fake apk bytes".toByteArray()

            // Missing digest fails before the request is made.
            val missingTarget = File(dir, "missing.apk")
            assertThrows(IOException::class.java) {
                UpdateChecker.download(update(null), missingTarget) {}
            }
            assertFalse(missingTarget.exists())

            // The served bytes do not match the pinned digest.
            val mismatchServer = serveOnce(payload)
            val mismatchTarget = File(dir, "mismatch.apk")
            assertThrows(IOException::class.java) {
                UpdateChecker.download(
                    update("0".repeat(64)).copy(
                        apkUrl = "http://127.0.0.1:${mismatchServer.localPort}/app.apk"
                    ),
                    mismatchTarget
                ) {}
            }
            mismatchServer.close()
            assertFalse(mismatchTarget.exists())

            // A matching digest installs the downloaded file.
            val okServer = serveOnce(payload)
            val okTarget = File(dir, "ok.apk")
            val url = "http://127.0.0.1:${okServer.localPort}/app.apk"
            val file = UpdateChecker.download(
                update(sha256Hex(payload)).copy(apkUrl = url, apkBytes = payload.size.toLong()),
                okTarget
            ) {}
            okServer.close()
            assertEquals(okTarget, file)
            assertEquals(payload.toList(), okTarget.readBytes().toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun downloadRejectsOversizedMetadataAndSizeMismatch() {
        val dir = Files.createTempDirectory("emmaus-update-test").toFile()
        try {
            val payload = "fake apk bytes".toByteArray()
            val hugeTarget = File(dir, "huge.apk")
            val huge = update("a".repeat(64)).copy(
                apkUrl = "http://127.0.0.1:1/app.apk",
                apkBytes = UpdateChecker.MAX_UPDATE_BYTES + 1
            )
            val hugeError = assertThrows(IOException::class.java) {
                UpdateChecker.download(huge, hugeTarget) {}
            }
            assertTrue(hugeError.message.orEmpty().contains("large"))
            assertFalse(hugeTarget.exists())

            val server = serveOnce(payload)
            val target = File(dir, "wrong-size.apk")
            val mismatch = update(sha256Hex(payload)).copy(
                apkUrl = "http://127.0.0.1:${server.localPort}/app.apk",
                apkBytes = payload.size.toLong() + 1
            )
            val error = assertThrows(IOException::class.java) {
                UpdateChecker.download(mismatch, target) {}
            }
            server.close()
            assertTrue(error.message.orEmpty().contains("size"))
            assertFalse(target.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
