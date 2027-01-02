package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind
import com.btaylor.emmaus.data.StrongsEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
fun DesktopActionPill(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = when {
            !enabled -> c.muted.copy(alpha = 0.5f)
            primary -> c.background
            else -> c.ink.copy(alpha = 0.9f)
        },
        fontSize = DesktopType.label,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (primary) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}

@Composable
private fun SearchChip(label: String, active: Boolean, onClick: () -> Unit) {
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
                contentDescription = DesktopA11y.searchScopeLabel(label)
            }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSearchScreen(
    bible: DesktopBible,
    store: DesktopUserStore,
    currentBook: Book?,
    currentTranslation: String,
    packsVersion: Int,
    onOpenHit: (translation: String, book: Int, chapter: Int, verse: Int) -> Unit,
    onOpenVerse: (book: Int, chapter: Int, verse: Int?) -> Unit,
    onOpenPacks: () -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    var query by remember { mutableStateOf("") }
    var scopeSelection by remember { mutableStateOf(DesktopSettings.loadSearchScope(store)) }
    var mode by remember {
        mutableStateOf(SearchTranslationMode.parse(store.setting("searchTranslation")))
    }
    val installedCodes = remember(packsVersion) { DesktopSearchEngine.installedTranslations(bible) }
    var translationMenu by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<DesktopSearchResults?>(null) }
    var searching by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var searchedQuery by remember { mutableStateOf<String?>(null) }
    var limit by remember { mutableStateOf(DesktopSearchEngine.DEFAULT_LIMIT) }
    var showAllVerses by remember { mutableStateOf(false) }
    var selectedStrongs by remember { mutableStateOf<StrongsEntry?>(null) }
    var selectedDictionary by remember { mutableStateOf<DictionaryEntry?>(null) }
    val searchRequest = remember { mutableStateOf(0) }
    val searchNow = remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val parsedReference = remember(query, books) { DesktopReferenceParser.parse(query, books) }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // Focus is best effort when the field is not attached yet.
        }
    }

    // A pack can be removed while a single-translation search is selected.
    LaunchedEffect(packsVersion) {
        val selected = mode
        if (selected is SearchTranslationMode.Only && !bible.isInstalled(selected.code)) {
            mode = SearchTranslationMode.AllInstalled
            store.setSetting("searchTranslation", SearchTranslationMode.ALL)
        }
    }

    fun selectMode(next: SearchTranslationMode) {
        mode = next
        store.setSetting("searchTranslation", next.storageValue())
        limit = DesktopSearchEngine.DEFAULT_LIMIT
        showAllVerses = false
        searchNow.value = true
        searchRequest.value++
    }

    fun runQueryNow(text: String) {
        query = text
        limit = DesktopSearchEngine.DEFAULT_LIMIT
        showAllVerses = false
        searchNow.value = true
        searchRequest.value++
    }

    LaunchedEffect(query, scopeSelection, mode, packsVersion, limit, searchRequest.value) {
        val q = query.trim()
        if (q.isEmpty() || DesktopReferenceParser.parse(q, books) != null) {
            results = null
            searching = false
            loadingMore = false
            searchedQuery = null
            return@LaunchedEffect
        }
        val keepResults = loadingMore && results?.query == q
        if (!keepResults) {
            results = null
            searchedQuery = null
            loadingMore = false
        }
        searching = true
        if (!searchNow.value) delay(300)
        searchNow.value = false
        val context = currentCoroutineContext()
        val outcome = try {
            withContext(Dispatchers.IO) {
                DesktopSearchEngine.search(
                    bible = bible,
                    query = q,
                    scope = scopeSelection,
                    mode = mode,
                    limit = limit,
                    isActive = { context.isActive }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val message = t.message?.takeIf { it.isNotBlank() }
                ?: DesktopStrings.text(
                    DesktopStringKeys.desktop_search_library_failed,
                    t.javaClass.simpleName
                )
            DesktopSearchResults(query = q, error = message)
        }
        if (!context.isActive) return@LaunchedEffect
        results = outcome
        searchedQuery = q
        searching = false
        loadingMore = false
    }

    fun submit() {
        val q = query.trim()
        if (q.isEmpty()) return
        val reference = DesktopReferenceParser.parse(q, books)
        if (reference != null) {
            onOpenVerse(reference.book, reference.chapter, reference.verse)
            return
        }
        store.addSearchHistory(q)
        searchNow.value = true
        searchRequest.value++
    }

    fun retry() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchNow.value = true
        searchRequest.value++
    }

    val selectedMode = mode
    val modeLabel = when (selectedMode) {
        SearchTranslationMode.AllInstalled ->
            DesktopStrings.text(DesktopStringKeys.desktop_search_all_installed_count, installedCodes.size)
        is SearchTranslationMode.Only -> {
            val translation = bible.translation(selectedMode.code)
            translation?.short ?: selectedMode.code
        }
    }
    val subtitle = when (selectedMode) {
        SearchTranslationMode.AllInstalled ->
            DesktopStrings.text(DesktopStringKeys.desktop_search_subtitle_all, installedCodes.size)
        is SearchTranslationMode.Only -> {
            val translation = bible.translation(selectedMode.code)
            val label = translation?.let {
                DesktopStrings.text(DesktopStringKeys.reader_translation_entry, it.short, it.name)
            } ?: selectedMode.code
            DesktopStrings.text(DesktopStringKeys.desktop_search_subtitle_single, label)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        Text(
            DesktopStrings.text(DesktopStringKeys.app_tab_search),
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = DesktopType.title,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            subtitle,
            color = c.muted,
            fontSize = 14.5.sp,
            lineHeight = 21.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    limit = DesktopSearchEngine.DEFAULT_LIMIT
                    showAllVerses = false
                    loadingMore = false
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .semantics {
                        contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_search_input_a11y)
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                            submit()
                            true
                        } else {
                            false
                        }
                    },
                placeholder = {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_search_placeholder),
                        fontSize = 15.5.sp
                    )
                },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = DesktopType.bodyLarge,
                    color = c.ink,
                    fontFamily = UiFont
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_clear)) {
                    query = ""
                    results = null
                    searching = false
                    searchedQuery = null
                    limit = DesktopSearchEngine.DEFAULT_LIMIT
                    try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // Focus is best effort when the field is not attached yet.
        }
                }
            }
            Spacer(Modifier.width(8.dp))
            DesktopActionPill(
                label = if (parsedReference != null) {
                    DesktopStrings.text(DesktopStringKeys.desktop_home_go_to_button)
                } else {
                    DesktopStrings.text(DesktopStringKeys.app_tab_search)
                },
                primary = true,
                enabled = query.isNotBlank()
            ) { submit() }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            fun applyScope(next: SearchScope) {
                if (scopeSelection == next) return
                scopeSelection = next
                DesktopSettings.saveSearchScope(store, next)
                limit = DesktopSearchEngine.DEFAULT_LIMIT
                showAllVerses = false
                searchNow.value = true
                searchRequest.value++
            }
            SearchChip(
                DesktopStrings.text(DesktopStringKeys.common_action_all),
                scopeSelection.kind == SearchScopeKind.ALL
            ) { applyScope(SearchScope.All) }
            SearchChip(
                DesktopStrings.text(DesktopStringKeys.testament_old),
                scopeSelection.kind == SearchScopeKind.OLD
            ) { applyScope(SearchScope(SearchScopeKind.OLD)) }
            SearchChip(
                DesktopStrings.text(DesktopStringKeys.testament_new),
                scopeSelection.kind == SearchScopeKind.NEW
            ) { applyScope(SearchScope(SearchScopeKind.NEW)) }
            currentBook?.let { book ->
                SearchChip(
                    book.name,
                    scopeSelection.kind == SearchScopeKind.BOOK && scopeSelection.book == book.id
                ) { applyScope(SearchScope(SearchScopeKind.BOOK, book.id)) }
            }
            Spacer(Modifier.width(8.dp))
            Box {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_search_mode_menu, modeLabel),
                    color = c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .controlFocusRing()
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopStrings.text(
                                DesktopStringKeys.desktop_search_mode_a11y,
                                modeLabel
                            )
                        }
                        .clickable(role = Role.Button) { translationMenu = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
                DropdownMenu(
                    expanded = translationMenu,
                    onDismissRequest = { translationMenu = false },
                    containerColor = c.surface
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                DesktopStrings.text(
                                    DesktopStringKeys.desktop_search_all_translations_count,
                                    installedCodes.size
                                ),
                                color = c.ink,
                                fontSize = DesktopType.body
                            )
                        },
                        onClick = {
                            translationMenu = false
                            selectMode(SearchTranslationMode.AllInstalled)
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    )
                    installedCodes.forEach { code ->
                        val translation = bible.translation(code)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    DesktopStrings.text(
                                        DesktopStringKeys.reader_translation_entry,
                                        translation?.short ?: code,
                                        translation?.name ?: code
                                    ),
                                    color = c.ink,
                                    fontSize = DesktopType.body
                                )
                            },
                            onClick = {
                                translationMenu = false
                                selectMode(SearchTranslationMode.Only(code))
                            },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_search_manage_packs),
                                color = c.accent,
                                fontSize = DesktopType.body,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        onClick = {
                            translationMenu = false
                            onOpenPacks()
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val outcome = results
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (searching && outcome != null) {
                CircularProgressIndicator(
                    color = c.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp).semantics {
                        contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_search_updating_results)
                    }
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                when {
                    searching && outcome == null -> DesktopStrings.text(DesktopStringKeys.desktop_search_searching)
                    searching -> DesktopStrings.text(DesktopStringKeys.desktop_search_loading_more)
                    outcome != null && outcome.error == null ->
                        DesktopStrings.plural(DesktopStringKeys.search_results_count, outcome.totalCount) +
                            (searchedQuery?.takeIf { it.isNotBlank() }?.let {
                                DesktopStrings.text(DesktopStringKeys.desktop_search_results_for, it)
                            } ?: "")
                    outcome?.error != null -> DesktopStrings.text(DesktopStringKeys.search_error_title)
                    else -> {
                        val scopeBookName = scopeSelection.book?.let { bible.book(it)?.name } ?: currentBook?.name
                        val scopeLabel = searchScopeLabel(scopeSelection, scopeBookName)
                        val target = when (selectedMode) {
                            SearchTranslationMode.AllInstalled ->
                                DesktopStrings.text(DesktopStringKeys.desktop_search_all_installed_lower)
                            is SearchTranslationMode.Only ->
                                bible.translation(selectedMode.code)?.short ?: selectedMode.code
                        }
                        DesktopStrings.text(DesktopStringKeys.desktop_search_scope_line, scopeLabel, target)
                    }
                },
                color = c.muted,
                fontSize = DesktopType.caption
            )
            Spacer(Modifier.weight(1f))
            if (outcome?.truncated == true) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_search_showing_first, outcome.hits.size),
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
            }
        }
        if (!searching && outcome?.correctedQuery != null) {
            val notice = DesktopStrings.text(
                DesktopStringKeys.search_corrected_notice,
                outcome.correctedQuery
            )
            Text(
                notice,
                color = c.accent,
                fontSize = DesktopType.caption,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .semantics { contentDescription = notice }
            )
        }
        Spacer(Modifier.height(10.dp))

        val referenceCard = parsedReference
        when {
            referenceCard != null && !searching -> {
                ReferenceCard(bible, referenceCard, currentTranslation) {
                    onOpenVerse(referenceCard.book, referenceCard.chapter, referenceCard.verse)
                }
            }
            searching && outcome == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = c.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_search_searching),
                            color = c.muted,
                            fontSize = DesktopType.body
                        )
                    }
                }
            }
            outcome?.error != null -> {
                Box(Modifier.fillMaxSize().padding(30.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.search_error_title),
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = DesktopType.heading,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            outcome.error,
                            color = c.red,
                            fontSize = DesktopType.body,
                            lineHeight = 21.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        DesktopActionPill(
                            DesktopStrings.text(DesktopStringKeys.common_action_try_again),
                            primary = true
                        ) { retry() }
                    }
                }
            }
            outcome != null && outcome.isEmpty && !searching -> {
                Box(Modifier.fillMaxSize().padding(30.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.search_empty_title),
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = DesktopType.heading,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_search_empty_body),
                            color = c.muted,
                            fontSize = DesktopType.body,
                            lineHeight = 21.sp
                        )
                        outcome.correctedQuery?.let { corrected ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                DesktopStrings.text(
                                    DesktopStringKeys.search_empty_did_you_mean,
                                    corrected
                                ),
                                color = c.accent,
                                fontSize = DesktopType.body,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
            outcome != null -> {
                SearchResultsList(
                    bible = bible,
                    outcome = outcome,
                    currentTranslation = currentTranslation,
                    showAllVerses = showAllVerses,
                    onShowAll = { showAllVerses = true },
                    onShowFewer = { showAllVerses = false },
                    onOpenHit = onOpenHit,
                    onOpenVerse = onOpenVerse,
                    loadingMore = searching,
                    onDictionary = { selectedDictionary = it },
                    onStrongs = { selectedStrongs = it },
                    onLoadMore = {
                        if (!loadingMore) {
                            loadingMore = true
                            searchNow.value = true
                            limit += DesktopSearchEngine.PAGE_STEP
                        }
                    }
                )
            }
            else -> {
                SearchIdle(
                    store = store,
                    onSuggestion = { text ->
                        store.addSearchHistory(text.trim('"'))
                        runQueryNow(text)
                    },
                    onRecent = { text ->
                        store.addSearchHistory(text)
                        runQueryNow(text)
                    }
                )
            }
        }
    }

    selectedDictionary?.let { entry ->
        SearchDetailDialog(
            title = entry.headword,
            subtitle = entry.source,
            body = entry.body
        ) { selectedDictionary = null }
    }
    selectedStrongs?.let { entry ->
        SearchDetailDialog(
            title = "${entry.id} · ${entry.lemma}",
            subtitle = listOfNotNull(
                entry.translit.takeIf { it.isNotBlank() },
                entry.pronounce.takeIf { it.isNotBlank() },
                entry.gloss.takeIf { it.isNotBlank() }
            ).joinToString(" · "),
            body = listOfNotNull(
                entry.definition.takeIf { it.isNotBlank() },
                entry.kjvUsage.takeIf { it.isNotBlank() }?.let {
                    DesktopStrings.text(DesktopStringKeys.desktop_search_kjv_usage, it)
                },
                entry.extended.takeIf { it.isNotBlank() }
            ).joinToString("\n\n")
        ) { selectedStrongs = null }
    }
}

