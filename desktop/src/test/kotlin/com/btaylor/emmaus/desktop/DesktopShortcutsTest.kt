package com.btaylor.emmaus.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopShortcutsTest {
    private val ready = DesktopMenuState(libraryReady = true, chapterLoaded = true)

    @Test
    fun chordParsingNormalisesModifiersAndKeys() {
        assertEquals(
            DesktopKeyChord("F", ctrl = true),
            DesktopShortcuts.parseChord("Ctrl+F")
        )
        assertEquals(
            DesktopKeyChord("F", ctrl = true),
            DesktopShortcuts.parseChord(" control + f ")
        )
        assertEquals(
            DesktopKeyChord("COMMA", ctrl = true),
            DesktopShortcuts.parseChord("Ctrl+,")
        )
        assertEquals(
            DesktopKeyChord("ARROW_LEFT", alt = true),
            DesktopShortcuts.parseChord("Alt+Left")
        )
        assertEquals(
            DesktopKeyChord("H", ctrl = true, shift = true),
            DesktopShortcuts.parseChord("ctrl+shift+h")
        )
        assertEquals(
            DesktopKeyChord("F1"),
            DesktopShortcuts.parseChord("F1")
        )
        assertEquals("Ctrl+Shift+H", DesktopKeyChord("H", ctrl = true, shift = true).label())
        assertEquals("Alt+Left", DesktopKeyChord("ARROW_LEFT", alt = true).label())
        assertEquals("Ctrl+,", DesktopKeyChord("COMMA", ctrl = true).label())
    }

    @Test
    fun chordParsingRejectsMalformedAndUnknownShortcuts() {
        for (bad in listOf(
            "", "Ctrl+", "+F", "Ctrl+Ctrl+F", "Hyper+F", "Ctrl+Unknown",
            "Ctrl+F+", "Shift", "F13", "Ctrl+Esc"
        )) {
            assertNull(DesktopShortcuts.parseChord(bad), "should reject: $bad")
        }
    }

    @Test
    fun shortcutTableHasNoConflictsAndCoversTheDocumentedSet() {
        assertTrue(DesktopShortcuts.conflicts().isEmpty(), "shortcut table must be conflict-free")
        assertEquals(
            DesktopShortcuts.all.size,
            DesktopShortcuts.all.map { it.action }.distinct().size,
            "each action should have exactly one shortcut"
        )
        assertEquals(
            DesktopShortcuts.all.size,
            DesktopShortcuts.all.map { it.chord }.distinct().size,
            "each chord should map to exactly one action"
        )

        val expected = mapOf(
            DesktopMenuAction.NAV_HOME to "Ctrl+1",
            DesktopMenuAction.NAV_READ to "Ctrl+2",
            DesktopMenuAction.NAV_SEARCH to "Ctrl+F",
            DesktopMenuAction.NAV_NOTES to "Ctrl+3",
            DesktopMenuAction.NAV_JOURNEY to "Ctrl+4",
            DesktopMenuAction.NAV_FOLLOW to "Ctrl+5",
            DesktopMenuAction.NAV_PLANS to "Ctrl+6",
            DesktopMenuAction.NAV_SERMONS to "Ctrl+7",
            DesktopMenuAction.NAV_PACKS to "Ctrl+8",
            DesktopMenuAction.NAV_MEMORY to "Ctrl+9",
            DesktopMenuAction.NAV_SETTINGS to "Ctrl+,",
            DesktopMenuAction.NAV_ABOUT to "F1",
            DesktopMenuAction.GO_TO_REFERENCE to "Ctrl+G",
            DesktopMenuAction.HISTORY_BACK to "Alt+Left",
            DesktopMenuAction.HISTORY_FORWARD to "Alt+Right",
            DesktopMenuAction.TOGGLE_READ_ALOUD to "Ctrl+R",
            DesktopMenuAction.QUIT to "Ctrl+Q"
        )
        for ((action, label) in expected) {
            assertEquals(label, DesktopShortcuts.labelFor(action), "shortcut for $action")
        }
    }

    @Test
    fun shortcutsDoNotStealTextEditingOrPlainTyping() {
        for (key in listOf("A", "C", "V", "X", "Z", "Y")) {
            val chord = DesktopKeyChord(key, ctrl = true)
            assertTrue(DesktopShortcuts.isTextEditingChord(chord))
            assertNull(
                DesktopShortcuts.actionFor(key, ctrl = true),
                "Ctrl+$key must stay with the text field"
            )
            assertFalse(DesktopShortcuts.all.any { it.chord == chord })
        }
        for (key in listOf("F", "G", "R", "Q", "1", "2")) {
            assertNull(DesktopShortcuts.actionFor(key), "plain $key must not navigate")
        }
        // Exact modifier matching: Ctrl+Shift+F is not Ctrl+F.
        assertNull(DesktopShortcuts.actionFor("F", ctrl = true, shift = true))
        assertNull(DesktopShortcuts.actionFor("F"))
        assertEquals(DesktopMenuAction.NAV_SEARCH, DesktopShortcuts.actionFor("F", ctrl = true))
        assertEquals(DesktopMenuAction.NAV_SETTINGS, DesktopShortcuts.actionFor("COMMA", ctrl = true))
        assertEquals(DesktopMenuAction.HISTORY_BACK, DesktopShortcuts.actionFor("ARROW_LEFT", alt = true))
        assertEquals(DesktopMenuAction.HISTORY_FORWARD, DesktopShortcuts.actionFor("ARROW_RIGHT", alt = true))
        assertEquals(DesktopMenuAction.NAV_ABOUT, DesktopShortcuts.actionFor("F1"))
        assertEquals(DesktopMenuAction.GO_TO_REFERENCE, DesktopShortcuts.actionFor("g", ctrl = true))
    }

    @Test
    fun conflictRulesDetectDuplicateChordAndDuplicateAction() {
        val first = DesktopShortcut(DesktopMenuAction.NAV_HOME, DesktopKeyChord("H", ctrl = true))
        val sameChord = DesktopShortcut(DesktopMenuAction.NAV_READ, DesktopKeyChord("H", ctrl = true))
        val sameAction = DesktopShortcut(DesktopMenuAction.NAV_HOME, DesktopKeyChord("J", ctrl = true))

        val chordConflicts = DesktopShortcuts.findConflicts(listOf(first, sameChord))
        assertEquals(1, chordConflicts.size)
        assertEquals(DesktopShortcutConflictKind.CHORD, chordConflicts.single().kind)

        val actionConflicts = DesktopShortcuts.findConflicts(listOf(first, sameAction))
        assertEquals(1, actionConflicts.size)
        assertEquals(DesktopShortcutConflictKind.ACTION, actionConflicts.single().kind)
    }

    @Test
    fun composeKeyBridgeCoversEveryShortcut() {
        for (shortcut in DesktopShortcuts.all) {
            val composeKey = assertNotNull(
                DesktopKeybindings.composeKey(shortcut.chord.key),
                "no Compose Key for ${shortcut.chord.key}"
            )
            assertEquals(shortcut.chord.key, DesktopKeybindings.keyName(composeKey))
            assertNotNull(DesktopKeybindings.shortcutFor(shortcut.action))
        }
        assertNull(DesktopKeybindings.composeKey("UNKNOWN"))
    }

    @Test
    fun menuWiringMapCoversActionsExactlyOnceAndShowsShortcuts() {
        assertEquals(
            listOf(
                DesktopMenuId.FILE,
                DesktopMenuId.NAVIGATE,
                DesktopMenuId.GO,
                DesktopMenuId.READING,
                DesktopMenuId.HELP
            ),
            DesktopMenuModel.menus.map { it.id }
        )
        assertEquals(
            listOf("File", "Navigate", "Go", "Reading", "Help"),
            DesktopMenuModel.menus.map { it.title }
        )
        val actions = DesktopMenuModel.actions
        assertEquals(actions.size, actions.distinct().size, "an action should live in one menu")
        for (menu in DesktopMenuModel.menus) {
            val items = menu.entries.filterIsInstance<DesktopMenuItem>()
            assertTrue(items.isNotEmpty(), "menu ${menu.title} should not be empty")
            assertEquals(menu, DesktopMenuModel.menuFor(items.first().action))
        }
        // Every keyboard shortcut is also reachable from the menu bar.
        for (shortcut in DesktopShortcuts.all) {
            val menu = DesktopMenuModel.menuFor(shortcut.action)
            assertNotNull(menu, "${shortcut.action} missing from menu bar")
            assertTrue(
                menu.entries.any { it is DesktopMenuItem && it.action == shortcut.action }
            )
        }
        // Menus requested by the brief are present and contain the real wired actions.
        val byId = DesktopMenuModel.menus.associateBy { it.id }
        val file = byId.getValue(DesktopMenuId.FILE).entries.filterIsInstance<DesktopMenuItem>().map { it.action }
        assertTrue(DesktopMenuAction.NAV_SETTINGS in file)
        assertTrue(DesktopMenuAction.NAV_ABOUT in file)
        assertTrue(DesktopMenuAction.QUIT in file)
        val navigate = byId.getValue(DesktopMenuId.NAVIGATE).entries.filterIsInstance<DesktopMenuItem>().map { it.action }
        assertTrue(DesktopMenuAction.NAV_HOME in navigate)
        assertTrue(DesktopMenuAction.NAV_READ in navigate)
        assertTrue(DesktopMenuAction.NAV_SEARCH in navigate)
        assertTrue(DesktopMenuAction.NAV_NOTES in navigate)
        assertTrue(DesktopMenuAction.NAV_PACKS in navigate)
        assertTrue(DesktopMenuAction.NAV_PLANS in navigate)
        assertTrue(DesktopMenuAction.NAV_SERMONS in navigate)
        assertTrue(DesktopMenuAction.NAV_MEMORY in navigate)
        assertTrue(DesktopMenuAction.NAV_JOURNEY in navigate)
        assertTrue(DesktopMenuAction.NAV_FOLLOW in navigate)
        val go = byId.getValue(DesktopMenuId.GO).entries.filterIsInstance<DesktopMenuItem>().map { it.action }
        assertEquals(
            listOf(
                DesktopMenuAction.GO_TO_REFERENCE,
                DesktopMenuAction.HISTORY_BACK,
                DesktopMenuAction.HISTORY_FORWARD
            ),
            go
        )
        val reading = byId.getValue(DesktopMenuId.READING).entries.filterIsInstance<DesktopMenuItem>().map { it.action }
        assertEquals(listOf(DesktopMenuAction.TOGGLE_READ_ALOUD), reading)
        val help = byId.getValue(DesktopMenuId.HELP).entries.filterIsInstance<DesktopMenuItem>().map { it.action }
        assertTrue(DesktopMenuAction.WELCOME_TOUR in help)
        assertTrue(DesktopMenuAction.CHECK_UPDATES in help)
        assertTrue(DesktopMenuAction.OPEN_REPOSITORY in help)
        assertTrue(DesktopMenuAction.OPEN_LICENCE in help)
    }

    @Test
    fun menuLabelsAndEnabledStateFollowLibraryAndHistory() {
        assertEquals("Read aloud", DesktopMenuModel.labelFor(DesktopMenuAction.TOGGLE_READ_ALOUD, speaking = false))
        assertEquals("Stop reading", DesktopMenuModel.labelFor(DesktopMenuAction.TOGGLE_READ_ALOUD, speaking = true))
        assertEquals("Read aloud / Stop reading", DesktopMenuModel.shortcutListLabelFor(DesktopMenuAction.TOGGLE_READ_ALOUD))
        assertEquals("Settings…", DesktopMenuModel.labelFor(DesktopMenuAction.NAV_SETTINGS, speaking = false))

        assertFalse(DesktopMenuModel.isEnabled(DesktopMenuAction.NAV_HOME, DesktopMenuState(libraryReady = false)))
        assertFalse(DesktopMenuModel.isEnabled(DesktopMenuAction.QUIT, DesktopMenuState(libraryReady = false)))
        assertTrue(DesktopMenuModel.isEnabled(DesktopMenuAction.NAV_HOME, ready))
        assertFalse(DesktopMenuModel.isEnabled(DesktopMenuAction.HISTORY_BACK, ready))
        assertFalse(DesktopMenuModel.isEnabled(DesktopMenuAction.HISTORY_FORWARD, ready))
        assertTrue(DesktopMenuModel.isEnabled(DesktopMenuAction.HISTORY_BACK, ready.copy(canGoBack = true)))
        assertTrue(DesktopMenuModel.isEnabled(DesktopMenuAction.HISTORY_FORWARD, ready.copy(canGoForward = true)))
        assertFalse(DesktopMenuModel.isEnabled(DesktopMenuAction.TOGGLE_READ_ALOUD, ready.copy(chapterLoaded = false)))
        assertTrue(
            DesktopMenuModel.isEnabled(
                DesktopMenuAction.TOGGLE_READ_ALOUD,
                ready.copy(chapterLoaded = false, speaking = true)
            )
        )
        assertFalse(DesktopMenuModel.isEnabled(DesktopMenuAction.CHECK_UPDATES, ready.copy(checkingUpdates = true)))
    }

    @Test
    fun windowTitleIncludesScreenAppAndVersion() {
        val version = AppVersion.VERSION
        val title = DesktopWindowTitle.title("Home", version)
        assertTrue(title.contains("Emmaus"))
        assertTrue(title.contains("Home"))
        assertTrue(title.contains(version))
        assertEquals("Emmaus — Home — 1.1.3", DesktopWindowTitle.title("Home", "1.1.3"))
        assertEquals("Emmaus — Welcome — 1.1.3", DesktopWindowTitle.firstRun("1.1.3"))
        assertEquals("Emmaus — Welcome tour — 1.1.3", DesktopWindowTitle.welcomeTour("1.1.3"))
        assertEquals("Emmaus — Library error — 1.1.3", DesktopWindowTitle.libraryError("1.1.3"))
    }
}
