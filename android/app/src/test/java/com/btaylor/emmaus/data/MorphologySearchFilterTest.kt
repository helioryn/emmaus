package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphologySearchFilterTest {

    @Test
    fun blankFilterIsAWildcardForTheWholeParsing() {
        val filter = Morphology.GreekFilter()
        assertTrue(filter.isEmpty)
        assertEquals("V-___%", filter.sqlPattern())
    }

    @Test
    fun tenseNarrowsTheFirstLetter() {
        val filter = Morphology.GreekFilter(tense = "A")
        assertFalse(filter.isEmpty)
        assertEquals("V-A__%", filter.sqlPattern())
    }

    @Test
    fun voiceAndMoodFillTheirPositions() {
        val filter = Morphology.GreekFilter(voice = "P", mood = "P")
        assertEquals("V-_PP%", filter.sqlPattern())
    }

    @Test
    fun fullFilterMatchesOneParsingFamily() {
        val filter = Morphology.GreekFilter(tense = "A", voice = "P", mood = "P", book = 45)
        assertEquals("V-APP%", filter.sqlPattern())
        assertEquals(45, filter.book)
    }

    @Test
    fun pickersStartWithTheAnyOption() {
        assertEquals("", Morphology.tenses.first().first)
        assertEquals("", Morphology.voices.first().first)
        assertEquals("", Morphology.moods.first().first)
    }

    @Test
    fun everyPickerValueIsASingleLetterOrBlank() {
        val all = Morphology.tenses + Morphology.voices + Morphology.moods
        assertTrue(all.all { it.first.length <= 1 })
    }
}
