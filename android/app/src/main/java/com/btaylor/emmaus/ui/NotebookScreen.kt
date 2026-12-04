package com.btaylor.emmaus.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.refLabel

@Composable
fun NotebookScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var exportOpen by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    val tabs = listOf("Notes", "Highlights", "Bookmarks")

    val tags = vm.user.allTags
    val filtering = query.isNotBlank() || selectedTag != null
    val noteKeys = vm.user.noteKeys()
    val highlightKeys = vm.user.highlightKeys()
    val bookmarkKeys = vm.user.bookmarkKeys()
    val visibleNotes = noteKeys.filter { key ->
        val (b, ch, v) = vm.user.parseKey(key) ?: return@filter false
        val tagged = selectedTag == null || vm.user.tags(b, ch, v).contains(selectedTag)
        tagged && (query.isBlank() || noteMatches(vm, key, query))
    }
    val visibleHighlights = if (filtering) highlightKeys.filter { refMatches(vm, it, query) } else highlightKeys
    val visibleBookmarks = if (filtering) bookmarkKeys.filter { refMatches(vm, it, query) } else bookmarkKeys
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
                Text("Notebook", color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${vm.user.notes.size} notes · ${vm.user.highlights.size} highlights · ${vm.user.bookmarks.size} bookmarks",
                    color = c.muted,
                    fontSize = 10.sp
                )
            }
            IconButton(onClick = { exportOpen = true }) {
                Icon(Icons.Outlined.IosShare, contentDescription = "Export", tint = c.accent)
            }
        }

        TabRow(
            selectedTabIndex = tab,
            containerColor = c.background,
            contentColor = c.accent
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title, fontSize = 11.sp) })
            }
        }

        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)),
                placeholder = { Text("Search notes or a reference…", fontSize = 12.5.sp) },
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
                    if (filtering) "$matchCount ${if (matchCount == 1) "match" else "matches"}" else "Note text or a reference like John 1:1",
                    color = c.muted,
                    fontSize = 9.5.sp
                )
                Spacer(Modifier.weight(1f))
                if (filtering) {
                    Text(
                        "Clear",
                        color = c.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { query = "" }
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
                TagChip("All", selectedTag == null) { selectedTag = null }
                tags.forEach { tag ->
                    TagChip(tag, selectedTag == tag) {
                        selectedTag = if (selectedTag == tag) null else tag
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
            EmptyNote("No matches", "Try another word or reference.", vm)
        } else {
            EmptyNote("No notes yet", "Open a verse, tap its number, and use the Notes tab.", vm)
        }
        return
    }
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(keys) { key ->
            val (b, ch, v) = vm.user.parseKey(key) ?: return@items
            val body = vm.user.notes[key] ?: return@items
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
                }
                IconButton(onClick = { vm.user.saveNote(b, ch, v, "") }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = c.muted)
                }
            }
        }
    }
}

@Composable
private fun HighlightsList(vm: AppViewModel, keys: List<String>, filtering: Boolean) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            EmptyNote("No matches", "Try another reference or clear the search.", vm)
        } else {
            EmptyNote("No highlights", "Select a verse, open Notes, and choose a highlight color.", vm)
        }
        return
    }
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(keys) { key ->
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
            }
        }
    }
}

@Composable
private fun BookmarksList(vm: AppViewModel, keys: List<String>, filtering: Boolean) {
    val c = Emmaus.colors
    if (keys.isEmpty()) {
        if (filtering) {
            EmptyNote("No matches", "Try another reference or clear the search.", vm)
        } else {
            EmptyNote("No bookmarks", "Bookmark a verse from the study sheet and it will appear here.", vm)
        }
        return
    }
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(keys) { key ->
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
                    .padding(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(refLabel(vm.bible.book(b), ch, v), color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(text, color = c.ink.copy(alpha = 0.88f), fontSize = 12.sp, fontFamily = ReadingFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                "Open the reader",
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
