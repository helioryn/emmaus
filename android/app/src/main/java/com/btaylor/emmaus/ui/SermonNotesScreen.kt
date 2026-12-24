package com.btaylor.emmaus.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.MenuBook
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.SermonReferenceIssue
import com.btaylor.emmaus.data.SermonSegment
import com.btaylor.emmaus.data.SermonVerseRef
import com.btaylor.emmaus.data.refLabel
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalDate

private data class AndroidChipTarget(
    val entryId: String,
    val start: Int,
    val end: Int,
    val reference: SermonVerseRef,
    val label: String
)

private const val PHOTO_FOLDER = "sermon-photos"

@Composable
private fun kindLabel(kind: String): String = when (SermonNotes.normalizeKind(kind)) {
    SermonNotes.KIND_POINT -> stringResource(R.string.sermon_notes_kind_point)
    SermonNotes.KIND_TODO -> stringResource(R.string.sermon_notes_kind_todo)
    SermonNotes.KIND_QUESTION -> stringResource(R.string.sermon_notes_kind_question)
    SermonNotes.KIND_PRAYER -> stringResource(R.string.sermon_notes_kind_prayer)
    else -> stringResource(R.string.sermon_notes_kind_note)
}

@Composable
private fun hintText(issue: SermonReferenceIssue?): String? = when (issue) {
    null -> null
    SermonReferenceIssue.BAD_CHAPTER -> stringResource(R.string.sermon_notes_hint_bad_chapter)
    SermonReferenceIssue.MISSING_VERSE -> stringResource(R.string.sermon_notes_hint_missing_verse)
    SermonReferenceIssue.BAD_RANGE -> stringResource(R.string.sermon_notes_hint_bad_range)
}

@Composable
private fun dateHeading(dateISO: String): String {
    val trimmed = dateISO.trim()
    if (trimmed.isEmpty()) return stringResource(R.string.sermon_notes_field_date)
    val today = LocalDate.now()
    return when (trimmed) {
        today.toString() -> stringResource(R.string.sermon_notes_date_today)
        today.minusDays(1).toString() -> stringResource(R.string.sermon_notes_date_yesterday)
        else -> trimmed
    }
}

