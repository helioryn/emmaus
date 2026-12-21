package com.btaylor.emmaus.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.VerseCardSpec
import java.io.File
import kotlin.random.Random

/** Draws a verse card and hands it to the system share sheet. Nothing leaves the device. */
object VerseCard {
    private const val WIDTH = 1200
    private const val HEIGHT = 1500
    private const val MARGIN = 110f

    private data class Palette(val top: Int, val bottom: Int, val ink: Int, val muted: Int, val accent: Int)

    private val palettes = listOf(
        Palette(0xFFF4EFE5.toInt(), 0xFFE7DCC7.toInt(), 0xFF241F18.toInt(), 0xFF6F6353.toInt(), 0xFF8A6A3B.toInt()),
        Palette(0xFF1F2531.toInt(), 0xFF0E1015.toInt(), 0xFFF3EEE4.toInt(), 0xFFB7AE9E.toInt(), 0xFFD2B47F.toInt()),
        Palette(0xFFFBFAF6.toInt(), 0xFFEDE8DC.toInt(), 0xFF23201A.toInt(), 0xFF7A7264.toInt(), 0xFF7C6A4E.toInt()),
        Palette(0xFFE7EBE2.toInt(), 0xFFD3DACC.toInt(), 0xFF1F241C.toInt(), 0xFF61695A.toInt(), 0xFF5C6B4C.toInt()),
    )

    fun render(spec: VerseCardSpec): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val p = palettes[spec.background.mod(palettes.size)]

        canvas.drawPaint(Paint().apply {
            shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), p.top, p.bottom, Shader.TileMode.CLAMP)
        })

        // A quiet rule above the reference, then the verse, then the credit.
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accent; strokeWidth = 3f }
        canvas.drawLine(MARGIN, 210f, MARGIN + 64f, 210f, rulePaint)

        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.ink
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        var size = 62f
        var layout: StaticLayout
        while (true) {
            body.textSize = size
            layout = StaticLayout.Builder
                .obtain(spec.verseText, 0, spec.verseText.length, body, (WIDTH - 2 * MARGIN).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.22f)
                .build()
            if (layout.height <= 820 || size <= 34f) break
            size -= 3f
        }
        // Centre the verse in the space between the rule and the reference, so a
        // short verse does not leave a hole in the middle of the card.
        val top = 280f
        val bottom = 1150f
        val y = top + ((bottom - top - layout.height) / 2f).coerceAtLeast(0f)
        canvas.save()
        canvas.translate(MARGIN, y)
        layout.draw(canvas)
        canvas.restore()

        val refPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.accent
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(spec.reference, MARGIN, 1230f, refPaint)

        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.muted
            textSize = 27f
            typeface = Typeface.SANS_SERIF
        }
        canvas.drawText(spec.translationName, MARGIN, 1284f, metaPaint)
        val credit = StaticLayout.Builder
            .obtain(spec.attribution, 0, spec.attribution.length, metaPaint, (WIDTH - 2 * MARGIN).toInt())
            .setLineSpacing(0f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(MARGIN, 1310f)
        credit.draw(canvas)
        canvas.restore()

        val markPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.muted
            textSize = 24f
            letterSpacing = 0.18f
            typeface = Typeface.SANS_SERIF
        }
        canvas.drawText("EMMAUS", MARGIN, HEIGHT - 90f, markPaint)
        return bitmap
    }

    fun share(context: Context, vm: AppViewModel, verse: Int) {
        val data = vm.chapterData ?: return
        val text = data.verses.firstOrNull { it.number == verse }?.text ?: return
        val reference = "${vm.bible.book(data.book)?.name ?: ""} ${data.chapter}:$verse"
        val tr = vm.bible.translation(data.translation)

        val spec = VerseCardSpec(
            verseText = text.trim(),
            reference = reference,
            translationName = tr?.name ?: data.translation,
            attribution = VerseCardSpec.creditLine(vm.bible.credit(data.translation), ""),
            background = Random.nextInt(VerseCardSpec.PALETTE_COUNT)
        )
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "verse-${reference.replace(Regex("[^A-Za-z0-9]"), "-")}.png")
        file.outputStream().use { VerseCard.render(spec).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                context.getString(
                    R.string.common_share_reference_text,
                    reference,
                    tr?.name ?: data.translation,
                    text
                )
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.common_action_share_verse)))
    }

    private fun shareText(context: Context, reference: String, text: String, translationName: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                context.getString(R.string.common_share_reference_text, reference, translationName, text)
            )
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.common_action_share_verse)))
    }
}
