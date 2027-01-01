package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.PlanLibrary

@Composable
fun DesktopPlansScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    onOpen: (Int, Int, Int?) -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    var selectedPlanId by remember { mutableStateOf<String?>(null) }
    var building by remember { mutableStateOf(false) }
    var restartTarget by remember { mutableStateOf<PlanView?>(null) }
    var deleteConfirm by remember { mutableStateOf(false) }
    val customKey = DesktopPlans.customSignature(store)
    val plans = remember(books, customKey) { DesktopPlans.allPlans(store, books) }
    val activeId = DesktopPlans.activePlanId(store)
    val custom = plans.firstOrNull { it.custom }

    if (building) {
        PlanBuilderView(
            store = store,
            books = books,
            existing = custom,
            onCancel = { building = false },
            onSaved = {
                building = false
                selectedPlanId = PlanLibrary.CUSTOM_PLAN_ID
            }
        )
    } else {
        val selected = selectedPlanId?.let { id -> plans.firstOrNull { it.id == id } }
        if (selected != null) {
            PlanDetailView(
                store = store,
                books = books,
                plan = selected,
                active = activeId == selected.id,
                onBack = { selectedPlanId = null },
                onStart = { DesktopPlans.startPlan(store, selected.id) },
                onStop = { DesktopPlans.stopPlan(store) },
                onRestart = { completed ->
                    if (completed > 0) restartTarget = selected
                    else DesktopPlans.restartPlan(store, selected.id)
                },
                onEdit = { building = true },
                onDelete = { deleteConfirm = true },
                onOpen = onOpen
            )
        } else {
            PlanListView(
                store = store,
                plans = plans,
                activeId = activeId,
                onOpenPlan = { selectedPlanId = it },
                onBuild = { building = true }
            )
        }
    }

    restartTarget?.let { plan ->
        val completed = DesktopPlans.completedDays(store, plan)
        Dialog(onDismissRequest = { restartTarget = null }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .semantics { paneTitle = DesktopA11y.dialogTitle(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_restart_title, plan.name)
                    ) }
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(18.dp)).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_restart_title, plan.name),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.plural(DesktopStringKeys.desktop_plans_restart_body, completed),
                    color = c.muted,
                    fontSize = DesktopType.body,
                    lineHeight = 22.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel)) { restartTarget = null }
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_action_restart),
                        primary = true
                    ) {
                        DesktopPlans.restartPlan(store, plan.id)
                        restartTarget = null
                    }
                }
            }
        }
    }

    if (deleteConfirm) {
        Dialog(onDismissRequest = { deleteConfirm = false }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .semantics { paneTitle = DesktopA11y.dialogTitle(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_delete_title)
                    ) }
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(18.dp)).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_delete_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_delete_body),
                    color = c.muted,
                    fontSize = DesktopType.body,
                    lineHeight = 22.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel)) { deleteConfirm = false }
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.common_action_delete),
                        primary = true
                    ) {
                        DesktopPlans.deleteCustomPlan(store)
                        deleteConfirm = false
                        selectedPlanId = null
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanListView(
    store: DesktopUserStore,
    plans: List<PlanView>,
    activeId: String?,
    onOpenPlan: (String) -> Unit,
    onBuild: () -> Unit
) {
    val c = Emmaus.colors
    val custom = plans.firstOrNull { it.custom }
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 840.dp).align(Alignment.TopCenter)
                .padding(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    DesktopStrings.text(DesktopStringKeys.library_plans_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_plans_subtitle_preview,
                        DesktopPlatform.previewLabel()
                    ),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DesktopActionPill(
                    if (custom == null) {
                        DesktopStrings.text(DesktopStringKeys.plans_build)
                    } else {
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_action_edit_custom)
                    },
                    primary = true,
                    onClick = onBuild
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_list_hint),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plans.forEach { plan ->
                    PlanListCard(plan, activeId == plan.id, store) { onOpenPlan(plan.id) }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PlanListCard(
    plan: PlanView,
    active: Boolean,
    store: DesktopUserStore,
    onOpen: () -> Unit
) {
    val c = Emmaus.colors
    val completed = DesktopPlans.completedDays(store, plan)
    val current = DesktopPlans.currentDay(store, plan)
    val complete = DesktopPlans.isComplete(store, plan)
    val fraction = DesktopPlans.progressFraction(completed, plan.days.size)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(if (active) c.accent.copy(alpha = 0.06f) else c.surface)
            .border(
                if (active) 1.dp else 0.7.dp,
                if (active) c.accent.copy(alpha = 0.35f) else c.border,
                RoundedCornerShape(DesktopMetrics.cardRadius)
            )
            .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
            .semantics { role = Role.Button }
            .clickable(onClickLabel = DesktopStrings.text(DesktopStringKeys.desktop_plans_open_a11y, plan.name), role = Role.Button, onClick = onOpen)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                plan.name,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (plan.custom) {
                PlanPill(DesktopStrings.text(DesktopStringKeys.desktop_plans_pill_custom), filled = false)
                Spacer(Modifier.width(6.dp))
            }
            if (active) PlanPill(DesktopStrings.text(DesktopStringKeys.plans_active), filled = true)
        }
        Text(
            plan.subtitle,
            color = c.muted,
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        )
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                DesktopStrings.text(DesktopStringKeys.plans_progress_days, completed, plan.days.size),
                color = c.muted,
                fontSize = DesktopType.caption
            )
            Spacer(Modifier.width(12.dp))
            Text(
                when {
                    complete -> DesktopStrings.text(DesktopStringKeys.desktop_plans_completed)
                    current != null -> DesktopStrings.text(
                        DesktopStringKeys.home_plan_next_day,
                        current.day,
                        current.label
                    )
                    else -> DesktopStrings.text(DesktopStringKeys.desktop_plans_no_readings)
                },
                color = if (complete) c.accent else c.muted,
                fontSize = DesktopType.caption,
                fontWeight = if (complete) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanDetailView(
    store: DesktopUserStore,
    books: List<Book>,
    plan: PlanView,
    active: Boolean,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: (Int) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpen: (Int, Int, Int?) -> Unit
) {
    val c = Emmaus.colors
    val completed = DesktopPlans.completedDays(store, plan)
    val current = DesktopPlans.currentDay(store, plan)
    val complete = DesktopPlans.isComplete(store, plan)
    val fraction = DesktopPlans.progressFraction(completed, plan.days.size)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp)
                .fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    PlansLink(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_back),
                        description = DesktopStrings.text(DesktopStringKeys.desktop_plans_back_a11y),
                        onClick = onBack
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            plan.name,
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = DesktopType.title,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (plan.custom) {
                            PlanPill(DesktopStrings.text(DesktopStringKeys.desktop_plans_pill_custom), filled = false)
                            Spacer(Modifier.width(6.dp))
                        }
                        if (active) PlanPill(DesktopStrings.text(DesktopStringKeys.plans_active), filled = true)
                    }
                    Text(
                        plan.subtitle,
                        color = c.muted,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
            item {
                PlansCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_progress))
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${(fraction * 100).toInt()}%",
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = c.accent,
                        trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_plans_complete_count, completed, plan.days.size),
                            color = c.ink,
                            fontSize = DesktopType.label
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            when {
                                complete -> DesktopStrings.text(DesktopStringKeys.desktop_plans_completed)
                                completed == 0 -> DesktopStrings.text(DesktopStringKeys.desktop_plans_not_started)
                                else -> DesktopStrings.text(DesktopStringKeys.desktop_plans_in_progress)
                            },
                            color = if (complete) c.accent else c.muted,
                            fontSize = DesktopType.label,
                            fontWeight = if (complete) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                    if (complete) {
                        Text(
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_plans_complete_banner,
                                plan.days.size
                            ),
                            color = c.accent,
                            fontFamily = ReadingFont,
                            fontSize = 17.sp,
                            lineHeight = 24.sp
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (active) {
                            DesktopActionPill(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_action_stop),
                                onClick = onStop
                            )
                            DesktopActionPill(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_action_restart_day)
                            ) { onRestart(completed) }
                        } else {
                            if (complete) {
                                DesktopActionPill(
                                    DesktopStrings.text(DesktopStringKeys.desktop_plans_action_start_again),
                                    primary = true
                                ) { onRestart(completed) }
                            } else {
                                DesktopActionPill(
                                    if (completed > 0) {
                                        DesktopStrings.text(DesktopStringKeys.desktop_plans_action_resume)
                                    } else {
                                        DesktopStrings.text(DesktopStringKeys.desktop_plans_action_start)
                                    },
                                    primary = true,
                                    onClick = onStart
                                )
                                if (completed > 0) {
                                    DesktopActionPill(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_action_restart_day)
                            ) { onRestart(completed) }
                                }
                            }
                        }
                        if (plan.custom) {
                            PlansLink(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_action_edit),
                                description = DesktopStrings.text(
                                    DesktopStringKeys.desktop_plans_action_edit_custom
                                ),
                                onClick = onEdit
                            )
                            PlansLink(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_action_delete),
                                description = DesktopStrings.text(
                                    DesktopStringKeys.desktop_plans_action_delete_custom
                                ),
                                danger = true,
                                onClick = onDelete
                            )
                        }
                    }
                }
            }
            if (current != null) {
                item {
                    PlansCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_current_day))
                            Spacer(Modifier.weight(1f))
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_day_of, current.day, plan.days.size),
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                        }
                        Text(
                            current.label,
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 28.sp
                        )
                        if (current.focus.isNotBlank()) {
                            Text(current.focus, color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.SemiBold)
                        }
                        if (current.prompt.isNotBlank()) {
                            Text(current.prompt, color = c.muted, fontSize = DesktopType.body, lineHeight = 21.sp)
                        }
                        if (current.readings.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                current.readings.forEach { reading ->
                                    PlanPassageChip(reading, books) {
                                        onOpen(reading.book, reading.chapter, reading.verse)
                                    }
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (current.readings.isNotEmpty()) {
                                DesktopActionPill(
                                    DesktopStrings.text(DesktopStringKeys.desktop_plans_action_open_reading),
                                    primary = true
                                ) {
                                    val first = current.readings.first()
                                    onOpen(first.book, first.chapter, first.verse)
                                }
                            }
                            DesktopActionPill(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_action_mark_complete),
                                primary = current.readings.isEmpty()
                            ) {
                                store.setPlanDay(plan.id, current.day, true)
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_all_days))
                    Spacer(Modifier.weight(1f))
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_complete_short, completed, plan.days.size),
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
            }
            items(plan.days, key = { it.day }) { day ->
                PlanDayRow(
                    store = store,
                    books = books,
                    plan = plan,
                    day = day,
                    isNext = current?.day == day.day,
                    onOpen = onOpen
                )
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun PlanDayRow(
    store: DesktopUserStore,
    books: List<Book>,
    plan: PlanView,
    day: PlanDayView,
    isNext: Boolean,
    onOpen: (Int, Int, Int?) -> Unit
) {
    val c = Emmaus.colors
    val done = store.isPlanDayDone(plan.id, day.day)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isNext) c.accent.copy(alpha = 0.06f) else c.surface)
            .border(
                0.6.dp,
                if (isNext) c.accent.copy(alpha = 0.3f) else c.border,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .controlFocusRing(CircleShape)
                .toggleable(
                    value = done,
                    role = Role.Checkbox,
                    onValueChange = { next -> store.setPlanDay(plan.id, day.day, next) }
                )
                .semantics {
                    role = Role.Checkbox
                    contentDescription = DesktopA11y.planDayLabel(day.day)
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (done) c.accent.copy(alpha = 0.16f) else c.surfaceAlt)
                    .border(1.dp, if (done) c.accent.copy(alpha = 0.6f) else c.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (done) "✓" else "${day.day}",
                    color = if (done) c.accent else c.muted,
                    fontSize = if (done) 14.sp else 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.plans_day, day.day),
                    color = if (done) c.muted else c.ink,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.SemiBold
                )
                if (isNext) {
                    Spacer(Modifier.width(8.dp))
                    PlanPill(DesktopStrings.text(DesktopStringKeys.plans_next), filled = false)
                }
            }
            if (day.focus.isNotBlank()) {
                Text(day.focus, color = c.accent, fontSize = DesktopType.caption, fontWeight = FontWeight.Medium)
            }
            Text(
                day.label,
                color = if (done) c.muted else c.ink.copy(alpha = 0.88f),
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
        if (day.readings.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            PlansLink(
                DesktopStrings.text(DesktopStringKeys.desktop_plans_open_arrow),
                description = DesktopStrings.text(DesktopStringKeys.desktop_plans_open_day_a11y, day.day)
            ) {
                val first = day.readings.first()
                onOpen(first.book, first.chapter, first.verse)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanBuilderView(
    store: DesktopUserStore,
    books: List<Book>,
    existing: PlanView?,
    onCancel: () -> Unit,
    onSaved: () -> Unit
) {
    val c = Emmaus.colors
    var name by remember { mutableStateOf(existing?.name ?: "") }
    val dayInputs = remember {
        mutableStateListOf<String>().apply {
            if (existing != null) addAll(DesktopPlans.editDayTexts(existing, books)) else add("")
        }
    }
    var validation by remember { mutableStateOf<CustomPlanValidation?>(null) }
    val existingProgress = remember { existing?.let { DesktopPlans.completedDays(store, it) } ?: 0 }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp)
                .fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    PlansLink(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_back),
                        description = DesktopStrings.text(DesktopStringKeys.desktop_plans_back_a11y),
                        onClick = onCancel
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (existing == null) {
                            DesktopStrings.text(DesktopStringKeys.plans_build)
                        } else {
                            DesktopStrings.text(DesktopStringKeys.plans_edit)
                        },
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = DesktopType.title,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (existing == null) {
                            DesktopStrings.text(DesktopStringKeys.desktop_plans_builder_subtitle_new)
                        } else if (existingProgress > 0) {
                            DesktopStrings.plural(
                                DesktopStringKeys.desktop_plans_builder_subtitle_replace_progress,
                                existingProgress
                            )
                        } else {
                            DesktopStrings.text(DesktopStringKeys.desktop_plans_builder_subtitle_replace)
                        },
                        color = c.muted,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
            item {
                PlansCard {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_plan_name))
                    val nameError = validation?.nameError
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            validation = null
                        },
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_plans_plan_name) },
                        placeholder = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.plans_custom_name),
                                fontSize = DesktopType.body
                            )
                        },
                        singleLine = true,
                        isError = nameError != null,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontSize = DesktopType.bodyLarge,
                            color = c.ink
                        ),
                        colors = planFieldColors()
                    )
                    nameError?.let { Text(it, color = c.red, fontSize = DesktopType.caption) }
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_builder_hint),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
            }
            itemsIndexed(dayInputs) { index, input ->
                val dayNumber = index + 1
                val dayError = validation?.dayErrors?.get(dayNumber)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surface)
                        .border(
                            if (dayError != null) 1.dp else 0.6.dp,
                            if (dayError != null) c.red.copy(alpha = 0.7f) else c.border,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(DesktopStrings.text(DesktopStringKeys.plans_day, dayNumber))
                        Spacer(Modifier.weight(1f))
                        if (dayInputs.size > 1) {
                            PlansLink(
                                DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_action),
                                description = DesktopStrings.text(
                                    DesktopStringKeys.desktop_plans_remove_day_a11y,
                                    dayNumber
                                ),
                                danger = true
                            ) {
                                dayInputs.removeAt(index)
                                validation = null
                            }
                        }
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            dayInputs[index] = it
                            validation = null
                        },
                        modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = DesktopStrings.text(
                                DesktopStringKeys.desktop_plans_day_passages_a11y,
                                dayNumber
                            )
                        },
                        placeholder = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_plans_day_placeholder),
                                fontSize = DesktopType.body
                            )
                        },
                        singleLine = true,
                        isError = dayError != null,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontSize = DesktopType.bodyLarge,
                            color = c.ink
                        ),
                        colors = planFieldColors()
                    )
                    dayError?.let { Text(it, color = c.red, fontSize = DesktopType.caption, lineHeight = 18.sp) }
                }
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_add_day),
                        enabled = dayInputs.size < DesktopPlans.MAX_CUSTOM_DAYS
                    ) {
                        dayInputs.add("")
                        validation = null
                    }
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_add_seven_days),
                        enabled = dayInputs.size < DesktopPlans.MAX_CUSTOM_DAYS
                    ) {
                        val toAdd = minOf(7, DesktopPlans.MAX_CUSTOM_DAYS - dayInputs.size)
                        repeat(toAdd) { dayInputs.add("") }
                        validation = null
                    }
                    Text(
                        DesktopStrings.text(
                            DesktopStringKeys.desktop_plans_day_counter,
                            dayInputs.size,
                            DesktopPlans.MAX_CUSTOM_DAYS
                        ),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
            item {
                val general = validation?.generalError
                if (general != null) {
                    Text(general, color = c.red, fontSize = DesktopType.label, lineHeight = 20.sp)
                } else if (validation?.dayErrors?.isNotEmpty() == true || validation?.nameError != null) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_fix_fields),
                        color = c.red,
                        fontSize = DesktopType.label,
                        lineHeight = 20.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.common_action_cancel),
                        onClick = onCancel
                    )
                    DesktopActionPill(
                        if (existing == null) {
                            DesktopStrings.text(DesktopStringKeys.desktop_plans_action_create)
                        } else {
                            DesktopStrings.text(DesktopStringKeys.desktop_plans_action_save)
                        },
                        primary = true
                    ) {
                        val result = DesktopPlans.validateCustomPlan(name, dayInputs, books)
                        if (result.isValid && DesktopPlans.saveCustomPlan(store, result)) {
                            onSaved()
                        } else {
                            validation = result
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun planFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)

@Composable
private fun PlansCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
    }
}

