package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.HandoutInputs
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream
import java.text.Bidi

/**
 * Writes the same chapter handout content as `Handout.kt` to an A4 PDF with
 * PDFBox (Apache-2.0). Runs headless: no AWT, no printer, no display.
 *
 * Text wraps at word boundaries (long words break by character), pages break
 * only between lines, and every page carries a "Page x of y" footer. Latin text
 * uses the standard Helvetica fonts; characters outside WinAnsi are drawn with
 * an embedded subset of DejaVu Sans (Bitstream Vera and Arev Fonts licences,
 * 759,720-byte font file, about 382 KB compressed in the app jar), covering
 * Greek, Hebrew, Cyrillic, Arabic/Persian and Turkish letters, with RTL bidi
 * reordering and genuine Bidi_Mirrored symbol mirroring. Unsupported combining
 * marks are dropped; Arabic alif wasla and Persian heh with yeh above fold to
 * their base letters. If that font is missing the export still succeeds with
 * "?" replacements. Scripts it does not cover (for example CJK, Thai or Indic)
 * are detected and named in a printed notice instead of silently becoming "?".
 */
object DesktopHandoutPdf {
    private const val MARGIN = 56f
    private const val FOOTER_SPACE = 26f
    private const val PAGE_WIDTH = 595f // A4, matching Android's HandoutPdf
    private const val PAGE_HEIGHT = 842f
    private const val UNICODE_FONT_RESOURCE = "/fonts/DejaVuSans.ttf"

    private data class FontStyle(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val size: Float = 11f
    )

    private data class Run(val text: String, val style: FontStyle)

    private data class Paragraph(
        val runs: List<Run>,
        val spaceBefore: Float = 0f,
        val spaceAfter: Float = 0f
    )

    private data class Fragment(val text: String, val style: FontStyle)

    private data class Line(
        val fragments: List<Fragment>,
        val gapBefore: Float,
        val height: Float,
        val maxSize: Float
    )

    private data class PositionedLine(val top: Float, val line: Line)

    private data class TextRun(val font: PDFont, val text: String)

    private class Fonts(unicodeFont: PDFont?) {
        val regular: PDFont = PDType1Font.HELVETICA
        val bold: PDFont = PDType1Font.HELVETICA_BOLD
        val italic: PDFont = PDType1Font.HELVETICA_OBLIQUE
        val unicode: PDFont? = unicodeFont

        fun of(style: FontStyle): PDFont = when {
            style.bold -> bold
            style.italic -> italic
            else -> regular
        }
    }

    /** Picks a font per character, falling back to the embedded Unicode font. */
    private class Encoder(private val fonts: Fonts) {
        private val supportCache = HashMap<PDFont, HashMap<Int, Boolean>>()
        private val widthCache = HashMap<Pair<FontStyle, String>, Float>()
        private val unsupportedChars = linkedSetOf<Int>()

        val unsupported: Set<Int> get() = unsupportedChars

        /**
         * Splits [raw] into runs by the font that can draw each character. The
         * primary style font is preferred so Latin keeps its bold/italic face;
         * characters it cannot encode use the Unicode fallback when available.
         */
        fun runs(style: FontStyle, raw: String): List<TextRun> {
            if (raw.isEmpty()) return emptyList()
            val out = mutableListOf<TextRun>()
            var index = 0
            while (index < raw.length) {
                val codePoint = raw.codePointAt(index)
                piece(style, codePoint)?.let { piece ->
                    val last = out.lastOrNull()
                    if (last != null && last.font === piece.font) {
                        out[out.lastIndex] = TextRun(piece.font, last.text + piece.text)
                    } else {
                        out += piece
                    }
                }
                index += Character.charCount(codePoint)
            }
            return out
        }

