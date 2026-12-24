package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.VerseCardSpec
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.font.LineBreakMeasurer
import java.awt.font.TextAttribute
import java.awt.font.TextLayout
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.AttributedString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.imageio.ImageIO

/**
 * Headless share-card renderer for Linux, matching the Android and macOS card
 * designs (Android `VerseCard.kt` / `MarkCard.kt`, macOS `VerseCard.swift` /
 * `MarkCardView`). Draws into a 1200×1500 ARGB image with Java2D, so it needs
 * no display and no Compose UI; the UI only previews the rendered image and
 * writes its PNG through the usual save dialog.
 *
 * The card content and palette rules come from the shared [VerseCardSpec]
 * (`VerseCardSpec.kt`, synced from Android). Verse text is drawn in full: the
 * body font shrinks from 62 to 32 px to fit the 820 px verse area, and never
 * truncates. Metadata keeps the Android layout positions (rule y=210,
 * reference y=1230, translation y=1284, credit y=1310, wordmark y=1410).
 */
object DesktopShareCards {
    const val WIDTH = 1200
    const val HEIGHT = 1500
    const val MARGIN = 110f

    private val contentWidth = WIDTH - 2 * MARGIN

    data class CardPalette(
        val top: Int,
        val bottom: Int,
        val ink: Int,
        val muted: Int,
        val accent: Int
    )

    /** Same four gradients as Android `VerseCard.palettes` and macOS `cardPalettes`. */
    val palettes: List<CardPalette> = listOf(
        CardPalette(
            top = 0xFFF4EFE5.toInt(),
            bottom = 0xFFE7DCC7.toInt(),
            ink = 0xFF241F18.toInt(),
            muted = 0xFF6F6353.toInt(),
            accent = 0xFF8A6A3B.toInt()
        ),
        CardPalette(
            top = 0xFF1F2531.toInt(),
            bottom = 0xFF0E1015.toInt(),
            ink = 0xFFF3EEE4.toInt(),
            muted = 0xFFB7AE9E.toInt(),
            accent = 0xFFD2B47F.toInt()
        ),
        CardPalette(
            top = 0xFFFBFAF6.toInt(),
            bottom = 0xFFEDE8DC.toInt(),
            ink = 0xFF23201A.toInt(),
            muted = 0xFF7A7264.toInt(),
            accent = 0xFF7C6A4E.toInt()
        ),
        CardPalette(
            top = 0xFFE7EBE2.toInt(),
            bottom = 0xFFD3DACC.toInt(),
            ink = 0xFF1F241C.toInt(),
            muted = 0xFF61695A.toInt(),
            accent = 0xFF5C6B4C.toInt()
        )
    )

    fun palette(index: Int): CardPalette = palettes[index.mod(palettes.size)]

    internal data class VerseBodyFit(
        val fontSize: Float,
        val font: Font,
        val lines: List<TextLayout>,
        val lineAdvance: Float,
        val lineAscent: Float,
        val consumed: Int
    ) {
        val height: Float get() = lines.size * lineAdvance
    }