@Composable
private fun ReferenceCard(
    bible: DesktopBible,
    reference: SearchReference,
    currentTranslation: String,
    onGo: () -> Unit
) {
    val c = Emmaus.colors
    val targetTranslation = bible.translation(currentTranslation)
    val label = reference.label(bible.books)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.accent.copy(alpha = 0.09f))
            .semantics { role = Role.Button }
            .clickable(
                onClickLabel = DesktopStrings.text(DesktopStringKeys.desktop_home_go_to_a11y, label),
                role = Role.Button,
                onClick = onGo
            )
            .padding(20.dp)
    ) {
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_search_go_to_reference_eyebrow),
            color = c.accent,
            fontSize = DesktopType.eyebrow,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = DesktopType.heading,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            DesktopStrings.text(
                DesktopStringKeys.desktop_search_press_enter,
                targetTranslation?.short ?: currentTranslation
            ),
            color = c.muted,
            fontSize = DesktopType.body
        )
    }
}

@Composable
private fun SearchResultsList(
    bible: DesktopBible,
    outcome: DesktopSearchResults,
    currentTranslation: String,
    showAllVerses: Boolean,
    loadingMore: Boolean,
    onShowAll: () -> Unit,
    onShowFewer: () -> Unit,
    onOpenHit: (translation: String, book: Int, chapter: Int, verse: Int) -> Unit,
    onOpenVerse: (book: Int, chapter: Int, verse: Int?) -> Unit,
    onDictionary: (DictionaryEntry) -> Unit,
    onStrongs: (StrongsEntry) -> Unit,
    onLoadMore: () -> Unit
) {
    val c = Emmaus.colors
    val hits = outcome.hits
    val visibleHits = if (showAllVerses) hits else hits.take(DesktopSearchEngine.VISIBLE_INITIAL)
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        if (hits.isNotEmpty()) {
            item(key = "verses-heading") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.search_section_verses, hits.size))
                    Spacer(Modifier.weight(1f))
                    if (hits.size > DesktopSearchEngine.VISIBLE_INITIAL) {
                        DesktopActionPill(
                            if (showAllVerses) {
                                DesktopStrings.text(DesktopStringKeys.desktop_search_show_fewer)
                            } else {
                                DesktopStrings.text(DesktopStringKeys.desktop_search_show_all, hits.size)
                            }
                        ) {
                            if (showAllVerses) onShowFewer() else onShowAll()
                        }
                    }
                }
            }
            itemsIndexed(
                visibleHits,
                key = { index, item ->
                    "v-${item.translation}-${item.hit.book}-${item.hit.chapter}-${item.hit.verse}-$index"
                }
            ) { _, item ->
                val hit = item.hit
                val reference = DesktopReferenceParser.label(
                    bible.book(hit.book),
                    hit.chapter,
                    hit.verse
                )
                val translationShort = bible.translation(item.translation)?.short ?: item.translation
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .semantics { role = Role.Button }
                        .clickable(
                            onClickLabel = DesktopStrings.text(
                                DesktopStringKeys.desktop_search_open_hit_a11y,
                                reference,
                                translationShort
                            ),
                            role = Role.Button
                        ) {
                            onOpenHit(item.translation, hit.book, hit.chapter, hit.verse)
                        }
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            reference,
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            translationShort,
                            color = c.muted,
                            fontSize = DesktopType.eyebrow,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.surfaceAlt)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        highlightSnippet(hit.snippet, c.accent),
                        color = c.ink.copy(alpha = 0.9f),
                        fontFamily = ReadingFont,
                        fontSize = DesktopType.bodyLarge,
                        lineHeight = 25.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (outcome.truncated) {
                item(key = "load-more") {
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (loadingMore) {
                                DesktopStrings.text(DesktopStringKeys.desktop_search_loading_more)
                            } else {
                                DesktopStrings.text(DesktopStringKeys.desktop_search_more_matches)
                            },
                            color = c.muted,
                            fontSize = DesktopType.caption,
                            modifier = Modifier.weight(1f)
                        )
                        if (loadingMore) {
                            CircularProgressIndicator(
                                color = c.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp).semantics {
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.desktop_search_loading_more_a11y
                                    )
                                }
                            )
                        } else {
                            DesktopActionPill(
                                DesktopStrings.text(DesktopStringKeys.desktop_search_load_more)
                            ) { onLoadMore() }
                        }
                    }
                }
            }
        }
        if (outcome.commentary.isNotEmpty()) {
            item(key = "commentary-heading") {
                Column(Modifier.padding(top = 10.dp)) {
                    SectionLabel(
                        DesktopStrings.text(DesktopStringKeys.search_section_commentary, outcome.commentary.size)
                    )
                }
            }
            itemsIndexed(
                outcome.commentary,
                key = { index, entry -> "c-$index-${entry.work}-${entry.book}-${entry.chapter}-${entry.verseStart}" }
            ) { _, entry ->
                val reference = DesktopReferenceParser.label(
                    bible.book(entry.book),
                    entry.chapter,
                    entry.verseStart
                )
                InlineHitRow(
                    title = "${entry.work.replace("-", " ")} · $reference",
                    detail = entry.body
                ) { onOpenVerse(entry.book, entry.chapter, entry.verseStart) }
            }
        }
        if (outcome.dictionary.isNotEmpty()) {
            item(key = "dictionary-heading") {
                Column(Modifier.padding(top = 10.dp)) {
                    SectionLabel(
                        DesktopStrings.text(DesktopStringKeys.search_section_dictionary, outcome.dictionary.size)
                    )
                }
            }
            itemsIndexed(
                outcome.dictionary,
                key = { index, entry -> "d-$index-${entry.id}" }
            ) { _, entry ->
                InlineHitRow(
                    title = "${entry.headword} · ${entry.source}",
                    detail = entry.body
                ) { onDictionary(entry) }
            }
        }
        if (outcome.strongs.isNotEmpty()) {
            item(key = "strongs-heading") {
                Column(Modifier.padding(top = 10.dp)) {
                    SectionLabel(
                        DesktopStrings.text(DesktopStringKeys.desktop_search_section_strongs, outcome.strongs.size)
                    )
                }
            }
            itemsIndexed(
                outcome.strongs,
                key = { index, entry -> "s-$index-${entry.id}" }
            ) { _, entry ->
                val detail = listOfNotNull(
                    entry.translit.takeIf { it.isNotBlank() },
                    entry.gloss.takeIf { it.isNotBlank() } ?: entry.definition.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                InlineHitRow(
                    title = "${entry.id} · ${entry.lemma}",
                    detail = detail
                ) { onStrongs(entry) }
            }
        }
    }
}

