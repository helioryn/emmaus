package com.btaylor.emmaus.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.audio.ReadingSpeed
import com.btaylor.emmaus.notifications.Reminders
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.Support
import com.btaylor.emmaus.data.UpdateInstaller
import com.btaylor.emmaus.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    var exportOpen by remember { mutableStateOf(false) }
    var pendingTest by remember { mutableStateOf(false) }
    val packPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importPacks(uris)
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            vm.toast = context.getString(R.string.app_notifications_off)
        } else if (pendingTest) {
            pendingTest = false
            Reminders.notifyNow(context)
        }
    }
    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var supportOpen by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val themes = listOf(
        Triple("parchment", stringResource(R.string.settings_theme_parchment), Color(0xFFF4EFE5)),
        Triple("light", stringResource(R.string.settings_theme_daylight), Color(0xFFFBFBFD)),
        Triple("sepia", stringResource(R.string.settings_theme_sepia), Color(0xFFF0E5CC)),
        Triple("night", stringResource(R.string.settings_theme_night), Color(0xFF14161A)),
        Triple("glass", stringResource(R.string.settings_theme_glass), Color(0xFF1B2745)),
        Triple("dawn", stringResource(R.string.settings_theme_dawn), Color(0xFFF9EEDC))
    )

    ModalBottomSheet(
        onDismissRequest = { vm.settingsOpen = false },
        sheetState = sheet,
        containerColor = c.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 6.dp)
        ) {
            Text(stringResource(R.string.settings_title), color = c.ink, fontFamily = ReadingFont, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.app_tagline), color = c.muted, fontSize = 10.5.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    vm.settingsOpen = false
                    vm.syncOpen = true
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Sync with your devices — no account", color = c.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("Nearby by default; encrypted file/folder optional. Nothing leaves your devices.", color = c.muted, fontSize = 11.5.sp)
            Spacer(Modifier.height(16.dp))

            SectionLabel(stringResource(R.string.settings_section_appearance))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                themes.forEach { (id, name, bg) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { vm.setTheme(id) }
                    ) {
                        Box(
                            Modifier
                                .width(42.dp)
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .then(
                                    if (vm.themeName == id) Modifier.background(c.accent.copy(alpha = 0.18f), CircleShape) else Modifier
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (vm.themeName == id) {
                                Box(Modifier.width(8.dp).height(8.dp).clip(CircleShape).background(c.accent))
                            }
                        }
                        Text(name, color = c.muted, fontSize = 8.5.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_reading_size), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.updateFontSize(vm.fontSize - 1) }) {
                    Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.settings_smaller), tint = c.accent)
                }
                Text("${vm.fontSize}", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                IconButton(onClick = { vm.updateFontSize(vm.fontSize + 1) }) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.settings_larger), tint = c.accent)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_strongs_underlines), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = vm.showStrongs,
                    onCheckedChange = { vm.updateShowStrongs(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_red_letters), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = vm.redLetter,
                    onCheckedChange = { vm.updateRedLetter(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_serif_type), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = vm.serif,
                    onCheckedChange = { vm.updateSerif(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_verse_numbers), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = vm.verseNumbers,
                    onCheckedChange = { vm.updateVerseNumbers(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_study_text_size), color = c.ink, fontSize = 13.sp)
                    Text(stringResource(R.string.settings_study_text_size_hint), color = c.muted, fontSize = 9.sp)
                }
                IconButton(onClick = { vm.adjustPanelScale(-0.1f) }) {
                    Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.settings_smaller_panels), tint = c.accent)
                }
                Text(stringResource(R.string.common_percent, (vm.panelScale * 100).toInt()), color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                IconButton(onClick = { vm.adjustPanelScale(0.1f) }) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.settings_larger_panels), tint = c.accent)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_line_spacing), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.updateLineSpacing(vm.lineSpacing - 1) }) {
                    Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.settings_tighter), tint = c.accent)
                }
                Text("${vm.lineSpacing}", color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                IconButton(onClick = { vm.updateLineSpacing(vm.lineSpacing + 1) }) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.settings_looser), tint = c.accent)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_glosses), color = c.ink, fontSize = 13.sp)
                    Text(
                        stringResource(R.string.settings_glosses_hint),
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                }
                Switch(
                    checked = vm.glossReader,
                    onCheckedChange = { vm.updateGlossReader(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_parallel_translation), color = c.ink, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                var pickerOpen by remember { mutableStateOf(false) }
                val offLabel = stringResource(R.string.settings_off)
                Box {
                    OutlinedButton(onClick = { pickerOpen = true }, shape = RoundedCornerShape(9.dp)) {
                        Text(
                            vm.parallelCode.ifBlank { offLabel }.let { code -> vm.bible.translation(code)?.short ?: offLabel },
                            color = c.ink,
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(offLabel) },
                            onClick = {
                                vm.setParallel("")
                                pickerOpen = false
                            }
                        )
                        vm.bible.translations
                            .filter { it.code != vm.translationCode && vm.bible.isInstalled(it.code) }
                            .forEach { tr ->
                                DropdownMenuItem(
                                    text = { Text("${tr.short} · ${tr.name}") },
                                    onClick = {
                                        vm.setParallel(tr.code)
                                        pickerOpen = false
                                    }
                                )
                            }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_section_pronunciation))
            Spacer(Modifier.height(6.dp))
            val lang = vm.activeTranslation.langCode
            val choices = vm.voiceChoices(lang)
            val chosen = vm.voiceFor(lang)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_reading_voice), color = c.ink, fontSize = 13.sp)
                    Text(
                        if (choices.isEmpty()) stringResource(R.string.settings_voice_none)
                        else stringResource(R.string.settings_voice_on_device_only),
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                }
                var voiceMenu by remember { mutableStateOf(false) }
                val automaticLabel = stringResource(R.string.settings_voice_automatic)
                Box {
                    OutlinedButton(onClick = { voiceMenu = true }, shape = RoundedCornerShape(9.dp)) {
                        Text(
                            choices.firstOrNull { it.first == chosen }?.second ?: automaticLabel,
                            color = c.ink,
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(automaticLabel) },
                            onClick = {
                                vm.setVoice(lang, null)
                                voiceMenu = false
                            }
                        )
                        choices.forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    vm.setVoice(lang, id)
                                    voiceMenu = false
                                }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_reading_speed), color = c.ink, fontSize = 13.sp)
                    Text(
                        stringResource(R.string.settings_reading_speed_hint),
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                }
                Text(ReadingSpeed.label(vm.readingSpeed), color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            val speedLabel = stringResource(R.string.settings_reading_speed)
            Slider(
                value = vm.readingSpeed,
                onValueChange = { vm.updateReadingSpeed(it) },
                valueRange = ReadingSpeed.MIN..ReadingSpeed.MAX,
                steps = 13,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.border
                ),
                modifier = Modifier.semantics {
                    contentDescription = speedLabel
                    stateDescription = ReadingSpeed.label(vm.readingSpeed)
                }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_slower), color = c.muted, fontSize = 9.sp)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.settings_faster), color = c.muted, fontSize = 9.sp)
            }
            Spacer(Modifier.height(10.dp))
            listOf(
                Triple(stringResource(R.string.settings_lang_hebrew), "he", "בְּרֵאשִׁית"),
                Triple(stringResource(R.string.settings_lang_greek), "grc", "ἀγάπη"),
                Triple(stringResource(R.string.settings_lang_latin), "la", "In principio"),
                Triple(stringResource(R.string.settings_lang_arabic), "ar", "فِي ٱلْبَدْءِ")
            ).forEach { (name, code, sample) ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(vm.tts.languageStatus(code), color = c.muted, fontSize = 9.sp)
                    }
                    Text(sample, color = c.muted, fontSize = 14.sp)
                    Spacer(Modifier.width(5.dp))
                    OutlinedButton(onClick = { vm.speakWord(sample, code) }) { Text(stringResource(R.string.settings_play), fontSize = 10.sp) }
                }
            }
            Text(
                stringResource(R.string.settings_tts_note),
                color = c.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_section_reminders))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_reminder_daily), color = c.ink, fontSize = 11.5.sp)
                    Text(stringResource(R.string.settings_reminder_daily_hint), color = c.muted, fontSize = 9.sp)
                }
                Switch(
                    checked = vm.user.boolSetting("reminders", false),
                    onCheckedChange = { on ->
                        vm.user.setSetting("reminders", on)
                        if (on) ensureNotificationPermission()
                        Reminders.schedule(context)
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_verse_of_day), color = c.ink, fontSize = 11.5.sp)
                    Text(stringResource(R.string.settings_verse_of_day_hint), color = c.muted, fontSize = 9.sp)
                }
                Switch(
                    checked = vm.user.boolSetting("verseOfDay", false),
                    onCheckedChange = { on ->
                        vm.user.setSetting("verseOfDay", on)
                        if (on) ensureNotificationPermission()
                        Reminders.schedule(context)
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_time), color = c.ink, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                val hour = vm.user.intSetting("reminderHour", 8)
                val minute = vm.user.intSetting("reminderMinute", 0)
                TextButton(onClick = {
                    TimePickerDialog(context, { _, h, m ->
                        vm.user.setSetting("reminderHour", h)
                        vm.user.setSetting("reminderMinute", m)
                        Reminders.schedule(context)
                    }, hour, minute, false).show()
                }) {
                    Text(formatReminderTime(hour, minute), color = c.accent, fontSize = 11.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val remindersOn = vm.user.boolSetting("reminders", false) ||
                    vm.user.boolSetting("verseOfDay", false)
                OutlinedButton(
                    enabled = remindersOn,
                    onClick = {
                        val granted = Build.VERSION.SDK_INT < 33 ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            Reminders.notifyNow(context)
                        } else {
                            pendingTest = true
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                ) { Text(stringResource(R.string.settings_send_test), fontSize = 10.5.sp) }
            }
            Text(
                stringResource(R.string.settings_reminders_note),
                color = c.muted,
                fontSize = 9.sp,
                lineHeight = 12.5.sp,
                modifier = Modifier.padding(top = 2.dp)
            )

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_section_translations))
            Spacer(Modifier.height(6.dp))
            val localTranslations = vm.bible.translations
            val missing = localTranslations.filter { vm.needsPack(it.code) }
            Text(
                when {
                    missing.isEmpty() && vm.installedPacks.isEmpty() ->
                        stringResource(R.string.settings_all_bundled, localTranslations.size)
                    missing.isEmpty() ->
                        stringResource(R.string.settings_all_installed, localTranslations.size, vm.installedPacks.size)
                    else -> {
                        val notInstalled = missing.take(8).joinToString(", ") { it.short } +
                            if (missing.size > 8) "…" else ""
                        stringResource(
                            R.string.settings_translations_installed,
                            localTranslations.size - missing.size,
                            localTranslations.size,
                            notInstalled
                        )
                    }
                },
                color = c.muted,
                fontSize = 9.5.sp,
                lineHeight = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { packPicker.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.settings_import_packs), fontSize = 10.5.sp)
                }
                OutlinedButton(onClick = {
                    vm.settingsOpen = false
                    vm.screen = Screen.PACKS
                }) {
                    Text(stringResource(R.string.settings_open_packs), fontSize = 10.5.sp)
                }
            }
            vm.installedPacks.forEach { code ->
                val tr = vm.bible.translation(code)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(code, color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(tr?.name ?: code, color = c.ink, fontSize = 10.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { vm.removePack(code) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.packs_remove, code), tint = c.muted)
                    }
                }
            }
            Text(
                stringResource(R.string.settings_packs_note),
                color = c.muted,
                fontSize = 9.sp,
                lineHeight = 12.5.sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_section_data))
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { exportOpen = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_export_data), fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    vm.settingsOpen = false
                    vm.screen = com.btaylor.emmaus.Screen.GUIDE
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.guide_title), fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { vm.restartOnboarding() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_show_tour), fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_data_note),
                color = c.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp
            )

            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = c.border)
            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.support_title))
            Text(
                stringResource(R.string.settings_support_note),
                color = c.muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_support_project),
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { supportOpen = true }
                    .padding(horizontal = 2.dp, vertical = 6.dp)
            )
            Spacer(Modifier.height(18.dp))
            SectionLabel(stringResource(R.string.settings_section_about))
            Text(
                stringResource(R.string.settings_about_body, UpdateInstaller.currentVersion(context)),
                color = c.muted,
                fontSize = 10.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_about_licence),
                color = c.muted,
                fontSize = 9.5.sp,
                lineHeight = 13.sp
            )
            Text(
                stringResource(R.string.settings_commercial_licensing),
                color = c.accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.openUrl(context, Support.LICENSING_URL) }
                    .padding(vertical = 6.dp, horizontal = 2.dp)
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { vm.checkForUpdates(manual = true) },
                enabled = !vm.updateChecking && !vm.updateDownloading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(if (vm.updateChecking) R.string.settings_checking_updates else R.string.settings_check_updates),
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (exportOpen) ExportDialog(vm) { exportOpen = false }
    if (supportOpen) SupportDialog(vm) { supportOpen = false }
}


@Composable
private fun formatReminderTime(hour: Int, minute: Int): String {
    val suffix = if (hour < 12) stringResource(R.string.common_time_am) else stringResource(R.string.common_time_pm)
    val display = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return "%d:%02d %s".format(display, minute, suffix)
}
