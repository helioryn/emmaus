package com.btaylor.emmaus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.ActivityRhythm
import com.btaylor.emmaus.data.MilestoneCategory
import com.btaylor.emmaus.data.MilestoneProgress
import kotlin.math.min

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JourneyScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val user = vm.user
    var view by remember { mutableStateOf(user.setting("journeyView", "road").let { if (it == "garden") "garden" else "road" }) }
    var selected by remember { mutableStateOf<MilestoneProgress?>(null) }
    val rhythm = remember(user.activityDays.size, user.activityDays.keys.toList()) {
        ActivityRhythm.stats(user.activityDays.keys)
    }
    val progress = vm.milestoneProgress()
    val next = progress.filter { !it.earned }.minByOrNull { it.remaining.toFloat() / it.target.coerceAtLeast(1) }
    val backfill = user.backfillCount
    val showBackfill = remember { backfill > 0 && !user.boolSetting("milestonesBackfillSeen") }
    if (showBackfill) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            user.setSetting("milestonesBackfillSeen", "1")
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.common_back_home),
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.screen = Screen.HOME }
                        .padding(vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.library_journey_title), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.journey_subtitle),
                color = c.muted,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.surfaceAlt)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "road" to stringResource(R.string.journey_view_road),
                        "garden" to stringResource(R.string.journey_view_garden)
                    ).forEach { (id, label) ->
                        val active = view == id
                        Text(
                            label,
                            color = if (active) c.background else c.muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) c.accent else Color.Transparent)
                                .clickable {
                                    view = id
                                    user.setSetting("journeyView", id)
                                }
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            item {
                if (view == "road") RoadCard(vm, rhythm, next) else GardenCard(vm)
            }
            if (showBackfill && backfill > 0) {
                item {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accent.copy(alpha = 0.08f))
                            .border(0.6.dp, c.accent.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            pluralStringResource(R.plurals.journey_backfill_added, backfill, backfill),
                            color = c.muted,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    MilestoneCategory.entries.forEach { category ->
                        val items = progress.filter { it.milestone.category == category }
                        val earnedCount = items.count { it.earned }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionLabel(milestoneCategoryLabel(context, category))
                                Spacer(Modifier.weight(1f))
                                Text("$earnedCount of ${items.size}", color = c.muted, fontSize = 9.5.sp)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items.forEach { item ->
                                    MarkTile(item, Modifier.width(104.dp)) { selected = item }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    selected?.let { item ->
        MarkDetailDialog(item) { selected = null }
    }
}

@Composable
private fun RoadCard(vm: AppViewModel, rhythm: ActivityRhythm.Stats, next: MilestoneProgress?) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val user = vm.user
    val recent = user.recentActivityDays(14)
    val elapsed = java.time.LocalDate.now().dayOfYear
    val daysThisYear = user.readingDaysThisYear
    val fraction = if (elapsed > 0) (daysThisYear.toFloat() / elapsed).coerceIn(0f, 1f) else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface)
            .border(0.7.dp, c.accent.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.journey_the_road))
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.journey_days_of_year, daysThisYear, elapsed), color = c.muted, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            val count = recent.size
            if (count == 0) return@Canvas
            val step = size.width / (count - 1).coerceAtLeast(1)
            val mid = size.height * 0.58f
            val path = Path()
            path.moveTo(0f, mid)
            for (i in 0 until count) {
                val x = i * step
                val wave = ((i % 2).toFloat() - 0.5f) * size.height * 0.18f
                if (i > 0) path.lineTo(x, mid + wave)
            }
            drawPath(path, color = c.border.copy(alpha = 0.75f), style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round))
            for (i in 0 until count) {
                val x = i * step
                val wave = if (i == 0) 0f else ((i % 2).toFloat() - 0.5f) * size.height * 0.18f
                val y = mid + wave
                val lit = recent[i].read
                if (lit) {
                    drawCircle(color = c.accent.copy(alpha = 0.16f), radius = 12.dp.toPx(), center = Offset(x, y - 8.dp.toPx()))
                    drawCircle(color = c.accent.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = Offset(x, y - 8.dp.toPx()))
                    drawCircle(color = c.accent, radius = 3.4.dp.toPx(), center = Offset(x, y - 8.dp.toPx()))
                } else {
                    drawCircle(color = c.surface, radius = 3.dp.toPx(), center = Offset(x, y))
                    drawCircle(
                        color = c.border,
                        radius = 3.dp.toPx(),
                        center = Offset(x, y),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.journey_14_days), color = c.muted.copy(alpha = 0.7f), fontSize = 9.sp)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.journey_lantern_hint), color = c.muted.copy(alpha = 0.75f), fontSize = 9.sp)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JourneyStat("${user.streak}", stringResource(R.string.journey_day_streak), Modifier.weight(1f))
            JourneyStat("${rhythm.bestStreak}", stringResource(R.string.journey_best_streak), Modifier.weight(1f))
            JourneyStat("${user.readingDaysTotal}", stringResource(R.string.journey_days_read), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        next?.let { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accent.copy(alpha = 0.07f))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.journey_next_mark),
                    color = c.accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.journey_milestone_remaining, milestoneTitle(context, item.milestone), item.remaining),
                    color = c.ink.copy(alpha = 0.85f),
                    fontSize = 10.5.sp
                )
            }
        }
    }
}

