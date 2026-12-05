package com.btaylor.emmaus.data

import org.json.JSONObject
import java.io.File
import java.io.IOException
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
        "https://github.com/helioryn/emmaus/releases/download/packs-v1/manifest.json"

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
            // A manifest is remote input: reject path tricks and entries without
            // a full SHA-256 instead of trusting them later.
            if (!codePattern.matches(code)) throw IOException("Unsupported pack code.")
            if (file.isBlank() || file.contains('/') || file.contains('\\') || file.contains("..") || !file.endsWith(".db")) {
                throw IOException("Unsupported pack file name.")
            }
            if (!hashPattern.matches(sha256)) throw IOException("Pack manifest is missing a checksum.")
            out += RemotePack(
                code = code,
                name = o.optString("name", code),
                file = file,
                bytes = o.optLong("bytes", 0),
                sha256 = sha256
            )
        }
        return out.sortedBy { it.code }
    }

    fun download(pack: RemotePack, target: File, onProgress: (Float) -> Unit): File {
        val url = "https://github.com/helioryn/emmaus/releases/download/packs-v1/${pack.file}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/octet-stream")
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("Download failed (HTTP $status).")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: pack.bytes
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
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        copied += read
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
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
