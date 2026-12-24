package com.btaylor.emmaus.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.VerseCardSpec
import java.awt.FileDialog
import java.awt.Frame
import java.awt.image.BufferedImage
import java.io.File
import java.util.Date
import java.util.Locale

/**
 * Preview-before-save dialogs for the share cards. The image itself is
 * rendered headlessly in [DesktopShareCards]; here it is shown at 1200:1500
 * and written through the native save dialog, with the same folder-opening
 * and inline-error pattern as the other desktop exports.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareCardPreviewDialog(
    title: String,
    subtitle: String,
    image: BufferedImage,
    imageDescription: String,
    defaultFileName: String,
    saveLabel: String,
    saveDialogTitle: String,
    saveKind: String,
    onSave: (File) -> String?,
    onDismiss: () -> Unit,
    extraControls: @Composable () -> Unit = {}
) {
    val c = Emmaus.colors
    var message by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<File?>(null) }
    val bitmap = remember(image) { image.toComposeImageBitmap() }

    LaunchedEffect(image) {
        message = null
        failed = false
        folder = null
    }

    fun saveCard() {
        message = null
        failed = false
        folder = null
        val dialog = FileDialog(null as Frame?, saveDialogTitle, FileDialog.SAVE)
        dialog.file = defaultFileName
        dialog.isVisible = true
        val chosen = dialog.file ?: return
        val directory = dialog.directory
        val target = if (directory != null) File(directory, chosen) else File(chosen)
        val error = onSave(target)
        if (error == null) {
            message = DesktopStrings.text(
                DesktopStringKeys.desktop_share_saved,
                saveKind,
                target.absolutePath
            )
            failed = false
            folder = target.absoluteFile.parentFile
        } else {
            message = error
            failed = true
            folder = null
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(min = 320.dp, max = 460.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics { paneTitle = DesktopA11y.dialogTitle(title) }
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            color = c.muted,
                            fontSize = DesktopType.caption,
                            lineHeight = 18.sp
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                VerseActionChip(
                    label = DesktopStrings.text(DesktopStringKeys.common_action_close),
                    description = DesktopStrings.text(DesktopStringKeys.desktop_share_close_preview_a11y, saveKind),
                    onClick = onDismiss
                )
            }
            Image(
                bitmap = bitmap,
                contentDescription = imageDescription,
                modifier = Modifier
                    .height(360.dp)
                    .aspectRatio(DesktopShareCards.WIDTH.toFloat() / DesktopShareCards.HEIGHT)
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.7.dp, c.border, RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Fit
            )
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                extraControls()
                DesktopActionPill(saveLabel, primary = true, onClick = ::saveCard)
                val savedFolder = folder
                if (!failed && savedFolder != null && savedFolder.exists()) {
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.desktop_settings_open_folder_link)) {
                        if (!DesktopLinks.openFolder(savedFolder)) {
                            message = DesktopStrings.text(
                                DesktopStringKeys.desktop_settings_could_not_open_path,
                                savedFolder.absolutePath
                            )
                            failed = true
                        }
                    }
                }
            }
            message?.let { text ->
                Text(
                    text,
                    color = if (failed) c.red else c.accent,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = text }
                )
            }
            Text(
                DesktopStrings.text(DesktopStringKeys.desktop_share_local_only),
                color = c.muted,
                fontSize = DesktopType.caption,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun VerseCardDialog(
    bible: DesktopBible,
    translationCode: String,
    reference: String,
    verseText: String,
    translationName: String,
    onDismiss: () -> Unit
) {
    var background by remember { mutableStateOf(0) }
    val attribution = remember(translationCode) {
        VerseCardSpec.creditLine(bible.credit(translationCode), "")
    }
    val spec = remember(verseText, reference, translationName, attribution, background) {
        VerseCardSpec(
            verseText = verseText.trim(),
            reference = reference,
            translationName = translationName,
            attribution = attribution,
            background = background
        )
    }
    val image = remember(spec) { DesktopShareCards.renderVerseCard(spec) }
    ShareCardPreviewDialog(
        title = DesktopStrings.text(DesktopStringKeys.desktop_share_verse_title),
        subtitle = reference,
        image = image,
        imageDescription = DesktopStrings.text(DesktopStringKeys.desktop_share_verse_preview_a11y, reference),
        defaultFileName = DesktopShareCards.verseCardFileName(reference),
        saveLabel = DesktopStrings.text(DesktopStringKeys.desktop_share_save_card),
        saveDialogTitle = DesktopStrings.text(DesktopStringKeys.desktop_share_save_verse_dialog),
        saveKind = DesktopStrings.text(DesktopStringKeys.desktop_share_verse_kind),
        onSave = { target -> DesktopShareCards.writeVerseCard(spec, target) },
        onDismiss = onDismiss,
        extraControls = {
            VerseActionChip(
                label = DesktopStrings.text(
                    DesktopStringKeys.desktop_share_background,
                    background + 1,
                    VerseCardSpec.PALETTE_COUNT
                ),
                description = DesktopStrings.text(
                    DesktopStringKeys.desktop_share_background_a11y,
                    background + 1,
                    VerseCardSpec.PALETTE_COUNT
                ),
                onClick = { background = VerseCardSpec.nextBackground(background) }
            )
        }
    )
}

@Composable
internal fun MilestoneCardDialog(milestone: Milestone, onDismiss: () -> Unit) {
    val date = remember(milestone.id) { Date() }
    val locale = DesktopStrings.javaLocale
    val titleText = milestoneTitle(milestone)
    val image = remember(milestone.id, milestone.title, milestone.detail, date, locale, DesktopStrings.locale) {
        DesktopShareCards.renderMilestoneCard(milestone, date, locale)
    }
    ShareCardPreviewDialog(
        title = DesktopStrings.text(DesktopStringKeys.desktop_share_mark_title),
        subtitle = titleText,
        image = image,
        imageDescription = DesktopStrings.text(DesktopStringKeys.desktop_share_mark_preview_a11y, titleText),
        defaultFileName = DesktopShareCards.milestoneCardFileName(milestone.title),
        saveLabel = DesktopStrings.text(DesktopStringKeys.desktop_share_save_card),
        saveDialogTitle = DesktopStrings.text(DesktopStringKeys.desktop_share_save_mark_dialog),
        saveKind = DesktopStrings.text(DesktopStringKeys.desktop_share_mark_kind),
        onSave = { target ->
            DesktopShareCards.writeMilestoneCard(milestone, target, date, locale)
        },
        onDismiss = onDismiss
    )
}
