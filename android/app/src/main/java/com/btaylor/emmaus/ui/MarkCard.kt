package com.btaylor.emmaus.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.format.DateFormat as AndroidDateFormat
import androidx.core.content.FileProvider
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.Milestone
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A small shareable card for an earned mark, matching the verse card style. */
object MarkCard {
    private const val WIDTH = 1200
    private const val HEIGHT = 1500
    private const val MARGIN = 110f

    fun render(
        milestone: Milestone,
        label: String,
        date: Date = Date(),
        title: String = milestone.title,
        detail: String = milestone.detail
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val top = 0xFFF4EFE5.toInt()
        val bottom = 0xFFE7DCC7.toInt()
        val ink = 0xFF241F18.toInt()
        val muted = 0xFF6F6353.toInt()
        val accent = 0xFF8A6A3B.toInt()

        canvas.drawPaint(Paint().apply {
            shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        })
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; strokeWidth = 3f }
        canvas.drawLine(MARGIN, 230f, MARGIN + 64f, 230f, rule)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            letterSpacing = 0.18f
        }
        canvas.drawText(label, MARGIN, 320f, labelPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 86f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        // Keep long titles on one line by shrinking a little.
        while (titlePaint.measureText(title) > WIDTH - 2 * MARGIN && titlePaint.textSize > 52f) {
            titlePaint.textSize -= 4f
        }
        canvas.drawText(title, MARGIN, 460f, titlePaint)

        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 50f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        drawWrapped(canvas, detail, detailPaint, MARGIN, 570f, WIDTH - 2 * MARGIN, 68f)

        val locale = Locale.getDefault()
        val dateText = SimpleDateFormat(
            AndroidDateFormat.getBestDateTimePattern(locale, "MMMMdyyyy"),
            locale
        ).format(date)
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 38f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(dateText, MARGIN, 1260f, datePaint)

        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 30f
            letterSpacing = 0.35f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("EMMAUS", MARGIN, 1360f, brand)
        return bitmap
    }

    private fun drawWrapped(
        canvas: Canvas,
        text: String,
        paint: Paint,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float
    ) {
        var y = startY
        var line = StringBuilder()
        for (word in text.split(" ")) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line.toString(), x, y, paint)
                y += lineHeight
                line = StringBuilder(word)
            } else {
                line = StringBuilder(candidate)
            }
        }
        if (line.isNotEmpty()) canvas.drawText(line.toString(), x, y, paint)
    }

    fun share(context: Context, milestone: Milestone): Boolean = runCatching {
        val title = milestoneTitle(context, milestone)
        val detail = milestoneDetail(context, milestone)
        val dir = File(context.cacheDir, "marks").apply { mkdirs() }
        val file = File(dir, "Emmaus Mark ${title.replace(Regex("[^A-Za-z0-9 ]"), "")}.png")
        file.outputStream().use { out ->
            render(milestone, context.getString(R.string.mark_card_label), title = title, detail = detail)
                .compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$title · $detail")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.mark_card_share)))
        true
    }.getOrDefault(false)
}
