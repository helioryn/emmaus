package com.btaylor.emmaus.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopA11yTest {
    @Test
    fun selectedAndToggleStatesAreExplicitWords() {
        assertEquals("Selected", DesktopA11y.selectedState(true))
        assertEquals("Not selected", DesktopA11y.selectedState(false))
        assertEquals("On", DesktopA11y.toggleState(true))
        assertEquals("Off", DesktopA11y.toggleState(false))
    }

    @Test
    fun sidebarItemLabelIncludesNotebookCountOnlyWhenPresent() {
        assertEquals("Home", DesktopA11y.sidebarItemLabel("Home"))
        assertEquals("Notebook", DesktopA11y.sidebarItemLabel("Notebook", 0))
        assertEquals("Notebook, 3 saved", DesktopA11y.sidebarItemLabel("Notebook", 3))
    }

    @Test
    fun searchScopeLabelDescribesSelectedFilter() {
        assertEquals("Old Testament scope selected", DesktopA11y.searchScopeLabel("Old Testament", true))
        assertEquals("Search scope New Testament", DesktopA11y.searchScopeLabel("New Testament", false))
    }

    @Test
    fun planDayLabelStatesCompletionAndAction() {
        val done = DesktopA11y.planDayLabel(4, done = true)
        val pending = DesktopA11y.planDayLabel(4, done = false)
        assertTrue(done.contains("Day 4"))
        assertTrue(done.contains("completed"))
        assertTrue(done.contains("not complete"))
        assertTrue(pending.contains("not completed"))
        assertTrue(pending.contains("mark complete"))
    }

    @Test
    fun packStatusAndDialogLabelsAreReadable() {
        assertEquals("BSB: installed", DesktopA11y.packStatusLabel("BSB", "installed"))
        assertEquals("Note on John 3:16", DesktopA11y.dialogTitle("Note on John 3:16"))
        assertEquals("Book: John", DesktopA11y.readerToolbarLabel("Book", "John"))
    }
}
