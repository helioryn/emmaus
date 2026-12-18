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
    fun searchScopeLabelDoesNotRepeatSelectedState() {
        val label = DesktopA11y.searchScopeLabel("Old Testament")
        assertEquals("Search scope Old Testament", label)
        assertTrue(!label.contains("selected", ignoreCase = true))
    }

    @Test
    fun planDayLabelDoesNotRepeatCompletionState() {
        val label = DesktopA11y.planDayLabel(4)
        assertEquals("Day 4", label)
        assertTrue(!label.contains("complete", ignoreCase = true))
        assertTrue(!label.contains("selected", ignoreCase = true))
    }

    @Test
    fun packStatusAndDialogLabelsAreReadable() {
        assertEquals("Note on John 3:16", DesktopA11y.dialogTitle("Note on John 3:16"))
        assertEquals("Book: John", DesktopA11y.readerToolbarLabel("Book", "John"))
    }
}
