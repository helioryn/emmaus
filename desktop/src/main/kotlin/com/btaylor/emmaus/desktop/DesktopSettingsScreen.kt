package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.foundation.layout.heightIn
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
    onOpenGuide: () -> Unit,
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
        val dialog = FileDialog(
            null as Frame?,
            DesktopStrings.text(DesktopStringKeys.desktop_settings_export_dialog),
            FileDialog.SAVE
        )
        dialog.file = DesktopBackup.fileName()
        dialog.isVisible = true
        val chosen = dialog.file ?: return
        val directory = dialog.directory
        val target = if (directory != null) File(directory, chosen) else File(chosen)
        val text = try {
            store.exportJson()
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            backupMessage = DesktopStrings.text(DesktopStringKeys.desktop_settings_backup_prepare_failed, reason)
            backupFailed = true
            return
        }
        val error = DesktopExports.writeBackup(text, target)
        if (error == null) {
            backupMessage = DesktopStrings.text(DesktopStringKeys.desktop_settings_backup_saved, target.absolutePath)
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
        val dialog = FileDialog(
            null as Frame?,
            DesktopStrings.text(DesktopStringKeys.desktop_settings_import_dialog),
            FileDialog.LOAD
        )
        dialog.isVisible = true
        val chosen = dialog.file ?: return
        val directory = dialog.directory
        val source = if (directory != null) File(directory, chosen) else File(chosen)
        val text = try {
            source.readText(Charsets.UTF_8)
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            backupMessage = DesktopStrings.text(DesktopStringKeys.desktop_settings_backup_read_failed, source.name, reason)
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
                    DesktopStrings.text(DesktopStringKeys.settings_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_subtitle),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }

            LanguageSettingsCard(store)

            SettingsCard(DesktopStrings.text(DesktopStringKeys.settings_section_appearance)) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_theme),
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.desktop_settings_theme_a11y,
                                        option.label
                                    )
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
                    label = DesktopStrings.text(DesktopStringKeys.settings_reading_size),
                    value = "${appearance.fontSize}",
                    onMinus = { onAppearance(appearance.withFontSize(appearance.fontSize - 1)) },
                    onPlus = { onAppearance(appearance.withFontSize(appearance.fontSize + 1)) },
                    minusEnabled = appearance.fontSize > ReadingAppearance.MIN_FONT_SIZE,
                    plusEnabled = appearance.fontSize < ReadingAppearance.MAX_FONT_SIZE
                )
                AppearanceStepper(
                    label = DesktopStrings.text(DesktopStringKeys.settings_line_spacing),
                    value = "${appearance.lineSpacing}",
                    onMinus = { onAppearance(appearance.withLineSpacing(appearance.lineSpacing - 1)) },
                    onPlus = { onAppearance(appearance.withLineSpacing(appearance.lineSpacing + 1)) },
                    minusEnabled = appearance.lineSpacing > ReadingAppearance.MIN_LINE_SPACING,
                    plusEnabled = appearance.lineSpacing < ReadingAppearance.MAX_LINE_SPACING
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.settings_serif_type),
                        color = c.ink,
                        fontSize = DesktopType.label,
                        modifier = Modifier.weight(1f)
                    )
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
                                contentDescription = DesktopStrings.text(DesktopStringKeys.settings_serif_type)
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
                AppearanceToggle(
                    DesktopStrings.text(DesktopStringKeys.settings_red_letters),
                    DesktopSettings.loadRedLetter(store)
                ) {
                    DesktopSettings.saveRedLetter(store, it)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_settings_panel_text_size),
                            color = c.ink,
                            fontSize = DesktopType.label
                        )
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_settings_panel_text_size_hint),
                            color = c.muted,
                            fontSize = DesktopType.caption
                        )
                    }
                    AppearanceStep(
                        label = "−",
                        description = DesktopStrings.text(DesktopStringKeys.desktop_settings_panel_decrease),
                        enabled = panelScale > DesktopSettings.MIN_PANEL_SCALE + 0.001f
                    ) {
                        onPanelScale(-0.1f)
                    }
                    val panelPercent = (panelScale * 100).toInt()
                    Text(
                        DesktopStrings.text(DesktopStringKeys.common_percent, panelPercent),
                        color = c.ink,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .semantics {
                                contentDescription = DesktopStrings.text(
                                    DesktopStringKeys.desktop_settings_panel_size_a11y,
                                    panelPercent
                                )
                            }
                    )
                    AppearanceStep(
                        label = "+",
                        description = DesktopStrings.text(DesktopStringKeys.desktop_settings_panel_increase),
                        enabled = panelScale < DesktopSettings.MAX_PANEL_SCALE - 0.001f
                    ) {
                        onPanelScale(0.1f)
                    }
                }
            }

            SettingsCard(
                DesktopStrings.text(DesktopStringKeys.desktop_settings_section_reading),
                subtitle = DesktopStrings.text(DesktopStringKeys.desktop_settings_reading_subtitle)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_default_translation),
                        color = c.ink,
                        fontSize = DesktopType.label,
                        modifier = Modifier.weight(1f)
                    )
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
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.desktop_settings_default_translation_a11y,
                                        currentTranslation?.name ?: translationCode
                                    )
                                }
                                .clickable(role = Role.Button) { menu = true }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = c.surface) {
                            installed.forEach { tr ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            DesktopStrings.text(
                                                DesktopStringKeys.reader_translation_entry,
                                                tr.short,
                                                tr.name
                                            ),
                                            color = c.ink,
                                            fontSize = DesktopType.body
                                        )
                                    },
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
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_only_installed),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_open_packs),
                    onClick = onOpenPacks
                )
            }

            SettingsCard(
                DesktopStrings.text(DesktopStringKeys.common_action_read_aloud),
                subtitle = DesktopSpeech.settingsSubtitle(
                    DesktopPlatform.isWindows(),
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_read_aloud_subtitle)
                )
            ) {
                ReadingSpeedControl(readingSpeed, onReadingSpeed)
                val engineStatus = remember(speech.state) { speech.engineStatus() }
                val engineMissing = !engineStatus.available
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_settings_speech_engine),
                            color = c.muted,
                            fontSize = DesktopType.caption
                        )
                        Text(
                            engineStatus.summary,
                            color = if (engineMissing) c.red else c.ink,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_retry)) { speech.retry() }
                }
                if (engineMissing) {
                    Text(
                        DesktopSpeech.noEngineMessage(DesktopPlatform.isWindows()),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
                Text(
                    DesktopSpeech.engineDescription(DesktopPlatform.isWindows()),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }

            SettingsCard(
                DesktopStrings.text(DesktopStringKeys.desktop_settings_section_data),
                subtitle = DesktopStrings.text(DesktopStringKeys.desktop_settings_data_subtitle)
            ) {
                SettingsPathRow(DesktopStrings.text(DesktopStringKeys.desktop_settings_personal_data), store.storageFile.absolutePath)
                SettingsPathRow(DesktopStrings.text(DesktopStringKeys.desktop_settings_bible_library), libraryPath)
                SettingsPathRow(DesktopStrings.text(DesktopStringKeys.desktop_settings_translation_packs), packsDir)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsStat(
                        DesktopStrings.formatNumber(store.notes.size),
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_stat_notes),
                        Modifier.weight(1f)
                    )
                    SettingsStat(
                        DesktopStrings.formatNumber(store.highlights.size),
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_stat_highlights),
                        Modifier.weight(1f)
                    )
                    SettingsStat(
                        DesktopStrings.formatNumber(store.bookmarks.size),
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_stat_bookmarks),
                        Modifier.weight(1f)
                    )
                    SettingsStat(
                        DesktopStrings.formatNumber(store.chaptersRead),
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_stat_chapters_read),
                        Modifier.weight(1f)
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_export_backup),
                        onClick = ::exportBackup
                    )
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_import_backup),
                        onClick = ::pickBackup
                    )
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.desktop_settings_open_data_folder)) {
                        val folder = store.storageFile.absoluteFile.parentFile
                        if (folder == null || !DesktopLinks.openFolder(folder)) {
                            backupMessage = if (folder == null) {
                                DesktopStrings.text(DesktopStringKeys.desktop_settings_could_not_open_data_folder)
                            } else {
                                DesktopStrings.text(DesktopStringKeys.desktop_settings_could_not_open_path, folder.absolutePath)
                            }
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
                            SettingsLink(
                                DesktopStrings.text(DesktopStringKeys.desktop_settings_open_folder_link),
                                DesktopStrings.text(DesktopStringKeys.desktop_settings_open_backup_folder_a11y)
                            ) {
                                if (!DesktopLinks.openFolder(folder)) {
                                    backupMessage = DesktopStrings.text(
                                        DesktopStringKeys.desktop_settings_could_not_open_path,
                                        folder.absolutePath
                                    )
                                    backupFailed = true
                                }
                            }
                        }
                    }
                }
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_backup_note),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }

            SettingsCard(DesktopStrings.text(DesktopStringKeys.support_title)) {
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
                    ) {
                        linkError = DesktopStrings.text(
                            DesktopStringKeys.desktop_link_open_failed,
                            DesktopAbout.supportPrimaryUrl()
                        )
                    }
                    DesktopLinkText(
                        DesktopStrings.text(DesktopStringKeys.support_open_project),
                        DesktopAbout.REPOSITORY_URL
                    ) {
                        linkError = DesktopStrings.text(
                            DesktopStringKeys.desktop_link_open_failed,
                            DesktopAbout.REPOSITORY_URL
                        )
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
                DesktopStrings.text(DesktopStringKeys.desktop_settings_keyboard_shortcuts),
                subtitle = DesktopStrings.text(
                    DesktopStringKeys.desktop_settings_keyboard_subtitle,
                    DesktopPlatform.platformName()
                )
            ) {
                DesktopShortcutsList()
            }

            SettingsCard(DesktopStrings.text(DesktopStringKeys.settings_section_about)) {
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
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_about_licences),
                        primary = true,
                        onClick = onOpenAbout
                    )
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_show_welcome_tour),
                        onClick = onShowTour
                    )
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.guide_title),
                        onClick = onOpenGuide
                    )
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
                    .semantics {
                        paneTitle = DesktopA11y.dialogTitle(
                            DesktopStrings.text(DesktopStringKeys.desktop_settings_import_title)
                        )
                    }
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_settings_import_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_settings_import_body,
                        pending.fileName,
                        pending.summary.line()
                    ),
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
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel)) {
                        pendingImport = null
                    }
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_replace_data),
                        primary = true
                    ) {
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

/**
 * Language selector card. Options are shown with native language names
 * (English, Español, Português (Brasil), Français, Deutsch) plus a localized
 * System default row. Selecting an option persists `settings.locale` and
 * applies it live to the whole desktop UI; translations are partial in
 * Slice 1, so untranslated keys keep the English text.
 */
@Composable
private fun LanguageSettingsCard(store: DesktopUserStore) {
    val c = Emmaus.colors
    val current = DesktopSettings.loadLocale(store)
    val strings = DesktopStrings.state
    SettingsCard(
        DesktopStrings.text(DesktopStringKeys.desktop_settings_language_title),
        subtitle = DesktopStrings.text(DesktopStringKeys.desktop_settings_language_subtitle)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DesktopLocales.options.forEach { option ->
                val label = DesktopLocales.optionLabel(option.id, strings)
                val active = current == option.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .controlFocusRing(RoundedCornerShape(10.dp))
                        .selectable(
                            selected = active,
                            role = Role.RadioButton,
                            onClick = {
                                DesktopSettings.saveLocale(store, option.id)
                                DesktopStrings.applyStored(store)
                            }
                        )
                        .semantics {
                            role = Role.RadioButton
                            this.selected = active
                            contentDescription = label
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(
                                if (active) 5.dp else 1.5.dp,
                                if (active) c.accent else c.border,
                                CircleShape
                            )
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        label,
                        color = if (active) c.ink else c.muted,
                        fontSize = DesktopType.label,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
            if (strings.pseudo) {
                Text(
                    DesktopLocales.PSEUDO_NAME,
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
            }
        }
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_settings_language_note),
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 19.sp
        )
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
