package com.btaylor.emmaus.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceNamingTest {
    @Test
    fun readsGenderFromGoogleVoiceNames() {
        assertEquals("Male", VoiceNaming.gender("en-us-x-sfg#male_1-local"))
        assertEquals("Female", VoiceNaming.gender("en-us-x-iol#female_2-local"))
        assertNull(VoiceNaming.gender("en-us-x-tpf-local"))
    }

    @Test
    fun labelsPreferGenderAndNumberDuplicates() {
        val labels = VoiceNaming.labels(
            listOf(
                "en-us-x-sfg#male_1-local",
                "en-us-x-sfg#male_2-local",
                "en-us-x-iol#female_1-local",
                "en-us-x-tpf-local"
            )
        )
        assertEquals(listOf("Male voice", "Male voice 2", "Female voice", "en-us-x-tpf"), labels)
    }

    @Test
    fun unnamedVoicesStayRecognisable() {
        assertEquals("de-de-x-abc", VoiceNaming.labels(listOf("de-de-x-abc-local")).single())
    }
}
