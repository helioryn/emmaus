package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.MilestoneCategory
import com.btaylor.emmaus.data.VerseCardSpec
import java.awt.Color
import java.awt.Font
import java.awt.font.FontRenderContext
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Date
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopShareCardsTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-share-cards-test").toFile().also { tempDirs += it }

    private val spec = VerseCardSpec(
        verseText = "For God so loved the world, that he gave his only begotten Son.",
        reference = "John 3:16",
        translationName = "Berean Standard Bible",
        attribution = "Public Domain",
        background = 0
    )

    private val milestone = Milestone(
        id = "first-week",
        title = "First Week",
        detail = "You opened the Word on seven days in a row. A quiet habit is taking root.",
        category = MilestoneCategory.RHYTHM,
        target = 7,
        metric = { 0 }
    )

    private fun fontContext(): FontRenderContext {
        val image = BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        return try {
            g.fontRenderContext
        } finally {
            g.dispose()
        }
    }

    private fun assertColorNear(expected: Int, actual: Int, tolerance: Int = 5) {
        val channels = listOf(16, 8, 0)
        for (shift in channels) {
            val e = (expected shr shift) and 0xFF
            val a = (actual shr shift) and 0xFF
            assertTrue(abs(e - a) <= tolerance, "channel at $shift: expected ~$e, got $a")
        }
    }

    private fun pixels(image: BufferedImage): IntArray =
        image.getRGB(0, 0, image.width, image.height, null, 0, image.width)

    private fun countNear(image: BufferedImage, color: Int, x0: Int, y0: Int, x1: Int, y1: Int, tolerance: Int = 28): Int {
        var count = 0
        val tr = (color shr 16) and 0xFF
        val tg = (color shr 8) and 0xFF
        val tb = color and 0xFF
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val rgb = image.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                if (abs(r - tr) <= tolerance && abs(g - tg) <= tolerance && abs(b - tb) <= tolerance) count++
            }
        }
        return count
    }

    @Test
    fun verseCardRendersHeadlessPngAtFullSize() {
        val image = DesktopShareCards.renderVerseCard(spec)
        assertEquals(DesktopShareCards.WIDTH, image.width)
        assertEquals(DesktopShareCards.HEIGHT, image.height)

        val bytes = DesktopShareCards.verseCardPng(spec)
        assertTrue(bytes.size > 10_000, "PNG looks too small: ${bytes.size}")
        val decoded = ImageIO.read(ByteArrayInputStream(bytes))
        assertNotNull(decoded)
        assertEquals(1200, decoded.width)
        assertEquals(1500, decoded.height)
    }

    @Test
    fun verseCardRenderIsDeterministic() {
        val first = DesktopShareCards.renderVerseCard(spec)
        val second = DesktopShareCards.renderVerseCard(spec)
        assertTrue(pixels(first).contentEquals(pixels(second)))
        assertTrue(
            DesktopShareCards.verseCardPng(spec).contentEquals(DesktopShareCards.verseCardPng(spec))
        )
    }

    @Test
    fun verseCardUsesSelectedPaletteGradient() {
        for (index in 0 until com.btaylor.emmaus.data.VerseCardSpec.PALETTE_COUNT) {
            val palette = DesktopShareCards.palette(index)
            val image = DesktopShareCards.renderVerseCard(spec.copy(background = index))
            assertColorNear(palette.top, image.getRGB(0, 0))
            assertColorNear(palette.bottom, image.getRGB(image.width - 1, image.height - 1))
        }
        assertEquals(DesktopShareCards.palette(0), DesktopShareCards.palette(4))
        assertEquals(DesktopShareCards.palette(3), DesktopShareCards.palette(-1))
    }

    @Test
    fun verseCardDrawsRuleVerseReferenceAndCredit() {
        val image = DesktopShareCards.renderVerseCard(spec)
        val p = DesktopShareCards.palette(0)

        // Accent rule at y = 210, x = 110..174.
        assertTrue(countNear(image, p.accent, 108, 204, 178, 216) > 60, "accent rule missing")

        // Ink glyphs in the verse area (short verse is vertically centred there).
        assertTrue(countNear(image, p.ink, 110, 280, 1090, 1150) > 400, "verse ink missing")

        // Reference (accent) at baseline 1230, and muted credit/meta below it.
        assertTrue(countNear(image, p.accent, 110, 1190, 900, 1235) > 80, "reference ink missing")
        assertTrue(countNear(image, p.muted, 110, 1250, 1090, 1420) > 200, "credit/meta ink missing")
    }

    @Test
    fun verseBodyShrinksLongTextToFitTheArea() {
        val frc = fontContext()
        val shortFit = DesktopShareCards.fitVerseBody("Jesus wept.", frc)
        assertEquals(62f, shortFit.fontSize)
        assertEquals(1, shortFit.lines.size)

        val longText = (1..40).joinToString(" ") {
            "For God so loved the world that he gave his only begotten Son."
        }
        val longFit = DesktopShareCards.fitVerseBody(longText, frc)
        assertTrue(longFit.fontSize < 62f, "long verse should shrink, was ${longFit.fontSize}")
        assertTrue(longFit.lines.size > 1)
        // Never shrinks below the 32 px floor reached by the 3 px steps and
        // never truncates input.
        assertTrue(longFit.fontSize >= 32f)
        assertTrue(longFit.lines.size > 1)
    }

    @Test
    fun detailWrappingBreaksAtSpacesAndHandlesEdgeCases() {
        val frc = fontContext()
        val font = Font(Font.SERIF, Font.PLAIN, 1).deriveFont(50f)
        assertTrue(DesktopShareCards.wrapDetail("", font, 980f, frc).isEmpty())

        val lines = DesktopShareCards.wrapDetail(milestone.detail, font, 980f, frc)
        assertTrue(lines.size >= 2)
        assertEquals(milestone.detail, lines.joinToString(" "))

        // A single word wider than the column stays on its own line without looping.
        val huge = "a".repeat(200)
        assertEquals(listOf(huge), DesktopShareCards.wrapDetail(huge, font, 980f, frc))
    }

    @Test
    fun longMilestoneTitleShrinksButShortTitleStaysLarge() {
        val frc = fontContext()
        val shortFont = DesktopShareCards.fitTitleFont("First Week", frc)
        assertEquals(86f, shortFont.size2D)
        val longTitle = "A Very Long Milestone Title That Cannot Possibly Fit On One Line At Full Size"
        val longFont = DesktopShareCards.fitTitleFont(longTitle, frc)
        assertTrue(longFont.size2D < 86f)
        assertTrue(longFont.size2D >= 50f)
        val extreme = "Supercalifragilistic".repeat(8)
        assertEquals(50f, DesktopShareCards.fitTitleFont(extreme, frc).size2D)
    }

    @Test
    fun milestoneCardRendersPaletteZeroAndReflectsDate() {
        val image = DesktopShareCards.renderMilestoneCard(milestone, Date(0L), Locale.US)
        assertEquals(DesktopShareCards.WIDTH, image.width)
        assertEquals(DesktopShareCards.HEIGHT, image.height)
        val p = DesktopShareCards.palette(0)
        assertColorNear(p.top, image.getRGB(0, 0))
        assertColorNear(p.bottom, image.getRGB(image.width - 1, image.height - 1))

        // Ink title/label/detail, accent rule and date.
        assertTrue(countNear(image, p.ink, 110, 280, 1090, 520) > 300, "mark title ink missing")
        assertTrue(countNear(image, p.muted, 110, 300, 1090, 900) > 200, "mark detail ink missing")
        assertTrue(countNear(image, p.accent, 110, 220, 180, 240) > 40, "mark accent rule missing")
        assertTrue(countNear(image, p.accent, 110, 1220, 800, 1270) > 50, "mark date ink missing")

        val sameDate = DesktopShareCards.renderMilestoneCard(milestone, Date(0L), Locale.US)
        assertTrue(pixels(image).contentEquals(pixels(sameDate)))
        val laterDate = DesktopShareCards.renderMilestoneCard(
            milestone,
            Date(1_800_000_000_000L),
            Locale.US
        )
        assertFalse(pixels(image).contentEquals(pixels(laterDate)))
    }

    @Test
    fun milestoneCardPngDecodes() {
        val bytes = DesktopShareCards.milestoneCardPng(milestone, Date(0L), Locale.US)
        assertTrue(bytes.size > 10_000)
        val decoded = ImageIO.read(ByteArrayInputStream(bytes))
        assertNotNull(decoded)
        assertEquals(1200, decoded.width)
        assertEquals(1500, decoded.height)
    }

    @Test
    fun suggestedFileNamesAreSafeAndBounded() {
        assertEquals("Emmaus Verse - John 3 16.png", DesktopShareCards.verseCardFileName("John 3:16"))
        assertEquals("Emmaus Verse - Card.png", DesktopShareCards.verseCardFileName("   "))
        assertEquals("Emmaus Mark - First Week.png", DesktopShareCards.milestoneCardFileName("First Week"))
        assertEquals("Emmaus Mark - Card.png", DesktopShareCards.milestoneCardFileName(""))

        val nasty = DesktopShareCards.verseCardFileName("../John/3:16\n\"quoted\" " + "x".repeat(200))
        assertTrue(nasty.endsWith(".png"))
        assertFalse(nasty.contains('/'))
        assertFalse(nasty.contains(':'))
        assertFalse(nasty.contains('\n'))
        assertTrue(nasty.length <= 84, "file name should stay bounded, was ${nasty.length}")
        assertTrue(nasty.startsWith("Emmaus Verse - "))

        val longMark = DesktopShareCards.milestoneCardFileName("A".repeat(300))
        assertTrue(longMark.endsWith(".png"))
        assertTrue(longMark.length <= 84)
    }

    @Test
    fun exportValidationMatchesDesktopExports() {
        val dir = tempDir()
        assertTrue(DesktopShareCards.verseCardExportError(null)!!.contains("verse card PNG"))
        assertTrue(DesktopShareCards.verseCardExportError(dir)!!.contains("folder"))
        val missingParent = File(dir, "absent/out.png")
        assertTrue(DesktopShareCards.verseCardExportError(missingParent)!!.contains("does not exist"))
        assertTrue(DesktopShareCards.milestoneCardExportError(null)!!.contains("mark card PNG"))
        assertTrue(DesktopShareCards.milestoneCardExportError(dir)!!.contains("folder"))
    }

    @Test
    fun writeVerseCardWritesAtomicallyAndRejectsBadTargets() {
        val dir = tempDir()
        val target = File(dir, "verse.png")

        assertNull(DesktopShareCards.writeVerseCard(spec, target))
        assertTrue(target.isFile)
        val decoded = ImageIO.read(target)
        assertNotNull(decoded)
        assertEquals(1200, decoded.width)
        val firstBytes = target.readBytes()

        // Replacing an existing card with another background works atomically.
        assertNull(DesktopShareCards.writeVerseCard(spec.copy(background = 1), target))
        assertFalse(firstBytes.contentEquals(target.readBytes()))
        assertEquals(1200, ImageIO.read(target).width)
        // No temporary files are left behind.
        assertEquals(listOf("verse.png"), dir.list()!!.sorted())

        // A directory is rejected and nothing is written into it.
        val error = DesktopShareCards.writeVerseCard(spec, dir)
        assertNotNull(error)
        assertEquals(listOf("verse.png"), dir.list()!!.sorted())

        val missing = File(dir, "nope/card.png")
        assertNotNull(DesktopShareCards.writeVerseCard(spec, missing))
        assertFalse(missing.exists())
        assertFalse(missing.parentFile.exists())
        // Failed writes must not leave temp files either.
        assertEquals(listOf("verse.png"), dir.list()!!.sorted())
    }

    @Test
    fun writeMilestoneCardWritesDecodablePng() {
        val dir = tempDir()
        val target = File(dir, "mark.png")
        assertNull(DesktopShareCards.writeMilestoneCard(milestone, target, Date(0L), Locale.US))
        assertTrue(target.isFile)
        val decoded = ImageIO.read(target)
        assertNotNull(decoded)
        assertEquals(1500, decoded.height)

        val error = DesktopShareCards.writeMilestoneCard(milestone, dir, Date(0L), Locale.US)
        assertNotNull(error)
        assertEquals(listOf("mark.png"), dir.list()!!.sorted())
    }
}
