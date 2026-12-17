package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TrailTest {

    private val john15 = TrailLocation(43, 15, 1)
    private val colossians = TrailLocation(51, 2, 6)

    private fun label(location: TrailLocation): String =
        "Book ${location.book} ${location.chapter}:${location.verse ?: 1}"

    @Test
    fun addAppendsNewPassage() {
        val trail = Trail.add(emptyList(), john15)
        assertEquals(listOf(john15), trail)
    }

    @Test
    fun addSkipsRepeatOfTheLastPassage() {
        val trail = Trail.add(listOf(john15), john15)
        assertEquals(listOf(john15), trail)
    }

    @Test
    fun addAllowsReturningToAnEarlierPassage() {
        val trail = Trail.add(listOf(john15, colossians), john15)
        assertEquals(listOf(john15, colossians, john15), trail)
    }

    @Test
    fun markdownWritesOneBulletPerPassage() {
        assertEquals(
            "• Book 43 15:1\n• Book 51 2:6",
            Trail.markdown(listOf(john15, colossians), ::label)
        )
    }

    @Test
    fun noteBodyLeavesAnEmptyTrailAlone() {
        assertEquals("My note", Trail.noteBody("My note", emptyList(), ::label))
    }

    @Test
    fun noteBodyAppendsTheTrailUnderAHeading() {
        assertEquals(
            "My note\n\nThread\n• Book 43 15:1\n• Book 51 2:6",
            Trail.noteBody("My note", listOf(john15, colossians), ::label)
        )
    }
}
