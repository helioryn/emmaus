package com.btaylor.emmaus.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class HandoutPdfTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun longChapterWritesAValidMultiPagePdf() {
        val verses = (1..176).map { it to "Verse $it of a long psalm, with enough words to wrap across the page width." }
        val inputs = HandoutInputs(
            reference = "Psalms 119",
            translationName = "King James Version",
            credit = "Public domain.",
            verses = verses,
            notes = mapOf(1 to "A note that is long enough to matter.", 88 to "Another note."),
            exportedOn = LocalDate.of(2026, 12, 1)
        )
        val file = File(context.cacheDir, "test-handout.pdf")
        HandoutPdf.write(inputs, file)

        val bytes = file.readBytes()
        assertEquals("%PDF", String(bytes, 0, 4, Charsets.US_ASCII))
        val pages = Regex("/Type\\s*/Page(?!s)").findAll(String(bytes, Charsets.ISO_8859_1)).count()
        assertTrue("expected several pages, got $pages", pages >= 3)
        file.delete()
    }
}
