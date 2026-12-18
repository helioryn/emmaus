package com.btaylor.emmaus.desktop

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SermonTemplate
import kotlinx.coroutines.delay
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * A pastor's sermon desk, matching the Android and macOS desks: seven
 * templates, Study/Shape/Proclamation fields, a structured outline with
 * transitions, live word count and speaking time, autosave, duplicate/delete
 * and a deterministic Markdown export. Everything stays on this device in
 * `user.json` under Android's `sermons` key.
 */
@Composable
fun DesktopSermonsScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    translationCode: String
) {
    val c = Emmaus.colors
    var draft by remember { mutableStateOf<Sermon?>(null) }
    var showTemplates by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }
    var exportedTarget by remember { mutableStateOf<File?>(null) }
    var saveNotice by remember { mutableStateOf<String?>(null) }
    val translationShort = bible.translation(translationCode)?.short ?: translationCode
    val latestDraft by rememberUpdatedState(draft)

    // A sidebar switch or window close disposes the screen; flush actual edits
    // only, so viewing an older sermon does not re-stamp or reorder it.
    DisposableEffect(Unit) {
        onDispose {
            latestDraft?.let { current ->
                if (DesktopSermons.needsSave(current, store.sermon(current.id))) {
                    store.saveSermon(current)
                }
            }
        }
    }

    fun clearExportNotice() {
        exportMessage = null
        exportFailed = false
        exportedTarget = null
    }

    fun openSermon(sermon: Sermon) {
        clearExportNotice()
        saveNotice = null
        draft = sermon
    }

    fun createFrom(template: SermonTemplate) {
        clearExportNotice()
        saveNotice = null
        showTemplates = false
        draft = store.saveSermon(template.scaffold())
    }

    fun leaveEditor() {
        draft?.let { current ->
            if (DesktopSermons.needsSave(current, store.sermon(current.id))) {
                store.saveSermon(current)
            }
        }
        clearExportNotice()
        saveNotice = null
        draft = null
    }

    // Autosave after a pause, the way the Android and macOS desks do.
    LaunchedEffect(draft) {
        val current = draft ?: return@LaunchedEffect
        delay(500)
        if (DesktopSermons.needsSave(current, store.sermon(current.id))) {
            store.saveSermon(current)
        }
    }

    fun duplicateCurrent(current: Sermon) {
        val saved = store.saveSermon(current)
        val copy = store.duplicateSermon(saved.id) ?: return
        clearExportNotice()
        saveNotice = null
        draft = copy
    }

    fun exportCurrent(current: Sermon) {
        clearExportNotice()
        val dialog = FileDialog(null as Frame?, "Export sermon as Markdown", FileDialog.SAVE)
        dialog.file = DesktopSermons.exportFileName(current.title)
        dialog.isVisible = true
        val chosenName = dialog.file ?: return
        val directory = dialog.directory
        val target = if (directory != null) File(directory, chosenName) else File(chosenName)
        val error = DesktopSermons.exportToFile(current, translationShort, target)
        if (error == null) {
            exportMessage = "Exported to ${target.absolutePath}"
            exportedTarget = target
            exportFailed = false
        } else {
            exportMessage = error
            exportedTarget = null
            exportFailed = true
        }
    }

    val current = draft
    if (current == null) {
        SermonList(
            sermons = store.sermons.toList(),
            onNew = { showTemplates = true },
            onPick = ::openSermon,
            onCreate = ::createFrom
        )
    } else {
        SermonEditor(
            sermon = current,
            translationShort = translationShort,
            onChange = {
                draft = it
                saveNotice = null
            },
            onBack = ::leaveEditor,
            onSave = {
                draft = store.saveSermon(current)
                saveNotice = if (store.saveError == null) "Saved" else "Couldn't save — see the notice above."
            },
            onDuplicate = { duplicateCurrent(current) },
            onDelete = { confirmDelete = true },
            onExport = { exportCurrent(current) },
            saveNotice = saveNotice,
            exportMessage = exportMessage,
            exportFailed = exportFailed,
            exportedFolder = exportedTarget?.absoluteFile?.parentFile,
            onOpenFolder = { folder ->
                if (!DesktopLinks.openFolder(folder)) {
                    exportMessage = "Could not open ${folder.absolutePath}. The file is at ${exportedTarget?.absolutePath}."
                    exportFailed = true
                }
            }
        )
    }

    if (showTemplates) {
        TemplatePickerDialog(
            onDismiss = { showTemplates = false },
            onPick = ::createFrom
        )
    }

    if (confirmDelete && current != null) {
        Dialog(onDismissRequest = { confirmDelete = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .semantics { paneTitle = DesktopA11y.dialogTitle("Delete this sermon?") }
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Delete this sermon?",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "\"${current.displayTitle}\" and its outline will be removed from this device. This cannot be undone.",
                    color = c.muted,
                    fontSize = DesktopType.body,
                    lineHeight = 22.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    DesktopActionPill("Cancel") { confirmDelete = false }
                    DesktopActionPill("Delete", primary = true) {
                        confirmDelete = false
                        store.deleteSermon(current.id)
                        clearExportNotice()
                        draft = null
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SermonList(
    sermons: List<Sermon>,
    onNew: () -> Unit,
    onPick: (Sermon) -> Unit,
    onCreate: (SermonTemplate) -> Unit
) {
    val c = Emmaus.colors
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    "Sermons",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "A local desk for preparing and preaching. Nothing is written for you; every sermon stays on this device.",
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DesktopActionPill(
                    if (sermons.isEmpty()) "Start a sermon" else "New sermon",
                    primary = true,
                    onClick = onNew
                )
                Text(
                    "${SermonTemplate.entries.size} templates: Expository, Topical, Narrative, Textual, Easter, Advent and Funeral.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            if (sermons.isEmpty()) {
                SermonEmptyState(onCreate)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sermons.forEach { sermon ->
                        SermonListCard(sermon) { onPick(sermon) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SermonEmptyState(onPick: (SermonTemplate) -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionLabel("No sermons yet")
        Text(
            "Start from a template; prompts stay as placeholders and the outline takes its shape.",
            color = c.muted,
            fontSize = DesktopType.body,
            lineHeight = 22.sp
        )
        TemplateChooser(onPick)
    }
}

@Composable
private fun TemplateChooser(onPick: (SermonTemplate) -> Unit) {
    val c = Emmaus.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SermonTemplate.entries.forEach { template ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                    .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
                    .controlFocusRing(RoundedCornerShape(12.dp))
                    .semantics {
                        role = Role.Button
                        contentDescription = "New ${template.title} sermon"
                    }
                    .clickable(role = Role.Button) { onPick(template) }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        template.title,
                        color = c.ink,
                        fontSize = DesktopType.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    val count = template.points.size
                    Text(
                        "$count outline ${if (count == 1) "point" else "points"}",
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                Text(
                    template.summary,
                    color = c.muted,
                    fontSize = DesktopType.label,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun SermonListCard(sermon: Sermon, onOpen: () -> Unit) {
    val c = Emmaus.colors
    val template = DesktopSermons.templateOf(sermon)
    val (words, minutes) = DesktopSermons.wordStats(sermon)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
            .semantics {
                role = Role.Button
                contentDescription = "Open ${sermon.displayTitle}"
            }
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                sermon.displayTitle,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            SermonPill(DesktopSermons.statusLabel(sermon.status), filled = sermon.status == "preached")
            Spacer(Modifier.width(6.dp))
            SermonPill(template.title, filled = false)
        }
        Text(
            buildString {
                append(sermon.reference.ifBlank { "No text" })
                append(" · ")
                append(sermon.dateISO.ifBlank { "No date" })
                append(" · ")
                append("$words words, about $minutes min")
            },
            color = c.muted,
            fontSize = DesktopType.label,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun TemplatePickerDialog(
    onDismiss: () -> Unit,
    onPick: (SermonTemplate) -> Unit
) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics { paneTitle = DesktopA11y.dialogTitle("New sermon") }
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "New sermon",
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        "Pick a shape; prompts stay as placeholders.",
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                DesktopActionPill("Cancel", onClick = onDismiss)
            }
            TemplateChooser(onPick)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SermonEditor(
    sermon: Sermon,
    translationShort: String,
    onChange: (Sermon) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    saveNotice: String?,
    exportMessage: String?,
    exportFailed: Boolean,
    exportedFolder: File?,
    onOpenFolder: (File) -> Unit
) {
    val c = Emmaus.colors
    val template = DesktopSermons.templateOf(sermon)
    val (words, minutes) = DesktopSermons.wordStats(sermon)
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SermonLink("← Sermons", "Back to saved sermons", onClick = onBack)
                Spacer(Modifier.weight(1f))
                Text(
                    "$words words · about $minutes min",
                    color = c.muted,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.Medium
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DesktopActionPill("Save", primary = true, onClick = onSave)
                DesktopActionPill("Duplicate", onClick = onDuplicate)
                DesktopActionPill("Export Markdown", onClick = onExport)
                DesktopActionPill("Delete", onClick = onDelete)
            }
            saveNotice?.let { message ->
                Text(
                    message,
                    color = if (message.startsWith("Couldn't")) c.red else c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics { contentDescription = message }
                )
            }
            exportMessage?.let { message ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        message,
                        color = if (exportFailed) c.red else c.accent,
                        fontSize = DesktopType.label,
                        lineHeight = 20.sp
                    )
                    if (!exportFailed && exportedFolder != null && exportedFolder.exists()) {
                        SermonLink("Open folder", "Open the export folder", onClick = { onOpenFolder(exportedFolder) })
                    }
                }
            }

            SermonCard {
                OutlinedTextField(
                    value = sermon.title,
                    onValueChange = { onChange(sermon.copy(title = it)) },
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Sermon title" },
                    placeholder = {
                        Text("Sermon title", fontFamily = ReadingFont, fontSize = 24.sp, color = c.muted)
                    },
                    textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 26.sp, color = c.ink),
                    colors = sermonFieldColors()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = sermon.series,
                        onValueChange = { onChange(sermon.copy(series = it)) },
                        modifier = Modifier.weight(1f).semantics { contentDescription = "Series" },
                        placeholder = { Text("Series (optional)", fontSize = DesktopType.label, color = c.muted) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = DesktopType.label, color = c.ink),
                        colors = sermonFieldColors()
                    )
                    OutlinedTextField(
                        value = sermon.dateISO,
                        onValueChange = { onChange(sermon.copy(dateISO = it)) },
                        modifier = Modifier.width(170.dp).semantics { contentDescription = "Sermon date" },
                        placeholder = { Text("YYYY-MM-DD", fontSize = DesktopType.label, color = c.muted) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = DesktopType.label, color = c.ink),
                        colors = sermonFieldColors()
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TemplateMenu(template) { picked ->
                        onChange(sermon.copy(template = picked.rawValue))
                    }
                    Spacer(Modifier.weight(1f))
                    DesktopSermons.STATUSES.forEach { status ->
                        val active = sermon.status.trim().lowercase() == status
                        StatusChip(DesktopSermons.statusLabel(status), active) {
                            onChange(sermon.copy(status = status))
                        }
                    }
                }
            }

            SermonCard {
                SectionLabel("Text")
                OutlinedTextField(
                    value = sermon.reference,
                    onValueChange = { onChange(sermon.copy(reference = it)) },
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Sermon passage" },
                    placeholder = {
                        Text("John 15:1-11", fontFamily = ReadingFont, fontSize = 16.sp, color = c.muted)
                    },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 16.sp, color = c.ink),
                    colors = sermonFieldColors()
                )
            }

            SectionHeader("Study", "The text in its world, then ours.")
            SermonField(
                label = "Context (them/then)",
                value = sermon.context,
                prompt = "Who wrote this, to whom, and why? What would the first hearers have understood?",
                onChange = { onChange(sermon.copy(context = it)) }
            )
            SermonField(
                label = "Observe",
                value = sermon.observation,
                prompt = "What does the text say? Repeated words, commands, contrasts, the flow.",
                onChange = { onChange(sermon.copy(observation = it)) }
            )
            SermonField(
                label = "Interpret",
                value = sermon.interpretation,
                prompt = "What did the author mean? How does the rest of Scripture agree?",
                onChange = { onChange(sermon.copy(interpretation = it)) }
            )

            SectionHeader("Shape", "The one point, and the road to it.")
            SermonField(
                label = "Big idea",
                value = sermon.bigIdea,
                prompt = template.bigIdeaPrompt,
                minLines = 2,
                onChange = { onChange(sermon.copy(bigIdea = it)) }
            )
            SermonField(
                label = "Fallen condition",
                value = sermon.fallenCondition,
                prompt = template.fallenPrompt,
                minLines = 2,
                onChange = { onChange(sermon.copy(fallenCondition = it)) }
            )
            SermonField(
                label = "Christ connection",
                value = sermon.christConnection,
                prompt = template.christPrompt,
                minLines = 2,
                onChange = { onChange(sermon.copy(christConnection = it)) }
            )
            OutlineEditor(sermon, template, onChange)

            SectionHeader("Proclamation", "What the congregation hears.")
            SermonField(
                label = "Introduction",
                value = sermon.introduction,
                prompt = "Where do we begin? Hook, need, or question.",
                onChange = { onChange(sermon.copy(introduction = it)) }
            )
            SermonField(
                label = "Illustration",
                value = sermon.illustration,
                prompt = "An image, story or example that carries the point.",
                onChange = { onChange(sermon.copy(illustration = it)) }
            )
            SermonField(
                label = "Application",
                value = sermon.application,
                prompt = "What does this ask of us this week?",
                onChange = { onChange(sermon.copy(application = it)) }
            )
            SermonField(
                label = "For this hearer",
                value = sermon.audience,
                prompt = "Who specifically is this for? Write with one person in mind.",
                minLines = 2,
                onChange = { onChange(sermon.copy(audience = it)) }
            )
            SermonField(
                label = "Response",
                value = sermon.response,
                prompt = "What do we ask them to do, believe or receive?",
                minLines = 2,
                onChange = { onChange(sermon.copy(response = it)) }
            )
            SermonField(
                label = "Conclusion",
                value = sermon.conclusion,
                prompt = "Where do we land?",
                onChange = { onChange(sermon.copy(conclusion = it)) }
            )
            SermonField(
                label = "Prayer",
                value = sermon.prayer,
                prompt = "How do we respond to God together?",
                onChange = { onChange(sermon.copy(prayer = it)) }
            )
            SermonField(
                label = "Study notes",
                value = sermon.notes,
                prompt = "Cross-references, commentary, word study, quotes.",
                minLines = 4,
                onChange = { onChange(sermon.copy(notes = it)) }
            )

            Text(
                "Saved automatically on this device. Export writes the Markdown with ${translationShort.ifBlank { "the active translation" }} for the passage.",
                color = c.muted,
                fontSize = DesktopType.caption,
                lineHeight = 19.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 30.dp)
            )
        }
    }
}

@Composable
private fun OutlineEditor(
    sermon: Sermon,
    template: SermonTemplate,
    onChange: (Sermon) -> Unit
) {
    val c = Emmaus.colors
    val prompts = template.points
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Outline")
            Spacer(Modifier.weight(1f))
            SermonLink("Add point", "Add an outline point") {
                onChange(DesktopSermons.withPointAdded(sermon))
            }
        }
        if (sermon.points.isEmpty()) {
            Text(
                "No outline points yet. Add one to shape the movement of the sermon.",
                color = c.muted,
                fontSize = DesktopType.label,
                lineHeight = 20.sp
            )
        }
        sermon.points.forEachIndexed { index, point ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${index + 1}",
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = point.heading,
                        onValueChange = { value ->
                            onChange(
                                DesktopSermons.withPointUpdated(sermon, index, point.copy(heading = value))
                            )
                        },
                        modifier = Modifier.weight(1f).semantics {
                            contentDescription = "Point ${index + 1} heading"
                        },
                        placeholder = {
                            Text(
                                prompts.getOrNull(index)?.first ?: "Point heading",
                                fontSize = DesktopType.body,
                                color = c.muted
                            )
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = DesktopType.body,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ink
                        ),
                        colors = sermonFieldColors()
                    )
                    SermonLink(
                        "↑",
                        if (index == 0) "Point ${index + 1} is first" else "Move point ${index + 1} up",
                        enabled = index > 0
                    ) {
                        onChange(DesktopSermons.withPointMoved(sermon, index, -1))
                    }
                    SermonLink(
                        "↓",
                        if (index == sermon.points.lastIndex) {
                            "Point ${index + 1} is last"
                        } else {
                            "Move point ${index + 1} down"
                        },
                        enabled = index < sermon.points.lastIndex
                    ) {
                        onChange(DesktopSermons.withPointMoved(sermon, index, 1))
                    }
                    SermonLink("Remove", "Remove point ${index + 1}", danger = true) {
                        onChange(DesktopSermons.withPointRemoved(sermon, index))
                    }
                }
                OutlinedTextField(
                    value = point.reference,
                    onValueChange = { value ->
                        onChange(DesktopSermons.withPointUpdated(sermon, index, point.copy(reference = value)))
                    },
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = "Point ${index + 1} reference"
                    },
                    placeholder = { Text("Reference (optional)", fontSize = DesktopType.caption, color = c.muted) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = DesktopType.label, color = c.ink),
                    colors = sermonFieldColors()
                )
                OutlinedTextField(
                    value = point.notes,
                    onValueChange = { value ->
                        onChange(DesktopSermons.withPointUpdated(sermon, index, point.copy(notes = value)))
                    },
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = "Point ${index + 1} notes"
                    },
                    placeholder = {
                        Text(
                            prompts.getOrNull(index)?.second ?: "Notes",
                            fontSize = DesktopType.label,
                            color = c.muted
                        )
                    },
                    minLines = 2,
                    textStyle = TextStyle(fontFamily = ReadingFont, fontSize = DesktopType.body, color = c.ink),
                    colors = sermonFieldColors()
                )
                OutlinedTextField(
                    value = point.transition,
                    onValueChange = { value ->
                        onChange(DesktopSermons.withPointUpdated(sermon, index, point.copy(transition = value)))
                    },
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = "Point ${index + 1} transition"
                    },
                    placeholder = {
                        Text("Transition to the next point", fontSize = DesktopType.caption, color = c.muted)
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = ReadingFont,
                        fontSize = DesktopType.label,
                        fontStyle = FontStyle.Italic,
                        color = c.muted
                    ),
                    colors = sermonFieldColors()
                )
            }
        }
    }
}

