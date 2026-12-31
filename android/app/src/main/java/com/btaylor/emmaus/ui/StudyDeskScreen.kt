package com.btaylor.emmaus.ui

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CommentaryEra
import com.btaylor.emmaus.data.CommentaryNeighbors
import com.btaylor.emmaus.data.CommentaryRangeRef
import com.btaylor.emmaus.data.CommentaryWork
import com.btaylor.emmaus.data.ReferenceParser
import com.btaylor.emmaus.data.StudyDesk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class StudyLoad(
    val entries: List<CommentaryEntry>,
    val chapterEntries: List<CommentaryEntry>,
    val neighbors: CommentaryNeighbors,
    val verseWorks: List<String>,
    val verseText: String
)

/**
 * Study desk v1: the bundled commentary library grouped by era, a reading pane
 * with previous/next notes, a chapter overview, and search inside commentary.
 * Mirrors the desktop screen and reads the same `commentaries` table and
 * shared `CommentaryCatalog`; recently read works use the shared
 * `commentaryRecent` setting so backups round-trip across platforms.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyDeskScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val bible = vm.bible
    val user = vm.user
    val books = remember { bible.books }
    val scope = rememberCoroutineScope()
    val initial = vm.studyRequest

    var book by remember { mutableStateOf(initial.book) }
    var chapter by remember { mutableStateOf(initial.chapter) }
    var verse by remember { mutableStateOf(initial.verse) }
    var workId by remember { mutableStateOf<String?>(initial.work) }

    var availableWorks by remember { mutableStateOf<List<String>?>(null) }
    var workCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var recent by remember {
        mutableStateOf(StudyDesk.parseRecent(user.setting(StudyDesk.RECENT_SETTING)))
    }

    var entries by remember { mutableStateOf<List<CommentaryEntry>>(emptyList()) }
    var chapterEntries by remember { mutableStateOf<List<CommentaryEntry>>(emptyList()) }
    var neighbors by remember { mutableStateOf(CommentaryNeighbors(null, null)) }
    var verseWorks by remember { mutableStateOf<List<String>>(emptyList()) }
    var verseText by remember { mutableStateOf("") }
    var dataLoaded by remember { mutableStateOf(false) }

    var refInput by remember { mutableStateOf("") }
    var searchInput by remember { mutableStateOf("") }
    var searchThisWorkOnly by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<CommentaryEntry>?>(null) }
    var searchedQuery by remember { mutableStateOf("") }
    var searchedThisWorkOnly by remember { mutableStateOf(false) }
    var searchedWork by remember { mutableStateOf<String?>(null) }
    var searchBusy by remember { mutableStateOf(false) }

    val parsedRef = remember(refInput, books) { ReferenceParser.parse(refInput, books) }
    val referenceLabel = StudyDesk.referenceLabel(books, book, chapter, verse)
    val chapterLabel = StudyDesk.chapterLabel(books, book, chapter)
    val translationShort = bible.translation(vm.translationCode)?.short ?: vm.translationCode

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val works = bible.commentaryWorks()
            val counts = bible.commentaryWorkCounts()
            val covering = bible.commentary(book, chapter, verse).map { it.work }.distinct()
            Triple(works, counts, covering)
        }
        availableWorks = loaded.first
        workCounts = loaded.second
        if (workId == null || workId !in loaded.first) {
            workId = StudyDesk.pickInitialWork(loaded.first, loaded.third, workId ?: initial.work)
        }
    }

    LaunchedEffect(workId, book, chapter, verse, vm.translationCode) {
        val currentWork = workId ?: return@LaunchedEffect
        dataLoaded = false
        val loaded = withContext(Dispatchers.IO) {
            StudyLoad(
                entries = bible.commentaryForWork(currentWork, book, chapter, verse),
                chapterEntries = bible.commentaryChapterForWork(currentWork, book, chapter),
                neighbors = bible.commentaryNeighbors(currentWork, book, chapter, verse),
                verseWorks = bible.commentary(book, chapter, verse).map { it.work }.distinct(),
                verseText = bible.verseText(vm.translationCode, book, chapter, verse) ?: ""
            )
        }
        entries = loaded.entries
        chapterEntries = loaded.chapterEntries
        neighbors = loaded.neighbors
        verseWorks = loaded.verseWorks
        verseText = loaded.verseText
        dataLoaded = true
        val updated = StudyDesk.addRecent(recent, currentWork, book, chapter, verse)
        if (updated != recent) {
            recent = updated
            withContext(Dispatchers.IO) {
                try {
                    user.setSetting(StudyDesk.RECENT_SETTING, StudyDesk.encodeRecent(updated))
                } catch (_: Exception) {
                    // A failed write leaves the previous recent list on disk.
                }
            }
        }
    }

    var showOverview by remember(workId, book, chapter) { mutableStateOf(false) }

    fun jumpToReference() {
        val ref = parsedRef ?: return
        book = ref.book
        chapter = ref.chapter
        verse = ref.verse ?: 1
        searchResults = null
    }

    fun openWorkAt(id: String, targetBook: Int, targetChapter: Int, targetVerse: Int) {
        workId = id
        book = targetBook
        chapter = targetChapter
        verse = targetVerse
        searchResults = null
    }

    fun openNeighbor(ref: CommentaryRangeRef?) {
        val target = ref ?: return
        book = target.book
        chapter = target.chapter
        verse = target.verseStart
    }

    fun runSearch() {
        val query = searchInput.trim()
        val currentWork = workId
        if (query.isEmpty()) {
            searchResults = null
            searchedQuery = ""
            return
        }
        val thisWorkOnly = searchThisWorkOnly && currentWork != null
        searchBusy = true
        searchedQuery = query
        searchedThisWorkOnly = thisWorkOnly
        searchedWork = currentWork
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                bible.searchCommentary(query, limit = 40, work = if (thisWorkOnly) currentWork else null)
            }
            searchResults = found
            searchBusy = false
        }
    }

    val works = availableWorks
    val currentWorkId = workId
    val currentWork = currentWorkId?.let { StudyDesk.work(it) }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
        ) {
            Text(
                stringResource(R.string.common_back_library),
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.screen = Screen.LIBRARY }
                    .padding(vertical = 5.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.desktop_nav_study),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.study_desk_subtitle),
                color = c.muted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Jump by reference and find inside commentaries.
            DeskCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val jumpA11y = stringResource(R.string.study_desk_jump_a11y)
                    OutlinedTextField(
                        value = refInput,
                        onValueChange = { refInput = it },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = jumpA11y },
                        placeholder = {
                            Text(stringResource(R.string.study_desk_jump_placeholder), fontSize = 12.sp)
                        },
                        textStyle = TextStyle(fontSize = 13.sp, color = c.ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (parsedRef != null) jumpToReference() }),
                        colors = deskFieldColors()
                    )
                    val goDescription = parsedRef?.let { ref ->
                        val name = books.firstOrNull { b -> b.id == ref.book }?.name ?: ref.book.toString()
                        val label = "$name ${ref.chapter}" + (ref.verse?.let { v -> ":$v" } ?: "")
                        stringResource(R.string.desktop_home_go_to_a11y, label)
                    } ?: stringResource(R.string.desktop_home_go_to_reference)
                    DeskButton(
                        label = stringResource(R.string.desktop_home_go_to_button),
                        description = goDescription,
                        primary = true,
                        enabled = parsedRef != null
                    ) { jumpToReference() }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val searchA11y = stringResource(R.string.study_desk_search_a11y)
                    OutlinedTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = searchA11y },
                        placeholder = {
                            Text(stringResource(R.string.study_desk_search_placeholder), fontSize = 12.sp)
                        },
                        textStyle = TextStyle(fontSize = 13.sp, color = c.ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (!searchBusy && searchInput.isNotBlank()) runSearch()
                        }),
                        colors = deskFieldColors()
                    )
                    DeskButton(
                        label = stringResource(
                            if (searchBusy) R.string.study_desk_searching else R.string.study_desk_search_button
                        ),
                        description = stringResource(R.string.study_desk_search_action_a11y),
                        primary = true,
                        enabled = !searchBusy && searchInput.isNotBlank()
                    ) { runSearch() }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeskChip(
                        label = stringResource(R.string.study_desk_search_this_work),
                        description = stringResource(R.string.study_desk_search_this_work_a11y),
                        active = searchThisWorkOnly
                    ) { searchThisWorkOnly = true }
                    DeskChip(
                        label = stringResource(R.string.study_desk_search_all_works),
                        description = stringResource(R.string.study_desk_search_all_works_a11y),
                        active = !searchThisWorkOnly
                    ) { searchThisWorkOnly = false }
                }
            }

            if (works == null) {
                DeskCard {
                    Text(
                        stringResource(R.string.study_desk_loading_library),
                        color = c.muted,
                        fontSize = 12.sp
                    )
                }
                return@Column
            }
            if (works.isEmpty()) {
                DeskCard {
                    SectionLabel(stringResource(R.string.study_desk_library_label))
                    Text(
                        stringResource(R.string.study_desk_empty_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        stringResource(R.string.study_desk_empty_body),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
                return@Column
            }
            if (currentWorkId == null || currentWork == null) {
                DeskCard {
                    Text(
                        stringResource(R.string.study_desk_loading_library),
                        color = c.muted,
                        fontSize = 12.sp
                    )
                }
                return@Column
            }

            val results = searchResults
            if (results != null) {
                StudySearchResults(
                    books = books,
                    query = searchedQuery,
                    scopeLabel = if (searchedThisWorkOnly) {
                        stringResource(
                            R.string.study_desk_scope_in_work,
                            StudyDesk.workName(searchedWork ?: "")
                        )
                    } else {
                        stringResource(R.string.study_desk_scope_in_all)
                    },
                    results = results,
                    onOpen = { entry ->
                        openWorkAt(entry.work, entry.book, entry.chapter, entry.verseStart)
                    },
                    onClear = {
                        searchResults = null
                        searchedQuery = ""
                    }
                )
            } else {
                val activeWork = currentWork
                val activeWorkId = currentWorkId
                DeskCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                activeWork.title,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${activeWork.author} · ${activeWork.dates} · ${activeWork.license}",
                                color = c.muted,
                                fontSize = 10.sp
                            )
                            Text(
                                activeWork.about,
                                color = c.muted,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                    DeskButton(
                        label = stringResource(R.string.study_desk_open_in_reader),
                        description = stringResource(
                            R.string.study_desk_open_in_reader_a11y,
                            referenceLabel
                        )
                    ) { vm.open(book, chapter, verse) }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val previous = neighbors.previous
                        DeskButton(
                            modifier = Modifier.weight(1f),
                            label = previous?.let { "← ${it.label(books)}" }
                                ?: stringResource(R.string.study_desk_previous),
                            description = previous?.let {
                                stringResource(R.string.study_desk_previous_a11y, it.label(books))
                            } ?: stringResource(R.string.study_desk_no_previous_a11y),
                            enabled = previous != null
                        ) { openNeighbor(previous) }
                        val next = neighbors.next
                        DeskButton(
                            modifier = Modifier.weight(1f),
                            label = next?.let { "${it.label(books)} →" }
                                ?: stringResource(R.string.study_desk_next),
                            description = next?.let {
                                stringResource(R.string.study_desk_next_a11y, it.label(books))
                            } ?: stringResource(R.string.study_desk_no_next_a11y),
                            enabled = next != null
                        ) { openNeighbor(next) }
                    }
                }

                DeskCard {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            referenceLabel,
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            translationShort,
                            color = c.muted,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    if (verseText.isNotBlank()) {
                        Text(
                            verseText,
                            color = c.ink.copy(alpha = 0.82f),
                            fontFamily = ReadingFont,
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    }
                    val others = StudyDesk.otherWorksAtVerse(verseWorks, activeWorkId)
                    if (others.isNotEmpty()) {
                        Text(
                            stringResource(R.string.study_desk_also_here),
                            color = c.muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            others.forEach { other ->
                                DeskChip(
                                    label = StudyDesk.workName(other),
                                    description = stringResource(
                                        R.string.study_desk_other_work_a11y,
                                        StudyDesk.workName(other),
                                        referenceLabel
                                    ),
                                    active = false
                                ) { openWorkAt(other, book, chapter, verse) }
                            }
                        }
                    }
                }

                if (!dataLoaded) {
                    DeskCard {
                        Text(
                            stringResource(R.string.study_desk_loading_note),
                            color = c.muted,
                            fontSize = 12.sp
                        )
                    }
                } else if (entries.isEmpty()) {
                    val next = neighbors.next
                    val previous = neighbors.previous
                    DeskCard {
                        SectionLabel(stringResource(R.string.study_desk_no_note_here))
                        Text(
                            stringResource(
                                R.string.study_desk_no_note_work,
                                activeWork.shortName,
                                referenceLabel
                            ),
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(
                                if (next != null || previous != null) {
                                    R.string.study_desk_no_note_neighbors
                                } else {
                                    R.string.study_desk_no_note_work_body
                                }
                            ),
                            color = c.muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                        if (next != null) {
                            val label = next.label(books)
                            DeskButton(
                                label = stringResource(R.string.study_desk_next_note, label),
                                description = stringResource(
                                    R.string.study_desk_go_next_note_a11y,
                                    label
                                ),
                                primary = true
                            ) { openNeighbor(next) }
                        } else if (previous != null) {
                            val label = previous.label(books)
                            DeskButton(
                                label = stringResource(R.string.study_desk_previous_note, label),
                                description = stringResource(
                                    R.string.study_desk_go_previous_note_a11y,
                                    label
                                ),
                                primary = true
                            ) { openNeighbor(previous) }
                        }
                    }
                } else {
                    DeskCard {
                        entries.forEachIndexed { index, entry ->
                            if (index > 0) Spacer(Modifier.height(6.dp))
                            Text(
                                StudyDesk.rangeLabel(entry),
                                color = c.accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                entry.body,
                                color = c.ink.copy(alpha = 0.92f),
                                fontFamily = ReadingFont,
                                fontSize = 14.sp,
                                lineHeight = 21.sp
                            )
                        }
                    }
                }

                DeskCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SectionLabel(stringResource(R.string.study_desk_chapter_overview))
                            Text(
                                "$chapterLabel · " + pluralStringResource(
                                    R.plurals.study_desk_notes_count,
                                    chapterEntries.size,
                                    chapterEntries.size
                                ),
                                color = c.muted,
                                fontSize = 10.sp
                            )
                        }
                        DeskButton(
                            label = stringResource(
                                if (showOverview) {
                                    R.string.study_desk_hide_overview
                                } else {
                                    R.string.study_desk_show_overview
                                }
                            ),
                            description = stringResource(
                                if (showOverview) {
                                    R.string.study_desk_hide_overview_a11y
                                } else {
                                    R.string.study_desk_show_overview_a11y
                                },
                                chapterLabel
                            )
                        ) { showOverview = !showOverview }
                    }
                    if (showOverview) {
                        if (chapterEntries.isEmpty()) {
                            Text(
                                stringResource(
                                    R.string.study_desk_overview_empty,
                                    activeWork.shortName,
                                    chapterLabel
                                ),
                                color = c.muted,
                                fontSize = 12.sp
                            )
                        } else {
                            chapterEntries.forEach { entry ->
                                val entryReference = StudyDesk.referenceLabel(
                                    books, entry.book, entry.chapter, entry.verseStart
                                )
                                val entryDescription = stringResource(
                                    R.string.study_desk_open_entry_a11y,
                                    activeWork.shortName,
                                    entryReference
                                )
                                val isSelected = entry.verseStart == verse
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = StudyDesk.MIN_TARGET_DP.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) c.selection
                                            else c.surfaceAlt.copy(alpha = 0.55f)
                                        )
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = entryDescription
                                            selected = isSelected
                                        }
                                        .clickable(role = Role.Button) {
                                            verse = entry.verseStart
                                            showOverview = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        entryReference,
                                        color = c.accent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        StudyDesk.plainSnippet(entry.body, 150),
                                        color = c.muted,
                                        fontSize = 10.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    "${activeWork.attribution} ${activeWork.sourceUrl}".trim(),
                    color = c.muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            // Library last: what the reader typed or searched for comes
            // first, then the reading pane, then browsing.
            // Library: recently read + works grouped by era.
            if (recent.isNotEmpty()) {
                DeskCard {
                    SectionLabel(stringResource(R.string.study_desk_recently_read))
                    recent.forEach { item ->
                        val label = StudyDesk.recentLabel(books, item)
                        DeskListRow(
                            title = StudyDesk.workName(item.work),
                            subtitle = StudyDesk.referenceLabel(
                                books, item.book, item.chapter, item.verse
                            ),
                            description = stringResource(R.string.study_desk_open_recent_a11y, label),
                            selected = false
                        ) {
                            openWorkAt(item.work, item.book, item.chapter, item.verse)
                        }
                    }
                }
            }
            DeskCard {
                SectionLabel(stringResource(R.string.study_desk_library_label))
                StudyDesk.groupedWorks(works).forEach { group ->
                    Text(
                        eraLabel(group.era),
                        color = c.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    group.works.forEach { info ->
                        StudyWorkRow(
                            info = info,
                            count = workCounts[info.id],
                            selected = info.id == workId
                        ) {
                            if (info.id != workId) {
                                workId = info.id
                                searchResults = null
                            }
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun eraLabel(era: CommentaryEra): String = stringResource(
    when (era) {
        CommentaryEra.EARLY_CHURCH -> R.string.study_desk_era_early_church
        CommentaryEra.REFORMATION -> R.string.study_desk_era_reformation
        CommentaryEra.PURITANS -> R.string.study_desk_era_puritans
        CommentaryEra.EIGHTEENTH_NINETEENTH -> R.string.study_desk_era_18_19
        CommentaryEra.MODERN -> R.string.study_desk_era_modern
        CommentaryEra.OTHER -> R.string.study_desk_era_other
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudySearchResults(
    books: List<com.btaylor.emmaus.data.Book>,
    query: String,
    scopeLabel: String,
    results: List<CommentaryEntry>,
    onOpen: (CommentaryEntry) -> Unit,
    onClear: () -> Unit
) {
    val c = Emmaus.colors
    DeskCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.study_desk_search_results),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "“$query” $scopeLabel · " + pluralStringResource(
                        R.plurals.study_desk_matches,
                        results.size,
                        results.size
                    ),
                    color = c.muted,
                    fontSize = 10.sp
                )
            }
            DeskButton(
                label = stringResource(R.string.study_desk_back_to_reading),
                description = stringResource(R.string.study_desk_back_to_reading_a11y)
            ) { onClear() }
        }
        if (results.isEmpty()) {
            Text(
                stringResource(R.string.study_desk_no_matches),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.study_desk_no_matches_body, query),
                color = c.muted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        } else {
            results.forEach { entry ->
                val work = StudyDesk.work(entry.work)
                val label = StudyDesk.referenceLabel(
                    books, entry.book, entry.chapter, entry.verseStart
                )
                val description = stringResource(
                    R.string.study_desk_open_entry_a11y,
                    work.shortName,
                    label
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = StudyDesk.MIN_TARGET_DP.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceAlt.copy(alpha = 0.55f))
                        .semantics {
                            role = Role.Button
                            contentDescription = description
                        }
                        .clickable(role = Role.Button) { onOpen(entry) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            work.shortName,
                            color = c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(label, color = c.muted, fontSize = 10.sp)
                        Text(
                            StudyDesk.plainSnippet(entry.body, 220),
                            color = c.ink.copy(alpha = 0.9f),
                            fontFamily = ReadingFont,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyWorkRow(
    info: CommentaryWork,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    val notesText = count?.let {
        pluralStringResource(R.plurals.study_desk_notes_count, it, it)
    }
    val description = buildString {
        append("${info.title}, ${info.author}, ${info.dates}. ${info.about}")
        if (notesText != null) append(", $notesText")
    }
    val shape = RoundedCornerShape(10.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = StudyDesk.MIN_TARGET_DP.dp)
            .clip(shape)
            .background(if (selected) c.selection else c.surface)
            .border(0.6.dp, if (selected) c.accent.copy(alpha = 0.45f) else c.border, shape)
            .semantics {
                role = Role.Button
                contentDescription = description
                this.selected = selected
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            info.title,
            color = if (selected) c.accent else c.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text("${info.author} · ${info.dates}", color = c.muted, fontSize = 10.sp)
        Text(info.about, color = c.muted, fontSize = 10.sp, lineHeight = 15.sp)
        if (notesText != null) {
            Text(
                "$notesText · ${info.license}",
                color = c.muted.copy(alpha = 0.85f),
                fontSize = 9.5.sp
            )
        }
    }
}

@Composable
private fun DeskListRow(
    title: String,
    subtitle: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = StudyDesk.MIN_TARGET_DP.dp)
            .clip(shape)
            .background(if (selected) c.selection else c.surface)
            .border(0.6.dp, c.border, shape)
            .semantics {
                role = Role.Button
                contentDescription = description
                this.selected = selected
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun DeskButton(
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        modifier
            .heightIn(min = StudyDesk.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (primary && enabled) c.accent else c.surfaceAlt)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !enabled -> c.muted.copy(alpha = 0.6f)
                primary -> c.background
                else -> c.ink.copy(alpha = 0.9f)
            },
            fontSize = 12.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeskChip(
    label: String,
    description: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    val shape = RoundedCornerShape(99.dp)
    Box(
        Modifier
            .heightIn(min = StudyDesk.MIN_TARGET_DP.dp)
            .clip(shape)
            .background(if (active) c.selection else c.surfaceAlt)
            .border(0.6.dp, if (active) c.accent.copy(alpha = 0.5f) else c.border, shape)
            .semantics {
                role = Role.Button
                selected = active
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (active) c.accent else c.ink.copy(alpha = 0.9f),
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeskCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.6.dp, c.border, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun deskFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
