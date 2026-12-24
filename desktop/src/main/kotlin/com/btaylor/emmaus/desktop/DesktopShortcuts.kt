package com.btaylor.emmaus.desktop

/**
 * The Linux menu bar, keyboard shortcuts and window-title model, kept pure so
 * the mapping, parsing and conflict rules can be unit-tested without launching
 * the UI.
 */
data class DesktopKeyChord(
    val key: String,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
    val meta: Boolean = false
) {
    /** Human-readable Linux label, e.g. `Ctrl+F`, `Alt+Left`, `F1`. */
    fun label(): String {
        val parts = buildList {
            if (ctrl) add("Ctrl")
            if (alt) add("Alt")
            if (shift) add("Shift")
            if (meta) add("Meta")
            add(
                when (key) {
                    "COMMA" -> ","
                    "ARROW_LEFT" -> "Left"
                    "ARROW_RIGHT" -> "Right"
                    "ARROW_UP" -> "Up"
                    "ARROW_DOWN" -> "Down"
                    else -> key
                }
            )
        }
        return parts.joinToString("+")
    }
}

enum class DesktopMenuAction(val labelKey: String) {
    NAV_HOME(DesktopStringKeys.app_tab_home),
    NAV_READ(DesktopStringKeys.app_tab_read),
    NAV_STUDY(DesktopStringKeys.desktop_nav_study),
    NAV_GUIDES(DesktopStringKeys.desktop_nav_chapter_guides),
    NAV_SEARCH(DesktopStringKeys.app_tab_search),
    NAV_NOTES(DesktopStringKeys.notebook_title),
    NAV_DICTIONARY(DesktopStringKeys.dictionary_title),
    NAV_TOPICS(DesktopStringKeys.topics_title),
    NAV_PACKS(DesktopStringKeys.library_packs_title),
    NAV_PLANS(DesktopStringKeys.library_plans_title),
    NAV_SERMONS(DesktopStringKeys.library_sermons_title),
    NAV_SERMON_NOTES(DesktopStringKeys.sermon_notes_title),
    NAV_MEMORY(DesktopStringKeys.desktop_nav_memory),
    NAV_JOURNEY(DesktopStringKeys.library_journey_title),
    NAV_FOLLOW(DesktopStringKeys.library_follow_title),
    NAV_SETTINGS(DesktopStringKeys.desktop_menu_settings),
    NAV_ABOUT(DesktopStringKeys.settings_section_about),
    GO_TO_REFERENCE(DesktopStringKeys.desktop_menu_go_to_reference),
    HISTORY_BACK(DesktopStringKeys.common_action_back),
    HISTORY_FORWARD(DesktopStringKeys.reader_forward),
    TOGGLE_READ_ALOUD(DesktopStringKeys.common_action_read_aloud),
    WELCOME_TOUR(DesktopStringKeys.desktop_menu_welcome_tour),
    CHECK_UPDATES(DesktopStringKeys.desktop_menu_check_updates),
    OPEN_REPOSITORY(DesktopStringKeys.desktop_menu_source_repository),
    OPEN_LICENCE(DesktopStringKeys.desktop_menu_licence),
    QUIT(DesktopStringKeys.desktop_menu_quit);

    val label: String
        get() = DesktopStrings.text(labelKey)
}

data class DesktopShortcut(
    val action: DesktopMenuAction,
    val chord: DesktopKeyChord
)

enum class DesktopShortcutConflictKind { CHORD, ACTION }

data class DesktopShortcutConflict(
    val kind: DesktopShortcutConflictKind,
    val first: DesktopShortcut,
    val second: DesktopShortcut
)