@Composable
private fun GardenCard(vm: AppViewModel) {
    val c = Emmaus.colors
    val user = vm.user
    val daysThisYear = user.readingDaysThisYear
    val shown = min(daysThisYear, 60)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface)
            .border(0.7.dp, c.accent.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.journey_the_garden))
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.journey_days_this_year, daysThisYear), color = c.muted, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (daysThisYear == 0) stringResource(R.string.journey_garden_empty)
            else stringResource(R.string.journey_garden_growing),
            color = c.muted,
            fontSize = 10.5.sp
        )
        Spacer(Modifier.height(12.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            val cols = 12
            if (shown == 0) {
                drawLine(
                    color = c.border.copy(alpha = 0.7f),
                    start = Offset(size.width * 0.08f, size.height * 0.82f),
                    end = Offset(size.width * 0.92f, size.height * 0.82f),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
                return@Canvas
            }
            val rows = ((shown + cols - 1) / cols).coerceAtLeast(1)
            val rowGap = (size.height * 0.62f) / rows.coerceAtLeast(1)
            val colGap = size.width * 0.84f / (cols - 1)
            val baseY = size.height * 0.86f
            for (i in 0 until shown) {
                val row = i / cols
                val col = i % cols
                val x = size.width * 0.08f + col * colGap + if (row % 2 == 1) colGap * 0.35f else 0f
                if (x > size.width * 0.95f) continue
                val y = baseY - row * rowGap
                val height = 20.dp.toPx() + (i % 3) * 4.dp.toPx()
                val sway = ((i * 37) % 11 - 5) * 0.9f
                val stem = c.accent.copy(alpha = 0.58f)
                drawLine(
                    color = stem,
                    start = Offset(x, y),
                    end = Offset(x + sway, y - height),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val leafColor = if (i % 4 == 0) c.accent.copy(alpha = 0.75f) else c.accent.copy(alpha = 0.58f)
                drawOval(
                    color = leafColor,
                    topLeft = Offset(x - 7.dp.toPx(), y - height * 0.72f),
                    size = Size(8.5.dp.toPx(), 4.4.dp.toPx())
                )
                drawOval(
                    color = c.accent.copy(alpha = 0.48f),
                    topLeft = Offset(x + sway - 1.dp.toPx(), y - height * 0.9f),
                    size = Size(8.5.dp.toPx(), 4.4.dp.toPx())
                )
                if (i % 5 == 0) {
                    drawCircle(
                        color = c.highlights[0].copy(alpha = 0.95f),
                        radius = 2.dp.toPx(),
                        center = Offset(x + sway, y - height - 1.dp.toPx())
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (daysThisYear > shown) {
            Text(
                stringResource(R.string.journey_more_days_growing, daysThisYear - shown),
                color = c.muted,
                fontSize = 9.5.sp
            )
            Spacer(Modifier.height(4.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JourneyStat("${user.streak}", stringResource(R.string.journey_day_streak), Modifier.weight(1f))
            JourneyStat("${user.readingDaysTotal}", stringResource(R.string.journey_days_read), Modifier.weight(1f))
            JourneyStat("${user.chaptersRead}", stringResource(R.string.journey_chapters), Modifier.weight(1f))
        }
    }
}

@Composable
private fun JourneyStat(value: String, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(
            value,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(label, color = c.muted, fontSize = 8.5.sp)
    }
}

@Composable
private fun MarkTile(item: MilestoneProgress, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val markTitle = milestoneTitle(context, item.milestone)
    val earned = item.earned
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (earned) c.surface else c.surface.copy(alpha = 0.55f))
            .border(
                0.6.dp,
                if (earned) c.accent.copy(alpha = 0.35f) else c.border.copy(alpha = 0.6f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (earned) c.accent.copy(alpha = 0.14f) else c.surfaceAlt)
                .border(
                    1.dp,
                    if (earned) c.accent.copy(alpha = 0.6f) else c.border.copy(alpha = 0.8f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                markTitle.take(1).uppercase(),
                color = if (earned) c.accent else c.muted.copy(alpha = 0.6f),
                fontFamily = ReadingFont,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            markTitle,
            color = if (earned) c.ink else c.muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 12.sp
        )
        Spacer(Modifier.height(5.dp))
        if (earned) {
            Text(stringResource(R.string.journey_earned), color = c.accent, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
        } else {
            Text(
                "${item.current} / ${item.target}",
                color = c.muted.copy(alpha = 0.8f),
                fontSize = 8.sp
            )
        }
    }
}

@Composable
private fun MarkDetailDialog(item: MilestoneProgress, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val markTitle = milestoneTitle(context, item.milestone)
    val markDetail = milestoneDetail(context, item.milestone)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .border(
                    0.7.dp,
                    if (item.earned) c.accent.copy(alpha = 0.4f) else c.border,
                    RoundedCornerShape(20.dp)
                )
                .clickable(onClick = onDismiss)
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(c.accent.copy(alpha = if (item.earned) 0.14f else 0.06f))
                    .border(
                        1.2.dp,
                        if (item.earned) c.accent.copy(alpha = 0.6f) else c.border,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    markTitle.take(1).uppercase(),
                    color = if (item.earned) c.accent else c.muted,
                    fontFamily = ReadingFont,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                markTitle,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                markDetail,
                color = c.muted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            if (item.earned) {
                Text(stringResource(R.string.journey_earned), color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.journey_share_card),
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .clickable { MarkCard.share(context, item.milestone) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            } else {
                LinearProgressIndicator(
                    progress = { item.fraction },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = c.accent,
                    trackColor = c.border.copy(alpha = 0.6f)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.journey_mark_progress, item.current, item.target, item.remaining),
                    color = c.muted,
                    fontSize = 10.sp
                )
            }
        }
    }
}