    fun renderVerseCard(spec: VerseCardSpec): BufferedImage {
        val image = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB)
        val g = graphics(image)
        try {
            val p = palette(spec.background)
            val top = Color(p.top, true)
            val bottom = Color(p.bottom, true)
            val ink = Color(p.ink, true)
            val muted = Color(p.muted, true)
            val accent = Color(p.accent, true)
            val frc = g.fontRenderContext

            g.paint = GradientPaint(0f, 0f, top, WIDTH.toFloat(), HEIGHT.toFloat(), bottom)
            g.fillRect(0, 0, WIDTH, HEIGHT)

            // A quiet rule above the verse, then the verse, then the credit.
            g.color = accent
            g.stroke = BasicStroke(3f)
            g.draw(Line2D.Float(MARGIN, 210f, MARGIN + 64f, 210f))

            val body = fitVerseBody(spec.verseText, frc)
            if (body.lines.isNotEmpty()) {
                val topY = 280f
                val bottomY = 1150f
                val y = topY + maxOf(0f, (bottomY - topY - body.height) / 2f)
                drawLines(g, body.lines, MARGIN, y, body.lineAscent, body.lineAdvance, ink)
            }

            drawSingleLine(g, spec.reference, sans(44f, bold = true), MARGIN, 1230f, accent, frc)
            drawSingleLine(g, spec.translationName, sans(27f), MARGIN, 1284f, muted, frc)

            if (spec.attribution.isNotEmpty()) {
                val creditFont = sans(27f)
                val creditLines = wrapText(spec.attribution, creditFont, contentWidth, frc)
                val advance = lineAdvance(creditFont, 1.15f, frc)
                val ascent = creditFont.getLineMetrics("Ag", frc).ascent
                drawLines(g, creditLines, MARGIN, 1310f, ascent, advance, muted)
            }

            drawSingleLine(g, "EMMAUS", sans(24f), MARGIN, HEIGHT - 90f, muted, frc, tracking = 0.18f)
        } finally {
            g.dispose()
        }
        return image
    }

    /**
     * The Journey mark card, mirroring Android `MarkCard.kt`: palette 0 only,
     * label and rule at the top, a one-line serif title that shrinks to fit,
     * wrapped detail at 68 px line steps, the date and the wordmark.
     */
    fun renderMilestoneCard(
        milestone: Milestone,
        date: Date = Date(),
        locale: Locale = DesktopStrings.javaLocale
    ): BufferedImage {
        val image = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB)
        val g = graphics(image)
        try {
            val p = palette(0)
            val ink = Color(p.ink, true)
            val muted = Color(p.muted, true)
            val accent = Color(p.accent, true)
            val frc = g.fontRenderContext

            g.paint = GradientPaint(
                0f, 0f, Color(p.top, true),
                WIDTH.toFloat(), HEIGHT.toFloat(), Color(p.bottom, true)
            )
            g.fillRect(0, 0, WIDTH, HEIGHT)

            g.color = accent
            g.stroke = BasicStroke(3f)
            g.draw(Line2D.Float(MARGIN, 230f, MARGIN + 64f, 230f))

            val cardLabel = DesktopStrings.text(DesktopStringKeys.mark_card_label)
            val cardTitle = milestoneTitle(milestone)
            val cardDetail = milestoneDetail(milestone)
            drawSingleLine(
                g, cardLabel, sans(30f), MARGIN, 320f, muted, frc, tracking = 0.18f
            )
            drawSingleLine(
                g, cardTitle, fitTitleFont(cardTitle, frc), MARGIN, 460f, ink, frc
            )

            val detailFont = serif(50f)
            val detailLines = wrapDetail(cardDetail, detailFont, contentWidth, frc)
            var baseline = 570f
            for (line in detailLines) {
                drawSingleLine(g, line, detailFont, MARGIN, baseline, muted, frc)
                baseline += 68f
            }

            val dateText = SimpleDateFormat("MMMM d, yyyy", locale).format(date)
            drawSingleLine(g, dateText, sans(38f), MARGIN, 1260f, accent, frc)
            drawSingleLine(g, "EMMAUS", sans(30f), MARGIN, 1360f, muted, frc, tracking = 0.35f)
        } finally {
            g.dispose()
        }
        return image
    }

    internal fun fitVerseBody(text: String, frc: FontRenderContext): VerseBodyFit {
        var size = 62f
        while (true) {
            val font = serif(size)
            val lines = wrapText(text, font, contentWidth, frc)
            val advance = lineAdvance(font, 1.22f, frc)
            val ascent = font.getLineMetrics("Ag", frc).ascent
            val fit = VerseBodyFit(
                fontSize = size,
                font = font,
                lines = lines,
                lineAdvance = advance,
                lineAscent = ascent,
                consumed = lines.sumOf { it.characterCount }
            )
            if (fit.height <= 820f || size <= 34f) return fit
            size -= 3f
        }
    }

    internal fun fitTitleFont(title: String, frc: FontRenderContext): Font {
        var size = 86f
        while (measureText(title, serif(size, bold = true), frc) > contentWidth && size > 52f) {
            size -= 4f
        }
        return serif(size, bold = true)
    }

    internal fun wrapDetail(
        text: String,
        font: Font,
        maxWidth: Float,
        frc: FontRenderContext
    ): List<String> {
        if (text.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        val line = StringBuilder()
        for (word in text.split(" ")) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (measureText(candidate, font, frc) > maxWidth && line.isNotEmpty()) {
                lines += line.toString()
                line.setLength(0)
                line.append(word)
            } else {
                line.setLength(0)
                line.append(candidate)
            }
        }
        if (line.isNotEmpty()) lines += line.toString()
        return lines
    }

    internal fun measureText(
        text: String,
        font: Font,
        frc: FontRenderContext,
        tracking: Float = 0f
    ): Float = if (text.isEmpty()) 0f else textLayout(text, font, frc, tracking).advance

    fun verseCardPng(spec: VerseCardSpec): ByteArray = pngBytes(renderVerseCard(spec))

    fun milestoneCardPng(
        milestone: Milestone,
        date: Date = Date(),
        locale: Locale = DesktopStrings.javaLocale
    ): ByteArray = pngBytes(renderMilestoneCard(milestone, date, locale))

    fun verseCardFileName(reference: String): String {
        val label = reference.trim().ifEmpty {
            DesktopStrings.text(DesktopStringKeys.desktop_share_filename_card)
        }
        return DesktopExports.safeFileName(
            DesktopStrings.text(DesktopStringKeys.desktop_share_filename_verse, label),
            "png",
            DesktopStrings.text(DesktopStringKeys.desktop_share_filename_verse_fallback)
        )
    }

    fun milestoneCardFileName(title: String): String {
        val label = title.trim().ifEmpty {
            DesktopStrings.text(DesktopStringKeys.desktop_share_filename_card)
        }
        return DesktopExports.safeFileName(
            DesktopStrings.text(DesktopStringKeys.desktop_share_filename_mark, label),
            "png",
            DesktopStrings.text(DesktopStringKeys.desktop_share_filename_mark_fallback)
        )
    }

    fun verseCardExportError(target: File?): String? = DesktopExports.exportError(
        target,
        DesktopStrings.text(DesktopStringKeys.desktop_share_kind_verse_png),
        "png",
        DesktopStrings.text(DesktopStringKeys.desktop_share_example_verse_png)
    )

    fun milestoneCardExportError(target: File?): String? = DesktopExports.exportError(
        target,
        DesktopStrings.text(DesktopStringKeys.desktop_share_kind_mark_png),
        "png",
        DesktopStrings.text(DesktopStringKeys.desktop_share_example_mark_png)
    )

    fun writeVerseCard(spec: VerseCardSpec, target: File): String? {
        verseCardExportError(target)?.let { return it }
        val bytes = try {
            verseCardPng(spec)
        } catch (error: Exception) {
            return renderError(DesktopStrings.text(DesktopStringKeys.desktop_share_verse_kind), error)
        }
        return DesktopExports.writeBytesAtomically(bytes, target)
    }

    fun writeMilestoneCard(
        milestone: Milestone,
        target: File,
        date: Date = Date(),
        locale: Locale = DesktopStrings.javaLocale
    ): String? {
        milestoneCardExportError(target)?.let { return it }
        val bytes = try {
            milestoneCardPng(milestone, date, locale)
        } catch (error: Exception) {
            return renderError(DesktopStrings.text(DesktopStringKeys.desktop_share_mark_kind), error)
        }
        return DesktopExports.writeBytesAtomically(bytes, target)
    }

    private fun renderError(kind: String, error: Exception): String {
        val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        return DesktopStrings.text(DesktopStringKeys.desktop_share_render_failed, kind, reason)
    }

    private fun pngBytes(image: BufferedImage): ByteArray {
        val out = ByteArrayOutputStream()
        check(ImageIO.write(image, "png", out)) {
            DesktopStrings.text(DesktopStringKeys.desktop_share_no_png_writer)
        }
        return out.toByteArray()
    }

    private fun graphics(image: BufferedImage): Graphics2D = image.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
        setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    }

    private fun serif(size: Float, bold: Boolean = false): Font =
        Font(Font.SERIF, if (bold) Font.BOLD else Font.PLAIN, 1).deriveFont(size)

    private fun sans(size: Float, bold: Boolean = false): Font =
        Font(Font.SANS_SERIF, if (bold) Font.BOLD else Font.PLAIN, 1).deriveFont(size)

    private fun attributed(text: String, font: Font, tracking: Float): AttributedString =
        AttributedString(text).apply {
            addAttribute(TextAttribute.FONT, font)
            if (tracking != 0f) addAttribute(TextAttribute.TRACKING, tracking)
        }

    private fun textLayout(
        text: String,
        font: Font,
        frc: FontRenderContext,
        tracking: Float = 0f
    ): TextLayout = TextLayout(attributed(text, font, tracking).iterator, frc)

    private fun wrapText(
        text: String,
        font: Font,
        maxWidth: Float,
        frc: FontRenderContext,
        tracking: Float = 0f
    ): List<TextLayout> {
        if (text.isEmpty()) return emptyList()
        val measurer = LineBreakMeasurer(attributed(text, font, tracking).iterator, frc)
        val lines = mutableListOf<TextLayout>()
        var guard = 0
        val limit = text.length + 2
        while (measurer.position < text.length && guard < limit) {
            val layout = measurer.nextLayout(maxWidth) ?: break
            lines += layout
            if (layout.characterCount <= 0 && measurer.position >= text.length) break
            guard++
        }
        return lines
    }

    private fun lineAdvance(font: Font, multiplier: Float, frc: FontRenderContext): Float {
        val metrics = font.getLineMetrics("Ag", frc)
        return (metrics.ascent + metrics.descent + metrics.leading) * multiplier
    }

    private fun drawLines(
        g: Graphics2D,
        lines: List<TextLayout>,
        x: Float,
        top: Float,
        ascent: Float,
        advance: Float,
        color: Color
    ) {
        g.color = color
        var baseline = top + ascent
        for (line in lines) {
            line.draw(g, x, baseline)
            baseline += advance
        }
    }

    private fun drawSingleLine(
        g: Graphics2D,
        text: String,
        font: Font,
        x: Float,
        baseline: Float,
        color: Color,
        frc: FontRenderContext,
        tracking: Float = 0f
    ) {
        if (text.isEmpty()) return
        g.color = color
        textLayout(text, font, frc, tracking).draw(g, x, baseline)
    }
}
