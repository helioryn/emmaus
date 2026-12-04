package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerseCardSpecTest {
    @Test
    fun backgroundsRotateThroughThePalette() {
        var i = 0
        repeat(VerseCardSpec.PALETTE_COUNT) { i = VerseCardSpec.nextBackground(i) }
        assertEquals(0, i)
        assertEquals(1, VerseCardSpec.nextBackground(0))
    }

    @Test
    fun creditDropsDuplicatesAndCollapsesWhitespace() {
        assertEquals(
            "Public Domain. King James Version (1769)",
            VerseCardSpec.creditLine("Public Domain.", "  King James   Version (1769) ")
        )
        assertEquals("Public Domain", VerseCardSpec.creditLine("Public Domain", "Public Domain."))
    }

    @Test
    fun creditIsCappedAtOneLine() {
        val long = VerseCardSpec.creditLine("x".repeat(300), "")
        assertTrue(long.length <= 140)
        assertTrue(long.endsWith("…"))
    }

    @Test
    fun missingCreditStaysEmpty() {
        assertEquals("", VerseCardSpec.creditLine("", "  "))
    }
}
