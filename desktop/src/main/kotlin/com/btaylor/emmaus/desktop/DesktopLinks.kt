package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.UrlPolicy
import java.awt.Desktop
import java.io.File
import java.net.URI

/**
 * Opens web links and local folders with the desktop's own handler. Uses
 * `java.awt.Desktop` first and falls back to a platform command when AWT
 * desktop integration is unavailable: `xdg-open` on Linux, `open` on macOS,
 * `rundll32`/`explorer.exe` on Windows. Returns false instead of throwing so
 * the UI can show the address for copying.
 */
object DesktopLinks {
    /**
     * Fallback command for opening a URL in the default browser. Pure so the
     * per-platform command lines can be unit-tested without launching anything.
     */
    fun browserCommand(
        url: String,
        osName: String = DesktopPlatform.currentOsName()
    ): List<String> = when (DesktopPlatform.os(osName)) {
        DesktopPlatform.Os.WINDOWS -> listOf("rundll32", "url.dll,FileProtocolHandler", url)
        DesktopPlatform.Os.MACOS -> listOf("open", url)
        DesktopPlatform.Os.LINUX -> listOf("xdg-open", url)
    }

    /** Fallback command for opening a folder in the system file manager. */
    fun folderCommand(
        folder: File,
        osName: String = DesktopPlatform.currentOsName()
    ): List<String> = when (DesktopPlatform.os(osName)) {
        DesktopPlatform.Os.WINDOWS -> listOf("explorer.exe", folder.absolutePath)
        DesktopPlatform.Os.MACOS -> listOf("open", folder.absolutePath)
        DesktopPlatform.Os.LINUX -> listOf("xdg-open", folder.absolutePath)
    }

    fun openUrl(url: String): Boolean {
        val clean = url.trim()
        if (!UrlPolicy.isAllowed(clean)) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        val viaAwt = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (viaAwt) return true
        return runCatching {
            ProcessBuilder(browserCommand(clean))
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            true
        }.getOrDefault(false)
    }

    fun openFolder(folder: File): Boolean {
        if (!folder.exists()) return false
        val viaAwt = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(folder)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (viaAwt) return true
        return runCatching {
            ProcessBuilder(folderCommand(folder))
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            true
        }.getOrDefault(false)
    }
}
