package com.btaylor.emmaus.data

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import java.io.File

/**
 * Lays out a chapter handout as an A4 PDF. Pages break only between lines, so no
 * line is cut in half. Uses the same [HandoutInputs] as the Markdown export.
 */
object HandoutPdf {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 56

    fun write(inputs: HandoutInputs, file: File) {
        val contentWidth = PAGE_WIDTH - 2 * MARGIN
        val contentHeight = PAGE_HEIGHT - 2 * MARGIN
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = 0xFF222222.toInt()
        }
        val text = body(inputs)
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.3f)
            .build()

        val document = PdfDocument()
        try {
            var firstLine = 0
            var pageNumber = 1
            do {
                val top = layout.getLineTop(firstLine)
                var lastLine = firstLine
                while (lastLine + 1 < layout.lineCount &&
                    layout.getLineBottom(lastLine + 1) - top <= contentHeight
                ) {
                    lastLine++
                }
                val page = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                )
                val canvas = page.canvas
                canvas.save()
                canvas.translate(MARGIN.toFloat(), (MARGIN - top).toFloat())
                canvas.clipRect(0, top, contentWidth, layout.getLineBottom(lastLine))
                layout.draw(canvas)
                canvas.restore()
                document.finishPage(page)
                firstLine = lastLine + 1
                pageNumber++
            } while (firstLine < layout.lineCount)
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }

    private fun body(inputs: HandoutInputs): SpannableStringBuilder {
        val text = SpannableStringBuilder()
        fun styled(value: String, size: Int? = null, bold: Boolean = false, italic: Boolean = false) {
            val start = text.length
            text.append(value)
            if (size != null) text.setSpan(AbsoluteSizeSpan(size, true), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val style = when {
                bold && italic -> Typeface.BOLD_ITALIC
                bold -> Typeface.BOLD
                italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (style != Typeface.NORMAL) text.setSpan(StyleSpan(style), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        styled(inputs.reference + "\n", size = 26, bold = true)
        styled(inputs.translationName + "\n\n", size = 13, italic = true)
        for ((number, verse) in inputs.verses) {
            styled("$number ", bold = true)
            styled(verse.trim() + "\n\n")
        }
        if (inputs.notes.isNotEmpty()) {
            styled("Notes\n", size = 15, bold = true)
            for ((number, note) in inputs.notes.toSortedMap()) {
                styled("$number  ", bold = true)
                styled(note.trim().replace("\n", " ") + "\n")
            }
            text.append("\n")
        }
        if (inputs.credit.isNotBlank()) styled("Scripture: ${inputs.credit}\n", size = 9)
        styled("Prepared with Emmaus on ${inputs.exportedOn}.", size = 9)
        return text
    }
}