        /**
         * Resolves one code point to its font and text, or null for control
         * characters and unsupported combining marks (Mn/Me) that should be
         * dropped silently. Unsupported base/standalone characters become "?"
         * and are recorded for the printed notice.
         */
        fun piece(style: FontStyle, codePoint: Int): TextRun? {
            val normalized = normalize(codePoint)
            if (normalized.isEmpty()) return null
            val primary = fonts.of(style)
            val unicode = fonts.unicode
            return when {
                canRender(primary, codePoint, normalized) -> TextRun(primary, normalized)
                unicode != null && canRender(unicode, codePoint, normalized) ->
                    TextRun(unicode, normalized)
                isDroppedCombiningMark(codePoint) -> null
                else -> {
                    unsupportedChars += codePoint
                    TextRun(primary, "?")
                }
            }
        }

        fun width(style: FontStyle, raw: String): Float = widthCache.getOrPut(style to raw) {
            var total = 0f
            for (run in runs(style, raw)) {
                total += run.font.getStringWidth(run.text) / 1000f * style.size
            }
            total
        }

        private fun normalize(codePoint: Int): String = when (codePoint) {
            // Arabic letter alef wasla has no DejaVu glyph; the plain alif keeps
            // the word readable in PDF text extraction.
            0x0671 -> "\u0627"
            // Arabic letter heh with yeh above (used in Persian) is missing from
            // DejaVu; fold it to the plain heh.
            0x06C0 -> "\u0647"
            '\u00A0'.code, '\t'.code, '\r'.code, '\n'.code -> " "
            in 0x00..0x1F, 0x7F -> ""
            else -> when {
                Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) -> " "
                else -> String(Character.toChars(codePoint))
            }
        }

        private fun isDroppedCombiningMark(codePoint: Int): Boolean {
            val type = Character.getType(codePoint)
            return type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
        }