@Composable
private fun InlineHitRow(title: String, detail: String, onClick: () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .semantics { role = Role.Button }
            .clickable(
                onClickLabel = DesktopStrings.text(DesktopStringKeys.desktop_open_a11y, title),
                role = Role.Button,
                onClick = onClick
            )
            .padding(14.dp)
    ) {
        Text(
            title,
            color = c.accent,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            detail.replace("\n", " "),
            color = c.ink.copy(alpha = 0.88f),
            fontFamily = ReadingFont,
            fontSize = DesktopType.body,
            lineHeight = 22.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchIdle(
    store: DesktopUserStore,
    onSuggestion: (String) -> Unit,
    onRecent: (String) -> Unit
) {
    val c = Emmaus.colors
    val recent = store.recentSearches()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                DesktopStrings.text(DesktopStringKeys.desktop_search_suggest_love),
                DesktopStrings.text(DesktopStringKeys.desktop_search_suggest_grace),
                DesktopStrings.text(DesktopStringKeys.desktop_search_suggest_shepherd),
                DesktopStrings.text(DesktopStringKeys.desktop_search_suggest_in_the_beginning),
                "G26",
                "H430",
                "John 3:16"
            ).forEach { text ->
                SearchChip(text, active = false) { onSuggestion(text) }
            }
        }
        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_search_recent_searches))
                Spacer(Modifier.weight(1f))
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.desktop_search_clear_history)
                ) { store.clearSearchHistory() }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recent.forEach { text ->
                    SearchChip(text, active = false) { onRecent(text) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_search_tips))
        Spacer(Modifier.height(8.dp))
        listOf(
            DesktopStringKeys.desktop_search_tip_quotes_title to DesktopStringKeys.desktop_search_tip_quotes_example,
            DesktopStringKeys.desktop_search_tip_stem_title to DesktopStringKeys.desktop_search_tip_stem_example,
            DesktopStringKeys.desktop_search_tip_and_or_title to DesktopStringKeys.desktop_search_tip_and_or_example,
            DesktopStringKeys.desktop_search_tip_strongs_title to DesktopStringKeys.desktop_search_tip_strongs_example,
            DesktopStringKeys.desktop_search_tip_accents_title to DesktopStringKeys.desktop_search_tip_accents_example,
            DesktopStringKeys.desktop_search_tip_reference_title to DesktopStringKeys.desktop_search_tip_reference_example
        ).forEach { (titleKey, exampleKey) ->
            Row(
                Modifier.padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "•",
                    color = c.accent.copy(alpha = 0.6f),
                    fontSize = DesktopType.body
                )
                Text(
                    DesktopStrings.text(titleKey),
                    color = c.muted,
                    fontSize = DesktopType.label
                )
                Text(
                    DesktopStrings.text(exampleKey),
                    color = c.accent.copy(alpha = 0.9f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = DesktopType.caption,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.accent.copy(alpha = 0.07f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchDetailDialog(
    title: String,
    subtitle: String,
    body: String,
    onDismiss: () -> Unit
) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics { paneTitle = DesktopA11y.dialogTitle(title) }
                .background(c.surface)
                .padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(subtitle, color = c.muted, fontSize = DesktopType.label)
                    }
                }
                DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_close), onClick = onDismiss)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                body.ifBlank { DesktopStrings.text(DesktopStringKeys.desktop_search_no_text) },
                color = c.ink.copy(alpha = 0.92f),
                fontSize = DesktopType.bodyLarge,
                lineHeight = 25.sp,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        }
    }
}

