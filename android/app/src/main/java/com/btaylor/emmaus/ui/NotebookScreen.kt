package com.btaylor.emmaus.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.NotebookOrganizer
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.refLabel

@Composable
fun NotebookScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var exportOpen by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var selectedColor by remember { mutableStateOf<Int?>(null) }
    val tabs = listOf(
        stringResource(R.string.common_notes),
        stringResource(R.string.notebook_tab_highlights),
        stringResource(R.string.notebook_tab_bookmarks)
    )

    val tags = vm.user.allTags
    val filtering = query.isNotBlank() || selectedTag != null || selectedColor != null
    val noteKeys = vm.user.noteKeys()
    val highlightKeys = vm.user.highlightKeys()
    val bookmarkKeys = vm.user.bookmarkKeys()
    val visibleNotes = noteKeys.filter { key ->
        val (b, ch, v) = vm.user.parseKey(key) ?: return@filter false
        val tagged = selectedTag == null || vm.user.tags(b, ch, v).contains(selectedTag)
        tagged && (query.isBlank() || noteMatches(vm, key, query))
    }
    val visibleHighlights = highlightKeys.filter { key ->
        (selectedColor == null || vm.user.highlights[key] == selectedColor) &&
            savedMatches(vm, key, query)
    }
    val visibleBookmarks = bookmarkKeys.filter { savedMatches(vm, it, query) }
    val matchCount = when (tab) {
        0 -> visibleNotes.size
        1 -> visibleHighlights.size
        else -> visibleBookmarks.size
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.notebook_title), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(
                        R.string.notebook_summary,
                        vm.user.notes.size,
                        vm.user.highlights.size,
                        vm.user.bookmarks.size
                    ),
                    color = c.muted,
                    fontSize = 10.sp
                )
            }
            IconButton(onClick = { exportOpen = true }) {
                Icon(
                    Icons.Outlined.IosShare,
                    contentDescription = stringResource(R.string.common_action_export),
                    tint = c.accent
                )
            }
        }

        TabRow(
            selectedTabIndex = tab,
            containerColor = c.background,
            contentColor = c.accent
        ) {
            val counts = listOf(noteKeys.size, highlightKeys.size, bookmarkKeys.size)
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text("$title (${counts[index]})", fontSize = 11.sp) }
                )
            }
        }

        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)),
                placeholder = { Text(stringResource(R.string.notebook_search_placeholder), fontSize = 12.5.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = c.accent) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = c.ink),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (filtering) pluralStringResource(R.plurals.notebook_match_count, matchCount, matchCount)
                    else stringResource(R.string.notebook_search_hint),
                    color = c.muted,
                    fontSize = 9.5.sp
                )
                Spacer(Modifier.weight(1f))
                if (filtering) {
                    Text(
                        stringResource(R.string.common_action_clear),
                        color = c.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { query = ""; selectedTag = null; selectedColor = null }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (tab == 0 && tags.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TagChip(stringResource(R.string.common_action_all), selectedTag == null) { selectedTag = null }
                tags.forEach { tag ->
                    TagChip(tag, selectedTag == tag) {
                        selectedTag = if (selectedTag == tag) null else tag
                    }
                }
            }
        }

        if (tab == 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TagChip(stringResource(R.string.common_action_all), selectedColor == null) {
                    selectedColor = null
                }
                val names = listOf(
                    stringResource(R.string.study_color_amber),
                    stringResource(R.string.study_color_rose),
                    stringResource(R.string.study_color_sage),
                    stringResource(R.string.study_color_sky),
                    stringResource(R.string.study_color_lilac)
                )
                names.forEachIndexed { index, name ->
                    TagChip(name, selectedColor == index) {
                        selectedColor = if (selectedColor == index) null else index
                    }
                }
            }
        }

        when (tab) {
            0 -> NotesList(vm, visibleNotes, filtering)
            1 -> HighlightsList(vm, visibleHighlights, filtering)
            else -> BookmarksList(vm, visibleBookmarks, filtering)
        }    }

    if (exportOpen) ExportDialog(vm) { exportOpen = false }
}

/** Reference labels are compared without spaces, so "john1:1" still finds "John 1:1". */
private fun normalized(value: String): String = value.lowercase().replace(Regex("\\s+"), "")

private fun refMatches(vm: AppViewModel, key: String, query: String): Boolean {
    val (b, ch, v) = vm.user.parseKey(key) ?: return false
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return true
    if (normalized(refLabel(vm.bible.book(b), ch, v)).contains(normalized(trimmed))) return true
    val parsed = vm.parseReference(trimmed) ?: return false
    val (book, chapter, verse) = parsed
    return book == b && chapter == ch && (verse == null || verse == v)
}

/** Highlights/bookmarks are findable by reference and by the verse's own words. */
private fun savedMatches(vm: AppViewModel, key: String, query: String): Boolean {
    if (query.isBlank()) return true
    if (refMatches(vm, key, query)) return true
    val (b, ch, v) = vm.user.parseKey(key) ?: return false
    val text = vm.bible.verseText(vm.translationCode, b, ch, v) ?: return false
    return text.contains(query.trim(), ignoreCase = true)
}

private fun noteMatches(vm: AppViewModel, key: String, query: String): Boolean {
    if (refMatches(vm, key, query)) return true
    val body = vm.user.notes[key] ?: return false
    return body.contains(query.trim(), ignoreCase = true)
}

