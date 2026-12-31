package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.PlanDefinition
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.PlanDay
import kotlin.math.roundToInt

@Composable
fun PlansScreen(vm: AppViewModel) {
    val definition = vm.openPlanId?.let { vm.planDefinition(it) }
    if (definition == null) PlanList(vm) else PlanDetail(vm, definition)
}

@Composable
private fun PlanList(vm: AppViewModel) {
    val c = Emmaus.colors
    var buildOpen by remember { mutableStateOf(false) }
    val custom = vm.customPlanDefinition()
    val plans = listOfNotNull(custom) + com.btaylor.emmaus.data.ThematicPlans.definitions + PlanLibrary.definitions

    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)) {
            Text(stringResource(R.string.plans_title), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.plans_subtitle),
                color = c.muted,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        OutlinedButton(
            onClick = { buildOpen = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            shape = RoundedCornerShape(9.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
            Spacer(Modifier.width(7.dp))
            Text(if (custom == null) stringResource(R.string.plans_build) else stringResource(R.string.plans_edit), color = c.ink, fontSize = 11.5.sp)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(plans, key = { it.id }) { definition ->
                PlanCard(vm, definition)
            }
        }
    }

    if (buildOpen) BuildPlanDialog(vm, onDismiss = { buildOpen = false })
}

@Composable
private fun BuildPlanDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val existing = vm.customPlanDefinition()
    var scopeIndex by remember {
        mutableStateOf(
            PlanLibrary.scopes.indexOfFirst { it.bookRange == existing?.bookRange }
                .let { if (it >= 0) it else 0 }
        )
    }
    var days by remember { mutableStateOf((existing?.days ?: 90).toFloat()) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .padding(18.dp)
        ) {
            Text(stringResource(R.string.plans_build), color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.plans_build_subtitle),
                color = c.muted,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PlanLibrary.scopes.forEachIndexed { index, scope ->
                    val active = index == scopeIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) c.accent.copy(alpha = 0.10f) else c.surfaceAlt)
                            .clickable { scopeIndex = index }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(planScopeLabel(context, scope.bookRange), color = c.ink, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        if (active) EmmausPill(stringResource(R.string.plans_selected), filled = true)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(stringResource(R.string.plans_days_label))
                Spacer(Modifier.weight(1f))
                Text(
                    pluralStringResource(R.plurals.plans_days_count, days.roundToInt(), days.roundToInt()),
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = days,
                onValueChange = { days = it },
                valueRange = 7f..730f,
                steps = 722,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.border
                )
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("7", color = c.muted, fontSize = 9.sp)
                Spacer(Modifier.weight(1f))
                Text("730", color = c.muted, fontSize = 9.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_action_cancel), color = c.muted, fontSize = 12.sp)
                }
                TextButton(onClick = {
                    vm.createCustomPlan(PlanLibrary.scopes[scopeIndex].bookRange, days.roundToInt())
                    onDismiss()
                }) {
                    Text(
                        if (existing == null) stringResource(R.string.plans_create) else stringResource(R.string.common_action_save),
                        color = c.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanCard(vm: AppViewModel, definition: PlanDefinition) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val completed = vm.planCompleted(definition)
    val current = vm.currentPlanDay(definition)
    val fraction = if (definition.days == 0) 0f else completed.toFloat() / definition.days
    val active = vm.activePlanId == definition.id
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(if (active) 1.dp else 0.6.dp, if (active) c.accent.copy(alpha = 0.4f) else c.border, RoundedCornerShape(12.dp))
            .clickable {
                vm.selectPlan(definition)
                vm.openPlanId = definition.id
            }
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(planName(context, definition), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            if (active) EmmausPill(stringResource(R.string.plans_active), filled = true)
        }
        Text(planSubtitle(context, definition), color = c.muted, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.plans_progress_days, completed, definition.days), color = c.muted, fontSize = 9.5.sp)
            Spacer(Modifier.weight(1f))
            if (current != null) {
                Text(
                    stringResource(R.string.plans_next_day, current.day, current.label),
                    color = c.accent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Text(stringResource(R.string.plans_finished), color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun PlanDetail(vm: AppViewModel, definition: PlanDefinition) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val plan = vm.readingPlan(definition)
    val completed = vm.planCompleted(definition)
    val current = vm.currentPlanDay(definition)
    val fraction = if (definition.days == 0) 0f else completed.toFloat() / definition.days

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.openPlanId = null }) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(R.string.plans_back_to_plans), tint = c.ink)
            }
            Column(Modifier.weight(1f)) {
                Text(planName(context, definition), color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.plans_progress_days, completed, definition.days), color = c.muted, fontSize = 10.sp)
            }
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        if (current != null) {
            OutlinedButton(
                onClick = { vm.openPlanDay(current) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(9.dp)
            ) {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
                Spacer(Modifier.width(7.dp))
                Text(stringResource(R.string.plans_current_day, current.day, current.label), color = c.ink, fontSize = 11.5.sp)
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(plan.days, key = { it.day }) { day ->
                DayRow(vm, definition, day, current?.day == day.day)
            }
        }
    }
}

@Composable
private fun DayRow(vm: AppViewModel, definition: PlanDefinition, day: PlanDay, isNext: Boolean) {
    val c = Emmaus.colors
    val done = vm.user.isPlanDayDone(definition.id, day.day)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (isNext) Modifier.background(c.accent.copy(alpha = 0.07f)) else Modifier)
            .clickable { vm.openPlanDay(day) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { vm.togglePlanDay(definition, day.day) }, modifier = Modifier.width(30.dp)) {
            Icon(
                if (done) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = stringResource(
                    if (done) R.string.plans_mark_day_undone else R.string.plans_mark_day_done,
                    day.day
                ),
                tint = if (done) c.accent else c.muted.copy(alpha = 0.55f)
            )
        }
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Text(stringResource(R.string.plans_day, day.day), color = if (done) c.muted else c.ink, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            Text(day.label, color = c.muted, fontSize = 10.sp, modifier = Modifier.padding(top = 1.dp))
            if (day.focus.isNotBlank()) {
                Text(day.focus, color = c.ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
            }
            if (day.prompt.isNotBlank()) {
                Text(day.prompt, color = c.muted, fontSize = 10.5.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 1.dp))
            }
        }
        if (isNext) EmmausPill(stringResource(R.string.plans_next))
    }
}
