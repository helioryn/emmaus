package com.btaylor.emmaus.desktop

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.SermonReferenceIssue
import com.btaylor.emmaus.data.SermonVerseRef
import kotlinx.coroutines.delay
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.LocalDate

private data class ChipTarget(
    val entryId: String,
    val start: Int,
    val end: Int,
    val reference: SermonVerseRef,
    val label: String
)

private fun snKindLabel(kind: String): String = when (SermonNotes.normalizeKind(kind)) {
    SermonNotes.KIND_POINT -> DesktopStrings.text(DesktopStringKeys.sermon_notes_kind_point)
    SermonNotes.KIND_TODO -> DesktopStrings.text(DesktopStringKeys.sermon_notes_kind_todo)
    SermonNotes.KIND_QUESTION -> DesktopStrings.text(DesktopStringKeys.sermon_notes_kind_question)
    SermonNotes.KIND_PRAYER -> DesktopStrings.text(DesktopStringKeys.sermon_notes_kind_prayer)
    else -> DesktopStrings.text(DesktopStringKeys.sermon_notes_kind_note)
}

private fun snHintText(issue: SermonReferenceIssue?): String? = when (issue) {
    null -> null
    SermonReferenceIssue.BAD_CHAPTER -> DesktopStrings.text(DesktopStringKeys.sermon_notes_hint_bad_chapter)
    SermonReferenceIssue.MISSING_VERSE -> DesktopStrings.text(DesktopStringKeys.sermon_notes_hint_missing_verse)
    SermonReferenceIssue.BAD_RANGE -> DesktopStrings.text(DesktopStringKeys.sermon_notes_hint_bad_range)
}

private fun snDateHeading(dateISO: String, today: LocalDate = LocalDate.now()): String {
    val trimmed = dateISO.trim()
    if (trimmed.isEmpty()) return DesktopStrings.text(DesktopStringKeys.sermon_notes_field_date)
    return when (trimmed) {
        today.toString() -> DesktopStrings.text(DesktopStringKeys.sermon_notes_date_today)
        today.minusDays(1).toString() -> DesktopStrings.text(DesktopStringKeys.sermon_notes_date_yesterday)
        else -> trimmed
    }
}