@Composable
private fun NotesList(vm: AppViewModel, keys: List<String>, filtering: Boolean) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            EmptyNote(
                stringResource(R.string.notebook_no_matches),
                stringResource(R.string.notebook_no_matches_notes),
                vm
            )
        } else {
            EmptyNote(
                stringResource(R.string.notebook_no_notes),
                stringResource(R.string.notebook_no_notes_body),
                vm
            )
        }
        return
    }
    val sermonBacklinks = SermonNotes.backlinks(vm.user.sermonNotes, vm.bible.books)
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        NotebookOrganizer.groupByBook(keys.sortedByDescending { vm.user.noteTimes[it] ?: 0L }).forEach { (book, bookKeys) ->
            item(key = "book-$book") { BookGroupHeader(vm, book, bookKeys.size) }
            items(bookKeys) { key ->
            val (b, ch, v) = vm.user.parseKey(key) ?: return@items
            val body = vm.user.notes[key] ?: return@items
            val sermonTitles = sermonBacklinks[key].orEmpty()
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.surface)
                    .clickable {
                        vm.open(b, ch, v)
                        vm.screen = Screen.READ
                        vm.selectVerse(v)
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(refLabel(vm.bible.book(b), ch, v), color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(body, color = c.ink.copy(alpha = 0.9f), fontSize = 12.sp, fontFamily = ReadingFont, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val editedAt = vm.user.noteTimes[key] ?: 0L
                    if (editedAt > 0L) {
                        Text(
                            stringResource(
                                R.string.notebook_edited_at,
                                DateUtils.getRelativeTimeSpanString(
                                    editedAt,
                                    System.currentTimeMillis(),
                                    DateUtils.MINUTE_IN_MILLIS
                                ).toString()
                            ),
                            color = c.muted,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                    val rowTags = vm.user.tags(b, ch, v)
                    if (rowTags.isNotEmpty()) {
                        Text(
                            rowTags.joinToString("  ") { "#$it" },
                            color = c.muted,
                            fontSize = 9.5.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                    if (sermonTitles.isNotEmpty()) {
                        Text(
                            stringResource(R.string.sermon_notes_in_notebook, sermonTitles.joinToString(", ")),
                            color = c.accent,
                            fontSize = 9.5.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
                IconButton(onClick = { vm.deleteNoteWithUndo(b, ch, v) }) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.common_action_delete),
                        tint = c.muted
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun BookGroupHeader(vm: AppViewModel, book: Int, count: Int) {
    val c = Emmaus.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            vm.bible.book(book)?.name ?: "",
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.width(6.dp))
        Text("$count", color = c.muted, fontSize = 10.sp)
    }
}

@Composable
private fun HighlightsList(vm: AppViewModel, keys: List<String>, filtering: Boolean) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            EmptyNote(
                stringResource(R.string.notebook_no_matches),
                stringResource(R.string.notebook_no_matches_ref),
                vm
            )
        } else {
            EmptyNote(
                stringResource(R.string.notebook_no_highlights),
                stringResource(R.string.notebook_no_highlights_body),
                vm
            )
        }
        return
    }
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        NotebookOrganizer.groupByBook(keys).forEach { (book, bookKeys) ->
            item(key = "book-$book") { BookGroupHeader(vm, book, bookKeys.size) }
            items(bookKeys) { key ->
            val (b, ch, v) = vm.user.parseKey(key) ?: return@items
            val colorIndex = vm.user.highlights[key] ?: return@items
            val text = vm.bible.verseText(vm.translationCode, b, ch, v) ?: ""
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.surface)
                    .clickable {
                        vm.open(b, ch, v)
                        vm.screen = Screen.READ
                    }
                    .padding(12.dp)
            ) {
                Box(Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(c.highlights.getOrElse(colorIndex) { c.accent }))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(refLabel(vm.bible.book(b), ch, v), color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = c.ink.copy(alpha = 0.88f), fontSize = 12.sp, fontFamily = ReadingFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    stringResource(R.string.desktop_notebook_remove_action),
                    color = c.muted,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.user.setHighlight(b, ch, v, null) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
            }
        }
    }
}

@Composable
private fun BookmarksList(vm: AppViewModel, keys: List<String>, filtering: Boolean) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            EmptyNote(
                stringResource(R.string.notebook_no_matches),
                stringResource(R.string.notebook_no_matches_ref),
                vm
            )
        } else {
            EmptyNote(
                stringResource(R.string.notebook_no_bookmarks),
                stringResource(R.string.notebook_no_bookmarks_body),
                vm
            )
        }
        return
    }
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        NotebookOrganizer.groupByBook(keys).forEach { (book, bookKeys) ->
            item(key = "book-$book") { BookGroupHeader(vm, book, bookKeys.size) }
            items(bookKeys) { key ->
            val (b, ch, v) = vm.user.parseKey(key) ?: return@items
            val text = vm.bible.verseText(vm.translationCode, b, ch, v) ?: ""
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.surface)
                    .clickable {
                        vm.open(b, ch, v)
                        vm.screen = Screen.READ
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Icons.Filled.Bookmark,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.width(16.dp).height(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(refLabel(vm.bible.book(b), ch, v), color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = c.ink.copy(alpha = 0.88f), fontSize = 12.sp, fontFamily = ReadingFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    stringResource(R.string.desktop_notebook_remove_action),
                    color = c.muted,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.user.toggleBookmark(b, ch, v) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
            }
        }
    }
}

@Composable
private fun TagChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (active) c.background else c.muted,
        fontSize = 10.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent else c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun EmptyNote(title: String, message: String, vm: AppViewModel) {
    val c = Emmaus.colors
    Box(Modifier.fillMaxSize().padding(30.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp)
            Spacer(Modifier.height(4.dp))
            Text(message, color = c.muted, fontSize = 11.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.notebook_open_reader),
                color = c.accent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accent.copy(alpha = 0.09f))
                    .clickable { vm.screen = Screen.READ }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}
