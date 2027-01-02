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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind
import com.btaylor.emmaus.data.refLabel

@Composable
fun SearchScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(stringResource(R.string.app_tab_search), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.search_subtitle), color = c.muted, fontSize = 10.5.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = vm.searchQuery,
                onValueChange = { vm.searchQuery = it },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)),
                placeholder = { Text(stringResource(R.string.search_placeholder), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = c.accent) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = c.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.runSearch() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.search_scope_translation, vm.activeTranslation.short),
                    color = c.muted,
                    fontSize = 9.5.sp
                )
                Spacer(Modifier.weight(1f))
                if (vm.hasSearched) {
                    val total = vm.searchResults.size + vm.noteHits.size +
                        vm.commentaryHits.size + vm.dictionaryHits.size
                    Text(
                        pluralStringResource(R.plurals.search_results_count, total, total),
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fun apply(scope: SearchScope) {
                    vm.searchScope = scope
                    if (vm.hasSearched) vm.runSearch()
                }
                ScopeChip(stringResource(R.string.common_action_all), vm.searchScope.kind == SearchScopeKind.ALL) { apply(SearchScope.All) }
                ScopeChip(stringResource(R.string.testament_old), vm.searchScope.kind == SearchScopeKind.OLD) {
                    apply(SearchScope(SearchScopeKind.OLD))
                }
                ScopeChip(stringResource(R.string.testament_new), vm.searchScope.kind == SearchScopeKind.NEW) {
                    apply(SearchScope(SearchScopeKind.NEW))
                }
                vm.activeBook?.let { book ->
                    ScopeChip(
                        book.name,
                        vm.searchScope.kind == SearchScopeKind.BOOK && vm.searchScope.book == book.id
                    ) { apply(SearchScope(SearchScopeKind.BOOK, book.id)) }
                }
            }
            if (vm.hasSearched && !vm.searching && vm.searchCorrectedQuery != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.search_corrected_notice, vm.searchCorrectedQuery!!),
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        when {
            vm.searching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.accent)
            }
            vm.searchError != null -> Box(
                Modifier.fillMaxSize().padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.search_error_title), color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp)
                    Text(vm.searchError.orEmpty(), color = c.red, fontSize = 11.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { vm.runSearch() }) {
                        Text(stringResource(R.string.common_action_try_again), color = c.accent, fontSize = 12.sp)
                    }
                }
            }
            vm.hasSearched && vm.searchResults.isEmpty() &&
                vm.noteHits.isEmpty() && vm.commentaryHits.isEmpty() &&
                vm.dictionaryHits.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.search_empty_title), color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp)
                    Text(stringResource(R.string.search_empty_body), color = c.muted, fontSize = 11.sp)
                    vm.searchCorrectedQuery?.let { corrected ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.search_empty_did_you_mean, corrected),
                            color = c.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            vm.hasSearched -> LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (vm.searchResults.isNotEmpty()) {
                    item(key = "verses-heading") {
                        SectionHeading(stringResource(R.string.search_section_verses, vm.searchResults.size))
                    }
                    items(vm.searchResults, key = { "v-${it.book}-${it.chapter}-${it.verse}" }) { hit ->
                        SearchResultRow(vm, hit) {
                            vm.open(hit.book, hit.chapter, hit.verse)
                            vm.screen = Screen.READ
                        }
                    }
                }
                if (vm.noteHits.isNotEmpty()) {
                    item(key = "notes-heading") { SectionHeading(stringResource(R.string.search_section_notes, vm.noteHits.size)) }
                    items(vm.noteHits, key = { "n-${it.book}-${it.chapter}-${it.verse}" }) { note ->
                        InlineHit(
                            title = refLabel(vm.bible.book(note.book), note.chapter, note.verse),
                            detail = note.body,
                            onClick = {
                                vm.openNote(note.book, note.chapter, note.verse)
                                vm.screen = Screen.READ
                            }
                        )
                    }
                }
                if (vm.commentaryHits.isNotEmpty()) {
                    item(key = "commentary-heading") {
                        SectionHeading(stringResource(R.string.search_section_commentary, vm.commentaryHits.size))
                    }
                    items(
                        vm.commentaryHits,
                        key = { "c-${it.work}-${it.book}-${it.chapter}-${it.verseStart}" }
                    ) { entry ->
                        InlineHit(
                            title = "${entry.work} · " +
                                refLabel(vm.bible.book(entry.book), entry.chapter, entry.verseStart),
                            detail = entry.body,
                            onClick = {
                                vm.open(entry.book, entry.chapter, entry.verseStart)
                                vm.screen = Screen.READ
                            }
                        )
                    }
                }
                if (vm.dictionaryHits.isNotEmpty()) {
                    item(key = "dictionary-heading") {
                        SectionHeading(stringResource(R.string.search_section_dictionary, vm.dictionaryHits.size))
                    }
                    items(
                        vm.dictionaryHits,
                        key = { "d-${it.id}" }
                    ) { entry ->
                        InlineHit(
                            title = "${entry.headword} · ${entry.source}",
                            detail = entry.body,
                            onClick = { vm.dictionaryDetail = entry }
                        )
                    }
                }
            }
            else -> SearchTips(vm)
        }
    }
}

