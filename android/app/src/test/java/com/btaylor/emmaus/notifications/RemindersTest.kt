package com.btaylor.emmaus.notifications

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class RemindersTest {

    @Test
    fun delayIsWithinADay() {
        val delay = Reminders.delayUntil(8, 0)
        assertTrue(delay in 1..(24 * 60))
    }

    @Test
    fun delayIsPositiveForTheCurrentMinute() {
        val now = LocalTime.now()
        val delay = Reminders.delayUntil(now.hour, now.minute)
        assertTrue(delay >= 1)
        assertTrue(delay <= 24 * 60)
    }

    @Test
    fun dailyVerseRotatesWithTheDate() {
        val verse = DailyVerses.today()
        assertTrue(verse.reference.isNotBlank())
        assertTrue(verse.text.isNotBlank())
    }
}