object DesktopShortcuts {
    /**
     * Documented Linux shortcut set. Never uses plain letters or the standard
     * text-editing chords (Ctrl+C/V/X/A/Z) so typing in fields keeps working.
     */
    val all: List<DesktopShortcut> = listOf(
        shortcut(DesktopMenuAction.NAV_HOME, "Ctrl+1"),
        shortcut(DesktopMenuAction.NAV_READ, "Ctrl+2"),
        shortcut(DesktopMenuAction.NAV_SEARCH, "Ctrl+F"),
        shortcut(DesktopMenuAction.NAV_NOTES, "Ctrl+3"),
        shortcut(DesktopMenuAction.NAV_JOURNEY, "Ctrl+4"),
        shortcut(DesktopMenuAction.NAV_FOLLOW, "Ctrl+5"),
        shortcut(DesktopMenuAction.NAV_PLANS, "Ctrl+6"),
        shortcut(DesktopMenuAction.NAV_SERMONS, "Ctrl+7"),
        shortcut(DesktopMenuAction.NAV_PACKS, "Ctrl+8"),
        shortcut(DesktopMenuAction.NAV_MEMORY, "Ctrl+9"),
        shortcut(DesktopMenuAction.NAV_SETTINGS, "Ctrl+,"),
        shortcut(DesktopMenuAction.NAV_ABOUT, "F1"),
        shortcut(DesktopMenuAction.GO_TO_REFERENCE, "Ctrl+G"),
        shortcut(DesktopMenuAction.HISTORY_BACK, "Alt+Left"),
        shortcut(DesktopMenuAction.HISTORY_FORWARD, "Alt+Right"),
        shortcut(DesktopMenuAction.TOGGLE_READ_ALOUD, "Ctrl+R"),
        shortcut(DesktopMenuAction.QUIT, "Ctrl+Q")
    )

    private fun shortcut(action: DesktopMenuAction, raw: String): DesktopShortcut {
        val chord = requireNotNull(parseChord(raw)) { "Invalid built-in shortcut: $raw" }
        return DesktopShortcut(action, chord)
    }

    /** Parses labels like `Ctrl+F`, `Ctrl+,`, `Alt+Left` and `F1`. */
    fun parseChord(raw: String): DesktopKeyChord? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split("+").map { it.trim() }
        if (parts.isEmpty() || parts.any { it.isEmpty() }) return null
        var ctrl = false
        var alt = false
        var shift = false
        var meta = false
        val seenModifiers = mutableSetOf<String>()
        for (i in 0 until parts.lastIndex) {
            val modifier = when (parts[i].lowercase()) {
                "ctrl", "control" -> "ctrl"
                "alt", "option" -> "alt"
                "shift" -> "shift"
                "meta", "cmd", "command", "super" -> "meta"
                else -> return null
            }
            if (!seenModifiers.add(modifier)) return null
            when (modifier) {
                "ctrl" -> ctrl = true
                "alt" -> alt = true
                "shift" -> shift = true
                "meta" -> meta = true
            }
        }
        val key = normalizeKey(parts.last()) ?: return null
        return DesktopKeyChord(key = key, ctrl = ctrl, alt = alt, shift = shift, meta = meta)
    }

    fun normalizeKey(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value == ",") return "COMMA"
        val upper = value.uppercase()
        if (upper == "COMMA") return "COMMA"
        if (upper.length == 1 && (upper[0] in 'A'..'Z' || upper[0] in '0'..'9')) return upper
        when (upper) {
            "LEFT", "ARROW_LEFT", "ARROWLEFT" -> return "ARROW_LEFT"
            "RIGHT", "ARROW_RIGHT", "ARROWRIGHT" -> return "ARROW_RIGHT"
            "UP", "ARROW_UP", "ARROWUP" -> return "ARROW_UP"
            "DOWN", "ARROW_DOWN", "ARROWDOWN" -> return "ARROW_DOWN"
        }
        if (upper.length in 2..3 && upper[0] == 'F') {
            val number = upper.drop(1).toIntOrNull()
            if (number != null && number in 1..12) return "F$number"
        }
        return null
    }

    fun chordFor(action: DesktopMenuAction): DesktopKeyChord? =
        all.firstOrNull { it.action == action }?.chord

    internal fun labelFor(action: DesktopMenuAction): String? = chordFor(action)?.label()

    fun shortcutFor(action: DesktopMenuAction): DesktopShortcut? =
        all.firstOrNull { it.action == action }

    /**
     * Resolves a key press to a shortcut. Only exact modifier matches count, so
     * Ctrl+Shift+F is not treated as Ctrl+F.
     */
    fun actionFor(
        key: String,
        ctrl: Boolean = false,
        alt: Boolean = false,
        shift: Boolean = false,
        meta: Boolean = false
    ): DesktopMenuAction? {
        val normalized = normalizeKey(key) ?: return null
        val chord = DesktopKeyChord(normalized, ctrl = ctrl, alt = alt, shift = shift, meta = meta)
        return all.firstOrNull { it.chord == chord }?.action
    }

    /** True for key combos owned by basic text editing; these are never bound. */
    fun isTextEditingChord(chord: DesktopKeyChord): Boolean {
        if (!chord.ctrl || chord.alt || chord.shift || chord.meta) return false
        return chord.key in setOf("A", "C", "V", "X", "Z", "Y")
    }

    fun findConflicts(shortcuts: List<DesktopShortcut>): List<DesktopShortcutConflict> {
        val conflicts = mutableListOf<DesktopShortcutConflict>()
        for (i in shortcuts.indices) {
            for (j in i + 1 until shortcuts.size) {
                val first = shortcuts[i]
                val second = shortcuts[j]
                if (first.chord == second.chord) {
                    conflicts += DesktopShortcutConflict(DesktopShortcutConflictKind.CHORD, first, second)
                }
                if (first.action == second.action) {
                    conflicts += DesktopShortcutConflict(DesktopShortcutConflictKind.ACTION, first, second)
                }
            }
        }
        return conflicts
    }

    fun conflicts(): List<DesktopShortcutConflict> = findConflicts(all)

    /** Shortcuts displayed in Help/About, in menu-friendly order. */
    fun helpEntries(): List<DesktopShortcut> = all
}

