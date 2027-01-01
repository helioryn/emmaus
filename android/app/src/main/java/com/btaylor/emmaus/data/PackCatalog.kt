package com.btaylor.emmaus.data

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class RemotePack(
    val code: String,
    val name: String,
    val file: String,
    val bytes: Long,
    val sha256: String
) {
    val sizeLabel: String get() = String.format(Locale.getDefault(), "%.1f MB", bytes / 1048576.0)
}

/** Reads the hosted pack manifest and downloads files with a SHA-256 check. */
object PackCatalog {
    const val MANIFEST_URL =
        "https://github.com/helioryn/emmaus/releases/download/packs-v3/manifest.json"
    const val BASE_URL =
        "https://github.com/helioryn/emmaus/releases/download/packs-v3/"

    /**
     * Hard caps for remote pack inputs. The largest published pack in
     * packs-v3 has 49 packs (398 MiB total; largest pack is 25 MiB), so 128 MiB
     * leaves ample headroom while refusing a hostile or corrupted response that could fill
     * the device's disk or memory.
     */
    const val MAX_PACK_BYTES: Long = 128L * 1024 * 1024
    const val MAX_MANIFEST_BYTES: Long = 1024L * 1024

    private val codePattern = Regex("^[A-Z0-9]{2,8}$")
    private val hashPattern = Regex("^[0-9a-fA-F]{64}$")

    fun fetch(): List<RemotePack> {
        val body = get(MANIFEST_URL, 20_000)
        val root = JSONObject(body)
        val schema = root.optInt("schema", 0)
        if (schema != 1) throw IOException("Unsupported pack manifest.")
        val packs = root.optJSONArray("packs") ?: return emptyList()
        val out = ArrayList<RemotePack>(packs.length())
        for (i in 0 until packs.length()) {
            val o = packs.getJSONObject(i)
            val code = o.optString("code")
            val file = o.optString("file")
            val sha256 = o.optString("sha256").trim()
            val bytes = o.optLong("bytes", 0)
            // A manifest is remote input: reject path tricks, impossible sizes
            // and entries without a full SHA-256 instead of trusting them later.
            if (!codePattern.matches(code)) throw IOException("Unsupported pack code.")
            if (file.isBlank() || file.contains('/') || file.contains('\\') || file.contains("..") || !file.endsWith(".db")) {
                throw IOException("Unsupported pack file name.")
            }
            if (!hashPattern.matches(sha256)) throw IOException("Pack manifest is missing a checksum.")
            if (bytes <= 0 || bytes > MAX_PACK_BYTES) throw IOException("Unsupported pack size.")
            out += RemotePack(
                code = code,
                name = o.optString("name", code),
                file = file,
                bytes = bytes,
                sha256 = sha256
            )
        }
        return out.sortedBy { it.code }
    }

    fun download(
        pack: RemotePack,
        target: File,
        baseUrl: String = BASE_URL,
        onProgress: (Float) -> Unit
    ): File {
        if (pack.bytes > MAX_PACK_BYTES) {
            throw IOException("The download is larger than the allowed size.")
        }
        val limit = if (pack.bytes > 0) minOf(MAX_PACK_BYTES, pack.bytes) else MAX_PACK_BYTES
        val url = baseUrl.trimEnd('/') + "/" + pack.file
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/octet-stream")
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("Download failed (HTTP $status).")
            val contentLength = conn.contentLengthLong
            if (contentLength > limit) throw IOException("The download is larger than the allowed size.")
            val total = contentLength.takeIf { it > 0 } ?: pack.bytes
            target.parentFile?.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            var last = 0f
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > limit) throw IOException("The download is larger than the allowed size.")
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
            if (copied == 0L) throw IOException("The download was empty.")
            if (pack.bytes > 0 && copied != pack.bytes) {
                throw IOException("The download size did not match the pack manifest.")
            }
            val expected = pack.sha256.trim()
            if (!hashPattern.matches(expected)) {
                target.delete()
                throw IOException("The pack manifest is missing its checksum.")
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) {
                target.delete()
                throw IOException("The download did not match its checksum.")
            }
            onProgress(1f)
            target
        } catch (e: Exception) {
            target.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun get(url: String, timeout: Int): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout
            readTimeout = timeout
            instanceFollowRedirects = true
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("HTTP $status")
            if (conn.contentLengthLong > MAX_MANIFEST_BYTES) throw IOException("The pack manifest is too large.")
            conn.inputStream.use { input -> readLimited(input, MAX_MANIFEST_BYTES, "The pack manifest is too large.") }
        } finally {
            conn.disconnect()
        }
    }

    private fun readLimited(input: InputStream, limit: Long, message: String): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) throw IOException(message)
            out.write(buffer, 0, read)
        }
        return out.toString("UTF-8")
    }
}
