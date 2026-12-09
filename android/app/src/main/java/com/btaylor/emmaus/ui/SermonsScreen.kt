package com.btaylor.emmaus.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SermonBuilder
import com.btaylor.emmaus.data.SermonPoint
import com.btaylor.emmaus.data.SermonTemplate
import kotlinx.coroutines.delay

/**
 * A pastor's sermon desk. Everything comes from the shipped library: the text,
 * cross-references and commentary. Nothing is written for the pastor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SermonsScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var draft by remember { mutableStateOf<Sermon?>(null) }
    var showTemplates by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var passage by remember { mutableStateOf<AppViewModel.SermonPassage?>(null) }
    var loadedReference by remember { mutableStateOf("") }

    // Autosave after a pause, the way the Mac desk does.
    LaunchedEffect(draft) {
        val current = draft ?: return@LaunchedEffect
        delay(350)
        vm.saveSermon(current)
    }

    // Let the keyboard consume the first Back press; the next one leaves the editor.
    BackHandler(enabled = draft != null && !WindowInsets.isImeVisible) {
        draft?.let { vm.saveSermon(it) }
        draft = null
        passage = null
        loadedReference = ""
    }

    if (draft == null) {
        SermonList(
            vm = vm,
            onNew = { showTemplates = true },
            onOpen = { sermon ->
                draft = sermon
                passage = null
                loadedReference = ""
            }
        )
    } else {
        SermonEditor(
            vm = vm,
            sermon = draft!!,
            onChange = { draft = it },
            onBack = {
                draft?.let { vm.saveSermon(it) }
                draft = null
                passage = null
                loadedReference = ""
            },
            onDelete = { confirmDelete = true },
            onPreview = { showPreview = true },
            passage = passage,
            loadedReference = loadedReference,
            onLoadPassage = {
                val current = draft
                if (current != null) {
                    val result = vm.sermonPassage(current.reference)
                    passage = result
                    loadedReference = if (result == null) "" else current.reference
                }
            },
            onInsertCrossRefs = {
                val current = draft
                if (current != null) {
                    val text = vm.sermonCrossRefNotes(passage?.crossRefs.orEmpty())
                    if (text.isNotBlank()) {
                        draft = current.copy(notes = current.notes + text)
                    }
                }
            },
            onInsertCommentary = {
                val current = draft
                if (current != null) {
                    val text = vm.sermonCommentaryNote(passage?.commentary.orEmpty())
                    if (text.isNotBlank()) {
                        draft = current.copy(notes = current.notes + text)
                    }
                }
            }
        )
    }

    if (showTemplates) {
        TemplatePicker(
            onDismiss = { showTemplates = false },
            onPick = { template ->
                showTemplates = false
                val saved = vm.saveSermon(template.scaffold())
                draft = saved
                passage = null
                loadedReference = ""
            }
        )
    }

    if (showPreview && draft != null) {
        SermonPreviewDialog(
            sermon = draft!!,
            translation = vm.activeTranslation.short,
            onClose = { showPreview = false }
        )
    }

    if (confirmDelete && draft != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this sermon?", fontFamily = ReadingFont, color = c.ink) },
            text = { Text("This cannot be undone.", color = c.muted, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    draft?.let { vm.deleteSermon(it.id) }
                    draft = null
                    passage = null
                }) { Text("Delete", color = c.red) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = c.muted) }
            }
        )
    }
}

@Composable
private fun SermonList(
    vm: AppViewModel,
    onNew: () -> Unit,
    onOpen: (Sermon) -> Unit
) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.screen = Screen.LIBRARY }) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = c.muted)
            }
            Column(Modifier.weight(1f)) {
                Text("Sermons", color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                Text("A local desk for preparing and preaching.", color = c.muted, fontSize = 10.5.sp)
            }
            IconButton(onClick = onNew) {
                Icon(Icons.Filled.Add, contentDescription = "New sermon", tint = c.accent)
            }
        }

        if (vm.user.sermons.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = c.accent.copy(alpha = 0.7f))
                Spacer(Modifier.height(8.dp))
                Text("No sermons yet", color = c.ink, fontFamily = ReadingFont, fontSize = 21.sp)
                Text(
                    "Start from a template; the text and study tools are already here.",
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "New sermon",
                    color = c.background,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.accent)
                        .clickable(onClick = onNew)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            return
        }

        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(vm.user.sermons, key = { it.id }) { sermon ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surface)
                        .clickable { onOpen(sermon) }
                        .padding(14.dp)
                ) {
                    Text(
                        sermon.displayTitle,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${sermon.reference.ifBlank { "No text" }} · ${sermon.status.replaceFirstChar { it.uppercase() }}",
                        color = c.muted,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SermonEditor(
    vm: AppViewModel,
    sermon: Sermon,
    onChange: (Sermon) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onPreview: () -> Unit,
    passage: AppViewModel.SermonPassage?,
    loadedReference: String,
    onLoadPassage: () -> Unit,
    onInsertCrossRefs: () -> Unit,
    onInsertCommentary: () -> Unit
) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val (words, minutes) = SermonBuilder.wordStats(sermon)
    val template = SermonTemplate.from(sermon.template)
    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(vm.sermonMarkdown(sermon).toByteArray())
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = "Back", tint = c.muted)
            }
            StatusMenu(sermon.status) { onChange(sermon.copy(status = it)) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onPreview) {
                Icon(Icons.Outlined.Visibility, contentDescription = "Preview", tint = c.muted)
            }
            IconButton(onClick = { export.launch("${sermon.title.ifBlank { "Sermon" }}.md") }) {
                Icon(Icons.Outlined.IosShare, contentDescription = "Export Markdown", tint = c.accent)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = c.muted)
            }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = sermon.title,
                onValueChange = { onChange(sermon.copy(title = it)) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Sermon title", fontFamily = ReadingFont, fontSize = 24.sp) },
                textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 24.sp, color = c.ink),
                colors = sermonFieldColors(c)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = sermon.series,
                    onValueChange = { onChange(sermon.copy(series = it)) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Series (optional)", fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = c.muted),
                    colors = sermonFieldColors(c)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = sermon.dateISO,
                    onValueChange = { onChange(sermon.copy(dateISO = it)) },
                    modifier = Modifier.width(118.dp),
                    placeholder = { Text("YYYY-MM-DD", fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = c.muted),
                    colors = sermonFieldColors(c)
                )
            }
            Text(
                "$words words · about $minutes min",
                color = c.muted,
                fontSize = 9.5.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            PassageCard(
                vm = vm,
                sermon = sermon,
                passage = passage,
                loadedReference = loadedReference,
                onChange = onChange,
                onLoad = onLoadPassage,
                onInsertCrossRefs = onInsertCrossRefs,
                onInsertCommentary = onInsertCommentary
            )

            SectionHeader("Study", "The text in its world, then ours.")
            SermonField("Context (them/then)", sermon.context,
                "Who wrote this, to whom, and why? What would the first hearers have understood?",
                { onChange(sermon.copy(context = it)) })
            SermonField("Observe", sermon.observation,
                "What does the text say? Repeated words, commands, contrasts, the flow.",
                { onChange(sermon.copy(observation = it)) })
            SermonField("Interpret", sermon.interpretation,
                "What did the author mean? How does the rest of Scripture agree?",
                { onChange(sermon.copy(interpretation = it)) })

            SectionHeader("Shape", "The one point, and the road to it.")
            SermonField("Big idea", sermon.bigIdea, template.bigIdeaPrompt,
                { onChange(sermon.copy(bigIdea = it)) }, minLines = 2)
            SermonField("Fallen condition", sermon.fallenCondition, template.fallenPrompt,
                { onChange(sermon.copy(fallenCondition = it)) }, minLines = 2)
            SermonField("Christ connection", sermon.christConnection, template.christPrompt,
                { onChange(sermon.copy(christConnection = it)) }, minLines = 2)
            Outline(
                sermon = sermon,
                template = template,
                onChange = onChange
            )

            SectionHeader("Proclamation", "What the congregation hears.")
            SermonField("Introduction", sermon.introduction, "Where do we begin? Hook, need, or question.",
                { onChange(sermon.copy(introduction = it)) })
            SermonField("Illustration", sermon.illustration, "An image, story or example that carries the point.",
                { onChange(sermon.copy(illustration = it)) })
            SermonField("Application", sermon.application, "What does this ask of us this week?",
                { onChange(sermon.copy(application = it)) })
            SermonField("For this hearer", sermon.audience,
                "Who specifically is this for? Write with one person in mind.",
                { onChange(sermon.copy(audience = it)) }, minLines = 2)
            SermonField("Response", sermon.response, "What do we ask them to do, believe or receive?",
                { onChange(sermon.copy(response = it)) }, minLines = 2)
            SermonField("Conclusion", sermon.conclusion, "Where do we land?",
                { onChange(sermon.copy(conclusion = it)) })
            SermonField("Prayer", sermon.prayer, "How do we respond to God together?",
                { onChange(sermon.copy(prayer = it)) })
            SermonField("Study notes", sermon.notes,
                "Cross-references, commentary, word study, quotes.",
                { onChange(sermon.copy(notes = it)) }, minLines = 4)

            Text(
                "Saved automatically on this device.",
                color = c.muted,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 40.dp)
            )
        }
    }
}

@Composable
private fun PassageCard(
    vm: AppViewModel,
    sermon: Sermon,
    passage: AppViewModel.SermonPassage?,
    loadedReference: String,
    onChange: (Sermon) -> Unit,
    onLoad: () -> Unit,
    onInsertCrossRefs: () -> Unit,
    onInsertCommentary: () -> Unit
) {
    val c = Emmaus.colors
    val isLoaded = passage != null && loadedReference == sermon.reference
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("Text")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = sermon.reference,
                onValueChange = { onChange(sermon.copy(reference = it)) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("John 15:1-11", fontFamily = ReadingFont, fontSize = 14.sp) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 14.sp, color = c.ink),
                colors = sermonFieldColors(c)
            )
            TextButton(onClick = onLoad, enabled = sermon.reference.isNotBlank()) {
                Text("Load", color = if (sermon.reference.isNotBlank()) c.accent else c.muted, fontSize = 11.sp)
            }
        }
        if (isLoaded) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.surfaceAlt)
                    .padding(12.dp)
            ) {
                passage!!.verses.forEach { (number, text) ->
                    Text(
                        "$number  $text",
                        color = c.ink.copy(alpha = 0.9f),
                        fontFamily = ReadingFont,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onInsertCrossRefs, enabled = passage!!.crossRefs.isNotEmpty()) {
                    Text("Add cross-references", color = c.accent, fontSize = 10.5.sp)
                }
                TextButton(onClick = onInsertCommentary, enabled = passage!!.commentary.isNotEmpty()) {
                    Text("Add commentary", color = c.accent, fontSize = 10.5.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("${passage.verses.size} verses · ${vm.activeTranslation.short}", color = c.muted, fontSize = 9.sp)
            }
        } else if (loadedReference.isNotBlank() && loadedReference != sermon.reference) {
            Text("Load the passage to use it here.", color = c.muted, fontSize = 9.5.sp)
        }
    }
}

@Composable
private fun Outline(
    sermon: Sermon,
    template: SermonTemplate,
    onChange: (Sermon) -> Unit
) {
    val c = Emmaus.colors
    val prompts = template.points
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Outline")
            Spacer(Modifier.weight(1f))
            Text(
                "Add point",
                color = c.accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onChange(sermon.copy(points = sermon.points + SermonPoint())) }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        sermon.points.forEachIndexed { index, point ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceAlt.copy(alpha = 0.6f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(18.dp))
                    OutlinedTextField(
                        value = point.heading,
                        onValueChange = { value ->
                            onChange(sermon.copy(points = sermon.points.replaceAt(index, point.copy(heading = value))))
                        },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(prompts.getOrNull(index)?.first ?: "Point heading", fontSize = 12.sp) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.ink),
                        colors = sermonFieldColors(c)
                    )
                    IconButton(onClick = {
                        onChange(sermon.copy(points = sermon.points.filterIndexed { i, _ -> i != index }))
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove point", tint = c.muted, modifier = Modifier.size(18.dp))
                    }
                }
                OutlinedTextField(
                    value = point.reference,
                    onValueChange = { value ->
                        onChange(sermon.copy(points = sermon.points.replaceAt(index, point.copy(reference = value))))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Reference (optional)", fontSize = 10.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 10.5.sp, color = c.muted),
                    colors = sermonFieldColors(c)
                )
                OutlinedTextField(
                    value = point.notes,
                    onValueChange = { value ->
                        onChange(sermon.copy(points = sermon.points.replaceAt(index, point.copy(notes = value))))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(prompts.getOrNull(index)?.second ?: "Notes", fontSize = 11.sp) },
                    minLines = 2,
                    textStyle = TextStyle(fontSize = 12.sp, fontFamily = ReadingFont, color = c.ink),
                    colors = sermonFieldColors(c)
                )
                OutlinedTextField(
                    value = point.transition,
                    onValueChange = { value ->
                        onChange(sermon.copy(points = sermon.points.replaceAt(index, point.copy(transition = value))))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Transition to the next point", fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 10.5.sp, fontFamily = ReadingFont, fontStyle = FontStyle.Italic, color = c.muted),
                    colors = sermonFieldColors(c)
                )
            }
        }
    }
}

private fun List<SermonPoint>.replaceAt(index: Int, value: SermonPoint): List<SermonPoint> =
    mapIndexed { i, point -> if (i == index) value else point }

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    val c = Emmaus.colors
    Column(Modifier.padding(top = 14.dp, bottom = 4.dp)) {
        Text(title.uppercase(), color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
        Text(subtitle, color = c.muted, fontSize = 10.5.sp, fontFamily = ReadingFont, fontStyle = FontStyle.Italic)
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
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(prompt, fontSize = 11.sp, lineHeight = 15.sp) },
            minLines = minLines,
            textStyle = TextStyle(fontSize = 12.5.sp, fontFamily = ReadingFont, color = c.ink, lineHeight = 18.sp),
            colors = sermonFieldColors(c)
        )
    }
}

@Composable
private fun sermonFieldColors(c: com.btaylor.emmaus.ui.EmmausColors) = TextFieldDefaults.colors(
    focusedContainerColor = c.surfaceAlt.copy(alpha = 0.55f),
    unfocusedContainerColor = c.surfaceAlt.copy(alpha = 0.55f),
    focusedIndicatorColor = c.accent,
    unfocusedIndicatorColor = c.border
)

@Composable
private fun StatusMenu(status: String, onPick: (String) -> Unit) {
    val c = Emmaus.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            status.replaceFirstChar { it.uppercase() },
            color = c.accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(c.accent.copy(alpha = 0.10f))
                .clickable { open = true }
                .padding(horizontal = 9.dp, vertical = 5.dp)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf("draft", "ready", "preached").forEach { value ->
                DropdownMenuItem(
                    text = { Text(value.replaceFirstChar { it.uppercase() }, fontSize = 12.sp) },
                    onClick = { open = false; onPick(value) }
                )
            }
        }
    }
}

@Composable
private fun TemplatePicker(onDismiss: () -> Unit, onPick: (SermonTemplate) -> Unit) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("New sermon", color = c.ink, fontFamily = ReadingFont, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Text("Pick a shape; prompts stay as placeholders.", color = c.muted, fontSize = 10.5.sp)
            Spacer(Modifier.height(4.dp))
            SermonTemplate.entries.forEach { template ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(c.surfaceAlt.copy(alpha = 0.55f))
                        .clickable { onPick(template) }
                        .padding(10.dp)
                ) {
                    Text(template.title, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(template.summary, color = c.muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun SermonPreviewDialog(sermon: Sermon, translation: String, onClose: () -> Unit) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sermon.displayTitle, color = c.ink, fontFamily = ReadingFont, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("Close", color = c.muted, fontSize = 11.sp, modifier = Modifier.clickable(onClick = onClose).padding(6.dp))
            }
            if (sermon.reference.isNotBlank()) {
                Text("${sermon.reference} · $translation", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (sermon.bigIdea.isNotBlank()) {
                    Text(sermon.bigIdea, color = c.ink, fontFamily = ReadingFont, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
                sermon.points.forEachIndexed { index, point ->
                    if (point.heading.isNotBlank() || point.notes.isNotBlank()) {
                        Column {
                            Text("${index + 1}. ${point.heading}", color = c.ink, fontFamily = ReadingFont, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            if (point.reference.isNotBlank()) Text(point.reference, color = c.accent, fontSize = 10.sp)
                            if (point.notes.isNotBlank()) Text(point.notes, color = c.ink.copy(alpha = 0.9f), fontFamily = ReadingFont, fontSize = 13.sp, lineHeight = 19.sp)
                            if (point.transition.isNotBlank()) Text(point.transition, color = c.muted, fontFamily = ReadingFont, fontSize = 10.5.sp, fontStyle = FontStyle.Italic)
                        }
                    }
                }
                listOf(
                    "Introduction" to sermon.introduction,
                    "Illustration" to sermon.illustration,
                    "Application" to sermon.application,
                    "Response" to sermon.response,
                    "Conclusion" to sermon.conclusion,
                    "Prayer" to sermon.prayer
                ).forEach { (heading, body) ->
                    if (body.isNotBlank()) {
                        Column {
                            Text(heading.uppercase(), color = c.muted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                            Text(body, color = c.ink.copy(alpha = 0.9f), fontFamily = ReadingFont, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }
        }
    }
}
