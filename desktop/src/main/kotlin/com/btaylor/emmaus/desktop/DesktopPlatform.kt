package com.btaylor.emmaus.desktop

import java.io.File

/**
 * Small, pure platform helper for the shared Compose desktop app. Each function
 * takes the OS name, environment and home folder so the mapping can be
 * unit-tested for Linux, Windows and macOS on any host.
 */
object DesktopPlatform {
    enum class Os { LINUX, WINDOWS, MACOS }

    const val APP_DIR_NAME = "Emmaus"

    /** `os.name` of the running JVM, e.g. `Linux`, `Windows 11`, `Mac OS X`. */
    fun currentOsName(): String = System.getProperty("os.name").orEmpty()

    fun os(osName: String = currentOsName()): Os {
        val name = osName.trim().lowercase()
        return when {
            name.startsWith("windows") -> Os.WINDOWS
            name.startsWith("mac") || name.startsWith("darwin") -> Os.MACOS
            else -> Os.LINUX
        }
    }

    fun isWindows(osName: String = currentOsName()): Boolean = os(osName) == Os.WINDOWS

    /**
     * Per-user application-data directory:
     * - Linux: `~/.local/share/Emmaus` (unchanged from the first preview)
     * - Windows: `%LOCALAPPDATA%\Emmaus`, or `~/AppData/Local/Emmaus` when the
     *   environment variable is missing
     * - macOS: `~/Library/Application Support/Emmaus`
     */
    fun appDataDirectory(
        osName: String = currentOsName(),
        env: Map<String, String> = System.getenv(),
        home: File = File(System.getProperty("user.home"))
    ): File = when (os(osName)) {
        Os.WINDOWS -> {
            val localAppData = env.entries
                .firstOrNull { it.key.equals("LOCALAPPDATA", ignoreCase = true) }
                ?.value?.trim().orEmpty()
            if (localAppData.isNotEmpty()) {
                File(localAppData, APP_DIR_NAME)
            } else {
                File(File(File(home, "AppData"), "Local"), APP_DIR_NAME)
            }
        }
        Os.MACOS -> File(home, "Library/Application Support/$APP_DIR_NAME")
        Os.LINUX -> File(home, ".local/share/$APP_DIR_NAME")
    }

    /** Older Linux lowercase workaround directory still accepted when finding `bible.db`. */
    fun linuxLegacyAppDataDirectory(home: File): File = File(home, ".local/share/emmaus")

    /** Human platform name for copy such as "a personal study Bible for Linux". */
    fun platformName(osName: String = currentOsName()): String = when (os(osName)) {
        Os.WINDOWS -> "Windows"
        Os.MACOS -> "macOS"
        Os.LINUX -> "Linux"
    }

    /** Label shown beside the version, e.g. `Linux preview` or localized equivalent. */
    fun previewLabel(osName: String = currentOsName()): String =
        DesktopStrings.text(DesktopStringKeys.desktop_platform_preview, platformName(osName))
}
