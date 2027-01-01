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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.btaylor.emmaus.data.SavedThemeDay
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
    var themeBuildOpen by remember { mutableStateOf(false) }
    val plans = vm.customPlanDefinitions() + com.btaylor.emmaus.data.ThematicPlans.definitions + PlanLibrary.definitions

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
            Text(stringResource(R.string.plans_build), color = c.ink, fontSize = 11.5.sp)
        }
        OutlinedButton(
            onClick = { themeBuildOpen = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            shape = RoundedCornerShape(9.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
            Spacer(Modifier.width(7.dp))
            Text(stringResource(R.string.plans_build_theme), color = c.ink, fontSize = 11.5.sp)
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
    if (themeBuildOpen) BuildThemeDialog(vm, onDismiss = { themeBuildOpen = false })
}

private data class ThemeDraft(val reference: String = "", val focus: String = "", val prompt: String = "")

@Composable
private fun BuildThemeDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    var name by remember { mutableStateOf("") }
    val drafts = remember { mutableStateListOf(ThemeDraft()) }
    var error by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 650.dp).clip(RoundedCornerShape(16.dp))
                .background(c.surface).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.plans_build_theme), color = c.ink,
                fontFamily = ReadingFont, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.plans_theme_help), color = c.muted, fontSize = 11.sp)
            OutlinedTextField(name, { name = it.take(60) },
                label = { Text(stringResource(R.string.desktop_plans_plan_name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            drafts.forEachIndexed { index, draft ->
                Text(stringResource(R.string.plans_day, index + 1), color = c.accent,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(draft.reference, { drafts[index] = draft.copy(reference = it) },
                    label = { Text(stringResource(R.string.plans_theme_reading)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(draft.focus, { drafts[index] = draft.copy(focus = it.take(120)) },
                    label = { Text(stringResource(R.string.plans_theme_focus)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(draft.prompt, { drafts[index] = draft.copy(prompt = it.take(300)) },
                    label = { Text(stringResource(R.string.plans_theme_prompt)) },
                    modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { if (drafts.size < 14) drafts.add(ThemeDraft()) }) {
                    Text(stringResource(R.string.plans_theme_add_day))
                }
                if (drafts.size > 1) TextButton(onClick = { drafts.removeAt(drafts.lastIndex) }) {
                    Text(stringResource(R.string.plans_theme_remove_day))
                }
            }
            if (error) Text(stringResource(R.string.plans_theme_error), color = c.accent, fontSize = 11.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
                TextButton(onClick = {
                    val days = drafts.map { draft ->
                        val ref = vm.parseReference(draft.reference)
                        if (ref == null || ref.third != null) null
                        else SavedThemeDay(ref.first, ref.second, draft.focus.trim(), draft.prompt.trim())
                    }
                    if (days.any { it == null } || !vm.createCustomThematicPlan(name, days.filterNotNull())) {
                        error = true
                    } else onDismiss()
                }) { Text(stringResource(R.string.plans_create)) }
            }
        }
    }
}

@Composable
private fun BuildPlanDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    var scopeIndex by remember { mutableStateOf(0) }
    var days by remember { mutableStateOf(90f) }
    var name by remember { mutableStateOf("") }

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
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text(stringResource(R.string.desktop_plans_plan_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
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
                    vm.createCustomPlan(PlanLibrary.scopes[scopeIndex].bookRange, days.roundToInt(), name)
                    onDismiss()
                }) {
                    Text(
                        stringResource(R.string.plans_create),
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
    var confirmDelete by remember(definition.id) { mutableStateOf(false) }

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
            if (definition.id == PlanLibrary.CUSTOM_PLAN_ID || definition.id.startsWith("custom-")) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.desktop_plans_action_delete), color = c.muted)
                }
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
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.desktop_plans_delete_title)) },
            text = { Text(stringResource(R.string.desktop_plans_delete_body)) },
            confirmButton = {
                TextButton(onClick = { vm.deleteCustomPlan(definition.id); confirmDelete = false }) {
                    Text(stringResource(R.string.common_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.common_action_cancel))
                }
            }
        )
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
