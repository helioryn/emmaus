package com.btaylor.emmaus.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration

/** One downloadable file attached to a GitHub release. */
data class UpdateAsset(val name: String, val url: String, val size: Long = 0L)

/**
 * A stable GitHub release that has a package available for the desktop
 * platform. [download] is the package for that platform: the Linux package on
 * Linux, the Windows preview MSI on Windows, or null when the release has none
 * for the platform (the card then links only the release page).
 */
data class AvailableUpdate(
    val version: String,
    val tag: String,
    val notes: String,
    val releasePageUrl: String,
    val download: UpdateAsset?
)

/** Result of one update check, kept pure so the UI and tests share it. */
sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Available(val update: AvailableUpdate, val currentVersion: String) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

/** One HTTP response reduced to what the update checker needs. */
data class UpdateHttpResponse(
    val status: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap()
)

/** Injectable transport so the update checker can be tested without network. */
fun interface UpdateHttpClient {
    fun get(url: String, headers: Map<String, String>): UpdateHttpResponse
}

/** Default transport: JDK [HttpClient], matching the first-run library downloader. */
object JdkUpdateHttpClient : UpdateHttpClient {
    override fun get(url: String, headers: Map<String, String>): UpdateHttpResponse {
        val builder = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(10))
            .GET()
        headers.forEach { (key, value) -> builder.header(key, value) }
        val client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
        val response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        val flattened = linkedMapOf<String, String>()
        response.headers().map().forEach { (key, values) ->
            flattened[key.lowercase()] = values.joinToString(",")
        }
        return UpdateHttpResponse(response.statusCode(), response.body() ?: "", flattened)
    }
}

/**
 * Read-only update check against the public GitHub Releases API. There is no
 * update server, no telemetry, and no auto-install: the app only compares the
 * latest stable release tag with [AppVersion.VERSION] and lets the reader open
 * the release page or Linux package in their browser.
 */
object DesktopUpdates {
    const val RELEASES_API = "https://api.github.com/repos/helioryn/emmaus/releases/latest"
    const val RELEASES_PAGE = "https://github.com/helioryn/emmaus/releases/latest"
    const val RELEASE_TAG_BASE = "https://github.com/helioryn/emmaus/releases/tag/"
    const val USER_AGENT = "Emmaus-Desktop"

    val REQUEST_HEADERS: Map<String, String> = mapOf(
        "Accept" to "application/vnd.github+json",
        "User-Agent" to USER_AGENT,
        "X-GitHub-Api-Version" to "2022-11-28"
    )

    /** Download preference: portable AppImage, then distro packages and tarball. */
    private val LINUX_EXTENSIONS = listOf(".appimage", ".deb", ".rpm", ".tar.gz")

    /** Stable release tags only: `v1.2` or `v1.2.3`, no suffix or platform marker. */
    private val TAG_PATTERN = Regex("""^[vV]?(\d+)\.(\d+)(?:\.(\d+))?$""")
    private val VERSION_PATTERN =
        Regex("""^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""")

