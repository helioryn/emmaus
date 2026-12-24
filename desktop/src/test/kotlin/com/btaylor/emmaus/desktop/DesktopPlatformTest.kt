package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.UrlPolicy
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopPlatformTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-platform-test").toFile().also { tempDirs += it }

    @Test
    fun osNameMappingCoversLinuxWindowsAndMac() {
        assertEquals(DesktopPlatform.Os.LINUX, DesktopPlatform.os("Linux"))
        assertEquals(DesktopPlatform.Os.LINUX, DesktopPlatform.os("linux"))
        assertEquals(DesktopPlatform.Os.WINDOWS, DesktopPlatform.os("Windows 11"))
        assertEquals(DesktopPlatform.Os.WINDOWS, DesktopPlatform.os("Windows 10"))
        assertEquals(DesktopPlatform.Os.WINDOWS, DesktopPlatform.os("windows"))
        assertEquals(DesktopPlatform.Os.MACOS, DesktopPlatform.os("Mac OS X"))
        assertEquals(DesktopPlatform.Os.MACOS, DesktopPlatform.os("macOS"))
        assertEquals(DesktopPlatform.Os.MACOS, DesktopPlatform.os("Darwin"))
        // Unknown names stay on the original Linux behaviour.
        assertEquals(DesktopPlatform.Os.LINUX, DesktopPlatform.os("FreeBSD"))
        assertFalse(DesktopPlatform.isWindows("Linux"))
        assertTrue(DesktopPlatform.isWindows("Windows 11"))
    }

    @Test
    fun appDataDirectoryIsUnchangedOnLinux() {
        val home = tempDir()
        val dir = DesktopPlatform.appDataDirectory(
            osName = "Linux",
            env = mapOf("LOCALAPPDATA" to "/should/not/be/used"),
            home = home
        )
        assertEquals(File(home, ".local/share/Emmaus"), dir)
        assertEquals(File(home, ".local/share/emmaus"), DesktopPlatform.linuxLegacyAppDataDirectory(home))
    }

    @Test
    fun appDataDirectoryUsesLocalAppDataOnWindows() {
        val home = tempDir()
        val localAppData = tempDir()
        val dir = DesktopPlatform.appDataDirectory(
            osName = "Windows 11",
            env = mapOf("LOCALAPPDATA" to localAppData.path),
            home = home
        )
        assertEquals(File(localAppData, "Emmaus"), dir)
    }

    @Test
    fun appDataDirectoryFallsBackToHomeAppDataLocalOnWindows() {
        val home = tempDir()
        val expected = File(File(File(home, "AppData"), "Local"), "Emmaus")
        assertEquals(expected, DesktopPlatform.appDataDirectory("Windows 10", emptyMap(), home))
        assertEquals(
            expected,
            DesktopPlatform.appDataDirectory("Windows 10", mapOf("LOCALAPPDATA" to "   "), home)
        )
    }

    @Test
    fun appDataDirectoryUsesApplicationSupportOnMac() {
        val home = tempDir()
        val dir = DesktopPlatform.appDataDirectory(
            osName = "Mac OS X",
            env = mapOf("LOCALAPPDATA" to "/should/not/be/used"),
            home = home
        )
        assertEquals(File(home, "Library/Application Support/Emmaus"), dir)
    }

    @Test
    fun platformLabelsAndPreviewNames() {
        assertEquals("Linux", DesktopPlatform.platformName("Linux"))
        assertEquals("Windows", DesktopPlatform.platformName("Windows 11"))
        assertEquals("macOS", DesktopPlatform.platformName("Mac OS X"))
        assertEquals("Linux preview", DesktopPlatform.previewLabel("Linux"))
        assertEquals("Windows preview", DesktopPlatform.previewLabel("Windows 11"))
        assertEquals("macOS preview", DesktopPlatform.previewLabel("Mac OS X"))
    }

    @Test
    fun storesResolveTheirDefaultFilesPerPlatform() {
        val home = tempDir()
        val localAppData = tempDir()
        val winEnv = mapOf("LOCALAPPDATA" to localAppData.path)

        assertEquals(
            File(File(home, ".local/share/Emmaus"), "packs"),
            DesktopPackStore.defaultDirectory(home, "Linux", emptyMap())
        )
        assertEquals(
            File(home, ".local/share/Emmaus/user.json"),
            DesktopUserStore.defaultFile("Linux", emptyMap(), home)
        )
        assertEquals(
            File(File(localAppData, "Emmaus"), "packs"),
            DesktopPackStore.defaultDirectory(home, "Windows 11", winEnv)
        )
        assertEquals(
            File(File(localAppData, "Emmaus"), "user.json"),
            DesktopUserStore.defaultFile("Windows 11", winEnv, home)
        )
        assertEquals(
            File(File(File(home, "AppData"), "Local"), "Emmaus/packs"),
            DesktopPackStore.defaultDirectory(home, "Windows 11", emptyMap())
        )
        assertEquals(
            File(File(File(home, "AppData"), "Local"), "Emmaus/user.json"),
            DesktopUserStore.defaultFile("Windows 11", emptyMap(), home)
        )
        assertEquals(
            File(home, "Library/Application Support/Emmaus/packs"),
            DesktopPackStore.defaultDirectory(home, "Mac OS X", emptyMap())
        )
        assertEquals(
            File(home, "Library/Application Support/Emmaus/user.json"),
            DesktopUserStore.defaultFile("Mac OS X", emptyMap(), home)
        )
    }

    @Test
    fun linkFallbackCommandsArePlatformSpecific() {
        assertEquals(
            listOf("xdg-open", "https://helioryn.com/emmaus"),
            DesktopLinks.browserCommand("https://helioryn.com/emmaus", "Linux")
        )
        assertEquals(
            listOf("rundll32", "url.dll,FileProtocolHandler", "https://helioryn.com/emmaus"),
            DesktopLinks.browserCommand("https://helioryn.com/emmaus", "Windows 11")
        )
        assertEquals(
            listOf("open", "https://helioryn.com/emmaus"),
            DesktopLinks.browserCommand("https://helioryn.com/emmaus", "Mac OS X")
        )

        val folder = File(tempDir(), "exports")
        assertEquals(
            listOf("xdg-open", folder.absolutePath),
            DesktopLinks.folderCommand(folder, "Linux")
        )
        assertEquals(
            listOf("explorer.exe", folder.absolutePath),
            DesktopLinks.folderCommand(folder, "Windows 11")
        )
        assertEquals(
            listOf("open", folder.absolutePath),
            DesktopLinks.folderCommand(folder, "Mac OS X")
        )
    }

    @Test
    fun urlPolicyAllowsOnlyHttpsWithAHost() {
        assertTrue(UrlPolicy.isAllowed("https://helioryn.com/emmaus"))
        assertTrue(UrlPolicy.isAllowed("  https://biblehub.com/john/3-16.htm  "))

        for (bad in listOf(
            "",
            "   ",
            "http://helioryn.com/emmaus",
            "file:///etc/passwd",
            "javascript:alert(1)",
            "mailto:hello@example.com",
            "emmaus://open",
            "https://",
            "https:///path",
            "/relative/path",
            "https://exa mple.com",
            "https://example.com/a\nb"
        )) {
            assertFalse(UrlPolicy.isAllowed(bad), "should reject '$bad'")
        }
        assertFalse(DesktopLinks.openUrl("file:///etc/passwd"))
        assertFalse(DesktopLinks.openUrl("javascript:alert(1)"))
        assertFalse(DesktopLinks.openUrl("mailto:test@example.com"))
        assertFalse(DesktopLinks.openUrl("http://helioryn.com"))
    }

    @Test
    fun updateInstallHintIsHonestOnWindows() {
        val linuxHint = DesktopUpdates.installHint(isWindows = false)
        assertTrue(linuxHint.contains("Download the package for your Linux distribution"))
        val windowsHint = DesktopUpdates.installHint(isWindows = true)
        assertTrue(windowsHint.contains("Windows preview MSI"))
        assertTrue(windowsHint.contains("GitHub Releases"))
        assertTrue(windowsHint.contains("no in-app update install"))
        assertFalse(windowsHint.contains("Linux"))
        assertFalse(windowsHint.contains("not published"))
        assertFalse(windowsHint.contains("Download the package for your Linux"))

        val noMsiHint = DesktopUpdates.installHint(isWindows = true, windowsMsi = false)
        assertTrue(noMsiHint.contains("no Windows preview MSI"))
        assertTrue(noMsiHint.contains("GitHub Releases"))
        assertTrue(noMsiHint.contains("no in-app update install"))
        assertFalse(noMsiHint.contains("Linux"))
    }
}
