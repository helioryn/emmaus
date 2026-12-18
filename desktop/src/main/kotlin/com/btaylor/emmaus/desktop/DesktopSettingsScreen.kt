package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.Support
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

private data class PendingImport(
    val fileName: String,
    val text: String,
    val summary: BackupSummary
)

@Composable
fun DesktopSettingsScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    translationCode: String,
    onTranslation: (String) -> Unit,
    appearance: ReadingAppearance,
    onAppearance: (ReadingAppearance) -> Unit,
    panelScale: Float,
    onPanelScale: (Float) -> Unit,
    speech: DesktopSpeechController,
    readingSpeed: Float,
    onReadingSpeed: (Float) -> Unit,
    libraryPath: String,
    onOpenPacks: () -> Unit,
    onOpenAbout: () -> Unit,
    updateChecking: Boolean,
    updateResult: UpdateCheckResult?,
    onCheckForUpdates: () -> Unit,
    onShowTour: () -> Unit,
    onImported: () -> Unit = {}
) {
    val c = Emmaus.colors
    var linkError by remember { mutableStateOf<String?>(null) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var backupFailed by remember { mutableStateOf(false) }
    var backupFolder by remember { mutableStateOf<File?>(null) }
    var pendingImport by remember { mutableStateOf<PendingImport?>(null) }
    val theme = DesktopThemes.parse(store.setting(DesktopThemes.KEY, DesktopThemes.DEFAULT))
    val installed = bible.translations.filter { bible.isInstalled(it.code) }
    val currentTranslation = bible.translation(translationCode)
    val packsDir = DesktopPackStore.defaultDirectory().absolutePath

    fun clearBackupNotice() {
        backupMessage = null
        backupFailed = false
        backupFolder = null
    }

    fun exportBackup() {
        clearBackupNotice()
        val dialog = FileDialog(null as Frame?, "Export Emmaus backup", FileDialog.SAVE)
        dialog.file = DesktopBackup.fileName()
        dialog.isVisible = true
        val chosen = dialog.file ?: return
        val directory = dialog.directory
        val target = if (directory != null) File(directory, chosen) else File(chosen)
        val text = try {
            store.exportJson()
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            backupMessage = "Could not prepare the backup: $reason"
            backupFailed = true
            return
        }
        val error = DesktopExports.writeBackup(text, target)
        if (error == null) {
            backupMessage = "Backup saved to ${target.absolutePath}"
            backupFolder = target.absoluteFile.parentFile
            backupFailed = false
        } else {
            backupMessage = error
            backupFolder = null
            backupFailed = true
        }
    }

    fun pickBackup() {
        clearBackupNotice()
        val dialog = FileDialog(null as Frame?, "Import Emmaus backup", FileDialog.LOAD)
        dialog.isVisible = true
        val chosen = dialog.file ?: return
        val directory = dialog.directory
        val source = if (directory != null) File(directory, chosen) else File(chosen)
        val text = try {
            source.readText(Charsets.UTF_8)
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            backupMessage = "Could not read ${source.name}: $reason"
            backupFailed = true
            return
        }
        when (val parsed = DesktopBackup.parse(text)) {
            is BackupParse.Invalid -> {
                backupMessage = parsed.message
                backupFailed = true
            }
            is BackupParse.Valid -> {
                pendingImport = PendingImport(source.name, text, parsed.summary)
            }
        }
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    "Settings",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Make the reading desk yours. Changes are saved as you make them.",
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }

            SettingsCard("Appearance") {
                Text("Theme", color = c.muted, fontSize = DesktopType.caption)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DesktopThemes.all.forEach { option ->
                        val active = theme == option.id
                        val preview = DesktopThemes.colors(option.id)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .controlFocusRing(RoundedCornerShape(10.dp))
                                .selectable(
                                    selected = active,
                                    role = Role.RadioButton,
                                    onClick = { store.setSetting(DesktopThemes.KEY, option.id) }
                                )
                                .semantics {
                                    role = Role.RadioButton
                                    this.selected = active
                                    contentDescription = "${option.label} theme"
                                    stateDescription = DesktopA11y.selectedState(active)
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(preview.background)
                                    .border(
                                        if (active) 2.dp else 1.dp,
                                        if (active) c.accent else c.border,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier
                                        .size(if (active) 12.dp else 9.dp)
                                        .clip(CircleShape)
                                        .background(preview.accent)
                                )
                            }
                            Text(
                                option.label,
                                color = if (active) c.accent else c.muted,
                                fontSize = DesktopType.caption,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
                AppearanceStepper(
                    label = "Reading size",
                    value = "${appearance.fontSize}",
                    onMinus = { onAppearance(appearance.withFontSize(appearance.fontSize - 1)) },
                    onPlus = { onAppearance(appearance.withFontSize(appearance.fontSize + 1)) },
                    minusEnabled = appearance.fontSize > ReadingAppearance.MIN_FONT_SIZE,
                    plusEnabled = appearance.fontSize < ReadingAppearance.MAX_FONT_SIZE
                )
                AppearanceStepper(
                    label = "Line spacing",
                    value = "${appearance.lineSpacing}",
                    onMinus = { onAppearance(appearance.withLineSpacing(appearance.lineSpacing - 1)) },
                    onPlus = { onAppearance(appearance.withLineSpacing(appearance.lineSpacing + 1)) },
                    minusEnabled = appearance.lineSpacing > ReadingAppearance.MIN_LINE_SPACING,
                    plusEnabled = appearance.lineSpacing < ReadingAppearance.MAX_LINE_SPACING
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Serif type", color = c.ink, fontSize = DesktopType.label, modifier = Modifier.weight(1f))
                    Text(
                        DesktopA11y.toggleState(appearance.serif),
                        color = if (appearance.serif) c.background else c.muted,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (appearance.serif) c.accent else c.surfaceAlt)
                            .controlFocusRing()
                            .toggleable(
                                value = appearance.serif,
                                role = Role.Switch,
                                onValueChange = { onAppearance(appearance.withSerif(it)) }
                            )
                            .semantics {
                                role = Role.Switch
                                contentDescription = "Serif type"
                                stateDescription = DesktopA11y.toggleState(appearance.serif)
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Study panel text size", color = c.ink, fontSize = DesktopType.label)
                        Text("Commentary, cross-references and notes", color = c.muted, fontSize = DesktopType.caption)
                    }
                    AppearanceStep(
                        label = "−",
                        description = "Decrease study panel text size",
                        enabled = panelScale > DesktopSettings.MIN_PANEL_SCALE + 0.001f
                    ) {
                        onPanelScale(-0.1f)
                    }
                    Text(
                        "${(panelScale * 100).toInt()}%",
                        color = c.ink,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .semantics { contentDescription = "Study panel text size: ${(panelScale * 100).toInt()}%" }
                    )
                    AppearanceStep(
                        label = "+",
                        description = "Increase study panel text size",
                        enabled = panelScale < DesktopSettings.MAX_PANEL_SCALE - 0.001f
                    ) {
                        onPanelScale(0.1f)
                    }
                }
            }

            SettingsCard("Reading", subtitle = "Choose the translation that opens by default.") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Default translation", color = c.ink, fontSize = DesktopType.label, modifier = Modifier.weight(1f))
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Text(
                            "${currentTranslation?.short ?: translationCode} · ${currentTranslation?.name ?: translationCode}  ▾",
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent.copy(alpha = 0.10f))
                                .controlFocusRing()
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Default translation: ${currentTranslation?.name ?: translationCode}"
                                    stateDescription = currentTranslation?.short ?: translationCode
                                }
                                .clickable(role = Role.Button) { menu = true }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
                            installed.forEach { tr ->
                                DropdownMenuItem(
                                    text = { Text("${tr.short} — ${tr.name}", color = c.ink, fontSize = DesktopType.body) },
                                    onClick = {
                                        menu = false
                                        onTranslation(tr.code)
                                    },
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
                Text(
                    "Only installed translations are listed. Add more in Translations & packs.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
                DesktopActionPill("Open translations & packs", onClick = onOpenPacks)
            }

            SettingsCard(
                "Read aloud",
                subtitle = "Offline local speech on this computer. Nothing is sent to a cloud voice."
            ) {
                ReadingSpeedControl(readingSpeed, onReadingSpeed)
                val engineStatus = remember(speech.state) { speech.engineStatus() }
                val engineMissing = !engineStatus.available
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Speech engine", color = c.muted, fontSize = DesktopType.caption)
                        Text(
                            engineStatus.summary,
                            color = if (engineMissing) c.red else c.ink,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    DesktopActionPill("Retry") { speech.retry() }
                }
                if (engineMissing) {
                    Text(
                        DesktopSpeech.NO_ENGINE_MESSAGE,
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
                Text(
                    "Uses Speech Dispatcher (spd-say) when installed, otherwise espeak-ng or espeak. " +
                        "On espeak-ng the default 0.75× is about 125 words per minute; 1.0× matches the earlier pace.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }

            SettingsCard("Data & storage", subtitle = "Everything stays on this computer. Nothing is uploaded.") {
                SettingsPathRow("Personal data", store.storageFile.absolutePath)
                SettingsPathRow("Bible library", libraryPath)
                SettingsPathRow("Translation packs", packsDir)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsStat("${store.notes.size}", "notes", Modifier.weight(1f))
                    SettingsStat("${store.highlights.size}", "highlights", Modifier.weight(1f))
                    SettingsStat("${store.bookmarks.size}", "bookmarks", Modifier.weight(1f))
                    SettingsStat("${store.chaptersRead}", "chapters read", Modifier.weight(1f))
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DesktopActionPill("Export backup…", onClick = ::exportBackup)
                    DesktopActionPill("Import backup…", onClick = ::pickBackup)
                    DesktopActionPill("Open data folder") {
                        val folder = store.storageFile.absoluteFile.parentFile
                        if (folder == null || !DesktopLinks.openFolder(folder)) {
                            backupMessage = "Could not open ${folder?.absolutePath ?: "the data folder"}."
                            backupFailed = true
                            backupFolder = null
                        }
                    }
                }
                backupMessage?.let { message ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            message,
                            color = if (backupFailed) c.red else c.accent,
                            fontSize = DesktopType.label,
                            lineHeight = 20.sp
                        )
                        val folder = backupFolder
                        if (!backupFailed && folder != null && folder.exists()) {
                            SettingsLink("Open folder", "Open the backup folder") {
                                if (!DesktopLinks.openFolder(folder)) {
                                    backupMessage = "Could not open ${folder.absolutePath}."
                                    backupFailed = true
                                }
                            }
                        }
                    }
                }
                Text(
                    "A backup is one JSON file with notes, highlights, bookmarks, reading plans, sermons, settings and history. Importing replaces this computer's data after a confirmation and keeps a safety copy of the current file. Same JSON keys as Android and macOS user.json.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }

            SettingsCard("Support Emmaus") {
                Text(
                    DesktopAbout.SUPPORT_SUMMARY,
                    color = c.ink.copy(alpha = 0.88f),
                    fontSize = DesktopType.body,
                    lineHeight = 22.sp
                )
                if (!Support.hasDonationPage) {
                    Text(
                        DesktopAbout.NO_DONATION_PAGE,
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DesktopLinkText(
                        DesktopAbout.supportPrimaryLabel(),
                        DesktopAbout.supportPrimaryUrl()
                    ) { linkError = "Could not open ${DesktopAbout.supportPrimaryUrl()}. Copy the address into your browser." }
                    DesktopLinkText("Open the project", DesktopAbout.REPOSITORY_URL) {
                        linkError = "Could not open ${DesktopAbout.REPOSITORY_URL}. Copy the address into your browser."
                    }
                }
                linkError?.let { message ->
                    Text(message, color = c.red, fontSize = DesktopType.caption, lineHeight = 18.sp)
                }
            }

            DesktopUpdateCard(
                store = store,
                checking = updateChecking,
                result = updateResult,
                onCheckForUpdates = onCheckForUpdates
            )

            SettingsCard(
                "Keyboard shortcuts",
                subtitle = "Linux keys for navigation, reading and help. Shortcuts never intercept typing or Ctrl+C/V/X/A/Z."
            ) {
                DesktopShortcutsList()
            }

            SettingsCard("About Emmaus") {
                Text(
                    DesktopAbout.versionLine,
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    DesktopAbout.LICENSE_SUMMARY,
                    color = c.muted,
                    fontSize = DesktopType.label,
                    lineHeight = 21.sp
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DesktopActionPill("About, licences & support", primary = true, onClick = onOpenAbout)
                    DesktopActionPill("Show welcome tour", onClick = onShowTour)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    pendingImport?.let { pending ->
        Dialog(onDismissRequest = { pendingImport = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .semantics { paneTitle = DesktopA11y.dialogTitle("Import backup?") }
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Import backup?",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "This replaces all notes, highlights, bookmarks, reading plans, sermons, settings and history on this computer with the contents of ${pending.fileName} (${pending.summary.line()}). A safety copy of your current data will be kept. This cannot be undone.",
                    color = c.muted,
                    fontSize = DesktopType.body,
                    lineHeight = 22.sp
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.weight(1f))
                    DesktopActionPill("Cancel") { pendingImport = null }
                    DesktopActionPill("Replace my data", primary = true) {
                        val result = store.importJson(pending.text)
                        pendingImport = null
                        if (result.ok) {
                            backupMessage = result.message
                            backupFailed = false
                            backupFolder = store.storageFile.absoluteFile.parentFile
                            onImported()
                        } else {
                            backupMessage = result.message
                            backupFailed = true
                            backupFolder = null
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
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
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionLabel(title)
            subtitle?.let {
                Text(it, color = c.muted, fontSize = DesktopType.caption, lineHeight = 19.sp)
            }
        }
        content()
    }
}

@Composable
private fun SettingsPathRow(label: String, path: String) {
    val c = Emmaus.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = c.muted, fontSize = DesktopType.caption)
        Text(
            path,
            color = c.ink,
            fontSize = DesktopType.label,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun SettingsStat(value: String, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(value, color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = c.muted, fontSize = DesktopType.caption)
    }
}

@Composable
private fun SettingsLink(
    label: String,
    description: String,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = c.accent,
        fontSize = DesktopType.label,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .controlFocusRing(RoundedCornerShape(8.dp))
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

@Composable
internal fun DesktopLinkText(
    label: String,
    url: String,
    onFailed: () -> Unit = {}
) {
    val c = Emmaus.colors
    Text(
        label,
        color = c.accent,
        fontSize = DesktopType.label,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .controlFocusRing(RoundedCornerShape(8.dp))
            .semantics {
                role = Role.Button
                contentDescription = "$label: $url"
            }
            .clickable(role = Role.Button) {
                if (!DesktopLinks.openUrl(url)) onFailed()
            }
            .padding(vertical = 6.dp, horizontal = 2.dp)
    )
}