/**
 * Sermon Notes mode: the local, during-service capture flow (distinct from the
 * sermon preparation desk). Free text, Bible references that become verse
 * chips with adjustable ranges, main points / to-dos / questions / prayers,
 * series/preacher/church tags, date grouping, optional local photos, notebook
 * backlinks and Markdown/JSON export. Everything stays in `user.json`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSermonNotesScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    translationCode: String,
    onOpenVerse: (Int, Int, Int?) -> Unit,
    onOpenNotebook: () -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val verseCache = remember(translationCode) { mutableMapOf<Triple<Int, Int, Int>, Boolean>() }
    val verseExists: (Int, Int, Int) -> Boolean = { book, chapter, verse ->
        verseCache.getOrPut(Triple(book, chapter, verse)) {
            bible.hasVerse(translationCode, book, chapter, verse)
        }
    }

    var draft by remember { mutableStateOf<SermonNote?>(null) }
    var filterField by remember { mutableStateOf<String?>(null) }
    var filterValue by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmEntryDelete by remember { mutableStateOf<String?>(null) }
    var composerKind by remember { mutableStateOf(SermonNotes.KIND_NOTE) }
    var composerText by remember { mutableStateOf("") }
    var chipTarget by remember { mutableStateOf<ChipTarget?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    val latestDraft by rememberUpdatedState(draft)

    DisposableEffect(Unit) {
        onDispose {
            latestDraft?.let { current ->
                if (SermonNotes.needsSave(current, store.sermonNote(current.id))) {
                    store.saveSermonNote(current)
                }
            }
        }
    }

    LaunchedEffect(draft) {
        val current = draft ?: return@LaunchedEffect
        delay(500)
        if (SermonNotes.needsSave(current, store.sermonNote(current.id))) {
            store.saveSermonNote(current)
        }
    }

    fun persistDraft(): SermonNote? {
        val current = draft ?: return null
        return if (SermonNotes.needsSave(current, store.sermonNote(current.id))) {
            store.saveSermonNote(current)
        } else {
            current
        }
    }

    fun closeEditor() {
        persistDraft()
        exportMessage = null
        exportFailed = false
        photoError = null
        chipTarget = null
        composerText = ""
        composerKind = SermonNotes.KIND_NOTE
        draft = null
    }

    fun startNote() {
        exportMessage = null
        exportFailed = false
        photoError = null
        val fresh = store.saveSermonNote(
            SermonNote(dateISO = LocalDate.now().toString())
        )
        draft = fresh
    }

    val current = draft
    if (current == null) {
        SermonNotesList(
            store = store,
            books = books,
            filterField = filterField,
            filterValue = filterValue,
            onFilter = { field, value ->
                filterField = field
                filterValue = value
            },
            onNew = { startNote() },
            onOpen = { note ->
                exportMessage = null
                exportFailed = false
                photoError = null
                draft = note
            }
        )
        return
    }

    val entryChips = current.entries.associate { entry ->
        entry.id to SermonNotes.chips(entry.text, books, verseExists)
    }
    val referenced = SermonNotes.referencedVerses(current, books, verseExists)
    val notebookRows = linkedMapOf<String, Pair<BookNote, String>>()
    for ((reference, label) in referenced) {
        val verse = reference.verse
        if (verse != null) {
            store.note(reference.book, reference.chapter, verse)?.let { body ->
                val bookNote = BookNote(
                    book = reference.book,
                    chapter = reference.chapter,
                    verse = verse,
                    body = body,
                    updated = store.noteTimes["${reference.book}-${reference.chapter}-${verse}"] ?: 0L
                )
                notebookRows.putIfAbsent(
                    "${bookNote.book}-${bookNote.chapter}-${bookNote.verse}",
                    bookNote to label
                )
            }
        }
        store.notesMentioning(label, reference.book, reference.chapter, verse ?: 1, 3).forEach { note ->
            notebookRows.putIfAbsent("${note.book}-${note.chapter}-${note.verse}", note to label)
        }
    }

    fun update(next: SermonNote) {
        draft = next
    }

    fun addComposerEntry() {
        val next = SermonNotes.addEntry(current, composerKind, composerText)
        if (next == current) return
        // Store recognized references in their canonical shape ("john 3:16-18" -> "John 3:16–18").
        val normalized = next.copy(entries = next.entries.map { entry ->
            if (entry.text == composerText.trim()) entry.copy(text = SermonNotes.normalizeReferences(entry.text, books, verseExists)) else entry
        }.let { entries -> entries.dropLast(1) + (entries.last().copy(text = SermonNotes.normalizeReferences(entries.last().text, books, verseExists))) })
        update(normalized)
        composerText = ""
        composerKind = SermonNotes.KIND_NOTE
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 880.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 32.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SnPill(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_title),
                    description = DesktopStrings.text(DesktopStringKeys.sermon_notes_back_a11y)
                ) { closeEditor() }
                Column(Modifier.weight(1f)) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = DesktopType.title,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_subtitle),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 18.sp
                    )
                }
            }

            SnCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_field_title),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        modifier = Modifier.width(64.dp)
                    )
                    SnField(
                        value = current.title,
                        placeholder = DesktopStrings.text(DesktopStringKeys.sermon_notes_untitled),
                        description = DesktopStrings.text(DesktopStringKeys.sermon_notes_field_title),
                        singleLine = true,
                        onChange = { update(current.copy(title = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SnTagField(DesktopStrings.text(DesktopStringKeys.sermon_notes_field_series), current.series, Modifier.weight(1f)) {
                        update(current.copy(series = it))
                    }
                    SnTagField(DesktopStrings.text(DesktopStringKeys.sermon_notes_field_preacher), current.preacher, Modifier.weight(1f)) {
                        update(current.copy(preacher = it))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SnTagField(DesktopStrings.text(DesktopStringKeys.sermon_notes_field_church), current.church, Modifier.weight(1f)) {
                        update(current.copy(church = it))
                    }
                    SnTagField(DesktopStrings.text(DesktopStringKeys.sermon_notes_field_date), current.dateISO, Modifier.weight(1f)) {
                        update(current.copy(dateISO = it))
                    }
                }
            }

            // Composer: free text + kind shortcuts + live reference hint.
            SnCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SermonNotes.KINDS.forEach { kind ->
                        SnChoicePill(
                            label = snKindLabel(kind),
                            selected = composerKind == kind,
                            onClick = { composerKind = kind }
                        )
                    }
                }
                SnField(
                    value = composerText,
                    placeholder = DesktopStrings.text(DesktopStringKeys.sermon_notes_composer_placeholder),
                    description = DesktopStrings.text(DesktopStringKeys.sermon_notes_composer_placeholder),
                    onChange = { composerText = it },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                val hint = snHintText(SermonNotes.referenceHint(composerText, books, verseExists))
                Text(
                    hint ?: DesktopStrings.text(DesktopStringKeys.sermon_notes_prefix_hint),
                    color = if (hint != null) c.red else c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 18.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnPill(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_add),
                        primary = true,
                        enabled = composerText.isNotBlank()
                    ) { addComposerEntry() }
                    val chipPreview = SermonNotes.chips(composerText, books, verseExists)
                    if (chipPreview.isNotEmpty()) {
                        Text(
                            chipPreview.joinToString(" · ") { it.label },
                            color = c.accent,
                            fontSize = DesktopType.caption,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Entries
            if (current.entries.isEmpty()) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_entries_empty),
                    color = c.muted,
                    fontSize = DesktopType.body,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    current.entries.forEach { entry ->
                        val chips = entryChips[entry.id].orEmpty()
                        SnCard(compact = true) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KindMenu(
                                    currentKind = entry.kind,
                                    onPick = { kind ->
                                        update(SermonNotes.setEntryKind(current, entry.id, kind))
                                    }
                                )
                                Spacer(Modifier.weight(1f))
                                SnLink(
                                    DesktopStrings.text(DesktopStringKeys.sermon_notes_remove_entry_a11y),
                                    danger = true
                                ) { confirmEntryDelete = entry.id }
                            }
                            Text(
                                entry.text,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = DesktopType.body,
                                lineHeight = 23.sp
                            )
                            if (chips.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    chips.forEach { chip ->
                                        SnPill(
                                            chip.label,
                                            description = DesktopStrings.text(
                                                DesktopStringKeys.sermon_notes_chip_open_a11y,
                                                chip.label
                                            ),
                                            onClick = {
                                                chipTarget = ChipTarget(
                                                    entryId = entry.id,
                                                    start = chip.start,
                                                    end = chip.end,
                                                    reference = chip.reference,
                                                    label = chip.label
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Photos (optional local slide/bulletin photos)
            SnCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.sermon_notes_photos))
                    Spacer(Modifier.weight(1f))
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_add_photo)) {
                        val dialog = FileDialog(
                            null as Frame?,
                            DesktopStrings.text(DesktopStringKeys.sermon_notes_add_photo),
                            FileDialog.LOAD
                        )
                        dialog.isVisible = true
                        val chosen = dialog.file ?: return@SnPill
                        val source = if (dialog.directory != null) File(dialog.directory, chosen) else File(chosen)
                        val imported = DesktopSermonNotes.importPhoto(source, store)
                        if (imported != null) {
                            photoError = null
                            update(SermonNotes.addPhoto(current, imported))
                        } else {
                            photoError = DesktopStrings.text(
                                DesktopStringKeys.sermon_notes_photo_error,
                                source.name
                            )
                        }
                    }
                }
                if (current.photos.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        current.photos.forEach { path ->
                            val bitmap = remember(path) { snLoadBitmap(path) }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = DesktopStrings.text(DesktopStringKeys.sermon_notes_photo_a11y),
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
                                        fontSize = DesktopType.caption,
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                                SnLink(DesktopStrings.text(DesktopStringKeys.sermon_notes_remove_photo_a11y), danger = true) {
                                    DesktopSermonNotes.removeOwnedPhoto(path, store)
                                    update(SermonNotes.removePhoto(current, path))
                                }
                            }
                        }
                    }
                }
                photoError?.let { message ->
                    Text(message, color = c.red, fontSize = DesktopType.caption)
                }
            }

            // Notebook backlinks
            SnCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.sermon_notes_notebook))
                    Spacer(Modifier.weight(1f))
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_open_notebook)) {
                        closeEditor()
                        onOpenNotebook()
                    }
                }
                if (notebookRows.isEmpty()) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_notebook_empty),
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                } else {
                    notebookRows.values.forEach { (note, label) ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .controlFocusRing(RoundedCornerShape(10.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.sermon_notes_notebook_row_a11y,
                                        "${label} ${note.chapter}:${note.verse}".trim()
                                    )
                                }
                                .clickable(role = Role.Button) {
                                    onOpenVerse(note.book, note.chapter, note.verse)
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                refLabelOf(books, note.book, note.chapter, note.verse),
                                color = c.accent,
                                fontSize = DesktopType.label,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                note.body,
                                color = c.muted,
                                fontSize = DesktopType.label,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Export & delete
            SnCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_export_markdown), primary = true) {
                        exportNote(current, books, markdown = true) { message, failed ->
                            exportMessage = message
                            exportFailed = failed
                        }
                    }
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_export_json)) {
                        exportNote(current, books, markdown = false) { message, failed ->
                            exportMessage = message
                            exportFailed = failed
                        }
                    }
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_delete)) {
                        confirmDelete = true
                    }
                }
                exportMessage?.let { message ->
                    Text(
                        message,
                        color = if (exportFailed) c.red else c.accent,
                        fontSize = DesktopType.caption,
                        lineHeight = 18.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    chipTarget?.let { target ->
        ChipDialog(
            target = target,
            books = books,
            verseExists = verseExists,
            onDismiss = { chipTarget = null },
            onOpenPassage = {
                onOpenVerse(target.reference.book, target.reference.chapter, target.reference.verse)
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

    if (confirmDelete) {
        ConfirmDialog(
            title = DesktopStrings.text(DesktopStringKeys.sermon_notes_delete),
            body = DesktopStrings.text(DesktopStringKeys.sermon_notes_delete_confirm),
            onCancel = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                current.photos.forEach { DesktopSermonNotes.removeOwnedPhoto(it, store) }
                store.deleteSermonNote(current.id)
                draft = null
            }
        )
    }

    confirmEntryDelete?.let { entryId ->
        ConfirmDialog(
            title = DesktopStrings.text(DesktopStringKeys.sermon_notes_remove_entry_a11y),
            body = "",
            onCancel = { confirmEntryDelete = null },
            onConfirm = {
                confirmEntryDelete = null
                update(SermonNotes.removeEntry(current, entryId))
            }
        )
    }
}

private fun refLabelOf(books: List<Book>, book: Int, chapter: Int, verse: Int): String =
    com.btaylor.emmaus.data.refLabel(books.firstOrNull { it.id == book }, chapter, verse)

private fun snLoadBitmap(path: String): ImageBitmap? = runCatching {
    val file = File(path)
    if (!file.isFile) return@runCatching null
    org.jetbrains.skia.Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
}.getOrNull()

private fun exportNote(
    note: SermonNote,
    books: List<Book>,
    markdown: Boolean,
    onResult: (message: String, failed: Boolean) -> Unit
) {
    val extension = if (markdown) "md" else "json"
    val dialog = FileDialog(
        null as Frame?,
        DesktopStrings.text(DesktopStringKeys.sermon_notes_export_title),
        FileDialog.SAVE
    )
    dialog.file = if (markdown) DesktopSermonNotes.markdownFileName(note) else DesktopSermonNotes.jsonFileName(note)
    dialog.isVisible = true
    val chosen = dialog.file ?: return
    val target = if (dialog.directory != null) File(dialog.directory, chosen) else File(chosen)
    val error = if (markdown) {
        DesktopSermonNotes.writeMarkdown(note, books, target)
    } else {
        DesktopSermonNotes.writeJson(note, target)
    }
    if (error == null) {
        onResult(
            DesktopStrings.text(DesktopStringKeys.sermon_notes_export_saved, target.absolutePath),
            false
        )
    } else {
        onResult(
            DesktopStrings.text(DesktopStringKeys.sermon_notes_export_error, error),
            true
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SermonNotesList(
    store: DesktopUserStore,
    books: List<Book>,
    filterField: String?,
    filterValue: String?,
    onFilter: (String?, String?) -> Unit,
    onNew: () -> Unit,
    onOpen: (SermonNote) -> Unit
) {
    val c = Emmaus.colors
    val all = store.sermonNotes.toList()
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
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_subtitle),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SnPill(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_new),
                    primary = true,
                    onClick = onNew
                )
                if (all.isNotEmpty()) {
                    Text(
                        DesktopStrings.plural(DesktopStringKeys.sermon_notes_count, all.size),
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
            }
            if (filterOptions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SnChoicePill(
                        label = DesktopStrings.text(DesktopStringKeys.sermon_notes_filter_all),
                        selected = filterValue == null,
                        onClick = { onFilter(null, null) }
                    )
                    filterOptions.forEach { (field, value) ->
                        SnChoicePill(
                            label = value,
                            selected = filterField == field && filterValue == value,
                            onClick = { onFilter(field, value) }
                        )
                    }
                }
            }
            if (all.isEmpty()) {
                SnCard {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_empty_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_empty_body),
                        color = c.muted,
                        fontSize = DesktopType.body,
                        lineHeight = 22.sp
                    )
                }
            } else if (filtered.isEmpty()) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_empty_title),
                    color = c.muted,
                    fontSize = DesktopType.body
                )
            } else {
                val today = LocalDate.now()
                SermonNotes.groupByDate(filtered).forEach { (date, notes) ->
                    Text(
                        snDateHeading(date, today),
                        color = c.accent,
                        fontSize = DesktopType.eyebrow,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .semantics { heading() }
                    )
                    notes.forEach { note ->
                        val title = note.title.trim().ifBlank {
                            DesktopStrings.text(DesktopStringKeys.sermon_notes_untitled)
                        }
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                                .background(c.surface)
                                .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                                .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.sermon_notes_open_a11y,
                                        title
                                    )
                                }
                                .clickable(role = Role.Button) { onOpen(note) }
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                title,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = listOf(note.series, note.preacher, note.church)
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            if (meta.isNotEmpty()) {
                                Text(
                                    meta.joinToString(" · "),
                                    color = c.muted,
                                    fontSize = DesktopType.label
                                )
                            }
                            val summary = buildList {
                                add(DesktopStrings.plural(DesktopStringKeys.sermon_notes_entry_count, note.entries.size))
                                if (note.photos.isNotEmpty()) {
                                    add(DesktopStrings.text(DesktopStringKeys.sermon_notes_photos) + " ${note.photos.size}")
                                }
                            }.joinToString(" · ")
                            Text(
                                summary,
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SnCard(compact: Boolean = false, content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(if (compact) 14.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
    ) {
        content()
    }
}

@Composable
private fun SnField(
    value: String,
    placeholder: String,
    description: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1
) {
    val c = Emmaus.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.semantics { contentDescription = description },
        placeholder = { Text(placeholder, fontSize = DesktopType.label, color = c.muted, lineHeight = 19.sp) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        textStyle = TextStyle(
            fontFamily = ReadingFont,
            fontSize = DesktopType.body,
            lineHeight = 23.sp,
            color = c.ink
        ),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            focusedTextColor = c.ink,
            unfocusedTextColor = c.ink,
            cursorColor = c.accent,
            focusedIndicatorColor = c.accent,
            unfocusedIndicatorColor = c.border
        )
    )
}

@Composable
private fun SnTagField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    val c = Emmaus.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = c.muted, fontSize = DesktopType.caption)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            singleLine = true,
            placeholder = { Text(label, fontSize = DesktopType.caption, color = c.muted) },
            textStyle = TextStyle(fontSize = DesktopType.label, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                focusedTextColor = c.ink,
                unfocusedTextColor = c.ink,
                cursorColor = c.accent,
                focusedIndicatorColor = c.accent,
                unfocusedIndicatorColor = c.border
            )
        )
    }
}

@Composable
private fun SnChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (selected) c.background else c.muted,
        fontSize = DesktopType.caption,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (selected) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.RadioButton
                this.selected = selected
                contentDescription = label
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun SnPill(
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
            .controlFocusRing()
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
            fontSize = DesktopType.label,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun SnLink(label: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = Emmaus.colors
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .controlFocusRing(RoundedCornerShape(8.dp))
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (danger) c.red else c.accent,
            fontSize = DesktopType.caption,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun KindMenu(currentKind: String, onPick: (String) -> Unit) {
    val c = Emmaus.colors
    var open by remember { mutableStateOf(false) }
    val label = snKindLabel(currentKind)
    Box {
        Box(
            Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(c.accent.copy(alpha = 0.10f))
                .controlFocusRing()
                .semantics {
                    role = Role.Button
                    contentDescription = DesktopStrings.text(
                        DesktopStringKeys.sermon_notes_change_kind_a11y,
                        label
                    )
                }
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label,
                color = c.accent,
                fontSize = DesktopType.caption,
                fontWeight = FontWeight.SemiBold
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.surface) {
            SermonNotes.KINDS.forEach { kind ->
                DropdownMenuItem(
                    text = {
                        Text(
                            snKindLabel(kind),
                            color = if (kind == SermonNotes.normalizeKind(currentKind)) c.accent else c.ink,
                            fontSize = DesktopType.body,
                            fontWeight = if (kind == SermonNotes.normalizeKind(currentKind)) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        open = false
                        onPick(kind)
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ChipDialog(
    target: ChipTarget,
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

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics { paneTitle = target.label }
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                target.label,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            if (startVerse == null) {
                SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_open_passage), primary = true) {
                    onOpenPassage()
                }
            } else {
                Text(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_adjust),
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_end_verse),
                    color = c.ink,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.Medium
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnPill(
                        "−",
                        enabled = endVerse != null && canUse((endVerse ?: startVerse) - 1),
                        description = DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_decrease_a11y)
                    ) {
                        error = false
                        endVerse = (endVerse ?: startVerse) - 1
                    }
                    Text(
                        "${endVerse ?: startVerse}",
                        color = c.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics {
                            contentDescription = target.label + " " + (endVerse ?: startVerse)
                        }
                    )
                    SnPill(
                        "+",
                        enabled = canUse((endVerse ?: startVerse) + 1),
                        description = DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_increase_a11y)
                    ) {
                        error = false
                        endVerse = (endVerse ?: startVerse) + 1
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        chipPreviewLabel(target.reference, endVerse, books),
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (error) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_invalid_range),
                        color = c.red,
                        fontSize = DesktopType.caption
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_open_passage)) {
                        onOpenPassage()
                    }
                    SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_chip_save), primary = true) {
                        val chosen = endVerse?.takeIf { it != startVerse }
                        if (onSave(chosen)) {
                            error = false
                        } else {
                            error = true
                        }
                    }
                    SnPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel), onClick = onDismiss)
                }
            }
        }
    }
}

private fun chipPreviewLabel(reference: SermonVerseRef, endVerse: Int?, books: List<Book>): String {
    val verse = reference.verse ?: return SermonNotes.refLabel(reference, books)
    val updated = reference.copy(endVerse = endVerse?.takeIf { it > verse })
    return SermonNotes.refLabel(updated, books)
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics { paneTitle = title }
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(18.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                title,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            if (body.isNotBlank()) {
                Text(body, color = c.muted, fontSize = DesktopType.body, lineHeight = 22.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SnPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel), onClick = onCancel)
                SnPill(DesktopStrings.text(DesktopStringKeys.sermon_notes_delete), primary = true, onClick = onConfirm)
            }
        }
    }
}
