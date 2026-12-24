package com.btaylor.emmaus.ui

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JourneyScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val user = vm.user
    var selected by remember { mutableStateOf<MilestoneProgress?>(null) }
    val rhythm = remember(user.activityDays.size, user.activityDays.keys.toList()) {
        ActivityRhythm.stats(user.activityDays.keys)
    }
    val progress = vm.milestoneProgress()
    val next = progress.filter { !it.earned }.minByOrNull { it.remaining.toFloat() / it.target.coerceAtLeast(1) }
    val backfill = user.backfillCount
    val showBackfill = remember { backfill > 0 && !user.boolSetting("milestonesBackfillSeen") }
    if (showBackfill) {
        LaunchedEffect(Unit) {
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
                JourneySceneCard(vm, rhythm, next)
            }
            item {
                ReadingLogSummaryCard(vm)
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
