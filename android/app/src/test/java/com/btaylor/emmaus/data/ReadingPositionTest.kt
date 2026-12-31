package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingPositionTest {
    @Test
    fun plainChapterOpenRestoresExactSavedPosition() {
        // Next chapter and back must land exactly where the reader left off,
        // index and pixel offset, not at the top.
        assertEquals(17 to 132, ReadingPosition.resolve(17 to 132, null, verseCount = 31))
    }

    @Test
    fun neverVisitedChapterStartsAtTop() {
        assertEquals(0 to 0, ReadingPosition.resolve(null, null, verseCount = 31))
    }

    @Test
    fun explicitVerseTargetOutranksSavedPosition() {
        // Verse index 15 (verse 16) is list item 16; heading is item 0.
        assertEquals(16 to 0, ReadingPosition.resolve(3 to 40, 15, verseCount = 31))
    }

    @Test
    fun outOfRangeVerseTargetFallsBackToSaved() {
        assertEquals(3 to 40, ReadingPosition.resolve(3 to 40, 99, verseCount = 31))
        assertEquals(3 to 40, ReadingPosition.resolve(3 to 40, -1, verseCount = 31))
    }

    @Test
    fun staleSavedPositionIsClamped() {
        assertEquals(32 to 0, ReadingPosition.resolve(500 to -20, null, verseCount = 31))
        assertEquals(0 to 12, ReadingPosition.resolve(-4 to 12, null, verseCount = 31))
    }
}
