package com.btaylor.emmaus.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSidebarTest {
    private val entries = DesktopScreen.entries

    @Test
    fun scrollableItemsExcludePinnedSettingsAndKeepOrder() {
        val items = DesktopSidebar.scrollableItems(entries)
        assertEquals(
            listOf(
                "Study desk", "Read", "Journey", "Chapter guides", "Follow", "Memory", "Sermons",
                "Notebook", "Home", "Dictionary", "Topics", "Translations & packs", "Reading plans",
                "Sermon notes"
            ),
            items.map { it.title }
        )
        assertFalse(items.contains(DesktopScreen.SEARCH))
        assertFalse(items.contains(DesktopScreen.SETTINGS))
        assertFalse(items.contains(DesktopScreen.ABOUT))
    }

    @Test
    fun settingsIsTheOnlyPinnedFooterDestination() {
        assertEquals(listOf(DesktopScreen.SETTINGS), DesktopSidebar.pinnedItems(entries))
        assertEquals("Settings", DesktopSidebar.pinnedItems(entries).single().title)
    }

    @Test
    fun focusOrderKeepsSettingsLastAsBefore() {
        val order = DesktopSidebar.focusOrder(entries)
        assertEquals(
            entries.filter { it.inSidebar }.map { it.title },
            order.map { it.title }
        )
        assertEquals(DesktopScreen.SETTINGS, order.last())
        assertFalse(order.contains(DesktopScreen.ABOUT))
    }

    @Test
    fun labelsPreserveSettingsNameAndNotebookCount() {
        assertEquals("Settings", DesktopSidebar.itemLabel(DesktopScreen.SETTINGS))
        assertEquals("Settings", DesktopSidebar.itemLabel(DesktopScreen.SETTINGS, 7))
        assertEquals("Home", DesktopSidebar.itemLabel(DesktopScreen.HOME, 4))
        assertEquals("Notebook", DesktopSidebar.itemLabel(DesktopScreen.NOTES, 0))
        assertEquals("Notebook, 3 saved", DesktopSidebar.itemLabel(DesktopScreen.NOTES, 3))
        // Label-in-name: the accessible name of the gear row is its visible label.
        assertEquals(DesktopScreen.SETTINGS.title, DesktopSidebar.itemLabel(DesktopScreen.SETTINGS))
    }

    @Test
    fun selectionTreatsAboutAsSettingsAndKeepsOthersDistinct() {
        assertTrue(DesktopSidebar.isSelected(DesktopScreen.SETTINGS, DesktopScreen.SETTINGS))
        assertTrue(DesktopSidebar.isSelected(DesktopScreen.SETTINGS, DesktopScreen.ABOUT))
        assertTrue(DesktopSidebar.isSelected(DesktopScreen.HOME, DesktopScreen.HOME))
        assertFalse(DesktopSidebar.isSelected(DesktopScreen.SETTINGS, DesktopScreen.HOME))
        assertFalse(DesktopSidebar.isSelected(DesktopScreen.HOME, DesktopScreen.SETTINGS))
        assertFalse(DesktopSidebar.isSelected(DesktopScreen.ABOUT, DesktopScreen.SETTINGS))
    }

    @Test
    fun settingsTargetMeetsMinimumTouchSize() {
        assertTrue(DesktopSidebar.itemMinHeightDp >= 44)
    }

    @Test
    fun scrollTargetIsNullWhenItemFitsOrIndexInvalid() {
        // Index 10 ends at 524 at 44 + 4 pitch, inside an 860px window's nav viewport.
        assertNull(DesktopSidebar.scrollTarget(10, 0, 670, 44, 4, 0))
        assertNull(DesktopSidebar.scrollTarget(-1, 0, 300, 44, 4, 400))
        assertNull(DesktopSidebar.scrollTarget(0, 0, 0, 44, 4, 400))
        // Already scrolled to the bottom: the last row is visible.
        assertNull(DesktopSidebar.scrollTarget(10, 36, 499, 44, 4, 36))
    }

    @Test
    fun scrollTargetBringsLastItemIntoViewAtSmallWindowAndHighScale() {
        // 1024x700 window: nav viewport ~499px; a row at index 10 has bottom 524.
        assertEquals(25, DesktopSidebar.scrollTarget(10, 0, 499, 44, 4, 36))
        // 200% display scale: rows and viewport double in pixels (44dp -> 88px, 238dp -> 476px).
        assertEquals(572, DesktopSidebar.scrollTarget(10, 0, 476, 88, 8, 1224))
        // Very short window: clamped to the available scroll range.
        assertEquals(36, DesktopSidebar.scrollTarget(10, 0, 200, 44, 4, 36))
    }

    @Test
    fun scrollTargetScrollsUpWhenActiveItemIsAbove() {
        // Scrolled to the bottom, then Home (index 0) becomes active: back to the top.
        assertEquals(0, DesktopSidebar.scrollTarget(0, 300, 500, 44, 4, 400))
        // Scrolled down to 200, an item above the viewport (index 2 top = 96) is brought to the top.
        assertEquals(96, DesktopSidebar.scrollTarget(2, 200, 500, 44, 4, 400))
    }
}
