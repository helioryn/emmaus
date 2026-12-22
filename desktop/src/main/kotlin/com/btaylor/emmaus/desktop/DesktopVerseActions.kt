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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.refLabel
import kotlinx.coroutines.delay
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/**
 * Highlight swatches matching Android's five-colour palette for light and night
 * themes. Stored values are palette indices (0–4), as in Android's user.json.
 */
object DesktopHighlights {
    const val COUNT = 5
    val names: List<String> = listOf("amber", "rose", "sage", "sky", "lilac")
    val light: List<Color> = listOf(
        Color(0xFFF5DF9B), Color(0xFFF4C9C9), Color(0xFFCFE6C9),
        Color(0xFFC9E1F2), Color(0xFFDED0F2)
    )
    val dark: List<Color> = listOf(
        Color(0xFF6A5320), Color(0xFF6B3034), Color(0xFF2F5138),
        Color(0xFF26465C), Color(0xFF463A60)
    )

    fun colors(isDark: Boolean): List<Color> = if (isDark) dark else light

    /** Out-of-range or missing indices are not a colour; callers fall back to accent/transparent. */
    fun color(isDark: Boolean, index: Int?): Color? {
        val palette = colors(isDark)
        return if (index != null && index in palette.indices) palette[index] else null
    }

    fun name(index: Int): String = names.getOrElse(index) { "${index + 1}" }
}

/** Small pure helpers for the verse action bar, kept apart so they can be tested. */
object DesktopVerseActions {
    const val ACTION_NOTE = "Add a note"
    const val ACTION_EDIT_NOTE = "Edit note"
    const val ACTION_COPY = "Copy verse"

    /** Same text Android copies: reference · translation, then the verse. */
    fun copyText(reference: String, translationName: String, text: String): String =
        "$reference · $translationName\n$text"

    /** Trims/lower-cases a typed tag the same way as store.addTag. */
    fun mergePendingTag(tags: List<String>, raw: String): List<String> {
        val clean = raw.trim().lowercase()
        if (clean.isEmpty() || clean in tags) return tags
        return (tags + clean).sorted()
    }

    fun copyToClipboard(text: String): Boolean = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        clipboard.setContents(StringSelection(text), null)
        true
    }.getOrDefault(false)
}