    fun check(
        currentVersion: String,
        client: UpdateHttpClient = JdkUpdateHttpClient,
        isWindows: Boolean = DesktopPlatform.isWindows()
    ): UpdateCheckResult {
        val response = try {
            client.get(RELEASES_API, REQUEST_HEADERS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            return UpdateCheckResult.Failed(networkFailureMessage(error))
        } catch (error: Exception) {
            return UpdateCheckResult.Failed(networkFailureMessage(error))
        }
        return mapResponse(response, currentVersion, isWindows)
    }

    /**
     * Maps one HTTP response to an update state with plain, non-technical
     * messages. [isWindows] selects Windows preview rules (MSI download, no
     * Linux download pill); it defaults to false so tests stay deterministic.
     */
    fun mapResponse(
        response: UpdateHttpResponse,
        currentVersion: String,
        isWindows: Boolean = false
    ): UpdateCheckResult {
        val status = response.status
        if (status == 200) {
            val root = runCatching { JSONObject(response.body) }.getOrNull()
                ?: return UpdateCheckResult.Failed(
                    DesktopStrings.text(DesktopStringKeys.desktop_update_err_unreadable)
                )
            // Drafts, prereleases, non-version tags (packs-v2) and releases without
            // a desktop package for this platform are ignored, not treated as an update.
            val update = parseReleaseObject(root, isWindows) ?: return UpdateCheckResult.UpToDate(currentVersion)
            return if (isNewer(update.version, currentVersion)) {
                UpdateCheckResult.Available(update, currentVersion)
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        }
        return when (status) {
            403, 429 -> {
                val remaining = header(response, "x-ratelimit-remaining")
                val retryAfter = header(response, "retry-after")
                if (status == 429 || remaining == "0" || !retryAfter.isNullOrBlank()) {
                    UpdateCheckResult.Failed(
                        DesktopStrings.text(DesktopStringKeys.desktop_update_err_rate_limited)
                    )
                } else {
                    UpdateCheckResult.Failed(
                        DesktopStrings.text(DesktopStringKeys.desktop_update_err_forbidden)
                    )
                }
            }
            404 -> UpdateCheckResult.Failed(
                DesktopStrings.text(DesktopStringKeys.desktop_update_err_no_release)
            )
            else -> UpdateCheckResult.Failed(
                DesktopStrings.text(DesktopStringKeys.desktop_update_err_http, status)
            )
        }
    }

    fun networkFailureMessage(error: Throwable): String = when {
        error is HttpTimeoutException || error is SocketTimeoutException ||
            error.message?.contains("timed out", ignoreCase = true) == true ->
            DesktopStrings.text(DesktopStringKeys.desktop_update_err_timeout)
        error is UnknownHostException || error is ConnectException ||
            error is NoRouteToHostException ->
            DesktopStrings.text(DesktopStringKeys.desktop_update_err_unreachable)
        else ->
            DesktopStrings.text(DesktopStringKeys.desktop_update_err_check)
    }

    private fun header(response: UpdateHttpResponse, name: String): String? =
        response.headers.entries
            .firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value
            ?.trim()

    /**
     * Parses one release JSON payload; returns null for anything not usable on
     * the desktop platform. [isWindows] selects the Windows preview MSI and
     * accepts a release that ships only the MSI; Linux stays unchanged.
     */
    fun parseRelease(json: String, isWindows: Boolean = false): AvailableUpdate? =
        runCatching { JSONObject(json) }.getOrNull()?.let { parseReleaseObject(it, isWindows) }

    private fun parseReleaseObject(root: JSONObject, isWindows: Boolean): AvailableUpdate? {
        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return null
        if (!root.has("tag_name") || root.isNull("tag_name")) return null
        val tag = root.optString("tag_name").trim()
        val version = parseStableTag(tag) ?: return null
        val assets = parseAssets(root.optJSONArray("assets"))
        val linuxDownload = selectLinuxDownload(assets, version)
        val windowsDownload = selectWindowsDownload(assets, version)
        // Linux keeps requiring a Linux package. Windows reports a newer release
        // when it carries either desktop package, but only ever links the MSI.
        val hasPackage = if (isWindows) {
            windowsDownload != null || linuxDownload != null
        } else {
            linuxDownload != null
        }
        if (!hasPackage) return null
        val download = if (isWindows) windowsDownload else linuxDownload
        val html = if (!root.isNull("html_url")) root.optString("html_url").trim() else ""
        val releasePageUrl = html.takeIf { it.startsWith("https://") } ?: (RELEASE_TAG_BASE + tag)
        val notes = if (root.isNull("body")) "" else root.optString("body")
        return AvailableUpdate(
            version = version,
            tag = tag,
            notes = notes,
            releasePageUrl = releasePageUrl,
            download = download
        )
    }

    private fun parseAssets(array: JSONArray?): List<UpdateAsset> {
        if (array == null) return emptyList()
        val out = mutableListOf<UpdateAsset>()
        for (i in 0 until array.length()) {
            val asset = array.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val url = if (asset.isNull("browser_download_url")) "" else asset.optString("browser_download_url").trim()
            if (name.isEmpty() || url.isEmpty()) continue
            out += UpdateAsset(name, url, asset.optLong("size"))
        }
        return out
    }

    /**
     * Normalises a stable version tag (`v1.2.3`) to `1.2.3`. Tags with suffixes
     * (`v1.2.3-beta`, `v1.2.3-macos`), non-version tags (`packs-v2`) and
     * malformed versions return null.
     */
    fun parseStableTag(tag: String): String? {
        val match = TAG_PATTERN.matchEntire(tag.trim()) ?: return null
        val parts = mutableListOf(match.groupValues[1], match.groupValues[2])
        val patch = match.groupValues[3]
        if (patch.isNotEmpty()) parts += patch
        return parts.joinToString(".")
    }

    /**
     * Picks a Linux package from a release's assets: prefer one whose name
     * matches [version], then AppImage, .deb, .rpm or tarball in that order.
     */
    fun selectLinuxDownload(assets: List<UpdateAsset>, version: String): UpdateAsset? {
        val cleanVersion = version.trim().removePrefix("v").removePrefix("V")
        val candidates = assets.filter { asset ->
            val lower = asset.name.lowercase()
            asset.url.startsWith("https://") &&
                !lower.contains("-core") &&
                LINUX_EXTENSIONS.any { lower.endsWith(it) }
        }
        if (candidates.isEmpty()) return null
        val matching = if (cleanVersion.isBlank()) {
            emptyList()
        } else {
            candidates.filter { it.name.contains(cleanVersion) }
        }
        val pool = if (matching.isNotEmpty()) matching else candidates
        return pool.sortedBy { asset ->
            LINUX_EXTENSIONS.indexOfFirst { asset.name.lowercase().endsWith(it) }
        }.firstOrNull()
    }

    /**
     * Picks the Windows preview MSI from a release's assets: prefer one whose
     * name matches [version], then any `.msi`. HTTPS only, matching
     * [selectLinuxDownload].
     */
    fun selectWindowsDownload(assets: List<UpdateAsset>, version: String): UpdateAsset? {
        val cleanVersion = version.trim().removePrefix("v").removePrefix("V")
        val candidates = assets.filter { asset ->
            asset.url.startsWith("https://") && asset.name.lowercase().endsWith(".msi")
        }
        if (candidates.isEmpty()) return null
        val matching = if (cleanVersion.isBlank()) {
            emptyList()
        } else {
            candidates.filter { it.name.contains(cleanVersion) }
        }
        return (if (matching.isNotEmpty()) matching else candidates).sortedBy { it.name }.firstOrNull()
    }

    /**
     * Plain hint under an available update. Releases carry Linux packages and a
     * Windows preview MSI; the check only links to the release page (and the
     * package for this platform) and never installs updates on any platform.
     * [windowsMsi] says whether this release attached the Windows MSI.
     */
    fun installHint(isWindows: Boolean, windowsMsi: Boolean = true): String =
        if (isWindows) {
            val msiNote = if (windowsMsi) {
                DesktopStrings.text(DesktopStringKeys.desktop_update_install_msi_present)
            } else {
                DesktopStrings.text(DesktopStringKeys.desktop_update_install_msi_missing)
            }
            DesktopStrings.text(DesktopStringKeys.desktop_update_install_windows, msiNote)
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_update_install_linux)
        }

    /** Label for the download link in the Updates card. */
    fun downloadLabel(asset: UpdateAsset, isWindows: Boolean): String =
        if (isWindows) {
            DesktopStrings.text(DesktopStringKeys.desktop_update_download_msi)
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_update_download_asset, asset.name)
        }