@Composable
private fun PlanPill(label: String, filled: Boolean) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (filled) c.background else c.accent,
        fontSize = DesktopType.caption,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (filled) c.accent else c.accent.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun PlansLink(
    label: String,
    description: String? = null,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (danger) c.red else c.accent,
        fontSize = DesktopType.label,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .controlFocusRing(RoundedCornerShape(8.dp))
            .semantics {
                role = Role.Button
                contentDescription = description ?: label
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp)
    )
}

@Composable
private fun PlanPassageChip(reading: PlanReading, books: List<Book>, onClick: () -> Unit) {
    val c = Emmaus.colors
    val label = DesktopPlans.readingLabel(reading, books)
    Text(
        label,
        color = c.accent,
        fontSize = DesktopType.label,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(c.accent.copy(alpha = 0.09f))
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_plans_open_a11y, label)
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

/**
 * Home's Today's Reading card. Shows the active plan's next day, invites the
 * reader to choose a plan when none is active, and shows a completed state when
 * every day is done. Tapping a passage opens the reader at that reference.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayReadingCard(
    store: DesktopUserStore,
    bible: DesktopBible,
    onOpenPlans: () -> Unit,
    onOpenReference: (SearchReference) -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val activeId = DesktopPlans.activePlanId(store)
    val customKey = DesktopPlans.customSignature(store)
    val activePlan = remember(books, activeId, customKey) {
        activeId?.let { DesktopPlans.planById(store, books, it) }
    }
    val state = DesktopPlans.todayReading(activePlan, store)
    when (state) {
        TodayReading.NoPlan -> {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                    .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .semantics { role = Role.Button }
                    .clickable(
                        onClickLabel = DesktopStrings.text(DesktopStringKeys.desktop_plans_choose_plan),
                        role = Role.Button,
                        onClick = onOpenPlans
                    )
                    .padding(20.dp)
            ) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_today_reading))
                Spacer(Modifier.height(8.dp))
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_choose_plan),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_today_empty),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp
                )
                Spacer(Modifier.height(12.dp))
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_choose_plan_button),
                    primary = true,
                    onClick = onOpenPlans
                )
            }
        }
        is TodayReading.Active -> {
            val plan = state.plan
            val day = state.day
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .background(Brush.linearGradient(listOf(c.surface, c.accent.copy(alpha = 0.08f))))
                    .border(
                        0.7.dp,
                        c.accent.copy(alpha = 0.28f),
                        RoundedCornerShape(DesktopMetrics.cardRadius)
                    )
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_today_reading))
                    Spacer(Modifier.weight(1f))
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_day_of, day.day, state.total),
                        color = c.muted,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            plan.name,
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(3.dp))
                        val openFirstPassage = {
                            val first = day.readings.firstOrNull()
                            if (first != null) {
                                onOpenReference(SearchReference(first.book, first.chapter, first.verse))
                            }
                        }
                        Text(
                            day.label,
                            color = c.ink.copy(alpha = 0.9f),
                            fontFamily = ReadingFont,
                            fontSize = 17.sp,
                            lineHeight = 24.sp,
                            modifier = if (day.readings.isNotEmpty()) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .controlFocusRing(RoundedCornerShape(8.dp))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_plans_open_a11y, day.label)
                                    }
                                    .clickable(role = Role.Button, onClick = openFirstPassage)
                                    .padding(vertical = 2.dp)
                            } else {
                                Modifier
                            }
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    PlansLink(
                        DesktopStrings.text(DesktopStringKeys.desktop_plans_view_plan),
                        description = DesktopStrings.text(DesktopStringKeys.desktop_plans_open_plans_a11y),
                        onClick = onOpenPlans
                    )
                }
                if (day.readings.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        day.readings.forEach { reading ->
                            PlanPassageChip(reading, books) {
                                onOpenReference(SearchReference(reading.book, reading.chapter, reading.verse))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (day.readings.isNotEmpty()) {
                        DesktopActionPill(
                            DesktopStrings.text(DesktopStringKeys.desktop_plans_continue_reading),
                            primary = true
                        ) {
                            val first = day.readings.first()
                            onOpenReference(SearchReference(first.book, first.chapter, first.verse))
                        }
                    }
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.desktop_plans_mark_complete)) {
                        store.setPlanDay(plan.id, day.day, true)
                    }
                }
            }
        }
        is TodayReading.Completed -> {
            val plan = state.plan
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                    .padding(20.dp)
            ) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_plans_today_reading))
                Spacer(Modifier.height(8.dp))
                Text(
                    plan.name,
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_complete_ok),
                    color = c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_finished_all, state.total),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp
                )
                Spacer(Modifier.height(12.dp))
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.desktop_plans_view_plan_short),
                    primary = true,
                    onClick = onOpenPlans
                )
            }
        }
    }
}