/**
 * Sermon Notes mode: a local, during-service capture flow (distinct from the
 * sermon preparation desk). Free text, Bible references that become verse
 * chips with adjustable ranges, main points / to-dos / questions / prayers,
 * series/preacher/church tags, date grouping, optional local photos, notebook
 * backlinks and Markdown/JSON export. Stored in `user.json` under `sermonNotes`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SermonNotesScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val books = vm.bible.books
    val verseExists: (Int, Int, Int) -> Boolean = { book, chapter, verse ->
        vm.sermonVerseExists(book, chapter, verse)
    }
    var draft by remember { mutableStateOf<SermonNote?>(null) }
    var filterField by remember { mutableStateOf<String?>(null) }
    var filterValue by remember { mutableStateOf<String?>(null) }
    var composerKind by remember { mutableStateOf(SermonNotes.KIND_NOTE) }
    var composerText by remember { mutableStateOf("") }
    var chipTarget by remember { mutableStateOf<AndroidChipTarget?>(null) }
    var showExport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val imported = importNotePhoto(context, uri)
            if (imported != null) {
                photoError = null
                val updated = draft?.let { SermonNotes.addPhoto(it, imported) }
                if (updated != null) {
                    draft = updated
                    vm.saveSermonNote(updated)
                }
            } else {
                photoError = context.getString(R.string.sermon_notes_photo_error, uri.lastPathSegment ?: "photo")
            }
        }
    }

    // Autosave after a pause, like the sermon desk and notebook.
    LaunchedEffect(draft) {
        val current = draft ?: return@LaunchedEffect
        delay(350)
        vm.saveSermonNote(current)
    }

    BackHandler(enabled = draft != null && !WindowInsets.isImeVisible) {
        draft?.let { vm.saveSermonNote(it) }
        draft = null
        photoError = null
        chipTarget = null
        composerText = ""
        composerKind = SermonNotes.KIND_NOTE
    }

    val current = draft
    if (current == null) {
        SermonNotesList(
            vm = vm,
            books = books,
            filterField = filterField,
            filterValue = filterValue,
            onFilter = { field, value ->
                filterField = field
                filterValue = value
            },
            onNew = {
                photoError = null
                draft = vm.saveSermonNote(SermonNote(dateISO = LocalDate.now().toString()))
            },
            onOpen = { note ->
                photoError = null
                composerText = ""
                composerKind = SermonNotes.KIND_NOTE
                draft = note
            }
        )
        return
    }

    fun update(next: SermonNote) {
        draft = next
    }

    fun addComposerEntry() {
        val next = SermonNotes.addEntry(current, composerKind, composerText)
        if (next.entries.size == current.entries.size) return
        val last = next.entries.last()
        val normalized = last.copy(text = SermonNotes.normalizeReferences(last.text, books, verseExists))
        update(next.copy(entries = next.entries.dropLast(1) + normalized))
        composerText = ""
        composerKind = SermonNotes.KIND_NOTE
    }

    val entryChips = current.entries.associate { entry ->
        entry.id to SermonNotes.chips(entry.text, books, verseExists)
    }
    val referenced = SermonNotes.referencedVerses(current, books, verseExists)
    val notebookRows = linkedMapOf<String, Pair<BookNote, String>>()
    for ((reference, label) in referenced) {
        val verse = reference.verse
        if (verse != null) {
            vm.user.note(reference.book, reference.chapter, verse)?.let { note ->
                val bookNote = BookNote(
                    book = reference.book,
                    chapter = reference.chapter,
                    verse = verse,
                    body = note,
                    updated = vm.user.noteTimes["${reference.book}-${reference.chapter}-$verse"] ?: 0L
                )
                notebookRows.putIfAbsent("${bookNote.book}-${bookNote.chapter}-${bookNote.verse}", bookNote to label)
            }
        }
        vm.user.notesMentioning(label, reference.book, reference.chapter, verse ?: 1, 3).forEach { note ->
            notebookRows.putIfAbsent("${note.book}-${note.chapter}-${note.verse}", note to label)
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                vm.saveSermonNote(current)
                draft = null
                photoError = null
                chipTarget = null
                composerText = ""
                composerKind = SermonNotes.KIND_NOTE
            }) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.sermon_notes_back_a11y),
                    tint = c.muted
                )
            }
            Text(
                stringResource(R.string.sermon_notes_title),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.saveSermonNote(current); showExport = true }) {
                Icon(
                    Icons.Outlined.IosShare,
                    contentDescription = stringResource(R.string.sermon_notes_export_a11y),
                    tint = c.accent
                )
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.sermon_notes_delete),
                    tint = c.muted
                )
            }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            // Title and tags (series / preacher / church / date)
            OutlinedTextField(
                value = current.title,
                onValueChange = { update(current.copy(title = it)) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        stringResource(R.string.sermon_notes_untitled),
                        fontFamily = ReadingFont,
                        fontSize = 22.sp,
                        color = c.muted
                    )
                },
                singleLine = true,
                textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 22.sp, color = c.ink),
                colors = noteFieldColors(c)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = current.series,
                    onValueChange = { update(current.copy(series = it)) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.sermon_notes_field_series), fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = c.ink),
                    colors = noteFieldColors(c)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = current.dateISO,
                    onValueChange = { update(current.copy(dateISO = it)) },
                    modifier = Modifier.width(126.dp),
                    placeholder = { Text(stringResource(R.string.sermon_notes_field_date), fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = c.ink),
                    colors = noteFieldColors(c)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = current.preacher,
                    onValueChange = { update(current.copy(preacher = it)) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.sermon_notes_field_preacher), fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = c.ink),
                    colors = noteFieldColors(c)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = current.church,
                    onValueChange = { update(current.copy(church = it)) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.sermon_notes_field_church), fontSize = 10.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = c.ink),
                    colors = noteFieldColors(c)
                )
            }

            Spacer(Modifier.height(10.dp))

            // Composer: free text + kind shortcuts + live reference hint.
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .padding(12.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SermonNotes.KINDS.forEach { kind ->
                        val kindName = kindLabel(kind)
                        NoteChoiceChip(
                            label = kindName,
                            selected = composerKind == kind,
                            description = stringResource(R.string.sermon_notes_kind_label_a11y, kindName)
                        ) { composerKind = kind }
                    }
                }
                OutlinedTextField(
                    value = composerText,
                    onValueChange = { composerText = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    placeholder = {
                        Text(stringResource(R.string.sermon_notes_composer_placeholder), fontSize = 12.5.sp)
                    },
                    minLines = 2,
                    textStyle = TextStyle(fontSize = 13.sp, color = c.ink),
                    colors = noteFieldColors(c)
                )
                val hint = hintText(SermonNotes.referenceHint(composerText, books, verseExists))
                Text(
                    hint ?: stringResource(R.string.sermon_notes_prefix_hint),
                    color = if (hint != null) c.red else c.muted,
                    fontSize = 9.5.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NotePill(
                        label = stringResource(R.string.sermon_notes_add),
                        primary = true,
                        enabled = composerText.isNotBlank(),
                        onClick = { addComposerEntry() }
                    )
                    val chipPreview = SermonNotes.chips(composerText, books, verseExists)
                    if (chipPreview.isNotEmpty()) {
                        Text(
                            chipPreview.joinToString(" · ") { it.label },
                            color = c.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Entries captured during the service
            if (current.entries.isEmpty()) {
                Text(
                    stringResource(R.string.sermon_notes_entries_empty),
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                current.entries.forEach { entry ->
                    val chips = entryChips[entry.id].orEmpty()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surface)
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NoteKindMenu(
                                currentKind = entry.kind,
                                onPick = { kind -> update(SermonNotes.setEntryKind(current, entry.id, kind)) }
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                stringResource(R.string.sermon_notes_remove_entry_a11y),
                                color = c.red,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        update(SermonNotes.removeEntry(current, entry.id))
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                        }
                        Text(
                            entry.text,
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        if (chips.isNotEmpty()) {
                            FlowRow(
                                Modifier.padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                chips.forEach { chip ->
                                    NotePill(
                                        label = chip.label,
                                        description = stringResource(
                                            R.string.sermon_notes_chip_open_a11y,
                                            chip.label
                                        )
                                    ) {
                                        chipTarget = AndroidChipTarget(
                                            entryId = entry.id,
                                            start = chip.start,
                                            end = chip.end,
                                            reference = chip.reference,
                                            label = chip.label
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Photos (optional local slide/bulletin photos)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(R.string.sermon_notes_photos))
                    Spacer(Modifier.weight(1f))
                    NotePill(stringResource(R.string.sermon_notes_add_photo)) {
                        photoPicker.launch("image/*")
                    }
                }
                if (current.photos.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        current.photos.forEach { path ->
                            val bitmap = remember(path) {
                                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = stringResource(R.string.sermon_notes_photo_a11y),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(120.dp, 90.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(0.6.dp, c.border, RoundedCornerShape(10.dp))
                                    )
                                } else {
                                    Text(
                                        File(path).name,
                                        color = c.muted,
                                        fontSize = 9.5.sp,
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                                Text(
                                    stringResource(R.string.sermon_notes_remove_photo_a11y),
                                    color = c.red,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) {
                                            removeNotePhoto(context, path)
                                            update(SermonNotes.removePhoto(current, path))
                                        }
                                        .padding(horizontal = 8.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
                photoError?.let { message ->
                    Text(message, color = c.red, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            // Notebook backlinks
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(R.string.sermon_notes_notebook))
                    Spacer(Modifier.weight(1f))
                    NotePill(stringResource(R.string.sermon_notes_open_notebook)) {
                        vm.saveSermonNote(current)
                        draft = null
                        vm.screen = Screen.NOTEBOOK
                    }
                }
                if (notebookRows.isEmpty()) {
                    Text(
                        stringResource(R.string.sermon_notes_notebook_empty),
                        color = c.muted,
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    notebookRows.values.forEach { (note, label) ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    vm.open(note.book, note.chapter, note.verse)
                                    vm.screen = Screen.READ
                                    vm.selectVerse(note.verse)
                                }
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                refLabel(vm.bible.book(note.book), note.chapter, note.verse),
                                color = c.accent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics {
                                    contentDescription = context.getString(
                                        R.string.sermon_notes_notebook_row_a11y,
                                        "$label ${note.chapter}:${note.verse}"
                                    )
                                }
                            )
                            Text(
                                note.body,
                                color = c.muted,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Text(
                stringResource(R.string.study_saved_automatically),
                color = c.muted,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 40.dp)
            )
        }
    }

    chipTarget?.let { target ->
        AndroidChipDialog(
            target = target,
            books = books,
            verseExists = verseExists,
            onDismiss = { chipTarget = null },
            onOpenPassage = {
                vm.open(target.reference.book, target.reference.chapter, target.reference.verse)
                vm.screen = Screen.READ
                target.reference.verse?.let { vm.selectVerse(it) }
                chipTarget = null
            },
            onSave = { endVerse ->
                val entry = current.entries.firstOrNull { it.id == target.entryId }
                val updatedText = entry?.let {
                    SermonNotes.setChipRange(
                        text = it.text,
                        start = target.start,
                        end = target.end,
                        reference = target.reference,
                        newEndVerse = endVerse,
                        books = books,
                        hasVerse = verseExists
                    )
                }
                if (updatedText != null) {
                    update(SermonNotes.updateEntry(current, target.entryId, updatedText))
                    chipTarget = null
                    true
                } else {
                    false
                }
            }
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            containerColor = c.surface,
            title = {
                Text(
                    stringResource(R.string.sermon_notes_export_title),
                    color = c.ink,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column {
                    NoteExportOption(
                        title = stringResource(R.string.sermon_notes_export_markdown),
                        detail = stringResource(R.string.sermon_notes_export_saved, "${current.title.ifBlank { "sermon-note" }}.md")
                    ) {
                        shareNoteText(
                            context,
                            vm.sermonNoteMarkdown(current),
                            "text/markdown",
                            context.getString(R.string.sermon_notes_export_title)
                        )
                        showExport = false
                    }
                    Spacer(Modifier.height(8.dp))
                    NoteExportOption(
                        title = stringResource(R.string.sermon_notes_export_json),
                        detail = stringResource(R.string.sermon_notes_export_saved, "${current.title.ifBlank { "sermon-note" }}.json")
                    ) {
                        shareNoteText(
                            context,
                            vm.sermonNoteJson(current),
                            "application/json",
                            context.getString(R.string.sermon_notes_export_title)
                        )
                        showExport = false
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExport = false }) {
                    Text(stringResource(R.string.common_action_cancel), color = c.muted)
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = c.surface,
            title = {
                Text(
                    stringResource(R.string.sermon_notes_delete),
                    color = c.ink,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    stringResource(R.string.sermon_notes_delete_confirm),
                    color = c.muted,
                    fontSize = 12.5.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    current.photos.forEach { removeNotePhoto(context, it) }
                    vm.deleteSermonNote(current.id)
                    draft = null
                }) {
                    Text(stringResource(R.string.sermon_notes_delete), color = c.red)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.common_action_cancel), color = c.muted)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SermonNotesList(
    vm: AppViewModel,
    books: List<Book>,
    filterField: String?,
    filterValue: String?,
    onFilter: (String?, String?) -> Unit,
    onNew: () -> Unit,
    onOpen: (SermonNote) -> Unit
) {
    val c = Emmaus.colors
    val all = vm.user.sermonNotes
    val filterOptions = buildList {
        SermonNotes.tagValues(all, "series").forEach { add("series" to it) }
        SermonNotes.tagValues(all, "preacher").forEach { add("preacher" to it) }
        SermonNotes.tagValues(all, "church").forEach { add("church" to it) }
    }
    val filtered = if (filterField != null && filterValue != null) {
        all.filter { SermonNotes.hasTag(it, filterField, filterValue) }
    } else {
        all
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.screen = Screen.LIBRARY }) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.common_action_back),
                    tint = c.muted
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.sermon_notes_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.sermon_notes_subtitle),
                    color = c.muted,
                    fontSize = 10.5.sp
                )
            }
            IconButton(onClick = onNew) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(R.string.sermon_notes_new),
                    tint = c.accent
                )
            }
        }

        if (all.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = c.accent.copy(alpha = 0.7f))
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.sermon_notes_empty_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 21.sp
                )
                Text(
                    stringResource(R.string.sermon_notes_empty_body),
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(12.dp))
                NotePill(stringResource(R.string.sermon_notes_new), primary = true, onClick = onNew)
            }
            return
        }

        if (filterOptions.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NoteChoiceChip(
                    label = stringResource(R.string.sermon_notes_filter_all),
                    selected = filterValue == null
                ) { onFilter(null, null) }
                filterOptions.forEach { (field, value) ->
                    NoteChoiceChip(
                        label = value,
                        selected = filterField == field && filterValue == value
                    ) { onFilter(field, value) }
                }
            }
        }

        if (filtered.isEmpty()) {
            Text(
                stringResource(R.string.sermon_notes_empty_title),
                color = c.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(20.dp)
            )
            return
        }

        val groups = SermonNotes.groupByDate(filtered)
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            groups.forEach { (date, notes) ->
                item(key = "date-$date") {
                    Text(
                        dateHeading(date),
                        color = c.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                    )
                }
                items(notes, key = { it.id }) { note ->
                    val title = note.title.trim().ifBlank {
                        stringResource(R.string.sermon_notes_untitled)
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .clickable { onOpen(note) }
                            .padding(14.dp)
                    ) {
                        Text(
                            title,
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val meta = listOf(note.series, note.preacher, note.church)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        if (meta.isNotEmpty()) {
                            Text(
                                meta.joinToString(" · "),
                                color = c.muted,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        val summary = buildList {
                            add(pluralStringResource(R.plurals.sermon_notes_entry_count, note.entries.size, note.entries.size))
                            if (note.photos.isNotEmpty()) {
                                add("${stringResource(R.string.sermon_notes_photos)} ${note.photos.size}")
                            }
                        }.joinToString(" · ")
                        Text(
                            summary,
                            color = c.muted,
                            fontSize = 9.5.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidChipDialog(
    target: AndroidChipTarget,
    books: List<Book>,
    verseExists: (Int, Int, Int) -> Boolean,
    onDismiss: () -> Unit,
    onOpenPassage: () -> Unit,
    onSave: (Int?) -> Boolean
) {
    val c = Emmaus.colors
    val startVerse = target.reference.verse
    var endVerse by remember(target.label) {
        mutableStateOf(target.reference.endVerse ?: startVerse)
    }
    var error by remember(target.label) { mutableStateOf(false) }

    fun canUse(next: Int?): Boolean {
        val verse = startVerse ?: return false
        val end = next ?: verse
        if (end < verse) return false
        if (end - verse + 1 > SermonNotes.MAX_RANGE_VERSES) return false
        return (verse..end).all { verseExists(target.reference.book, target.reference.chapter, it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(target.label, color = c.ink, fontFamily = ReadingFont, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (startVerse != null) {
                    Text(
                        stringResource(R.string.sermon_notes_chip_end_verse),
                        color = c.muted,
                        fontSize = 10.5.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NotePill(
                            label = "−",
                            description = stringResource(R.string.sermon_notes_chip_decrease_a11y),
                            enabled = endVerse != null && canUse((endVerse ?: startVerse) - 1)
                        ) {
                            error = false
                            endVerse = (endVerse ?: startVerse) - 1
                        }
                        Text(
                            "${endVerse ?: startVerse}",
                            color = c.ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        NotePill(
                            label = "+",
                            description = stringResource(R.string.sermon_notes_chip_increase_a11y),
                            enabled = canUse((endVerse ?: startVerse) + 1)
                        ) {
                            error = false
                            endVerse = (endVerse ?: startVerse) + 1
                        }
                        Text(
                            chipPreviewLabel(target.reference, endVerse, books),
                            color = c.accent,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        stringResource(R.string.sermon_notes_chip_adjust),
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                    if (error) {
                        Text(
                            stringResource(R.string.sermon_notes_chip_invalid_range),
                            color = c.red,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (startVerse != null) {
                TextButton(onClick = {
                    val chosen = endVerse?.takeIf { it != startVerse }
                    if (onSave(chosen)) error = false else error = true
                }) {
                    Text(stringResource(R.string.sermon_notes_chip_save), color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = onOpenPassage) {
                    Text(stringResource(R.string.sermon_notes_chip_open_passage), color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            Row {
                if (startVerse != null) {
                    TextButton(onClick = onOpenPassage) {
                        Text(stringResource(R.string.sermon_notes_chip_open_passage), color = c.accent)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_action_cancel), color = c.muted)
                }
            }
        }
    )
}

private fun chipPreviewLabel(reference: SermonVerseRef, endVerse: Int?, books: List<Book>): String {
    val verse = reference.verse ?: return SermonNotes.refLabel(reference, books)
    val updated = reference.copy(endVerse = endVerse?.takeIf { it > verse })
    return SermonNotes.refLabel(updated, books)
}

@Composable
private fun NoteKindMenu(currentKind: String, onPick: (String) -> Unit) {
    val c = Emmaus.colors
    var open by remember { mutableStateOf(false) }
    val label = kindLabel(currentKind)
    Box {
        Text(
            label,
            color = c.accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(c.accent.copy(alpha = 0.10f))
                .semantics {
                    role = Role.Button
                    contentDescription = label
                }
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 10.dp, vertical = 14.dp)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SermonNotes.KINDS.forEach { kind ->
                DropdownMenuItem(
                    text = {
                        Text(
                            kindLabel(kind),
                            color = if (kind == SermonNotes.normalizeKind(currentKind)) c.accent else c.ink,
                            fontSize = 12.5.sp,
                            fontWeight = if (kind == SermonNotes.normalizeKind(currentKind)) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        open = false
                        onPick(kind)
                    }
                )
            }
        }
    }
}

@Composable
private fun NotePill(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    description: String = label,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(
                when {
                    !enabled -> c.surfaceAlt.copy(alpha = 0.5f)
                    primary -> c.accent
                    else -> c.surfaceAlt
                }
            )
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !enabled -> c.muted.copy(alpha = 0.5f)
                primary -> c.background
                else -> c.ink.copy(alpha = 0.9f)
            },
            fontSize = 11.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun NoteChoiceChip(
    label: String,
    selected: Boolean,
    description: String = label,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (selected) c.background else c.muted,
        fontSize = 10.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (selected) c.accent else c.surfaceAlt)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = description
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    )
}

@Composable
private fun NoteExportOption(title: String, detail: String, onClick: () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(c.background)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(title, color = c.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = c.muted, fontSize = 9.5.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun noteFieldColors(c: EmmausColors) = TextFieldDefaults.colors(
    focusedContainerColor = c.surface,
    unfocusedContainerColor = c.surface,
    focusedTextColor = c.ink,
    unfocusedTextColor = c.ink,
    cursorColor = c.accent,
    focusedIndicatorColor = c.accent,
    unfocusedIndicatorColor = c.border
)

private fun shareNoteText(context: Context, text: String, mime: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

private fun photoDir(context: Context): File = File(context.filesDir, PHOTO_FOLDER)

private fun importNotePhoto(context: Context, uri: Uri): String? {
    return runCatching {
        val dir = photoDir(context).apply { mkdirs() }
        val mime = context.contentResolver.getType(uri).orEmpty()
        val extension = when {
            mime.endsWith("png") -> "png"
            mime.endsWith("webp") -> "webp"
            mime.endsWith("gif") -> "gif"
            mime.endsWith("bmp") -> "bmp"
            else -> "jpg"
        }
        val file = File(dir, "photo-${System.currentTimeMillis()}.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        file.absolutePath
    }.getOrNull()
}

private fun removeNotePhoto(context: Context, path: String) {
    val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return
    val dir = runCatching { photoDir(context).canonicalFile }.getOrNull() ?: return
    if (file.parentFile == dir) file.delete()
}
