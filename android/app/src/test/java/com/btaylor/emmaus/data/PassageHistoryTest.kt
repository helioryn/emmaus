package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PassageHistoryTest {

    private fun entry(book: Int, chapter: Int, verse: Int? = null) =
        PassageHistory.Entry(book, chapter, verse)

    @Test
    fun startHasNowhereToGo() {
        val history = PassageHistory()
        history.start(entry(43, 1))

        assertEquals(entry(43, 1), history.current)
        assertFalse(history.canGoBack)
        assertFalse(history.canGoForward)
        assertNull(history.back())
        assertNull(history.forward())
    }

    @Test
    fun pushingTurnsThePreviousPassageIntoBack() {
        val history = PassageHistory()
        history.start(entry(43, 1))
        history.push(entry(45, 8, 28))

        assertTrue(history.canGoBack)
        assertFalse(history.canGoForward)
        assertEquals(entry(45, 8, 28), history.current)
    }

    @Test
    fun backAndForwardWalkTheList() {
        val history = PassageHistory()
        history.start(entry(1, 1))
        history.push(entry(2, 3))
        history.push(entry(3, 5))

        assertEquals(entry(2, 3), history.back())
        assertEquals(entry(1, 1), history.back())
        assertNull(history.back())
        assertFalse(history.canGoBack)

        assertEquals(entry(2, 3), history.forward())
        assertEquals(entry(3, 5), history.forward())
        assertNull(history.forward())
    }

    @Test
    fun pushingAfterBackDropsForwardEntries() {
        val history = PassageHistory()
        history.start(entry(1, 1))
        history.push(entry(2, 2))
        history.back()
        history.push(entry(19, 23))

        assertFalse(history.canGoForward)
        assertEquals(entry(19, 23), history.current)
        assertEquals(entry(1, 1), history.back())
    }

    @Test
    fun duplicateDestinationsAreNotRepeated() {
        val history = PassageHistory()
        history.start(entry(43, 1))
        history.push(entry(43, 1))

        assertEquals(1, history.size)
        assertFalse(history.canGoBack)
    }

    @Test
    fun limitDropsTheOldestEntries() {
        val history = PassageHistory(limit = 3)
        history.start(entry(1, 1))
        history.push(entry(2, 1))
        history.push(entry(3, 1))
        history.push(entry(4, 1))

        assertEquals(3, history.size)
        assertEquals(entry(3, 1), history.back())
        assertEquals(entry(2, 1), history.back())
        assertNull(history.back())
    }
}
