package com.btaylor.emmaus.desktop

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopReadingTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-reading-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    @Test
    fun defaultsMatchMacAndAndroid() {
        val appearance = ReadingAppearance()
        assertEquals(19, appearance.fontSize)
        assertEquals(8, appearance.lineSpacing)
        assertTrue(appearance.serif)
        assertEquals(27, appearance.lineHeight)
        assertEquals(19 * 0.60f, appearance.verseNumberSize)
    }

    @Test
    fun parseFallsBackAndClamps() {
        assertEquals(ReadingAppearance(), ReadingAppearance.parse(null, null, null))
        assertEquals(ReadingAppearance(), ReadingAppearance.parse("", "  ", "maybe"))
        assertEquals(ReadingAppearance(19, 8, false), ReadingAppearance.parse("not-a-number", "x", "false"))
        assertEquals(ReadingAppearance(fontSize = 15), ReadingAppearance.parse("9", null, null))
        assertEquals(ReadingAppearance(fontSize = 28), ReadingAppearance.parse("99", null, null))
        assertEquals(ReadingAppearance(lineSpacing = 3), ReadingAppearance.parse(null, "0", null))
        assertEquals(ReadingAppearance(lineSpacing = 16), ReadingAppearance.parse(null, "40", null))
        assertTrue(ReadingAppearance.parse(null, null, "1").serif)
        assertFalse(ReadingAppearance.parse(null, null, "0").serif)
        assertFalse(ReadingAppearance.parse(null, null, "false").serif)
        assertTrue(ReadingAppearance.parse(null, null, "true").serif)
    }

    @Test
    fun updatesClampToAllowedRanges() {
        val appearance = ReadingAppearance()
        assertEquals(20, appearance.withFontSize(20).fontSize)
        assertEquals(ReadingAppearance.MAX_FONT_SIZE, appearance.withFontSize(200).fontSize)
        assertEquals(ReadingAppearance.MIN_FONT_SIZE, appearance.withFontSize(1).fontSize)
        assertEquals(9, appearance.withLineSpacing(9).lineSpacing)
        assertEquals(ReadingAppearance.MAX_LINE_SPACING, appearance.withLineSpacing(99).lineSpacing)
        assertEquals(ReadingAppearance.MIN_LINE_SPACING, appearance.withLineSpacing(-4).lineSpacing)
        assertFalse(appearance.withSerif(false).serif)
    }

    @Test
    fun appearancePersistsInStore() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        val custom = ReadingAppearance(fontSize = 23, lineSpacing = 12, serif = false)
        custom.save(store)

        val reopened = DesktopUserStore(file)
        assertEquals(custom, ReadingAppearance.load(reopened))
        assertEquals("23", reopened.setting(ReadingAppearance.KEY_FONT_SIZE))
        assertEquals("12", reopened.setting(ReadingAppearance.KEY_LINE_SPACING))
        assertEquals("0", reopened.setting(ReadingAppearance.KEY_SERIF))

        val onFile = tempFile()
        val onStore = DesktopUserStore(onFile)
        ReadingAppearance(serif = true).save(onStore)
        assertEquals("1", DesktopUserStore(onFile).setting(ReadingAppearance.KEY_SERIF))
        assertTrue(ReadingAppearance.load(DesktopUserStore(onFile)).serif)
    }

    @Test
    fun setSettingsWritesAllKeysTogether() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        store.setSettings(mapOf("a" to "1", "b" to "2"))
        store.setSettings(emptyMap())
        val reopened = DesktopUserStore(file)
        assertEquals("1", reopened.setting("a"))
        assertEquals("2", reopened.setting("b"))
    }
}
