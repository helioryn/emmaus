package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.NoteSearch
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.refLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Pure filtering for the Notebook. Reference queries are compared without
 * spaces ("john3:16" finds "John 3:16") and can also jump to a chapter or
 * verse; note text uses the synced `NoteSearch` for multi-letter queries.
 */
object NotebookSearch {
    fun normalize(value: String): String = value.lowercase().replace(Regex("\\s+"), "")

    fun parseReference(query: String, books: List<Book>): Triple<Int, Int, Int>? =
        DesktopReferenceParser.parse(query, books)?.let { ref ->
            Triple(ref.book, ref.chapter, ref.verse ?: 0)
        }

    fun refMatches(
        label: String,
        book: Int,
        chapter: Int,
        verse: Int,
        query: String,
        parsed: Triple<Int, Int, Int>?
    ): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        if (normalize(label).contains(normalize(trimmed))) return true
        val ref = parsed ?: return false
        return ref.first == book && ref.second == chapter && (ref.third == 0 || ref.third == verse)
    }

    fun noteMatches(
        note: BookNote,
        label: String,
        query: String,
        parsed: Triple<Int, Int, Int>?
    ): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        if (refMatches(label, note.book, note.chapter, note.verse, trimmed, parsed)) return true
        return if (trimmed.length < 2) {
            note.body.contains(trimmed, ignoreCase = true)
        } else {
            NoteSearch.matching(listOf(note), trimmed, 1).isNotEmpty()
        }
    }

    fun sortedKeys(store: DesktopUserStore, keys: List<String>): List<String> =
        keys.mapNotNull { key -> store.parseKey(key)?.let { key to it } }
            .sortedWith(compareBy({ it.second.first }, { it.second.second }, { it.second.third }))
            .map { it.first }
}

