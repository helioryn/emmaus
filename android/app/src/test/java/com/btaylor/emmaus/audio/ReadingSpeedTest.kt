package com.btaylor.emmaus.audio

import com.btaylor.emmaus.data.UserStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ReadingSpeedTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun defaultIsMeaningfullySlowerThanTheOldChapterRate() {
        val rate = ReadingSpeed.chapterRate(ReadingSpeed.DEFAULT)
        assertEquals(0.95f * 0.75f, rate, 0.0001f)
        assertTrue(rate < 0.95f * 0.85f)
    }

    @Test
    fun rangeReachesSlowerAndFasterThanToday() {
        assertTrue(ReadingSpeed.MIN < ReadingSpeed.DEFAULT)
        assertTrue(ReadingSpeed.MAX > 1.0f)
        assertTrue(ReadingSpeed.chapterRate(ReadingSpeed.MIN) < ReadingSpeed.chapterRate(ReadingSpeed.DEFAULT))
        assertTrue(ReadingSpeed.chapterRate(ReadingSpeed.MAX) > ReadingSpeed.chapterRate(1.0f))
    }

    @Test
    fun wordsAndSlowWordsScaleWithTheSetting() {
        assertEquals(0.9f * 0.75f, ReadingSpeed.wordRate(ReadingSpeed.DEFAULT), 0.0001f)
        assertEquals(0.65f * 0.75f, ReadingSpeed.wordRate(ReadingSpeed.DEFAULT, slow = true), 0.0001f)
        assertTrue(ReadingSpeed.wordRate(1.0f, slow = true) < ReadingSpeed.wordRate(1.0f))
        assertTrue(
            ReadingSpeed.wordRate(ReadingSpeed.DEFAULT, slow = true) <
                ReadingSpeed.wordRate(ReadingSpeed.DEFAULT)
        )
    }

    @Test
    fun clampingSnapsToStepAndBounds() {
        assertEquals(0.6f, ReadingSpeed.clamp(0.1f), 0.0001f)
        assertEquals(1.3f, ReadingSpeed.clamp(9f), 0.0001f)
        assertEquals(0.75f, ReadingSpeed.clamp(0.77f), 0.0001f)
        assertEquals(0.8f, ReadingSpeed.clamp(0.78f), 0.0001f)
        assertEquals(ReadingSpeed.DEFAULT, ReadingSpeed.clamp(Float.NaN), 0.0001f)
        assertEquals(ReadingSpeed.DEFAULT, ReadingSpeed.clamp(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals("0.75×", ReadingSpeed.label(0.75f))
        assertEquals("1.00×", ReadingSpeed.label(1f))
        assertEquals("0.80", ReadingSpeed.storageValue(0.8f))
    }

    @Test
    fun storedValueRoundTripsAndGarbageFallsBackToTheDefault() {
        assertEquals(ReadingSpeed.DEFAULT, ReadingSpeed.fromSetting(null), 0.0001f)
        assertEquals(ReadingSpeed.DEFAULT, ReadingSpeed.fromSetting(""), 0.0001f)
        assertEquals(ReadingSpeed.DEFAULT, ReadingSpeed.fromSetting("fast"), 0.0001f)
        assertEquals(0.6f, ReadingSpeed.fromSetting("0.1"), 0.0001f)
        assertEquals(1.3f, ReadingSpeed.fromSetting("5"), 0.0001f)

        val file = File(temp.root, "user.json")
        val first = UserStore(file)
        first.setSetting("readingSpeed", ReadingSpeed.storageValue(0.9f))

        val reopened = UserStore(file)
        assertEquals(0.9f, ReadingSpeed.fromSetting(reopened.setting("readingSpeed")), 0.0001f)
        assertEquals(ReadingSpeed.DEFAULT, ReadingSpeed.fromSetting(reopened.setting("readingSize")), 0.0001f)
    }

    @Test
    fun presetsOfferSlowerDefaultOriginalAndFaster() {
        assertEquals(listOf(0.6f, 0.75f, 1.0f, 1.25f), ReadingSpeed.presets.map { it.multiplier })
        assertTrue(ReadingSpeed.presets.any { it.multiplier == ReadingSpeed.DEFAULT })
    }
}