    /** True when [candidate] is a newer semver than [current]; invalid tags are never newer. */
    fun isNewer(candidate: String, current: String): Boolean {
        val next = parseVersion(candidate) ?: return false
        val now = parseVersion(current) ?: return false
        return next > now
    }

    /** Semver comparison: -1, 0 or 1, or null when either value is not a version. */
    fun compareVersions(candidate: String, current: String): Int? {
        val next = parseVersion(candidate) ?: return null
        val now = parseVersion(current) ?: return null
        return next.compareTo(now)
    }

    fun parseVersion(value: String): SemVer? {
        val match = VERSION_PATTERN.matchEntire(value.trim()) ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val prerelease = match.groupValues[4]
            .takeIf { it.isNotEmpty() }
            ?.split('.')
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
            ?: emptyList()
        return SemVer(
            major = match.groupValues[1].toIntOrNull() ?: return null,
            minor = match.groupValues[2].toIntOrNull() ?: return null,
            patch = patch,
            prerelease = prerelease
        )
    }
}

/** Semver core + prerelease ordering; build metadata is ignored. */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: List<String> = emptyList()
) : Comparable<SemVer> {
    val isPrerelease: Boolean get() = prerelease.isNotEmpty()

    override fun compareTo(other: SemVer): Int {
        major.compareTo(other.major).let { if (it != 0) return it }
        minor.compareTo(other.minor).let { if (it != 0) return it }
        patch.compareTo(other.patch).let { if (it != 0) return it }
        if (prerelease.isEmpty() && other.prerelease.isNotEmpty()) return 1
        if (prerelease.isNotEmpty() && other.prerelease.isEmpty()) return -1
        val count = maxOf(prerelease.size, other.prerelease.size)
        for (i in 0 until count) {
            val left = prerelease.getOrNull(i) ?: return -1
            val right = other.prerelease.getOrNull(i) ?: return 1
            val leftNumber = left.toIntOrNull()
            val rightNumber = right.toIntOrNull()
            val cmp = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}