private fun noteEditedTime(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(Locale.forLanguageTag(DesktopStrings.locale))
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

@Composable
fun DesktopNotebookScreen(
    bible: DesktopBible,
    store: DesktopUserStore,
    translationCode: String,
    onOpen: (Int, Int, Int) -> Unit,
    onOpenRead: () -> Unit
) {
    val c = Emmaus.colors
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<BookNote?>(null) }
    var undoNote by remember { mutableStateOf<BookNote?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }
    var exportedTarget by remember { mutableStateOf<File?>(null) }
    var exportedFolder by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(undoNote?.updated) {
        if (undoNote != null) {
            kotlinx.coroutines.delay(6000)
            undoNote = null
        }
    }
    val tabs = listOf(
        DesktopStrings.text(DesktopStringKeys.app_tab_notes),
        DesktopStrings.text(DesktopStringKeys.notebook_tab_highlights),
        DesktopStrings.text(DesktopStringKeys.notebook_tab_bookmarks)
    )
    val books = bible.books
    val bookName: (Int) -> String = { id ->
        books.firstOrNull { it.id == id }?.name
            ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, id)
    }
    val parsedQuery = remember(query, books) { NotebookSearch.parseReference(query, books) }

    fun clearExportNotice() {
        exportMessage = null
        exportFailed = false
        exportedTarget = null
        exportedFolder = null
    }

    fun exportMarkdown(only: BookNote? = null) {
        clearExportNotice()
        val dialog = FileDialog(
            null as Frame?,
            if (only == null) {
                DesktopStrings.text(DesktopStringKeys.export_share_notes)
            } else {
                DesktopStrings.text(DesktopStringKeys.desktop_notebook_export_note_dialog)
            },
            FileDialog.SAVE
        )
        dialog.file = if (only == null) {
            DesktopExports.notesFileName()
        } else {
            DesktopExports.noteFileName(bookName(only.book), only.chapter, only.verse)
        }
        dialog.isVisible = true
        val chosenName = dialog.file ?: return
        val directory = dialog.directory
        val target = if (directory != null) File(directory, chosenName) else File(chosenName)
        val allNotes = store.notesInBookAll()
        val markdown = DesktopExports.notesMarkdown(
            notes = if (only == null) allNotes else listOf(only),
            bookmarkKeys = if (only == null) store.bookmarkKeys() else emptyList(),
            highlights = if (only == null) store.highlights.toMap() else emptyMap(),
            noteTags = store.noteTags.toMap(),
            allNotes = allNotes,
            bookName = bookName
        )
        val error = DesktopExports.writeText(markdown, target)
        if (error == null) {
            exportMessage = DesktopStrings.text(
                DesktopStringKeys.desktop_notebook_exported,
                target.absolutePath
            )
            exportedTarget = target
            exportedFolder = target.absoluteFile.parentFile
            exportFailed = false
        } else {
            exportMessage = error
            exportedTarget = null
            exportedFolder = null
            exportFailed = true
        }
    }

    val allNotes = store.notesInBookAll()
    val highlightKeys = store.highlightKeys()
    val bookmarkKeys = store.bookmarkKeys()
    val tagOptions = store.allTags
    val filtering = query.isNotBlank() || selectedTag != null

    val visibleNotes = allNotes.filter { note ->
        val label = refLabel(books.firstOrNull { it.id == note.book }, note.chapter, note.verse)
        val tagged = selectedTag == null || store.tags(note.book, note.chapter, note.verse).contains(selectedTag)
        tagged && NotebookSearch.noteMatches(note, label, query, parsedQuery)
    }
    val visibleHighlightKeys = NotebookSearch.sortedKeys(store, highlightKeys).filter { key ->
        val (b, ch, v) = store.parseKey(key) ?: return@filter false
        NotebookSearch.refMatches(
            refLabel(books.firstOrNull { it.id == b }, ch, v),
            b, ch, v, query, parsedQuery
        )
    }
    val visibleBookmarkKeys = NotebookSearch.sortedKeys(store, bookmarkKeys).filter { key ->
        val (b, ch, v) = store.parseKey(key) ?: return@filter false
        NotebookSearch.refMatches(
            refLabel(books.firstOrNull { it.id == b }, ch, v),
            b, ch, v, query, parsedQuery
        )
    }
    val matchCount = when (tab) {
        0 -> visibleNotes.size
        1 -> visibleHighlightKeys.size
        else -> visibleBookmarkKeys.size
    }

    val previewKeys = remember(allNotes, highlightKeys, bookmarkKeys) {
        (allNotes.map { "${it.book}-${it.chapter}-${it.verse}" } + highlightKeys + bookmarkKeys).distinct()
    }
    var previews by remember(translationCode) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(translationCode, previewKeys) {
        previews = withContext(Dispatchers.IO) {
            previewKeys.associateWith { key ->
                val (b, ch, v) = store.parseKey(key) ?: return@associateWith ""
                bible.verseText(translationCode, b, ch, v) ?: ""
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.notebook_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    DesktopStrings.text(
                        DesktopStringKeys.notebook_summary,
                        store.notes.size,
                        store.highlights.size,
                        store.bookmarks.size
                    ),
                    color = c.muted,
                    fontSize = DesktopType.body,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_notebook_local_only),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            DesktopActionPill(
                DesktopStrings.text(DesktopStringKeys.sermons_export_markdown),
                enabled = store.notes.isNotEmpty() || store.highlights.isNotEmpty() || store.bookmarks.isNotEmpty()
            ) { exportMarkdown() }
        }
        exportMessage?.let { message ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    message,
                    color = if (exportFailed) c.red else c.accent,
                    fontSize = DesktopType.label,
                    lineHeight = 20.sp,
                    modifier = Modifier.weight(1f)
                )
                val folder = exportedFolder
                if (!exportFailed && folder != null && folder.exists()) {
                    NotebookLink(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_open_folder_link),
                        DesktopStrings.text(DesktopStringKeys.desktop_notebook_open_folder_a11y)
                    ) {
                        if (!DesktopLinks.openFolder(folder)) {
                            exportMessage = DesktopStrings.text(
                                DesktopStringKeys.desktop_notebook_open_folder_failed,
                                folder.absolutePath,
                                exportedTarget?.absolutePath ?: message
                            )
                            exportFailed = true
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        Row(
            Modifier.clip(RoundedCornerShape(99.dp)).background(c.surfaceAlt)
                .selectableGroup()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, title ->
                val active = tab == index
                val count = when (index) {
                    0 -> store.notes.size
                    1 -> store.highlights.size
                    else -> store.bookmarks.size
                }
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_notebook_tab_count, title, count),
                    color = if (active) c.background else c.muted,
                    fontSize = DesktopType.label,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (active) c.accent else androidx.compose.ui.graphics.Color.Transparent)
                        .controlFocusRing()
                        .selectable(selected = active, role = Role.Tab, onClick = { tab = index })
                        .semantics {
                            role = Role.Tab
                            contentDescription = DesktopStrings.text(
                                DesktopStringKeys.desktop_notebook_tab_a11y,
                                title,
                                count
                            )
                            this.selected = active
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_notebook_search_a11y)
                },
            placeholder = {
                Text(
                    DesktopStrings.text(DesktopStringKeys.notebook_search_placeholder),
                    fontSize = DesktopType.body
                )
            },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                focusedIndicatorColor = c.accent,
                unfocusedIndicatorColor = c.border,
                focusedTextColor = c.ink,
                unfocusedTextColor = c.ink,
                cursorColor = c.accent
            )
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (filtering) DesktopStrings.plural(DesktopStringKeys.notebook_match_count, matchCount)
                else DesktopStrings.text(DesktopStringKeys.notebook_search_hint),
                color = c.muted,
                fontSize = DesktopType.caption
            )
            Spacer(Modifier.weight(1f))
            if (query.isNotBlank() || selectedTag != null) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.common_action_clear),
                    color = c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .controlFocusRing(RoundedCornerShape(8.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_notebook_clear_filter_a11y)
                        }
                        .clickable(role = Role.Button) {
                            query = ""
                            selectedTag = null
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
        if (tab == 0 && tagOptions.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NotebookTagChip(
                    DesktopStrings.text(DesktopStringKeys.common_action_all),
                    active = selectedTag == null
                ) { selectedTag = null }
                tagOptions.forEach { tag ->
                    NotebookTagChip(tag, active = selectedTag == tag) {
                        selectedTag = if (selectedTag == tag) null else tag
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> NotesList(
                    store = store,
                    books = books,
                    notes = visibleNotes,
                    sermonBacklinks = SermonNotes.backlinks(store.sermonNotes.toList(), books),
                    filtering = filtering,
                    onOpen = onOpen,
                    onEdit = { editing = it },
                    onExport = { exportMarkdown(it) },
                    onDelete = { note ->
                        undoNote = note
                        store.deleteNote(note.book, note.chapter, note.verse)
                    },
                    onOpenRead = onOpenRead
                )
                1 -> HighlightsList(
                    store = store,
                    books = books,
                    keys = visibleHighlightKeys,
                    previews = previews,
                    filtering = filtering,
                    onOpen = onOpen,
                    onOpenRead = onOpenRead
                )
                else -> BookmarksList(
                    store = store,
                    books = books,
                    keys = visibleBookmarkKeys,
                    previews = previews,
                    filtering = filtering,
                    onOpen = onOpen,
                    onOpenRead = onOpenRead
                )
            }
        }
    }
    undoNote?.let { deleted ->
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).clip(RoundedCornerShape(10.dp))
                    .background(c.surfaceAlt).border(0.7.dp, c.border, RoundedCornerShape(10.dp))
                    .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(DesktopStrings.text(DesktopStringKeys.notebook_note_deleted), color = c.ink, fontSize = DesktopType.label)
                Text(
                    DesktopStrings.text(DesktopStringKeys.common_action_undo),
                    color = c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        store.restoreNote(deleted)
                        undoNote = null
                    }.padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Text(
                    "×",
                    color = c.muted,
                    fontSize = DesktopType.label,
                    modifier = Modifier.clickable { undoNote = null }.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
    }
    }

    editing?.let { note ->
        val key = "${note.book}-${note.chapter}-${note.verse}"
        DesktopNoteEditorDialog(
            store = store,
            bible = bible,
            bookId = note.book,
            chapter = note.chapter,
            verse = note.verse,
            verseText = previews[key].orEmpty(),
            onOpen = { b, ch, v ->
                editing = null
                onOpen(b, ch, v ?: 1)
            },
            onDismiss = { editing = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotesList(
    store: DesktopUserStore,
    books: List<Book>,
    notes: List<BookNote>,
    sermonBacklinks: Map<String, List<String>> = emptyMap(),
    filtering: Boolean,
    onOpen: (Int, Int, Int) -> Unit,
    onEdit: (BookNote) -> Unit,
    onExport: (BookNote) -> Unit,
    onDelete: (BookNote) -> Unit,
    onOpenRead: () -> Unit
) {
    val c = Emmaus.colors
    if (notes.isEmpty()) {
        if (filtering) {
            NotebookEmpty(
                DesktopStrings.text(DesktopStringKeys.notebook_no_matches),
                DesktopStrings.text(DesktopStringKeys.desktop_notebook_no_matches_notes),
                onOpenRead
            )
        } else {
            NotebookEmpty(
                DesktopStrings.text(DesktopStringKeys.notebook_no_notes),
                DesktopStrings.text(DesktopStringKeys.desktop_notebook_no_notes_body),
                onOpenRead
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(notes, key = { "${it.book}-${it.chapter}-${it.verse}" }) { note ->
            val label = refLabel(books.firstOrNull { it.id == note.book }, note.chapter, note.verse)
            val tags = store.tags(note.book, note.chapter, note.verse)
            val mentions = store.mentionCount(label, note.book, note.chapter, note.verse)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
                    .controlFocusRing(RoundedCornerShape(12.dp))
                    .semantics { role = Role.Button }
                    .clickable(
                        onClickLabel = DesktopStrings.text(
                            DesktopStringKeys.desktop_notebook_open_note_a11y,
                            label
                        ),
                        role = Role.Button
                    ) {
                        onOpen(note.book, note.chapter, note.verse)
                    }
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    NotebookLink(
                        DesktopStrings.text(DesktopStringKeys.desktop_notebook_action_edit),
                        DesktopStrings.text(DesktopStringKeys.desktop_notebook_edit_note_a11y, label)
                    ) { onEdit(note) }
                    Spacer(Modifier.width(4.dp))
                    NotebookLink(
                        DesktopStrings.text(DesktopStringKeys.common_action_export),
                        DesktopStrings.text(DesktopStringKeys.desktop_notebook_export_note_a11y, label)
                    ) { onExport(note) }
                    Spacer(Modifier.width(4.dp))
                    NotebookLink(
                        DesktopStrings.text(DesktopStringKeys.common_action_delete),
                        DesktopStrings.text(DesktopStringKeys.desktop_notebook_delete_note_a11y, label)
                    ) { onDelete(note) }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    note.body,
                    color = c.ink.copy(alpha = 0.92f),
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.body,
                    lineHeight = 23.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                if (note.updated > 0L) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        DesktopStrings.text(
                            DesktopStringKeys.notebook_edited_at,
                            noteEditedTime(note.updated)
                        ),
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                if (tags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tags.forEach { tag ->
                            Text(
                                "#$tag",
                                color = c.accent,
                                fontSize = DesktopType.caption,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(c.accent.copy(alpha = 0.10f))
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                if (mentions > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        DesktopStrings.plural(DesktopStringKeys.desktop_notebook_mentions, mentions),
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                val sermonTitles = sermonBacklinks["${note.book}-${note.chapter}-${note.verse}"].orEmpty()
                if (sermonTitles.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        DesktopStrings.text(
                            DesktopStringKeys.sermon_notes_in_notebook,
                            sermonTitles.joinToString(", ")
                        ),
                        color = c.accent,
                        fontSize = DesktopType.caption
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightsList(
    store: DesktopUserStore,
    books: List<Book>,
    keys: List<String>,
    previews: Map<String, String>,
    filtering: Boolean,
    onOpen: (Int, Int, Int) -> Unit,
    onOpenRead: () -> Unit
) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            NotebookEmpty(
                DesktopStrings.text(DesktopStringKeys.notebook_no_matches),
                DesktopStrings.text(DesktopStringKeys.notebook_no_matches_ref),
                onOpenRead
            )
        } else {
            NotebookEmpty(
                DesktopStrings.text(DesktopStringKeys.notebook_no_highlights),
                DesktopStrings.text(DesktopStringKeys.desktop_notebook_no_highlights_body),
                onOpenRead
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(keys, key = { "h-$it" }) { key ->
            val (book, chapter, verse) = store.parseKey(key) ?: return@items
            val colorIndex = store.highlights[key] ?: return@items
            val label = refLabel(books.firstOrNull { it.id == book }, chapter, verse)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
                    .controlFocusRing(RoundedCornerShape(12.dp))
                    .semantics { role = Role.Button }
                    .clickable(
                        onClickLabel = DesktopStrings.text(
                            DesktopStringKeys.desktop_notebook_open_highlight_a11y,
                            label
                        ),
                        role = Role.Button
                    ) {
                        onOpen(book, chapter, verse)
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(42.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DesktopHighlights.color(c.isDark, colorIndex) ?: c.accent)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.SemiBold)
                    val text = previews[key].orEmpty()
                    if (text.isNotBlank()) {
                        Text(
                            text,
                            color = c.ink.copy(alpha = 0.88f),
                            fontFamily = ReadingFont,
                            fontSize = DesktopType.body,
                            lineHeight = 22.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                NotebookLink(
                    DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_action),
                    DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_highlight_a11y, label)
                ) {
                    store.setHighlight(book, chapter, verse, null)
                }
            }
        }
    }
}

@Composable
private fun BookmarksList(
    store: DesktopUserStore,
    books: List<Book>,
    keys: List<String>,
    previews: Map<String, String>,
    filtering: Boolean,
    onOpen: (Int, Int, Int) -> Unit,
    onOpenRead: () -> Unit
) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            NotebookEmpty(
                DesktopStrings.text(DesktopStringKeys.notebook_no_matches),
                DesktopStrings.text(DesktopStringKeys.notebook_no_matches_ref),
                onOpenRead
            )
        } else {
            NotebookEmpty(
                DesktopStrings.text(DesktopStringKeys.notebook_no_bookmarks),
                DesktopStrings.text(DesktopStringKeys.desktop_notebook_no_bookmarks_body),
                onOpenRead
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(keys, key = { "b-$it" }) { key ->
            val (book, chapter, verse) = store.parseKey(key) ?: return@items
            val label = refLabel(books.firstOrNull { it.id == book }, chapter, verse)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
                    .controlFocusRing(RoundedCornerShape(12.dp))
                    .semantics { role = Role.Button }
                    .clickable(
                        onClickLabel = DesktopStrings.text(
                            DesktopStringKeys.desktop_notebook_open_bookmark_a11y,
                            label
                        ),
                        role = Role.Button
                    ) {
                        onOpen(book, chapter, verse)
                    }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.SemiBold)
                    val text = previews[key].orEmpty()
                    if (text.isNotBlank()) {
                        Text(
                            text,
                            color = c.ink.copy(alpha = 0.88f),
                            fontFamily = ReadingFont,
                            fontSize = DesktopType.body,
                            lineHeight = 22.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                NotebookLink(
                    DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_action),
                    DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_bookmark_a11y, label)
                ) {
                    store.setBookmark(book, chapter, verse, false)
                }
            }
        }
    }
}

@Composable
private fun NotebookTagChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (active) c.background else c.muted,
        fontSize = DesktopType.label,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent else c.surface)
            .controlFocusRing()
            .selectable(selected = active, role = Role.RadioButton, onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = active
                contentDescription = DesktopStrings.text(
                    DesktopStringKeys.desktop_notebook_tag_filter_a11y,
                    label
                )
            }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun NotebookLink(label: String, description: String, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = c.accent,
        fontSize = DesktopType.caption,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .controlFocusRing(RoundedCornerShape(7.dp))
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}

@Composable
private fun NotebookEmpty(title: String, message: String, onOpenRead: () -> Unit) {
    val c = Emmaus.colors
    Box(Modifier.fillMaxSize().padding(30.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(message, color = c.muted, fontSize = DesktopType.body, lineHeight = 22.sp)
            Spacer(Modifier.height(12.dp))
            val openReader = DesktopStrings.text(DesktopStringKeys.notebook_open_reader)
            Text(
                openReader,
                color = c.accent,
                fontSize = DesktopType.label,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accent.copy(alpha = 0.10f))
                    .controlFocusRing(RoundedCornerShape(8.dp))
                    .semantics {
                        role = Role.Button
                        contentDescription = openReader
                    }
                    .clickable(role = Role.Button, onClick = onOpenRead)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}
