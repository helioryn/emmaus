package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.TopicEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Nave's Topical Bible, by section or by search. */
@Composable
fun TopicsScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    val sections = remember { vm.topicSections() }
    var section by remember { mutableStateOf(sections.firstOrNull() ?: "") }
    var entries by remember { mutableStateOf<List<TopicEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<TopicEntry?>(null) }

    LaunchedEffect(query, section) {
        entries = withContext(Dispatchers.IO) {
            if (query.isBlank()) vm.topics(section) else vm.searchTopics(query)
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.screen = Screen.LIBRARY }) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = stringResource(R.string.common_action_back), tint = c.muted)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.topics_title), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.topics_subtitle), color = c.muted, fontSize = 10.5.sp)
            }
        }

        Column(Modifier.padding(horizontal = 14.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)),
                placeholder = { Text(stringResource(R.string.topics_placeholder), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = c.accent) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = c.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            if (query.isBlank()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sections.forEach { name ->
                        TopicSectionChip(name, section == name) { section = name }
                    }
                }
            }
            Text(
                pluralStringResource(R.plurals.topics_subjects_count, entries.size, entries.size),
                color = c.muted,
                fontSize = 9.5.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(entries, key = { it.id }) { entry ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(c.surface)
                        .clickable { selected = entry }
                        .padding(12.dp)
                ) {
                    Text(entry.subject, color = c.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        entry.entry.replace("\n", " "),
                        color = c.muted,
                        fontSize = 11.sp,
                        maxLines = 3,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }
    }

    selected?.let { entry ->
        TopicDialog(entry) { selected = null }
    }
}

@Composable
private fun TopicSectionChip(label: String, active: Boolean, onClick: () -> Unit) {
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
private fun TopicDialog(entry: TopicEntry, onClose: () -> Unit) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(entry.subject, color = c.ink, fontFamily = ReadingFont, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text(entry.section, color = c.muted, fontSize = 9.5.sp)
                }
                Text(
                    stringResource(R.string.common_action_close),
                    color = c.accent,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .padding(6.dp)
                )
            }
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 10.dp)
            ) {
                Text(entry.entry, color = c.ink.copy(alpha = 0.92f), fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}
