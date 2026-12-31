package com.btaylor.emmaus.ui

import android.Manifest
import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.notifications.Reminders

private enum class OnboardingStep { WELCOME, ROLE, APPEARANCE, LIBRARY, REMINDERS, PLAN, DONE }

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    var step by remember { mutableStateOf(OnboardingStep.WELCOME) }
    var planChoice by remember { mutableStateOf(vm.activePlanId) }
    var roleChoice by remember { mutableStateOf(vm.user.setting("role").ifBlank { null }) }
    var remindersOn by remember { mutableStateOf(vm.user.boolSetting("reminders", false)) }
    var verseOn by remember { mutableStateOf(vm.user.boolSetting("verseOfDay", false)) }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val steps = OnboardingStep.entries

    fun requestNotificationsIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(Modifier.fillMaxSize().background(c.background).navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.app_name), color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(
                "${steps.indexOf(step) + 1} / ${steps.size}",
                color = c.muted,
                fontSize = 10.sp
            )
            // Skip is only offered once the role question is answered.
            if (roleChoice != null) {
                TextButton(onClick = { vm.finishOnboarding() }) {
                    Text(stringResource(R.string.onboarding_skip), color = c.muted, fontSize = 11.sp)
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp)
        ) {
            when (step) {
                OnboardingStep.WELCOME -> WelcomeStep()
                OnboardingStep.ROLE -> RoleStep(roleChoice) {
                    roleChoice = it
                    vm.setRole(it)
                }
                OnboardingStep.APPEARANCE -> AppearanceStep(vm)
                OnboardingStep.LIBRARY -> LibraryStep(vm)
                OnboardingStep.REMINDERS -> RemindersStep(
                    remindersOn = remindersOn,
                    verseOn = verseOn,
                    hour = vm.user.intSetting("reminderHour", 8),
                    minute = vm.user.intSetting("reminderMinute", 0),
                    onReminders = {
                        remindersOn = it
                        vm.user.setSetting("reminders", it)
                        if (it) requestNotificationsIfNeeded()
                        Reminders.schedule(context)
                    },
                    onVerse = {
                        verseOn = it
                        vm.user.setSetting("verseOfDay", it)
                        if (it) requestNotificationsIfNeeded()
                        Reminders.schedule(context)
                    },
                    onTime = { h, m ->
                        vm.user.setSetting("reminderHour", h)
                        vm.user.setSetting("reminderMinute", m)
                        Reminders.schedule(context)
                    }
                )
                OnboardingStep.PLAN -> PlanStep(planChoice) { planChoice = it }
                OnboardingStep.DONE -> DoneStep(remindersOn || verseOn)
            }
            Spacer(Modifier.height(20.dp))
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step != OnboardingStep.WELCOME) {
                OutlinedButton(
                    onClick = { step = steps[steps.indexOf(step) - 1] },
                    shape = RoundedCornerShape(9.dp)
                ) { Text(stringResource(R.string.common_action_back), fontSize = 12.sp) }
            }
            Spacer(Modifier.weight(1f))
            OutlinedButton(
                enabled = step != OnboardingStep.ROLE || roleChoice != null,
                onClick = {
                    if (step == OnboardingStep.DONE) {
                        PlanLibrary.definition(planChoice)?.let { vm.selectPlan(it) }
                        vm.finishOnboarding()
                    } else {
                        step = steps[steps.indexOf(step) + 1]
                    }
                },
                shape = RoundedCornerShape(9.dp)
            ) {
                Text(
                    if (step == OnboardingStep.DONE) stringResource(R.string.book_overview_start_reading)
                    else stringResource(R.string.onboarding_continue),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun StepHeading(title: String, body: String) {
    val c = Emmaus.colors
    Text(
        title,
        color = c.ink,
        fontFamily = ReadingFont,
        fontSize = 30.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 22.dp)
    )
    Text(
        body,
        color = c.muted,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 18.dp)
    )
}

