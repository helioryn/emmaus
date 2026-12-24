package com.btaylor.emmaus.desktop

import java.io.File
import java.net.ConnectException
import java.net.UnknownHostException
import java.net.http.HttpTimeoutException
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopUpdatesTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempStore(): DesktopUserStore {
        val dir = Files.createTempDirectory("emmaus-desktop-updates-test").toFile().also { tempDirs += it }
        return DesktopUserStore(File(dir, "user.json"))
    }

    private class FakeClient(
        private val handler: (String, Map<String, String>) -> UpdateHttpResponse
    ) : UpdateHttpClient {
        var lastUrl: String? = null
        var lastHeaders: Map<String, String>? = null

        override fun get(url: String, headers: Map<String, String>): UpdateHttpResponse {
            lastUrl = url
            lastHeaders = headers
            return handler(url, headers)
        }
    }

    // --- version comparison ---

    @Test
    fun comparesSemverNewerOlderEqualAndPrerelease() {
        assertTrue(DesktopUpdates.isNewer("1.4.1", "1.4.0"))
        assertTrue(DesktopUpdates.isNewer("1.10.0", "1.9.9"))
        assertTrue(DesktopUpdates.isNewer("2.0", "1.99.99"))
        assertTrue(DesktopUpdates.isNewer("V1.2.3", "1.1.3"))
        assertTrue(DesktopUpdates.isNewer("v1.2.3", "1.1.3"))
        assertFalse(DesktopUpdates.isNewer("1.4.1", "1.4.1"))
        assertFalse(DesktopUpdates.isNewer("1.4.0", "1.4.1"))

        assertTrue(DesktopUpdates.isNewer("1.1.3", "1.1.3-rc.1"))
        assertFalse(DesktopUpdates.isNewer("1.1.3-rc.1", "1.1.3"))
        assertTrue(DesktopUpdates.isNewer("1.1.4-rc.1", "1.1.3"))
        assertTrue(DesktopUpdates.isNewer("1.1.3-alpha.beta", "1.1.3-alpha.1"))
        assertTrue(DesktopUpdates.isNewer("1.1.3-alpha.10", "1.1.3-alpha.2"))
        assertTrue(DesktopUpdates.isNewer("1.1.3-rc.1", "1.1.3-beta.2"))
        assertFalse(DesktopUpdates.isNewer("1.1.3-rc.1", "1.1.3-rc.1"))
        assertEquals(0, DesktopUpdates.compareVersions("1.1.3+build.5", "v1.1.3"))
        assertEquals(1, DesktopUpdates.compareVersions("2.0.0", "1.9.9"))
        assertEquals(-1, DesktopUpdates.compareVersions("1.9.9", "2.0.0"))
    }

    @Test
    fun weirdOrInvalidVersionsAreNeverNewer() {
        for (weird in listOf(
            "packs-v2", "latest", "v1", "v1.2.x", "1.1.3.4", "", "  ",
            "release-1.2.3", "1.2.3-"
        )) {
            assertFalse(DesktopUpdates.isNewer(weird, "1.1.3"), "expected $weird not to be newer")
        }
        assertNull(DesktopUpdates.parseStableTag("v1.5.0-macos"))
        assertNull(DesktopUpdates.parseStableTag("v1.5.0-android"))
        assertNull(DesktopUpdates.parseStableTag("packs-v2"))
        assertNull(DesktopUpdates.compareVersions("packs-v2", "1.1.3"))
        assertFalse(DesktopUpdates.isNewer("1.2.3", "not-a-version"))
        assertFalse(DesktopUpdates.isNewer("", ""))
    }

    // --- release parsing and filtering ---

    private val v150Json = """
        {
          "tag_name": "v1.5.0",
          "html_url": "https://github.com/helioryn/emmaus/releases/tag/v1.5.0",
          "body": "Changes in this release",
          "draft": false,
          "prerelease": false,
          "assets": [
            {"name":"Emmaus-1.5.0.dmg","size":10,"browser_download_url":"https://example.test/Emmaus-1.5.0.dmg"},
            {"name":"Emmaus-1.5.0.apk","size":10,"browser_download_url":"https://example.test/Emmaus-1.5.0.apk"},
            {"name":"bible.db","size":10,"browser_download_url":"https://example.test/bible.db"},
            {"name":"emmaus_1.5.0_amd64.tar.gz","size":10,"browser_download_url":"https://example.test/emmaus_1.5.0_amd64.tar.gz"},
            {"name":"emmaus_1.5.0_x86_64.rpm","size":10,"browser_download_url":"https://example.test/emmaus_1.5.0_x86_64.rpm"},
            {"name":"emmaus_1.5.0_amd64.deb","size":10,"browser_download_url":"https://example.test/emmaus_1.5.0_amd64.deb"},
            {"name":"Emmaus-1.5.0-x86_64.AppImage","size":30,"browser_download_url":"https://example.test/Emmaus-1.5.0-x86_64.AppImage"},
            {"name":"Emmaus-1.5.0.msi","size":70,"browser_download_url":"https://example.test/Emmaus-1.5.0.msi"}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesLinuxReleaseAndSelectsTheLinuxPackage() {
        val update = DesktopUpdates.parseRelease(v150Json)
        assertNotNull(update)
        assertEquals("1.5.0", update.version)
        assertEquals("v1.5.0", update.tag)
        assertEquals("Changes in this release", update.notes)
        assertEquals("https://github.com/helioryn/emmaus/releases/tag/v1.5.0", update.releasePageUrl)
        assertEquals("Emmaus-1.5.0-x86_64.AppImage", update.download?.name)
        assertEquals("https://example.test/Emmaus-1.5.0-x86_64.AppImage", update.download?.url)
    }

    @Test
    fun ignoresNonAppDraftPrereleaseAndOtherPlatformReleases() {
        assertNull(DesktopUpdates.parseRelease("""{"tag_name":"packs-v2","assets":[{"name":"WEB.db","browser_download_url":"https://example.test/WEB.db"}]}"""))
        assertNull(DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0","draft":true,"assets":[{"name":"emmaus_1.5.0_amd64.deb","browser_download_url":"https://example.test/deb"}]}"""
        ))
        assertNull(DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0","prerelease":true,"assets":[{"name":"emmaus_1.5.0_amd64.deb","browser_download_url":"https://example.test/deb"}]}"""
        ))
        assertNull(DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0-beta.1","assets":[{"name":"emmaus_1.5.0_amd64.deb","browser_download_url":"https://example.test/deb"}]}"""
        ))
        assertNull(DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0-macos","assets":[{"name":"Emmaus-1.5.0.dmg","browser_download_url":"https://example.test/app.dmg"}]}"""
        ))
        assertNull(DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0","assets":[{"name":"Emmaus-1.5.0.apk","browser_download_url":"https://example.test/app.apk"}]}"""
        ))
        assertNull(DesktopUpdates.parseRelease("not json"))
        assertNull(DesktopUpdates.parseRelease("{}"))
    }

    @Test
    fun fallsBackToTagReleasePageWhenHtmlUrlIsMissing() {
        val update = DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0","assets":[{"name":"emmaus_1.5.0_amd64.deb","browser_download_url":"https://example.test/deb"}]}"""
        )
        assertNotNull(update)
        assertEquals("https://github.com/helioryn/emmaus/releases/tag/v1.5.0", update.releasePageUrl)
        assertEquals("emmaus_1.5.0_amd64.deb", update.download?.name)
    }

    @Test
    fun selectsDownloadByVersionThenLinuxFormatPriority() {
        val appImage = UpdateAsset("Emmaus-1.5.0-x86_64.AppImage", "https://example.test/app")
        val deb = UpdateAsset("emmaus_1.5.0_amd64.deb", "https://example.test/deb")
        val rpm = UpdateAsset("emmaus_1.5.0_x86_64.rpm", "https://example.test/rpm")
        val tarball = UpdateAsset("emmaus_1.5.0_amd64.tar.gz", "https://example.test/tar")
        val otherVersion = UpdateAsset("Emmaus-1.6.0-x86_64.AppImage", "https://example.test/next")
        val core = UpdateAsset("emmaus_1.5.0_amd64-core.deb", "https://example.test/core")
        val checksum = UpdateAsset("SHA256SUMS-1.5.0.txt", "https://example.test/sums")
        val insecure = UpdateAsset("Emmaus-1.5.0-x86_64.AppImage", "http://example.test/plain")

        assertEquals(appImage, DesktopUpdates.selectLinuxDownload(listOf(tarball, rpm, deb, appImage, core, checksum, insecure), "1.5.0"))
        assertEquals(deb, DesktopUpdates.selectLinuxDownload(listOf(tarball, rpm, deb, otherVersion), "1.5.0"))
        assertEquals(rpm, DesktopUpdates.selectLinuxDownload(listOf(tarball, rpm), "1.5.0"))
        assertEquals(tarball, DesktopUpdates.selectLinuxDownload(listOf(tarball), "1.5.0"))
        assertEquals(deb, DesktopUpdates.selectLinuxDownload(listOf(otherVersion, deb), "1.5.0"))
        assertNull(DesktopUpdates.selectLinuxDownload(listOf(core, checksum, insecure), "1.5.0"))
        assertNull(DesktopUpdates.selectLinuxDownload(emptyList(), "1.5.0"))
    }

    @Test
    fun selectsWindowsMsiByVersionAndHttpsOnly() {
        val msi150 = UpdateAsset("Emmaus-1.5.0.msi", "https://example.test/Emmaus-1.5.0.msi")
        val msi160 = UpdateAsset("Emmaus-1.6.0.msi", "https://example.test/Emmaus-1.6.0.msi")
        val deb = UpdateAsset("emmaus_1.5.0_amd64.deb", "https://example.test/deb")
        val insecure = UpdateAsset("Emmaus-1.5.0.msi", "http://example.test/plain")

        assertEquals(msi150, DesktopUpdates.selectWindowsDownload(listOf(msi160, deb, msi150), "1.5.0"))
        assertEquals(msi150, DesktopUpdates.selectWindowsDownload(listOf(msi150), "1.5.0"))
        assertNull(DesktopUpdates.selectWindowsDownload(listOf(deb, insecure), "1.5.0"))
        assertNull(DesktopUpdates.selectWindowsDownload(emptyList(), "1.5.0"))

        val linuxLabel = DesktopUpdates.downloadLabel(UpdateAsset("Emmaus-1.5.0-x86_64.AppImage", "https://example.test/app"), isWindows = false)
        assertEquals("Download Emmaus-1.5.0-x86_64.AppImage", linuxLabel)
        assertEquals("Download Windows MSI", DesktopUpdates.downloadLabel(msi150, isWindows = true))
    }

    @Test
    fun windowsUpdateStateLinksTheMsiAndNeverTheLinuxPackage() {
        val update = DesktopUpdates.parseRelease(v150Json, isWindows = true)
        assertNotNull(update)
        assertEquals("1.5.0", update.version)
        assertEquals("Emmaus-1.5.0.msi", update.download?.name)
        assertEquals("https://example.test/Emmaus-1.5.0.msi", update.download?.url)

        // Linux behaviour is unchanged: the Linux package is still selected.
        val linuxUpdate = DesktopUpdates.parseRelease(v150Json)
        assertNotNull(linuxUpdate)
        assertEquals("Emmaus-1.5.0-x86_64.AppImage", linuxUpdate.download?.name)

        // A release with only a Linux package still reports the newer version on
        // Windows, but offers no download pill: the card links the release page.
        val linuxOnly = DesktopUpdates.parseRelease(
            """{"tag_name":"v1.5.0","assets":[{"name":"emmaus_1.5.0_amd64.deb","browser_download_url":"https://example.test/deb"}]}""",
            isWindows = true
        )
        assertNotNull(linuxOnly)
        assertNull(linuxOnly.download)

        // A Windows-only MSI release is an update on Windows, not on Linux.
        val msiOnlyJson = """{"tag_name":"v1.5.0","assets":[{"name":"Emmaus-1.5.0.msi","browser_download_url":"https://example.test/Emmaus-1.5.0.msi"}]}"""
        assertEquals("Emmaus-1.5.0.msi", DesktopUpdates.parseRelease(msiOnlyJson, isWindows = true)?.download?.name)
        assertNull(DesktopUpdates.parseRelease(msiOnlyJson, isWindows = false))
    }

    @Test
    fun checkOnWindowsReportsMsiOnlyReleasesAndKeepsLinuxUnchanged() {
        val msiOnlyJson = """{"tag_name":"v1.5.0","assets":[{"name":"Emmaus-1.5.0.msi","browser_download_url":"https://example.test/Emmaus-1.5.0.msi"}]}"""
        val windowsResult = DesktopUpdates.check(
            "1.1.3",
            FakeClient { _, _ -> UpdateHttpResponse(200, msiOnlyJson) },
            isWindows = true
        )
        val available = assertIs<UpdateCheckResult.Available>(windowsResult)
        assertEquals("Emmaus-1.5.0.msi", available.update.download?.name)

        // Explicit isWindows = false: check() otherwise defaults to the host OS
        // (which is Windows on the Windows CI runner).
        val linuxResult = DesktopUpdates.check(
            "1.1.3",
            FakeClient { _, _ -> UpdateHttpResponse(200, msiOnlyJson) },
            isWindows = false
        )
        assertIs<UpdateCheckResult.UpToDate>(linuxResult)
    }

    // --- HTTP states and request shape ---

    @Test
    fun checkReportsNewerStableReleaseAndUsesReadOnlyGitHubRequest() {
        val client = FakeClient { _, _ -> UpdateHttpResponse(200, v150Json) }
        val result = DesktopUpdates.check("1.1.3", client)
        val available = assertIs<UpdateCheckResult.Available>(result)
        assertEquals("1.5.0", available.update.version)
        assertEquals("1.1.3", available.currentVersion)
        assertEquals(DesktopUpdates.RELEASES_API, client.lastUrl)
        assertEquals("Emmaus-Desktop", client.lastHeaders?.get("User-Agent"))
        assertEquals("application/vnd.github+json", client.lastHeaders?.get("Accept"))
        assertTrue(client.lastHeaders?.containsKey("X-GitHub-Api-Version") == true)
    }

    @Test
    fun checkReportsUpToDateForSameOlderAndIgnoredReleases() {
        val same = FakeClient { _, _ -> UpdateHttpResponse(200, v150Json) }
        assertIs<UpdateCheckResult.UpToDate>(DesktopUpdates.check("1.5.0", same))
        assertIs<UpdateCheckResult.UpToDate>(DesktopUpdates.check("1.6.0", same))
        assertIs<UpdateCheckResult.UpToDate>(DesktopUpdates.check("2.0.0", same))

        val packs = FakeClient { _, _ ->
            UpdateHttpResponse(200, """{"tag_name":"packs-v2","assets":[{"name":"WEB.db","browser_download_url":"https://example.test/WEB.db"}]}""")
        }
        assertIs<UpdateCheckResult.UpToDate>(DesktopUpdates.check("1.1.3", packs))

        val older = FakeClient { _, _ -> UpdateHttpResponse(200, """{"tag_name":"v1.1.2","assets":[{"name":"emmaus_1.1.2_amd64.deb","browser_download_url":"https://example.test/deb"}]}""") }
        assertIs<UpdateCheckResult.UpToDate>(DesktopUpdates.check("1.1.3", older))
    }

    @Test
    fun mapsRateLimitAndHttpErrorsToPlainMessages() {
        val rateLimited = FakeClient { _, _ ->
            UpdateHttpResponse(403, "{}", mapOf("X-RateLimit-Remaining" to "0"))
        }
        val r1 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", rateLimited))
        assertTrue(r1.message.contains("limiting", ignoreCase = true), r1.message)
        assertTrue(r1.message.contains("Try again later", ignoreCase = true), r1.message)

        val tooMany = FakeClient { _, _ -> UpdateHttpResponse(429, "{}") }
        val r2 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", tooMany))
        assertTrue(r2.message.contains("limiting", ignoreCase = true), r2.message)

        val forbidden = FakeClient { _, _ -> UpdateHttpResponse(403, "{}") }
        val r3 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", forbidden))
        assertTrue(r3.message.contains("HTTP 403"), r3.message)

        val notFound = FakeClient { _, _ -> UpdateHttpResponse(404, "{}") }
        val r4 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", notFound))
        assertTrue(r4.message.contains("No published release"), r4.message)

        val serverError = FakeClient { _, _ -> UpdateHttpResponse(500, "oops") }
        val r5 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", serverError))
        assertTrue(r5.message.contains("HTTP 500"), r5.message)

        val malformed = FakeClient { _, _ -> UpdateHttpResponse(200, "not json") }
        val r6 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", malformed))
        assertTrue(r6.message.contains("could not read", ignoreCase = true), r6.message)
    }

    @Test
    fun mapsTimeoutAndOfflineErrorsToClearMessages() {
        val timedOut = FakeClient { _, _ -> throw HttpTimeoutException("request timed out") }
        val r1 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", timedOut))
        assertTrue(r1.message.contains("timed out"), r1.message)
        assertTrue(r1.message.contains("internet connection", ignoreCase = true), r1.message)

        val offline = FakeClient { _, _ -> throw UnknownHostException("api.github.com") }
        val r2 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", offline))
        assertTrue(r2.message.contains("Could not reach GitHub"), r2.message)

        val refused = FakeClient { _, _ -> throw ConnectException("Connection refused") }
        val r3 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", refused))
        assertTrue(r3.message.contains("Could not reach GitHub"), r3.message)

        val generic = FakeClient { _, _ -> throw IllegalStateException("boom") }
        val r4 = assertIs<UpdateCheckResult.Failed>(DesktopUpdates.check("1.1.3", generic))
        assertTrue(r4.message.contains("Could not check for updates"), r4.message)
    }

    // --- daily check preference ---

    @Test
    fun autoUpdateCheckIsOffByDefaultAndRunsOnceADayWhenEnabled() {
        val store = tempStore()
        assertFalse(DesktopSettings.loadAutoUpdateCheck(store))
        assertEquals("", store.setting(DesktopSettings.KEY_AUTO_UPDATE_CHECK))
        assertFalse(DesktopSettings.shouldAutoCheckForUpdates(store, 1_000_000L))

        DesktopSettings.saveAutoUpdateCheck(store, true)
        assertEquals("1", store.setting(DesktopSettings.KEY_AUTO_UPDATE_CHECK))
        assertTrue(DesktopSettings.shouldAutoCheckForUpdates(store, 1_000_000L))

        DesktopSettings.recordUpdateCheck(store, 1_000_000L)
        assertEquals("1000000", store.setting(DesktopSettings.KEY_LAST_UPDATE_CHECK))
        assertFalse(DesktopSettings.shouldAutoCheckForUpdates(store, 1_000_000L + 86_399L))
        assertTrue(DesktopSettings.shouldAutoCheckForUpdates(store, 1_000_000L + 86_400L))
        assertTrue(DesktopSettings.shouldAutoCheckForUpdates(store, 999_999L))

        val reopened = DesktopUserStore(store.storageFile)
        assertTrue(DesktopSettings.loadAutoUpdateCheck(reopened))
        assertTrue(DesktopSettings.shouldAutoCheckForUpdates(reopened, 1_000_000L + 86_400L))

        DesktopSettings.saveAutoUpdateCheck(reopened, false)
        assertEquals("0", reopened.setting(DesktopSettings.KEY_AUTO_UPDATE_CHECK))
        assertFalse(DesktopSettings.shouldAutoCheckForUpdates(reopened, 9_999_999L))
    }

    @Test
    fun invalidLastCheckValuesFallBackToDueWhenEnabled() {
        val store = tempStore()
        DesktopSettings.saveAutoUpdateCheck(store, true)
        store.setSetting(DesktopSettings.KEY_LAST_UPDATE_CHECK, "not-a-number")
        assertTrue(DesktopSettings.shouldAutoCheckForUpdates(store, 500_000L))
        store.setSetting(DesktopSettings.KEY_LAST_UPDATE_CHECK, "-5")
        assertTrue(DesktopSettings.shouldAutoCheckForUpdates(store, 500_000L))
    }
}