@Composable
fun ReferenceJumpDialog(
    bible: DesktopBible,
    subtitle: String = "",
    onDismiss: () -> Unit,
    onGo: (SearchReference) -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    var text by remember { mutableStateOf("") }
    val reference = remember(text, books) { DesktopReferenceParser.parse(text, books) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // Focus is best effort when the field is not attached yet.
        }
    }

    fun go() {
        val target = reference ?: return
        onGo(target)
        onDismiss()
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics {
                    paneTitle = DesktopA11y.dialogTitle(
                        DesktopStrings.text(DesktopStringKeys.desktop_home_go_to_reference)
                    )
                }
                .background(c.surface)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                DesktopStrings.text(DesktopStringKeys.desktop_home_go_to_reference),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = DesktopType.heading,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = c.muted, fontSize = DesktopType.label)
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .semantics {
                        contentDescription = DesktopStrings.text(
                            DesktopStringKeys.desktop_search_bible_reference_a11y
                        )
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                            go()
                            true
                        } else {
                            false
                        }
                    },
                placeholder = {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_home_reference_placeholder),
                        fontSize = 15.5.sp
                    )
                },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = DesktopType.bodyLarge,
                    color = c.ink,
                    fontFamily = UiFont
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.background,
                    unfocusedContainerColor = c.background,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            Text(
                when {
                    text.isBlank() ->
                        DesktopStrings.text(DesktopStringKeys.desktop_search_reference_hint)
                    reference != null ->
                        DesktopStrings.text(DesktopStringKeys.desktop_home_go_to_a11y, reference.label(books))
                    else -> DesktopStrings.text(DesktopStringKeys.desktop_home_reference_hint)
                },
                color = when {
                    text.isBlank() -> c.muted
                    reference != null -> c.accent
                    else -> c.red
                },
                fontSize = DesktopType.label,
                fontWeight = if (reference != null) FontWeight.SemiBold else FontWeight.Normal
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel), onClick = onDismiss)
                Spacer(Modifier.width(8.dp))
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.desktop_home_go_to_button),
                    primary = true,
                    enabled = reference != null
                ) { go() }
            }
        }
    }
}