@Composable
private fun WelcomeStep() {
    StepHeading(
        stringResource(R.string.app_tagline),
        stringResource(R.string.onboarding_welcome_body)
    )
    val c = Emmaus.colors
    listOf(
        stringResource(R.string.onboarding_feature_offline_title) to stringResource(R.string.onboarding_feature_offline_body),
        stringResource(R.string.onboarding_feature_study_title) to stringResource(R.string.onboarding_feature_study_body),
        stringResource(R.string.onboarding_feature_notes_title) to stringResource(R.string.onboarding_feature_notes_body)
    ).forEach { (title, body) ->
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
            Spacer(Modifier.width(9.dp))
            Column {
                Text(title, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(body, color = c.muted, fontSize = 10.5.sp, lineHeight = 14.sp)
            }
        }
    }
}

@Composable
private fun RoleStep(selected: String?, onSelect: (String) -> Unit) {
    val c = Emmaus.colors
    StepHeading(
        stringResource(R.string.onboarding_role_title),
        stringResource(R.string.onboarding_role_body)
    )
    listOf(
        Triple(
            "reading",
            stringResource(R.string.onboarding_role_reading_title),
            stringResource(R.string.onboarding_role_reading_body)
        ),
        Triple(
            "study",
            stringResource(R.string.onboarding_role_study_title),
            stringResource(R.string.onboarding_role_study_body)
        ),
        Triple(
            "teach",
            stringResource(R.string.onboarding_role_teach_title),
            stringResource(R.string.onboarding_role_teach_body)
        )
    ).forEach { (id, title, body) ->
        val isSelected = selected == id
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isSelected) c.accent.copy(alpha = 0.12f) else c.surface)
                .border(1.dp, if (isSelected) c.accent else c.muted.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .clickable { onSelect(id) }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(title, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = c.muted, fontSize = 10.5.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AppearanceStep(vm: AppViewModel) {
    val c = Emmaus.colors
    StepHeading(
        stringResource(R.string.onboarding_appearance_title),
        stringResource(R.string.onboarding_appearance_body)
    )
    val themes = listOf(
        Triple("parchment", stringResource(R.string.settings_theme_parchment), Color(0xFFF4EFE5)),
        Triple("light", stringResource(R.string.settings_theme_daylight), Color(0xFFFBFBFD)),
        Triple("sepia", stringResource(R.string.settings_theme_sepia), Color(0xFFF0E5CC)),
        Triple("night", stringResource(R.string.settings_theme_night), Color(0xFF14161A))
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        themes.forEach { (id, name, bg) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.setTheme(id) }) {
                Box(
                    Modifier
                        .width(52.dp)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .then(
                            if (vm.themeName == id) Modifier.background(c.accent.copy(alpha = 0.25f), CircleShape)
                            else Modifier
                        )
                )
                Text(name, color = if (vm.themeName == id) c.accent else c.muted, fontSize = 9.5.sp)
            }
        }
    }
    Spacer(Modifier.height(22.dp))
    Text(stringResource(R.string.onboarding_text_size, vm.fontSize), color = c.ink, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    Slider(
        value = vm.fontSize.toFloat(),
        onValueChange = { vm.updateFontSize(it.toInt()) },
        valueRange = 15f..28f,
        steps = 12
    )
    Text(
        "In the beginning was the Word, and the Word was with God, and the Word was God.",
        color = c.ink,
        fontFamily = ReadingFont,
        fontSize = vm.fontSize.sp,
        lineHeight = (vm.fontSize + 8).sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.surface)
            .padding(14.dp)
    )
}