enum class DesktopMenuId { FILE, NAVIGATE, GO, READING, HELP }

sealed interface DesktopMenuEntry

data class DesktopMenuItem(val action: DesktopMenuAction) : DesktopMenuEntry

data object DesktopMenuSeparator : DesktopMenuEntry

data class DesktopMenu(
    val id: DesktopMenuId,
    val titleKey: String,
    val mnemonic: Char,
    val entries: List<DesktopMenuEntry>
) {
    val title: String get() = DesktopStrings.text(titleKey)
}

data class DesktopMenuState(
    val libraryReady: Boolean,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val chapterLoaded: Boolean = false,
    val speaking: Boolean = false,
    val checkingUpdates: Boolean = false
)

object DesktopMenuModel {
    val menus: List<DesktopMenu> = listOf(
        DesktopMenu(
            id = DesktopMenuId.FILE,
            titleKey = DesktopStringKeys.desktop_menu_file,
            mnemonic = 'F',
            entries = listOf(
                DesktopMenuItem(DesktopMenuAction.NAV_SETTINGS),
                DesktopMenuItem(DesktopMenuAction.NAV_ABOUT),
                DesktopMenuSeparator,
                DesktopMenuItem(DesktopMenuAction.QUIT)
            )
        ),
        DesktopMenu(
            id = DesktopMenuId.NAVIGATE,
            titleKey = DesktopStringKeys.desktop_menu_navigate,
            mnemonic = 'N',
            entries = listOf(
                DesktopMenuItem(DesktopMenuAction.NAV_HOME),
                DesktopMenuItem(DesktopMenuAction.NAV_READ),
                DesktopMenuItem(DesktopMenuAction.NAV_STUDY),
                DesktopMenuItem(DesktopMenuAction.NAV_GUIDES),
                DesktopMenuItem(DesktopMenuAction.NAV_SEARCH),
                DesktopMenuItem(DesktopMenuAction.NAV_NOTES),
                DesktopMenuSeparator,
                DesktopMenuItem(DesktopMenuAction.NAV_JOURNEY),
                DesktopMenuItem(DesktopMenuAction.NAV_FOLLOW),
                DesktopMenuSeparator,
                DesktopMenuItem(DesktopMenuAction.NAV_PLANS),
                DesktopMenuItem(DesktopMenuAction.NAV_SERMONS),
                DesktopMenuItem(DesktopMenuAction.NAV_SERMON_NOTES),
                DesktopMenuItem(DesktopMenuAction.NAV_MEMORY),
                DesktopMenuItem(DesktopMenuAction.NAV_PACKS),
                DesktopMenuSeparator,
                DesktopMenuItem(DesktopMenuAction.NAV_DICTIONARY),
                DesktopMenuItem(DesktopMenuAction.NAV_TOPICS)
            )
        ),
        DesktopMenu(
            id = DesktopMenuId.GO,
            titleKey = DesktopStringKeys.desktop_menu_go,
            mnemonic = 'G',
            entries = listOf(
                DesktopMenuItem(DesktopMenuAction.GO_TO_REFERENCE),
                DesktopMenuSeparator,
                DesktopMenuItem(DesktopMenuAction.HISTORY_BACK),
                DesktopMenuItem(DesktopMenuAction.HISTORY_FORWARD)
            )
        ),
        DesktopMenu(
            id = DesktopMenuId.READING,
            titleKey = DesktopStringKeys.desktop_menu_reading,
            mnemonic = 'R',
            entries = listOf(
                DesktopMenuItem(DesktopMenuAction.TOGGLE_READ_ALOUD)
            )
        ),
        DesktopMenu(
            id = DesktopMenuId.HELP,
            titleKey = DesktopStringKeys.desktop_menu_help,
            mnemonic = 'H',
            entries = listOf(
                DesktopMenuItem(DesktopMenuAction.WELCOME_TOUR),
                DesktopMenuItem(DesktopMenuAction.CHECK_UPDATES),
                DesktopMenuSeparator,
                DesktopMenuItem(DesktopMenuAction.OPEN_REPOSITORY),
                DesktopMenuItem(DesktopMenuAction.OPEN_LICENCE)
            )
        )
    )

