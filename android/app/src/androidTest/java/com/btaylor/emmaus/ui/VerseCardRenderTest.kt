package com.btaylor.emmaus.ui

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.btaylor.emmaus.data.VerseCardSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VerseCardRenderTest {
    @Test
    fun rendersFullSizeCardAndWritesItForInspection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val spec = VerseCardSpec(
            verseText = "In the beginning was the Word, and the Word was with God, and the Word was God.",
            reference = "John 1:1",
            translationName = "King James Version",
            attribution = "Public Domain. King James Version (1769) with Strong's numbers.",
            background = 0
        )
        val bitmap = VerseCard.render(spec)
        assertEquals(1200, bitmap.width)
        assertEquals(1500, bitmap.height)
        assertNotEquals(bitmap.getPixel(20, 20), bitmap.getPixel(1180, 1480))

        File(context.getExternalFilesDir(null), "verse-card-preview.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
