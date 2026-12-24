package com.btaylor.emmaus.data

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AvailableUpdate(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkBytes: Long,
    val sha256: String?
)

/**
 * Reads the latest GitHub release. There is no update server: the same public
 * release page that serves the APK is the source of truth.
 */
object UpdateChecker {
    const val RELEASES_API = "https://api.github.com/repos/helioryn/emmaus/releases/latest"
    /** Hard cap for a downloaded APK; the current release APK is about 71 MB. */
    const val MAX_UPDATE_BYTES: Long = 256L * 1024 * 1024
    const val MAX_RELEASE_JSON_BYTES: Long = 2L * 1024 * 1024
    private val SHA256_PATTERN = Regex("^[0-9a-fA-F]{64}$")

    fun fetch(currentVersion: String): AvailableUpdate? {
        val body = get(RELEASES_API)
        val update = parseRelease(body) ?: return null
        return if (isNewer(update.version, currentVersion)) update else null
    }

    /** Parses the release JSON; exposed for tests. */
    fun parseRelease(json: String): AvailableUpdate? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val tag = root.optString("tag_name")
        // Tags are vX.Y.Z (older builds used vX.Y.Z-android). Non-version
        // releases such as the packs tag are ignored.
        val version = Regex("""v?(\d+(?:\.\d+){1,3})""").find(tag)?.groupValues?.get(1) ?: return null

        val assets = root.optJSONArray("assets") ?: return null
        var chosen: JSONObject? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            if (name.contains("-core", ignoreCase = true)) continue
            chosen = asset
            if (name.contains(version)) break
        }
        val apk = chosen ?: return null
        val digest = apk.optString("digest").takeIf { it.startsWith("sha256:") }
            ?.removePrefix("sha256:")
            ?.takeIf { it.isNotBlank() }

        return AvailableUpdate(
            version = version,
            notes = root.optString("body"),
            apkUrl = apk.optString("browser_download_url"),
            apkBytes = apk.optLong("size"),
            sha256 = digest
        )
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parts(value: String): List<Int> =
        value.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }

    /**
     * Returns the update's pinned SHA-256 or throws. An update without a full
     * `sha256:` asset digest fails closed instead of being downloaded and
     * offered to the installer.
     */
    @Throws(IOException::class)
    fun requireSha256(update: AvailableUpdate): String {
        val digest = update.sha256?.trim()?.lowercase()
        if (digest == null || !SHA256_PATTERN.matches(digest)) {
            throw IOException("The update is missing a SHA-256 digest; it will not be installed.")
        }
        return digest
    }

    fun download(update: AvailableUpdate, target: File, onProgress: (Float) -> Unit): File {
        val expectedSha256 = requireSha256(update)
        if (update.apkBytes > MAX_UPDATE_BYTES) {
            throw IOException("The update is larger than the allowed size.")
        }
        val limit = if (update.apkBytes > 0) minOf(MAX_UPDATE_BYTES, update.apkBytes) else MAX_UPDATE_BYTES
        val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("User-Agent", "Emmaus-Android")
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("Download failed (HTTP $status).")
            val contentLength = conn.contentLengthLong
            if (contentLength > limit) throw IOException("The update is larger than the allowed size.")
            val total = contentLength.takeIf { it > 0 } ?: update.apkBytes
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
                        if (copied > limit) throw IOException("The update is larger than the allowed size.")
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
            if (update.apkBytes > 0 && copied != update.apkBytes) {
                throw IOException("The download size did not match the release metadata.")
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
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

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Emmaus-Android")
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("HTTP $status")
            if (conn.contentLengthLong > MAX_RELEASE_JSON_BYTES) {
                throw IOException("The release response is too large.")
            }
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RELEASE_JSON_BYTES) throw IOException("The release response is too large.")
                    out.write(buffer, 0, read)
                }
                out.toString("UTF-8")
            }
        } finally {
            conn.disconnect()
        }
    }
}