@Composable
fun PackPromptDialog(
    translationCode: String,
    translationLabel: String,
    targetLabel: String,
    fallbackCode: String?,
    fallbackLabel: String?,
    onOpenPacks: () -> Unit,
    onUseFallback: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Emmaus.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(18.dp))
                .semantics {
                    paneTitle = DesktopA11y.dialogTitle(
                        DesktopStrings.text(
                            DesktopStringKeys.desktop_pack_prompt_not_installed,
                            translationLabel
                        )
                    )
                }
                .background(c.surface)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                DesktopStrings.text(DesktopStringKeys.desktop_pack_prompt_not_installed, translationLabel),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = DesktopType.heading,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                buildString {
                    if (targetLabel.isNotBlank()) {
                        append(
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_pack_prompt_to_open,
                                targetLabel
                            )
                        )
                    }
                    append(
                        DesktopStrings.text(
                            DesktopStringKeys.desktop_pack_prompt_install,
                            translationCode
                        )
                    )
                    if (fallbackCode != null) {
                        append(
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_pack_prompt_also,
                                fallbackLabel ?: fallbackCode
                            )
                        )
                    }
                },
                color = c.muted,
                fontSize = DesktopType.body,
                lineHeight = 22.sp
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel), onClick = onDismiss)
                if (fallbackCode != null) {
                    Spacer(Modifier.width(8.dp))
                    DesktopActionPill(
                        DesktopStrings.text(
                            DesktopStringKeys.desktop_pack_prompt_use,
                            fallbackLabel ?: fallbackCode
                        )
                    ) { onUseFallback() }
                }
                Spacer(Modifier.width(8.dp))
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.library_packs_title),
                    primary = true
                ) { onOpenPacks() }
            }
        }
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
