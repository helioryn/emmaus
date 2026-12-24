package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

class PackCatalogTest {

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Starts a one-shot HTTP server that answers any request with [payload]. */
    private fun serveOnce(payload: ByteArray, contentLength: Boolean = true): ServerSocket {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            server.use { socket ->
                socket.accept().use { client ->
                    val input = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = input.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val header = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        if (contentLength) append("Content-Length: ${payload.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    client.getOutputStream().apply {
                        write(header.toByteArray(Charsets.US_ASCII))
                        write(payload)
                        flush()
                    }
                }
            }
        }
        return server
    }

    @Test
    fun downloadVerifiesSizeChecksumAndInstallsFile() {
        val dir = Files.createTempDirectory("emmaus-packcatalog-test").toFile()
        try {
            val payload = ByteArray(2048) { (it % 251).toByte() }
            val server = serveOnce(payload)
            val target = File(dir, "WEB.db")
            val pack = RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong(), sha256Hex(payload))
            val progress = mutableListOf<Float>()
            val file = PackCatalog.download(
                pack,
                target,
                baseUrl = "http://127.0.0.1:${server.localPort}/"
            ) { progress += it }
            server.close()
            assertEquals(target, file)
            assertEquals(payload.toList(), target.readBytes().toList())
            assertEquals(1f, progress.last())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun downloadRejectsOversizedManifestSizeBeforeTheRequest() {
        val dir = Files.createTempDirectory("emmaus-packcatalog-test").toFile()
        try {
            val target = File(dir, "WEB.db")
            val pack = RemotePack(
                "WEB",
                "World English Bible",
                "WEB.db",
                PackCatalog.MAX_PACK_BYTES + 1,
                "a".repeat(64)
            )
            val error = assertThrows(IOException::class.java) {
                PackCatalog.download(pack, target, baseUrl = "http://127.0.0.1:1/") {}
            }
            assertTrue(error.message.orEmpty().contains("large"))
            assertFalse(target.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun downloadRejectsDeclaredSizeMismatchAndDeletesPartialFile() {
        val dir = Files.createTempDirectory("emmaus-packcatalog-test").toFile()
        try {
            val payload = ByteArray(512) { it.toByte() }
            val digest = sha256Hex(payload)

            // Manifest size larger than the body: rejected after transfer.
            val largerServer = serveOnce(payload)
            val largerTarget = File(dir, "larger.db")
            val larger = assertThrows(IOException::class.java) {
                PackCatalog.download(
                    RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong() + 1, digest),
                    largerTarget,
                    baseUrl = "http://127.0.0.1:${largerServer.localPort}/"
                ) {}
            }
            largerServer.close()
            assertTrue(larger.message.orEmpty().contains("size"))
            assertFalse(largerTarget.exists())

            // Manifest size smaller than the body: aborted while streaming.
            val smallerServer = serveOnce(payload)
            val smallerTarget = File(dir, "smaller.db")
            val smaller = assertThrows(IOException::class.java) {
                PackCatalog.download(
                    RemotePack("WEB", "World English Bible", "WEB.db", payload.size.toLong() - 1, digest),
                    smallerTarget,
                    baseUrl = "http://127.0.0.1:${smallerServer.localPort}/"
                ) {}
            }
            smallerServer.close()
            assertTrue(smaller.message.orEmpty().contains("large"))
            assertFalse(smallerTarget.exists())

            // Unknown size still streams under the hard cap and verifies the hash.
            val unknownServer = serveOnce(payload)
            val unknownTarget = File(dir, "unknown.db")
            val file = PackCatalog.download(
                RemotePack("WEB", "World English Bible", "WEB.db", 0, digest),
                unknownTarget,
                baseUrl = "http://127.0.0.1:${unknownServer.localPort}/"
            ) {}
            unknownServer.close()
            assertEquals(payload.toList(), file.readBytes().toList())
        } finally {
            dir.deleteRecursively()
        }
    }
}