/**
 * Actions for the selected verse: note (with tags), highlight colour/remove,
 * bookmark toggle, copy, share-card preview/save and local read-aloud.
 * Chapter handouts live in the reader's Export menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopVerseActionBar(
    store: DesktopUserStore,
    bible: DesktopBible,
    translationCode: String,
    bookId: Int,
    chapter: Int,
    verse: Int,
    verseText: String,
    speech: DesktopSpeechController,
    languageCode: String,
    readingSpeed: Float,
    onOpen: (Int, Int, Int?) -> Unit
) {
    val c = Emmaus.colors
    var choosingColor by remember(bookId, chapter, verse) { mutableStateOf(false) }
    var editingNote by remember(bookId, chapter, verse) { mutableStateOf(false) }
    var showingCard by remember(bookId, chapter, verse) { mutableStateOf(false) }
    var feedback by remember(bookId, chapter, verse) { mutableStateOf<String?>(null) }
    val highlightIndex = store.highlight(bookId, chapter, verse)
    val bookmarked = store.isBookmarked(bookId, chapter, verse)
    val hasNote = !store.note(bookId, chapter, verse).isNullOrBlank()
    val book = bible.book(bookId)
    val reference = refLabel(book, chapter, verse)
    val translationName = bible.translation(translationCode)?.name ?: translationCode
    val speaking = speech.state is DesktopSpeechState.Speaking

    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(1800)
            feedback = null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VerseActionChip(
                label = if (hasNote) DesktopVerseActions.ACTION_EDIT_NOTE else DesktopVerseActions.ACTION_NOTE,
                description = if (hasNote) "Edit note on $reference" else "Add a note to $reference"
            ) { editingNote = true }
            VerseActionChip(
                label = if (highlightIndex != null) "Highlight ✓" else "Highlight",
                active = choosingColor || highlightIndex != null,
                description = if (highlightIndex != null) "Change or remove highlight on $reference"
                else "Highlight $reference",
                stateDescription = when {
                    highlightIndex != null -> "Highlighted"
                    choosingColor -> "Choosing a colour"
                    else -> "Not highlighted"
                }
            ) { choosingColor = !choosingColor }
            VerseActionChip(
                label = if (bookmarked) "Bookmarked ✓" else "Bookmark",
                active = bookmarked,
                description = if (bookmarked) "Remove bookmark from $reference" else "Bookmark $reference",
                stateDescription = if (bookmarked) "Bookmarked" else "Not bookmarked"
            ) {
                val marked = store.toggleBookmark(bookId, chapter, verse)
                feedback = if (marked) "Bookmark added" else "Bookmark removed"
            }
            val savedForMemory = store.isMemoryVerse(bookId, chapter, verse)
            VerseActionChip(
                label = if (savedForMemory) "Memorise ✓" else "Memorise",
                active = savedForMemory,
                description = if (savedForMemory) {
                    "Remove $reference from memory practice"
                } else {
                    "Save $reference for memory practice"
                },
                stateDescription = if (savedForMemory) "Saved for memory practice" else "Not saved for memory practice"
            ) {
                val nowSaved = store.toggleMemoryVerse(bookId, chapter, verse, translationCode)
                feedback = if (nowSaved) "Saved for memory practice" else "Removed from memory practice"
            }
            VerseActionChip(
                label = DesktopVerseActions.ACTION_COPY,
                description = "Copy $reference text"
            ) {
                val copied = DesktopVerseActions.copyToClipboard(
                    DesktopVerseActions.copyText(reference, translationName, verseText)
                )
                feedback = if (copied) "Verse copied" else "Could not copy"
            }
            VerseActionChip(
                label = "Share card",
                description = "Preview and save a share card for $reference"
            ) {
                if (verseText.isBlank()) {
                    feedback = "Verse text is not available"
                } else {
                    showingCard = true
                }
            }
            VerseActionChip(
                label = if (speaking) "Stop reading" else "Read aloud",
                active = speaking,
                description = if (speaking) "Stop reading aloud" else "Read $reference aloud",
                stateDescription = if (speaking) "Reading aloud" else "Not reading aloud"
            ) {
                if (speaking) {
                    speech.stop()
                } else {
                    speech.speak(verseText, languageCode, readingSpeed, reference)
                }
            }
        }
        if (choosingColor) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DesktopHighlights.colors(c.isDark).forEachIndexed { index, color ->
                    val selected = highlightIndex == index
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) c.ink else c.border,
                                shape = CircleShape
                            )
                            .semantics {
                                role = Role.Button
                                contentDescription = "Highlight colour ${DesktopHighlights.name(index)}"
                                this.selected = selected
                            }
                            .clickable(role = Role.Button) {
                                store.setHighlight(bookId, chapter, verse, index)
                                choosingColor = false
                                feedback = "Highlight saved"
                            }
                    )
                }
                VerseActionChip(
                    label = "No highlight",
                    description = "Remove highlight from $reference"
                ) {
                    store.setHighlight(bookId, chapter, verse, null)
                    choosingColor = false
                    feedback = "Highlight removed"
                }
                VerseActionChip(label = "Close", description = "Close highlight colours") {
                    choosingColor = false
                }
            }
        }
        feedback?.let { message ->
            Text(
                message,
                color = c.accent,
                fontSize = DesktopType.caption,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.semantics { contentDescription = message }
            )
        }
    }

    if (editingNote) {
        DesktopNoteEditorDialog(
            store = store,
            bible = bible,
            bookId = bookId,
            chapter = chapter,
            verse = verse,
            verseText = verseText,
            onOpen = { b, ch, v ->
                editingNote = false
                onOpen(b, ch, v)
            },
            onDismiss = { editingNote = false }
        )
    }
    if (showingCard && verseText.isNotBlank()) {
        VerseCardDialog(
            bible = bible,
            translationCode = translationCode,
            reference = reference,
            verseText = verseText,
            translationName = translationName,
            onDismiss = { showingCard = false }
        )
    }
}

@Composable
internal fun VerseActionChip(
    label: String,
    description: String,
    active: Boolean = false,
    stateDescription: String? = null,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (active) c.background else c.ink.copy(alpha = 0.9f),
        fontSize = DesktopType.label,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = description
                if (stateDescription != null) this.stateDescription = stateDescription
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopNoteEditorDialog(
    store: DesktopUserStore,
    bible: DesktopBible,
    bookId: Int,
    chapter: Int,
    verse: Int,
    verseText: String,
    onOpen: (Int, Int, Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Emmaus.colors
    val reference = refLabel(bible.book(bookId), chapter, verse)
    val existingBody = store.note(bookId, chapter, verse).orEmpty()
    var body by remember(bookId, chapter, verse) { mutableStateOf(existingBody) }
    var tags by remember(bookId, chapter, verse) {
        mutableStateOf(store.tags(bookId, chapter, verse))
    }
    var tagInput by remember(bookId, chapter, verse) { mutableStateOf("") }
    val mentions = store.notesMentioning(reference, bookId, chapter, verse, limit = Int.MAX_VALUE)
    val bodyFocus = remember(bookId, chapter, verse) { FocusRequester() }

    LaunchedEffect(bookId, chapter, verse) {
        try {
            bodyFocus.requestFocus()
        } catch (_: Exception) {
            // The dialog window may not be attached yet; focus is optional.
        }
    }

    fun addPendingTag() {
        tags = DesktopVerseActions.mergePendingTag(tags, tagInput)
        tagInput = ""
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(min = 340.dp, max = 580.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics { paneTitle = DesktopA11y.dialogTitle("Note on $reference") }
                .background(c.surface)
                .border(1.dp, c.border, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Note on $reference",
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (verseText.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            verseText,
                            color = c.muted,
                            fontFamily = ReadingFont,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                VerseActionChip(label = "Close", description = "Close note editor", onClick = onDismiss)
            }
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 132.dp)
                    .focusRequester(bodyFocus)
                    .semantics { contentDescription = "Note text for $reference" },
                placeholder = { Text("Write your note…", fontSize = DesktopType.body) },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = DesktopType.bodyLarge,
                    lineHeight = 23.sp,
                    color = c.ink,
                    fontFamily = ReadingFont
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceAlt,
                    unfocusedContainerColor = c.surfaceAlt,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border,
                    focusedTextColor = c.ink,
                    unfocusedTextColor = c.ink,
                    cursorColor = c.accent
                )
            )
            SectionLabel("Tags")
            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.forEach { tag ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent.copy(alpha = 0.10f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tag, color = c.accent, fontSize = DesktopType.caption, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "×",
                                color = c.muted,
                                fontSize = DesktopType.label,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .controlFocusRing(CircleShape)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "Remove tag $tag"
                                    }
                                    .clickable(role = Role.Button) { tags = tags - tag }
                                    .padding(horizontal = 3.dp)
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Add a tag" }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                addPendingTag()
                                true
                            } else {
                                false
                            }
                        },
                    placeholder = { Text("Add a tag…", fontSize = DesktopType.body) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = DesktopType.body,
                        color = c.ink
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceAlt,
                        unfocusedContainerColor = c.surfaceAlt,
                        focusedIndicatorColor = c.accent,
                        unfocusedIndicatorColor = c.border,
                        focusedTextColor = c.ink,
                        unfocusedTextColor = c.ink,
                        cursorColor = c.accent
                    )
                )
                Spacer(Modifier.width(8.dp))
                VerseActionChip(label = "Add tag", description = "Add tag", onClick = { addPendingTag() })
            }
            Text(
                "Tags stay with the verse even if the note body is cleared.",
                color = c.muted,
                fontSize = DesktopType.caption
            )
            if (mentions.isNotEmpty()) {
                SectionLabel("Mentioned in your notes")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    mentions.forEach { note ->
                        val noteLabel = refLabel(bible.book(note.book), note.chapter, note.verse)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceAlt.copy(alpha = 0.65f))
                                .controlFocusRing(RoundedCornerShape(10.dp))
                                .semantics { role = Role.Button }
                                .clickable(onClickLabel = "Open note on $noteLabel", role = Role.Button) {
                                    onOpen(note.book, note.chapter, note.verse)
                                }
                                .padding(10.dp)
                        ) {
                            Text(noteLabel, color = c.accent, fontSize = DesktopType.caption, fontWeight = FontWeight.SemiBold)
                            Text(
                                note.body,
                                color = c.ink.copy(alpha = 0.9f),
                                fontFamily = ReadingFont,
                                fontSize = DesktopType.body,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Text(
                "Stored on this device only. Nothing is uploaded.",
                color = c.muted,
                fontSize = DesktopType.caption
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (existingBody.isNotBlank()) {
                    Text(
                        "Delete note",
                        color = c.red,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .controlFocusRing(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Delete note on $reference"
                            }
                            .clickable(role = Role.Button) {
                                store.saveNote(bookId, chapter, verse, "")
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                VerseActionChip(label = "Cancel", description = "Cancel note edit", onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                VerseActionChip(
                    label = "Save note",
                    description = "Save note on $reference",
                    active = true
                ) {
                    val finalTags = DesktopVerseActions.mergePendingTag(tags, tagInput)
                    store.saveNoteWithTags(bookId, chapter, verse, body, finalTags)
                    onDismiss()
                }
            }
        }
    }
}
