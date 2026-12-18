package com.btaylor.emmaus.desktop

import java.awt.Desktop
import java.io.File
import java.net.URI

/**
 * Opens web links and local folders with the desktop's own handler. Uses
 * `java.awt.Desktop` first and falls back to `xdg-open` on minimal Linux
 * desktops where AWT desktop integration is unavailable. Returns false instead
 * of throwing so the UI can show the address for copying.
 */
object DesktopLinks {
    fun openUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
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
            ProcessBuilder("xdg-open", clean)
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
            ProcessBuilder("xdg-open", folder.absolutePath)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            true
        }.getOrDefault(false)
    }
}
