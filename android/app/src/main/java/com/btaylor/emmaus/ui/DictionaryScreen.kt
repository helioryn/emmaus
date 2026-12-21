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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.DictionaryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Easton, Smith, Hitchcock and Nave's, searchable as one dictionary. */
@Composable
fun DictionaryScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    var source by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<DictionaryEntry>>(emptyList()) }
    val sources = remember { vm.dictionarySources() }

    LaunchedEffect(query, source) {
        entries = withContext(Dispatchers.IO) { vm.dictionaryEntries(query, source) }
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
                Text(stringResource(R.string.dictionary_title), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.dictionary_subtitle), color = c.muted, fontSize = 10.5.sp)
            }
        }

        Column(Modifier.padding(horizontal = 14.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)),
                placeholder = { Text(stringResource(R.string.dictionary_placeholder), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = c.accent) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = c.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DictionarySourceChip(stringResource(R.string.common_action_all), source == null) { source = null }
                sources.forEach { name ->
                    DictionarySourceChip(name, source == name) { source = name }
                }
            }
            Text(
                pluralStringResource(R.plurals.dictionary_entries_count, entries.size, entries.size),
                color = c.muted,
                fontSize = 9.5.sp,
                modifier = Modifier.padding(bottom = 4.dp)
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
                        .clickable { vm.dictionaryDetail = entry }
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.headword, color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(entry.source, color = c.muted, fontSize = 8.5.sp)
                    }
                    Text(
                        entry.body,
                        color = c.muted,
                        fontSize = 11.sp,
                        maxLines = 3,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DictionarySourceChip(label: String, active: Boolean, onClick: () -> Unit) {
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
