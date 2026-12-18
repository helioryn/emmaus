package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.HandoutInputs
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType1Font
import java.io.ByteArrayOutputStream

/**
 * Writes the same chapter handout content as `Handout.kt` to an A4 PDF with
 * PDFBox (Apache-2.0). Runs headless: no AWT, no printer, no display.
 *
 * Text wraps at word boundaries (long words break by character), pages break
 * only between lines, and every page carries a "Page x of y" footer. The
 * standard Helvetica fonts keep the file small and deterministic; characters
 * outside their encoding are folded to safe equivalents or "?" instead of
 * failing the export.
 */
object DesktopHandoutPdf {
    private const val MARGIN = 56f
    private const val FOOTER_SPACE = 26f
    private const val PAGE_WIDTH = 595f // A4, matching Android's HandoutPdf
    private const val PAGE_HEIGHT = 842f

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

    private class Fonts {
        val regular: PDFont = PDType1Font.HELVETICA
        val bold: PDFont = PDType1Font.HELVETICA_BOLD
        val italic: PDFont = PDType1Font.HELVETICA_OBLIQUE

        fun of(style: FontStyle): PDFont = when {
            style.bold -> bold
            style.italic -> italic
            else -> regular
        }
    }

    /** Folds unsupported characters and remembers per-font support. */
    private class Encoder {
        private val cache = HashMap<PDFont, HashMap<Char, String>>()

        fun safe(font: PDFont, raw: String): String {
            val fontCache = cache.getOrPut(font) { HashMap() }
            val out = StringBuilder(raw.length)
            for (ch in raw) {
                val cached = fontCache[ch]
                if (cached != null) {
                    out.append(cached)
                    continue
                }
                val mapped = mapChar(ch)
                val resolved = if (canRender(font, mapped)) mapped else "?"
                fontCache[ch] = resolved
                out.append(resolved)
            }
            return out.toString()
        }

        private fun mapChar(ch: Char): String = when (ch) {
            '\u2014', '\u2013', '\u2212' -> "-"
            '\u2018', '\u2019', '\u201A' -> "'"
            '\u201C', '\u201D', '\u201E' -> "\""
            '\u2026' -> "..."
            '\u2022' -> "-"
            '\u00A0', '\t', '\r', '\n' -> " "
            else -> ch.toString()
        }

        private fun canRender(font: PDFont, text: String): Boolean =
            runCatching { font.getStringWidth(text) }.isSuccess
    }

    fun bytes(inputs: HandoutInputs): ByteArray {
        val fonts = Fonts()
        val encoder = Encoder()
        val paragraphs = buildParagraphs(inputs)
        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        val lines = layout(paragraphs, contentWidth, fonts, encoder)
        val pages = paginate(lines, MARGIN, PAGE_HEIGHT - MARGIN - FOOTER_SPACE)

        val document = PDDocument()
        try {
            document.documentInformation.title = inputs.reference
            document.documentInformation.creator = "Emmaus"
            val total = pages.size
            for ((pageIndex, pageLines) in pages.withIndex()) {
                val page = PDPage(PDRectangle.A4)
                document.addPage(page)
                PDPageContentStream(document, page).use { stream ->
                    for (positioned in pageLines) {
                        val line = positioned.line
                        var x = MARGIN
                        val baselineFromTop = positioned.top + line.maxSize * 0.92f
                        val pdfY = PAGE_HEIGHT - baselineFromTop
                        for (fragment in line.fragments) {
                            val font = fonts.of(fragment.style)
                            val text = encoder.safe(font, fragment.text)
                            if (text.isEmpty()) continue
                            stream.beginText()
                            stream.setFont(font, fragment.style.size)
                            stream.newLineAtOffset(x, pdfY)
                            stream.showText(text)
                            stream.endText()
                            x += font.getStringWidth(text) / 1000f * fragment.style.size
                        }
                    }
                    drawFooter(stream, fonts, encoder, pageIndex + 1, total)
                }
            }
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun drawFooter(
        stream: PDPageContentStream,
        fonts: Fonts,
        encoder: Encoder,
        page: Int,
        total: Int
    ) {
        val text = "Page $page of $total"
        val font = fonts.regular
        val safe = encoder.safe(font, text)
        val size = 9f
        val width = font.getStringWidth(safe) / 1000f * size
        stream.beginText()
        stream.setFont(font, size)
        stream.newLineAtOffset((PAGE_WIDTH - width) / 2f, 30f)
        stream.showText(safe)
        stream.endText()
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
                listOf(Run("Notes", FontStyle(bold = true, size = 15f))),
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
                listOf(Run("Scripture: ${inputs.credit}", FontStyle(size = 9f))),
                spaceBefore = 12f,
                spaceAfter = 2f
            )
        }
        out += Paragraph(
            listOf(
                Run(
                    "Prepared with Emmaus on ${inputs.exportedOn}.",
                    FontStyle(size = 9f)
                )
            ),
            spaceBefore = if (inputs.credit.isNotBlank()) 0f else 12f
        )
        return out
    }

    private fun widthOf(font: PDFont, size: Float, encoder: Encoder, text: String): Float {
        if (text.isEmpty()) return 0f
        val safe = encoder.safe(font, text)
        return font.getStringWidth(safe) / 1000f * size
    }

    private fun layout(
        paragraphs: List<Paragraph>,
        contentWidth: Float,
        fonts: Fonts,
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
                val font = fonts.of(style)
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
                    if (ch == ' ' || ch == '\t') {
                        var end = index
                        while (end < text.length && (text[end] == ' ' || text[end] == '\t')) end++
                        val spaces = text.substring(index, end).replace('\t', ' ')
                        if (current.isNotEmpty()) {
                            val spacesWidth = widthOf(font, style.size, encoder, spaces)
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
                    while (end < text.length && !text[end].isWhitespace()) end++
                    val word = text.substring(index, end)
                    val wordWidth = widthOf(font, style.size, encoder, word)
                    if (wordWidth > contentWidth) {
                        if (current.isNotEmpty()) {
                            flush(pendingGap)
                            pendingGap = 0f
                        }
                        val chunk = StringBuilder()
                        for (candidateChar in word) {
                            val next = chunk.toString() + candidateChar
                            if (chunk.isNotEmpty() &&
                                widthOf(font, style.size, encoder, next) > contentWidth
                            ) {
                                val chunkText = chunk.toString()
                                addFragment(chunkText, style)
                                currentWidth += widthOf(font, style.size, encoder, chunkText)
                                flush(pendingGap)
                                pendingGap = 0f
                                chunk.setLength(0)
                            }
                            chunk.append(candidateChar)
                        }
                        if (chunk.isNotEmpty()) {
                            val chunkText = chunk.toString()
                            if (current.isNotEmpty() &&
                                currentWidth + widthOf(font, style.size, encoder, chunkText) > contentWidth
                            ) {
                                flush(pendingGap)
                                pendingGap = 0f
                            }
                            addFragment(chunkText, style)
                            currentWidth += widthOf(font, style.size, encoder, chunkText)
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
