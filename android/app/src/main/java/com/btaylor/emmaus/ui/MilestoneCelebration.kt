package com.btaylor.emmaus.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.Milestone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A classy, non-blocking celebration: a seal settles in with a soft spring and
 * fine theme-coloured sparkles. Honors the system animation scale.
 */
@Composable
fun MilestoneCelebration(milestone: Milestone, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val title = milestoneTitle(context, milestone)
    val detail = milestoneDetail(context, milestone)
    val scale = remember(milestone.id) { Animatable(if (reduceMotion) 1f else 0.65f) }
    val progress = remember(milestone.id) { Animatable(0f) }
    val sparkles = remember(milestone.id) { createSparkles(milestone.id) }

    LaunchedEffect(milestone.id) {
        if (!reduceMotion) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scale.animateTo(
                1f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
            )
            progress.animateTo(1f, animationSpec = tween(durationMillis = 1700, easing = FastOutSlowInEasing))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            if (!reduceMotion) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = progress.value
                    if (t <= 0f || t >= 1f) return@Canvas
                    val palette = listOf(
                        c.accent,
                        c.highlights[0],
                        c.highlights[2],
                        c.highlights[3],
                        c.red.copy(alpha = 0.75f)
                    )
                    val center = Offset(size.width / 2f, size.height * 0.42f)
                    sparkles.forEachIndexed { index, s ->
                        val angle = s.angle + (1 - t) * 0.18f
                        val distance = s.distance * size.minDimension * (0.25f + t * 1.05f)
                        val x = center.x + cos(angle) * distance
                        val y = center.y + sin(angle) * distance + t * t * s.drop * size.minDimension
                        val alpha = (1f - t).coerceIn(0f, 1f)
                        val color = palette[index % palette.size].copy(alpha = alpha * 0.9f)
                        val unit = size.minDimension
                        val w = s.width * unit
                        val h = s.height * unit
                        rotate(degrees = s.spin + t * s.turns * 360f, pivot = Offset(x, y)) {
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(x - w / 2f, y - h / 2f),
                                size = Size(w, h),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.35f)
                            )
                        }
                    }
                }
            }
            Column(
                Modifier
                    .widthIn(max = 340.dp)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(c.surface)
                    .border(0.8.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 26.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .size(104.dp)
                        .scale(scale.value)
                        .clip(CircleShape)
                        .background(c.accent.copy(alpha = 0.12f))
                        .border(1.4.dp, c.accent.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        title.take(1).uppercase(),
                        color = c.accent,
                        fontFamily = ReadingFont,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.milestone_celebration_new_mark),
                    color = c.accent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    title,
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    detail,
                    color = c.muted,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.milestone_celebration_tap_continue),
                    color = c.muted.copy(alpha = 0.7f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

private data class Sparkle(
    val angle: Float,
    val distance: Float,
    val drop: Float,
    val width: Float,
    val height: Float,
    val spin: Float,
    val turns: Float
)

private fun createSparkles(seedText: String): List<Sparkle> {
    val random = Random(seedText.hashCode())
    return List(46) {
        val angle = random.nextFloat() * (2f * PI.toFloat())
        Sparkle(
            angle = angle,
            distance = 0.35f + random.nextFloat() * 0.75f,
            drop = 0.08f + random.nextFloat() * 0.22f,
            width = 0.009f + random.nextFloat() * 0.006f,
            height = 0.012f + random.nextFloat() * 0.010f,
            spin = random.nextFloat() * 360f,
            turns = 1f + random.nextFloat() * 2f
        )
    }
}