    val actions: List<DesktopMenuAction> = menus.flatMap { menu ->
        menu.entries.filterIsInstance<DesktopMenuItem>().map { it.action }
    }

    fun menuFor(action: DesktopMenuAction): DesktopMenu? =
        menus.firstOrNull { menu -> menu.entries.any { it is DesktopMenuItem && it.action == action } }

    internal fun labelFor(
        action: DesktopMenuAction,
        speaking: Boolean,
        strings: DesktopStringsState = DesktopStrings.state
    ): String =
        if (action == DesktopMenuAction.TOGGLE_READ_ALOUD) {
            if (speaking) {
                strings.text(DesktopStringKeys.desktop_menu_stop_reading)
            } else {
                strings.text(DesktopStringKeys.common_action_read_aloud)
            }
        } else {
            strings.text(action.labelKey)
        }

    /** Static label used in shortcut references; the menu itself says Read aloud/Stop reading. */
    internal fun shortcutListLabelFor(
        action: DesktopMenuAction,
        strings: DesktopStringsState = DesktopStrings.state
    ): String =
        if (action == DesktopMenuAction.TOGGLE_READ_ALOUD) {
            strings.text(DesktopStringKeys.desktop_menu_read_aloud_pair)
        } else {
            strings.text(action.labelKey)
        }

    fun isEnabled(action: DesktopMenuAction, state: DesktopMenuState): Boolean {
        if (!state.libraryReady) return false
        return when (action) {
            DesktopMenuAction.HISTORY_BACK -> state.canGoBack
            DesktopMenuAction.HISTORY_FORWARD -> state.canGoForward
            DesktopMenuAction.TOGGLE_READ_ALOUD -> state.chapterLoaded || state.speaking
            DesktopMenuAction.CHECK_UPDATES -> !state.checkingUpdates
            else -> true
        }
    }
}

object DesktopWindowTitle {
    internal fun title(
        screen: String,
        version: String,
        strings: DesktopStringsState = DesktopStrings.state
    ): String = strings.text(DesktopStringKeys.desktop_window_title, screen, version)

    internal fun firstRun(version: String, strings: DesktopStringsState = DesktopStrings.state): String =
        title(strings.text(DesktopStringKeys.desktop_window_welcome), version, strings)

    internal fun welcomeTour(version: String, strings: DesktopStringsState = DesktopStrings.state): String =
        title(strings.text(DesktopStringKeys.desktop_window_welcome_tour), version, strings)

    internal fun opening(version: String, strings: DesktopStringsState = DesktopStrings.state): String =
        title(strings.text(DesktopStringKeys.desktop_window_opening), version, strings)

    internal fun libraryError(version: String, strings: DesktopStringsState = DesktopStrings.state): String =
        title(strings.text(DesktopStringKeys.desktop_window_library_error), version, strings)
}
