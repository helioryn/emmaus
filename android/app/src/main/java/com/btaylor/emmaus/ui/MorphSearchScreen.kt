package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.Morphology
import com.btaylor.emmaus.data.Occurrence
import com.btaylor.emmaus.data.refLabel

/**
 * "Every aorist passive participle in Romans." The occurrences table stores a
 * morphology code per word, so this is a local query, not a search engine.
 */
@Composable
fun MorphSearchScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var tense by remember { mutableStateOf("") }
    var voice by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf("") }
    var onlyBook by remember { mutableStateOf(false) }

    fun run() {
        vm.runMorphSearch(
            Morphology.GreekFilter(
                tense = tense,
                voice = voice,
                mood = mood,
                book = if (onlyBook) vm.bookId else null
            )
        )
    }

    // Resolving 200 parses one per row would repeat the lookup on every
    // recomposition, so do it once per result set.
    val rows = remember(vm.morphResults) {
        vm.morphResults.map { occurrence ->
            occurrence to (Morphology.describe("grc", occurrence.morph) { code ->
                vm.bible.morphExpansion(code)
            } ?: occurrence.morph)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.morph_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.morph_subtitle),
                    color = c.muted,
                    fontSize = 11.sp
                )
            }
            Text(
                stringResource(R.string.common_action_close),
                color = c.muted,
                fontSize = 11.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.morphOpen = false }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            )
        }
        HorizontalDivider(color = c.border.copy(alpha = 0.7f))

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterRow(stringResource(R.string.morph_filter_tense), Morphology.tenses, tense) { tense = it }
            FilterRow(stringResource(R.string.morph_filter_voice), Morphology.voices, voice) { voice = it }
            FilterRow(stringResource(R.string.morph_filter_mood), Morphology.moods, mood) { mood = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(
                        R.string.morph_only_book,
                        vm.activeBook?.name ?: stringResource(R.string.morph_this_book)
                    ),
                    color = c.ink,
                    fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = onlyBook,
                    onCheckedChange = { onlyBook = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent)
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (vm.morphSearched && !vm.morphSearching) {
                    val count = vm.morphResults.size
                    Text(
                        if (count >= Morphology.SEARCH_LIMIT) {
                            pluralStringResource(R.plurals.morph_first_matches, count, count)
                        } else {
                            pluralStringResource(R.plurals.morph_matches_count, count, count)
                        },
                        color = c.muted,
                        fontSize = 10.sp
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.app_tab_search),
                    color = c.background,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.accent)
                        .clickable { run() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        when {
            vm.morphSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.accent)
            }
            vm.morphSearched && vm.morphResults.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.morph_empty_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 20.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.morph_empty_body),
                        color = c.muted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            else -> LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 14.dp,
                    vertical = 4.dp
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(rows, key = { "${it.first.book}-${it.first.chapter}-${it.first.verse}-${it.first.morph}" }) { (occurrence, parsing) ->
                    OccurrenceRow(vm, occurrence, parsing)
                }
            }
        }
    }
}

@Composable
private fun FilterRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val c = Emmaus.colors
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = c.ink, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Box {
            Text(
                options.firstOrNull { it.first == selected }?.second ?: options.first().second,
                color = c.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.surface)
                    .clickable { open = true }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (code, label) ->
                    DropdownMenuItem(
                        text = { Text(label, fontSize = 12.sp) },
                        onClick = {
                            onSelect(code)
                            open = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OccurrenceRow(vm: AppViewModel, occurrence: Occurrence, parsing: String) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                vm.open(occurrence.book, occurrence.chapter, occurrence.verse)
                vm.morphOpen = false
                vm.screen = Screen.READ
            }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                refLabel(vm.bible.book(occurrence.book), occurrence.chapter, occurrence.verse),
                color = c.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(parsing, color = c.muted, fontSize = 10.5.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            occurrence.form,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 14.sp,
            fontStyle = FontStyle.Normal
        )
    }
}