        private fun canRender(font: PDFont, codePoint: Int, text: String): Boolean {
            val cache = supportCache.getOrPut(font) { HashMap() }
            return cache.getOrPut(codePoint) {
                // PDFBox's getStringWidth encodes the string and rejects glyphs
                // missing from the font with IllegalArgumentException.
                runCatching { font.getStringWidth(text) }.isSuccess
            }
        }
    }

    private fun loadUnicodeFont(document: PDDocument): PDFont? {
        val stream = DesktopHandoutPdf::class.java.getResourceAsStream(UNICODE_FONT_RESOURCE)
            ?: return null
        return try {
            stream.use { PDType0Font.load(document, it, true) }
        } catch (_: Exception) {
            null
        }
    }

    fun bytes(inputs: HandoutInputs): ByteArray = bytes(inputs) { loadUnicodeFont(it) }

    /**
     * Export with an injectable Unicode font loader so tests can exercise the
     * graceful fallback when the bundled font is unavailable.
     */
    internal fun bytes(inputs: HandoutInputs, loadUnicode: (PDDocument) -> PDFont?): ByteArray {
        val document = PDDocument()
        try {
            val unicodeFont = runCatching { loadUnicode(document) }.getOrNull()
            val fonts = Fonts(unicodeFont)
            val encoder = Encoder(fonts)
            val paragraphList = buildParagraphs(inputs).toMutableList()

            // Scan first so the notice can be laid out with the rest of the text.
            for (paragraph in paragraphList) {
                for (run in paragraph.runs) encoder.runs(run.style, run.text)
            }
            if (encoder.unsupported.isNotEmpty()) {
                paragraphList += Paragraph(
                    listOf(Run(unsupportedNotice(encoder.unsupported, unicodeFont != null), FontStyle(size = 9f))),
                    spaceBefore = 12f
                )
            }

            val contentWidth = PAGE_WIDTH - 2 * MARGIN
            val lines = layout(paragraphList, contentWidth, encoder)
            val pages = paginate(lines, MARGIN, PAGE_HEIGHT - MARGIN - FOOTER_SPACE)

            document.documentInformation.title = inputs.reference
            document.documentInformation.creator = "Emmaus"
            val total = pages.size
            for ((pageIndex, pageLines) in pages.withIndex()) {
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    for (positioned in pageLines) {
                        val line = positioned.line
                        val baselineFromTop = positioned.top + line.maxSize * 0.92f
                        val pdfY = PAGE_HEIGHT - baselineFromTop
                        drawLine(stream, encoder, line, MARGIN, pdfY)
                    }
                    drawFooter(stream, encoder, pageIndex + 1, total)
                }
            }
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun unsupportedNotice(unsupported: Set<Int>, fontAvailable: Boolean): String {
        val sample = unsupported.take(8).joinToString(", ") { codePoint ->
            "U+" + codePoint.toString(16).uppercase().padStart(4, '0')
        }
        val count = unsupported.size
        if (!fontAvailable) {
            return DesktopStrings.plural(
                DesktopStringKeys.desktop_handout_pdf_unsupported_missing,
                count,
                sample
            )
        }
        val scripts = unsupported.mapNotNull(::scriptLabel).distinct().sorted()
        return if (scripts.isEmpty()) {
            DesktopStrings.plural(
                DesktopStringKeys.desktop_handout_pdf_unsupported_plain,
                count,
                sample
            )
        } else {
            DesktopStrings.plural(
                DesktopStringKeys.desktop_handout_pdf_unsupported_scripts,
                count,
                scripts.joinToString(", "),
                sample
            )
        }
    }

    private fun scriptLabel(codePoint: Int): String? = when (codePoint) {
        in 0x0370..0x03FF, in 0x1F00..0x1FFF -> DesktopStrings.text(DesktopStringKeys.settings_lang_greek)
        in 0x0400..0x052F -> DesktopStrings.text(DesktopStringKeys.desktop_script_cyrillic)
        in 0x0590..0x05FF -> DesktopStrings.text(DesktopStringKeys.settings_lang_hebrew)
        in 0x0600..0x06FF, in 0x0750..0x077F, in 0x08A0..0x08FF,
        in 0xFB50..0xFDFF, in 0xFE70..0xFEFF -> DesktopStrings.text(DesktopStringKeys.desktop_script_arabic_persian)
        in 0x2E80..0x9FFF, in 0xF900..0xFAFF, in 0x20000..0x2FA1F -> DesktopStrings.text(DesktopStringKeys.desktop_script_cjk)
        in 0x1100..0x11FF, in 0xAC00..0xD7AF -> DesktopStrings.text(DesktopStringKeys.desktop_script_hangul)
        in 0x3040..0x30FF -> DesktopStrings.text(DesktopStringKeys.desktop_script_japanese_kana)
        in 0x0E00..0x0E7F -> DesktopStrings.text(DesktopStringKeys.desktop_script_thai)
        in 0x1000..0x109F -> DesktopStrings.text(DesktopStringKeys.desktop_script_myanmar)
        in 0x0900..0x0DFF -> DesktopStrings.text(DesktopStringKeys.desktop_script_indic)
        in 0x1F000..0x1FAFF -> DesktopStrings.text(DesktopStringKeys.desktop_script_emoji)
        else -> null
    }

    /**
     * Draws one line in visual order using `java.text.Bidi`, so RTL runs
     * (Hebrew, Arabic, Persian) read correctly on the page and PDFBox's text
     * extractor can recover the original logical order. Styling is preserved
     * per character across fragment boundaries.
     */
    private fun drawLine(
        stream: PDPageContentStream,
        encoder: Encoder,
        line: Line,
        xStart: Float,
        y: Float
    ) {
        val codePoints = mutableListOf<Int>()
        val styles = mutableListOf<FontStyle>()
        val charOffsets = mutableListOf<Int>()
        val logical = StringBuilder()
        for (fragment in line.fragments) {
            var index = 0
            while (index < fragment.text.length) {
                val codePoint = fragment.text.codePointAt(index)
                charOffsets += logical.length
                codePoints += codePoint
                styles += fragment.style
                logical.appendCodePoint(codePoint)
                index += Character.charCount(codePoint)
            }
        }
        if (codePoints.isEmpty()) return

        val bidi = Bidi(logical.toString(), Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
        val count = bidi.runCount
        val levels = ByteArray(count) { bidi.getRunLevel(it).toByte() }
        val runOrder = Array(count) { it }
        Bidi.reorderVisually(levels, 0, runOrder, 0, count)
        val visualCodePoints = mutableListOf<Int>()
        val visualStyles = mutableListOf<FontStyle>()
        for (run in runOrder) {
            val start = bidi.getRunStart(run)
            val limit = bidi.getRunLimit(run)
            val inRun = codePoints.indices.filter { charOffsets[it] in start until limit }
            if ((levels[run].toInt() and 1) == 1) {
                for (i in inRun.asReversed()) {
                    // Unicode Bidi rule L4: paired brackets resolve mirrored in RTL runs.
                    visualCodePoints += mirrorCodePoint(codePoints[i])
                    visualStyles += styles[i]
                }
            } else {
                for (i in inRun) {
                    visualCodePoints += codePoints[i]
                    visualStyles += styles[i]
                }
            }
        }

        var x = xStart
        var pendingFont: PDFont? = null
        var pendingSize = 0f
        val pendingText = StringBuilder()

        fun flushPending() {
            val font = pendingFont ?: return
            if (pendingText.isEmpty()) return
            val text = pendingText.toString()
            stream.beginText()
            stream.setFont(font, pendingSize)
            stream.newLineAtOffset(x, y)
            stream.showText(text)
            stream.endText()
            x += font.getStringWidth(text) / 1000f * pendingSize
            pendingText.setLength(0)
            pendingFont = null
        }

        for (index in visualCodePoints.indices) {
            val style = visualStyles[index]
            val piece = encoder.piece(style, visualCodePoints[index]) ?: continue
            if (pendingFont != null && (pendingFont !== piece.font || pendingSize != style.size)) {
                flushPending()
            }
            pendingFont = piece.font
            pendingSize = style.size
            pendingText.append(piece.text)
        }
        flushPending()
    }

    /** Mirrors genuine Bidi_Mirrored brackets and symbols for RTL output (Unicode Bidi rule L4). */
    private fun mirrorCodePoint(codePoint: Int): Int = when (codePoint) {
        '('.code -> ')'.code
        ')'.code -> '('.code
        '['.code -> ']'.code
        ']'.code -> '['.code
        '{'.code -> '}'.code
        '}'.code -> '{'.code
        '<'.code -> '>'.code
        '>'.code -> '<'.code
        0x00AB -> 0x00BB
        0x00BB -> 0x00AB
        0x2039 -> 0x203A
        0x203A -> 0x2039
        0x27E8 -> 0x27E9
        0x27E9 -> 0x27E8
        0x3008 -> 0x3009
        0x3009 -> 0x3008
        0x300A -> 0x300B
        0x300B -> 0x300A
        0x300C -> 0x300D
        0x300D -> 0x300C
        0x300E -> 0x300F
        0x300F -> 0x300E
        0x3010 -> 0x3011
        0x3011 -> 0x3010
        0x3014 -> 0x3015
        0x3015 -> 0x3014
        0x3016 -> 0x3017
        0x3017 -> 0x3016
        0x3018 -> 0x3019
        0x3019 -> 0x3018
        0x301A -> 0x301B
        0x301B -> 0x301A
        0x2208 -> 0x220B
        0x2209 -> 0x220C
        0x220A -> 0x220D
        0x220B -> 0x2208
        0x220C -> 0x2209
        0x220D -> 0x220A
        0x2264 -> 0x2265
        0x2265 -> 0x2264
        0x2266 -> 0x2267
        0x2267 -> 0x2266
        0x226A -> 0x226B
        0x226B -> 0x226A
        0x226E -> 0x226F
        0x226F -> 0x226E
        0x2270 -> 0x2271
        0x2271 -> 0x2270
        0x2272 -> 0x2273
        0x2273 -> 0x2272
        0x2274 -> 0x2275
        0x2275 -> 0x2274
        0x2276 -> 0x2277
        0x2277 -> 0x2276
        0x2278 -> 0x2279
        0x2279 -> 0x2278
        0x227A -> 0x227B
        0x227B -> 0x227A
        0x227C -> 0x227D
        0x227D -> 0x227C
        0x227E -> 0x227F
        0x227F -> 0x227E
        0x2280 -> 0x2281
        0x2281 -> 0x2280
        0x2282 -> 0x2283
        0x2283 -> 0x2282
        0x2284 -> 0x2285
        0x2285 -> 0x2284
        0x2286 -> 0x2287
        0x2287 -> 0x2286
        0x2288 -> 0x2289
        0x2289 -> 0x2288
        0x228A -> 0x228B
        0x228B -> 0x228A
        else -> codePoint
    }

    private fun isLayoutWhitespace(ch: Char): Boolean =
        ch == ' ' || ch == '\t' || ch == '\u00A0' ||
            Character.isWhitespace(ch) || Character.isSpaceChar(ch)

    private fun drawFooter(
        stream: PDPageContentStream,
        encoder: Encoder,
        page: Int,
        total: Int
    ) {
        val style = FontStyle(size = 9f)
        val text = DesktopStrings.text(DesktopStringKeys.desktop_handout_pdf_page, page, total)
        val width = encoder.width(style, text)
        var x = (PAGE_WIDTH - width) / 2f
        for (run in encoder.runs(style, text)) {
            if (run.text.isEmpty()) continue
            stream.beginText()
            stream.setFont(run.font, style.size)
            stream.newLineAtOffset(x, 30f)
            stream.showText(run.text)
            stream.endText()
            x += run.font.getStringWidth(run.text) / 1000f * style.size
        }
    }

    private fun buildParagraphs(inputs: HandoutInputs): List<Paragraph> {
        val out = mutableListOf<Paragraph>()
        val normal = FontStyle()
        val bold = FontStyle(bold = true)
        out += Paragraph(
            listOf(Run(inputs.reference, FontStyle(bold = true, size = 26f))),
            spaceAfter = 4f
        )
        out += Paragraph(
            listOf(Run(inputs.translationName, FontStyle(italic = true, size = 13f))),
            spaceAfter = 12f
        )
        for ((number, text) in inputs.verses) {
            out += Paragraph(
                listOf(Run("$number ", bold), Run(text.trim(), normal)),
                spaceAfter = 8f
            )
        }
        if (inputs.notes.isNotEmpty()) {
            out += Paragraph(
                listOf(
                    Run(
                        DesktopStrings.text(DesktopStringKeys.app_tab_notes),
                        FontStyle(bold = true, size = 15f)
                    )
                ),
                spaceBefore = 6f,
                spaceAfter = 4f
            )
            for ((number, body) in inputs.notes.toSortedMap()) {
                out += Paragraph(
                    listOf(
                        Run("$number  ", bold),
                        Run(body.trim().replace("\n", " "), normal)
                    ),
                    spaceAfter = 3f
                )
            }
        }
        if (inputs.credit.isNotBlank()) {
            out += Paragraph(
                listOf(
                    Run(
                        DesktopStrings.text(DesktopStringKeys.desktop_handout_pdf_scripture_credit, inputs.credit),
                        FontStyle(size = 9f)
                    )
                ),
                spaceBefore = 12f,
                spaceAfter = 2f
            )
        }
        out += Paragraph(
            listOf(
                Run(
                    DesktopStrings.text(DesktopStringKeys.desktop_handout_pdf_prepared, inputs.exportedOn),
                    FontStyle(size = 9f)
                )
            ),
            spaceBefore = if (inputs.credit.isNotBlank()) 0f else 12f
        )
        return out
    }

    private fun widthOf(style: FontStyle, encoder: Encoder, text: String): Float =
        encoder.width(style, text)

    private fun layout(
        paragraphs: List<Paragraph>,
        contentWidth: Float,
        encoder: Encoder
    ): List<Line> {
        val lines = mutableListOf<Line>()
        val current = mutableListOf<Fragment>()
        var currentWidth = 0f
        var currentMaxSize = 0f
        var pendingGap = 0f

        fun addFragment(text: String, style: FontStyle) {
            if (text.isEmpty()) return
            val last = current.lastOrNull()
            if (last != null && last.style == style) {
                current[current.lastIndex] = Fragment(last.text + text, style)
            } else {
                current += Fragment(text, style)
            }
            currentMaxSize = maxOf(currentMaxSize, style.size)
        }

        fun flush(gap: Float) {
            if (current.isEmpty()) return
            lines += Line(
                fragments = current.toList(),
                gapBefore = gap,
                height = maxOf(currentMaxSize, 1f) * 1.35f,
                maxSize = maxOf(currentMaxSize, 1f)
            )
            current.clear()
            currentWidth = 0f
            currentMaxSize = 0f
        }

        for (paragraph in paragraphs) {
            pendingGap += paragraph.spaceBefore
            for (run in paragraph.runs) {
                val style = run.style
                val text = run.text
                var index = 0
                while (index < text.length) {
                    val ch = text[index]
                    if (ch == '\n' || ch == '\r') {
                        if (ch == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                        flush(pendingGap)
                        pendingGap = 0f
                        index++
                        continue
                    }
                    if (isLayoutWhitespace(ch)) {
                        var end = index
                        while (end < text.length && isLayoutWhitespace(text[end]) &&
                            text[end] != '\n' && text[end] != '\r'
                        ) {
                            end++
                        }
                        if (end == index) end++ // always advance, never spin on odd whitespace
                        val spaces = " ".repeat(end - index)
                        if (current.isNotEmpty()) {
                            val spacesWidth = widthOf(style, encoder, spaces)
                            if (currentWidth + spacesWidth <= contentWidth) {
                                addFragment(spaces, style)
                                currentWidth += spacesWidth
                            } else {
                                flush(pendingGap)
                                pendingGap = 0f
                            }
                        }
                        index = end
                        continue
                    }
                    var end = index
                    while (end < text.length && !isLayoutWhitespace(text[end])) end++
                    if (end == index) end++ // defensive: every iteration advances
                    val word = text.substring(index, end)
                    val wordWidth = widthOf(style, encoder, word)
                    if (wordWidth > contentWidth) {
                        if (current.isNotEmpty()) {
                            flush(pendingGap)
                            pendingGap = 0f
                        }
                        val chunk = StringBuilder()
                        var charIndex = 0
                        while (charIndex < word.length) {
                            val codePoint = word.codePointAt(charIndex)
                            val step = Character.charCount(codePoint)
                            val candidate = word.substring(charIndex, charIndex + step)
                            val next = chunk.toString() + candidate
                            if (chunk.isNotEmpty() &&
                                widthOf(style, encoder, next) > contentWidth
                            ) {
                                val chunkText = chunk.toString()
                                addFragment(chunkText, style)
                                currentWidth += widthOf(style, encoder, chunkText)
                                flush(pendingGap)
                                pendingGap = 0f
                                chunk.setLength(0)
                            }
                            chunk.append(candidate)
                            charIndex += step
                        }
                        if (chunk.isNotEmpty()) {
                            val chunkText = chunk.toString()
                            if (current.isNotEmpty() &&
                                currentWidth + widthOf(style, encoder, chunkText) > contentWidth
                            ) {
                                flush(pendingGap)
                                pendingGap = 0f
                            }
                            addFragment(chunkText, style)
                            currentWidth += widthOf(style, encoder, chunkText)
                        }
                        index = end
                        continue
                    }
                    if (current.isNotEmpty() && currentWidth + wordWidth > contentWidth) {
                        flush(pendingGap)
                        pendingGap = 0f
                    }
                    addFragment(word, style)
                    currentWidth += wordWidth
                    index = end
                }
            }
            flush(pendingGap)
            pendingGap = 0f
            pendingGap += paragraph.spaceAfter
        }
        flush(0f)
        return lines
    }

    private fun paginate(lines: List<Line>, top: Float, bottom: Float): List<List<PositionedLine>> {
        val pages = mutableListOf<MutableList<PositionedLine>>()
        var page = mutableListOf<PositionedLine>()
        var y = top
        for (line in lines) {
            val gap = if (page.isEmpty()) 0f else line.gapBefore
            if (page.isNotEmpty() && y + gap + line.height > bottom) {
                pages += page
                page = mutableListOf()
                y = top
            }
            val usedGap = if (page.isEmpty()) 0f else gap
            y += usedGap
            page += PositionedLine(y, line)
            y += line.height
        }
        if (page.isNotEmpty() || pages.isEmpty()) pages += page
        return pages
    }
}