@Composable
private fun TemplateMenu(selected: SermonTemplate, onPick: (SermonTemplate) -> Unit) {
    val c = Emmaus.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "Template: ${selected.title} ▾",
            color = c.accent,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(c.accent.copy(alpha = 0.10f))
                .controlFocusRing()
                .semantics {
                    role = Role.Button
                    contentDescription = "Template: ${selected.title}. Change template"
                    stateDescription = selected.title
                }
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.surface) {
            SermonTemplate.entries.forEach { template ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                template.title,
                                color = if (template == selected) c.accent else c.ink,
                                fontSize = DesktopType.body,
                                fontWeight = if (template == selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(template.summary, color = c.muted, fontSize = DesktopType.caption)
                        }
                    },
                    onClick = {
                        open = false
                        onPick(template)
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (active) c.background else c.muted,
        fontSize = DesktopType.caption,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.RadioButton
                this.selected = active
                contentDescription = "$label status"
                stateDescription = DesktopA11y.selectedState(active)
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun SermonPill(label: String, filled: Boolean) {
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
private fun SermonLink(
    label: String,
    description: String,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = when {
            !enabled -> c.muted.copy(alpha = 0.45f)
            danger -> c.red
            else -> c.accent
        },
        fontSize = DesktopType.label,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .controlFocusRing(RoundedCornerShape(8.dp))
            .semantics {
                role = Role.Button
                contentDescription = description
                stateDescription = if (enabled) "Available" else "Unavailable"
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp)
    )
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.accent.copy(alpha = 0.06f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            title.uppercase(),
            color = c.accent,
            fontSize = DesktopType.eyebrow,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
        Text(
            subtitle,
            color = c.muted,
            fontFamily = ReadingFont,
            fontSize = DesktopType.label,
            fontStyle = FontStyle.Italic
        )
    }
}

@Composable
private fun SermonCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun SermonField(
    label: String,
    value: String,
    prompt: String,
    onChange: (String) -> Unit,
    minLines: Int = 3
) {
    val c = Emmaus.colors
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            placeholder = { Text(prompt, fontSize = DesktopType.label, color = c.muted, lineHeight = 19.sp) },
            minLines = minLines,
            textStyle = TextStyle(
                fontFamily = ReadingFont,
                fontSize = DesktopType.body,
                lineHeight = 23.sp,
                color = c.ink
            ),
            colors = sermonFieldColors()
        )
    }
}

@Composable
private fun sermonFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
