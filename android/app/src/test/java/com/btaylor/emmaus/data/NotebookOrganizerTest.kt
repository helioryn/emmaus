package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotebookOrganizerTest {
    @Test
    fun sortsNumericallyNotLexicographically() {
        val keys = listOf("43-10-1", "2-1-1", "43-2-1", "10-1-1", "43-2-10", "43-2-2")
        assertEquals(
            listOf("2-1-1", "10-1-1", "43-2-1", "43-2-2", "43-2-10", "43-10-1"),
            NotebookOrganizer.sortedKeys(keys)
        )
    }

    @Test
    fun groupsByBookInBibleOrder() {
        val groups = NotebookOrganizer.groupByBook(listOf("43-1-1", "1-1-1", "43-3-16", "1-2-3"))
        assertEquals(listOf(1, 43), groups.map { it.first })
        assertEquals(listOf("1-1-1", "1-2-3"), groups[0].second)
        assertEquals(listOf("43-1-1", "43-3-16"), groups[1].second)
    }

    @Test
    fun malformedKeysParseToNullAndSortLast() {
        assertNull(NotebookOrganizer.parse("john-3"))
        assertNull(NotebookOrganizer.parse("a-b-c"))
        assertEquals(
            listOf("1-1-1", "junk"),
            NotebookOrganizer.sortedKeys(listOf("junk", "1-1-1"))
        )
    }
}