@Composable
private fun SearchTips(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(stringResource(R.string.search_tips_title), color = c.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        listOf("love", "grace", "shepherd", "\"in the beginning\"", "G26", "H430").forEach { q ->
            Text(
                q,
                color = c.accent,
                fontSize = 13.sp,
                fontFamily = ReadingFont,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(c.accent.copy(alpha = 0.08f))
                    .clickable {
                        vm.searchQuery = q
                        vm.runSearch()
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.search_tips_body),
            color = c.muted,
            fontSize = 10.sp,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun SectionHeading(text: String) {
    Column(Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp)) {
        SectionLabel(text)
    }
}

/** A note, commentary excerpt or dictionary entry in the one search result list. */
@Composable
private fun InlineHit(title: String, detail: String, onClick: () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            title,
            color = c.accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            detail,
            color = c.ink.copy(alpha = 0.9f),
            fontSize = 12.sp,
            fontFamily = ReadingFont,
            lineHeight = 17.sp,
            maxLines = 3
        )
    }
}

@Composable
private fun SearchResultRow(vm: AppViewModel, hit: SearchHit, onClick: () -> Unit) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    refLabel(vm.bible.book(hit.book), hit.chapter, hit.verse),
                    color = c.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(7.dp))
                val hitTranslation = hit.translation
                    .takeIf { it.isNotBlank() }
                    ?.let { vm.bible.translation(it)?.short ?: it }
                    ?: vm.activeTranslation.short
                EmmausPill(hitTranslation, filled = false)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                highlightSnippet(hit.snippet, c.accent),
                color = c.ink.copy(alpha = 0.9f),
                fontSize = 12.5.sp,
                fontFamily = ReadingFont,
                lineHeight = 18.sp,
                maxLines = 4
            )
        }
        Icon(Icons.Outlined.ArrowOutward, contentDescription = null, tint = c.muted.copy(alpha = 0.5f))
    }
}

private fun highlightSnippet(snippet: String, accent: Color): AnnotatedString = buildAnnotatedString {
    var rest = snippet
    while (rest.isNotEmpty()) {
        val open = rest.indexOf('⟦')
        if (open < 0) {
            append(rest)
            break
        }
        append(rest.substring(0, open))
        val after = rest.substring(open + 1)
        val close = after.indexOf('⟧')
        if (close < 0) {
            append(after)
            break
        }
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)) {
            append(after.substring(0, close))
        }
        rest = after.substring(close + 1)
    }
}


@Composable
private fun ScopeChip(label: String, active: Boolean, onClick: () -> Unit) {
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