@Composable
private fun LibraryStep(vm: AppViewModel) {
    val c = Emmaus.colors
    StepHeading(
        stringResource(R.string.onboarding_library_title),
        stringResource(R.string.onboarding_library_body)
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            "KJV" to stringResource(R.string.onboarding_library_kjv),
            "BSB" to stringResource(R.string.onboarding_library_bsb),
            "HEB" to stringResource(R.string.onboarding_library_heb),
            "GRK" to stringResource(R.string.onboarding_library_grk),
            stringResource(R.string.onboarding_library_reference_code) to stringResource(R.string.onboarding_library_reference_label)
        ).forEach { (code, label) ->
            Row {
                Text(code, color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(74.dp))
                Text(label, color = c.ink, fontSize = 11.sp)
            }
        }
    }
    val suggested = vm.suggestedTranslation()
    if (suggested != null && suggested.code != vm.translationCode) {
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.fillMaxWidth().glassCard(14.dp).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.onboarding_language_title, suggested.name),
                color = c.ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.onboarding_language_body),
                color = c.muted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            val downloading = vm.downloadProgress.containsKey(suggested.code)
            val installed = vm.isPackInstalled(suggested.code)
            Text(
                when {
                    installed -> stringResource(R.string.onboarding_language_use, suggested.code)
                    downloading -> stringResource(R.string.onboarding_language_downloading)
                    else -> stringResource(R.string.onboarding_language_download, suggested.code)
                },
                color = c.background,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(c.accent)
                    .clickable(enabled = !downloading) {
                        if (installed) vm.changeTranslation(suggested.code)
                        else vm.downloadSuggestedPack(suggested.code)
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
    Text(
        stringResource(R.string.onboarding_library_note),
        color = c.muted,
        fontSize = 9.5.sp,
        lineHeight = 13.sp,
        modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun RemindersStep(
    remindersOn: Boolean,
    verseOn: Boolean,
    hour: Int,
    minute: Int,
    onReminders: (Boolean) -> Unit,
    onVerse: (Boolean) -> Unit,
    onTime: (Int, Int) -> Unit
) {
    val c = Emmaus.colors
    val context = LocalContext.current
    StepHeading(
        stringResource(R.string.onboarding_reminders_title),
        stringResource(R.string.onboarding_reminders_body)
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_reminder_daily), color = c.ink, fontSize = 12.sp)
            Text(stringResource(R.string.onboarding_reminder_daily_body), color = c.muted, fontSize = 9.5.sp)
        }
        Switch(checked = remindersOn, onCheckedChange = onReminders)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_verse_of_day), color = c.ink, fontSize = 12.sp)
            Text(stringResource(R.string.onboarding_verse_body), color = c.muted, fontSize = 9.5.sp)
        }
        Switch(checked = verseOn, onCheckedChange = onVerse)
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Text(stringResource(R.string.settings_time), color = c.ink, fontSize = 11.5.sp)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = {
            TimePickerDialog(context, { _, h, m -> onTime(h, m) }, hour, minute, false).show()
        }) {
            val suffix = if (hour < 12) stringResource(R.string.common_time_am) else stringResource(R.string.common_time_pm)
            val h12 = if (hour % 12 == 0) 12 else hour % 12
            Text("%d:%02d %s".format(h12, minute, suffix), color = c.accent, fontSize = 11.5.sp)
        }
    }
    if (remindersOn || verseOn) {
        Text(
            stringResource(R.string.onboarding_reminders_note),
            color = c.muted,
            fontSize = 9.5.sp,
            lineHeight = 13.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun PlanStep(selected: String, onSelect: (String) -> Unit) {
    val c = Emmaus.colors
    val context = LocalContext.current
    StepHeading(
        stringResource(R.string.onboarding_plan_title),
        stringResource(R.string.onboarding_plan_body)
    )
    PlanLibrary.definitions.forEach { definition ->
        val active = definition.id == selected
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (active) c.accent.copy(alpha = 0.08f) else c.surface)
                .clickable { onSelect(definition.id) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (active) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (active) c.accent else c.muted.copy(alpha = 0.5f)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(planName(context, definition), color = c.ink, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Text(
                    stringResource(R.string.onboarding_plan_days, definition.days, planSubtitle(context, definition)),
                    color = c.muted,
                    fontSize = 9.sp
                )
            }
        }
    }
}

@Composable
private fun DoneStep(reminders: Boolean) {
    val c = Emmaus.colors
    StepHeading(
        stringResource(R.string.onboarding_done_title),
        stringResource(R.string.onboarding_done_body)
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(stringResource(R.string.onboarding_done_read), color = c.ink, fontSize = 11.sp)
        Text(stringResource(R.string.onboarding_done_search), color = c.ink, fontSize = 11.sp)
        Text(stringResource(R.string.onboarding_done_settings), color = c.ink, fontSize = 11.sp)
        if (reminders) Text(stringResource(R.string.onboarding_done_reminders), color = c.accent, fontSize = 11.sp)
    }
}
