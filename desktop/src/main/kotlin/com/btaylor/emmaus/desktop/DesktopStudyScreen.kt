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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CommentaryGroup
import com.btaylor.emmaus.data.CommentaryWork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Study desk v1: the bundled commentary library grouped by era, a reading pane
 * with previous/next notes, a chapter overview, and search inside commentary.
 * Lives beside the reader and reads the same `commentaries` table.
 *
 * The logic behind grouping, work selection, neighbours, recent works and
 * snippets is in [DesktopCommentary] and [DesktopBible]; this file is layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopStudyScreen(
    bible: DesktopBible,
    store: DesktopUserStore,
    translationCode: String,
    initial: StudyRequest,
    onOpenReader: (Int, Int, Int) -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val scope = rememberCoroutineScope()

    var book by remember { mutableStateOf(initial.book) }
    var chapter by remember { mutableStateOf(initial.chapter) }
    var verse by remember { mutableStateOf(initial.verse) }
    var workId by remember { mutableStateOf<String?>(initial.work) }

    var availableWorks by remember { mutableStateOf<List<String>?>(null) }
    var workCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var recent by remember {
        mutableStateOf(DesktopCommentary.parseRecent(store.setting(DesktopCommentary.RECENT_SETTING)))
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
    var searchBusy by remember { mutableStateOf(false) }
    var showOverview by remember(workId, book, chapter) { mutableStateOf(false) }

    val parsedRef = remember(refInput, books) { DesktopReferenceParser.parse(refInput, books) }
    val referenceLabel = DesktopCommentary.referenceLabel(books, book, chapter, verse)
    val chapterLabel = DesktopCommentary.chapterLabel(books, book, chapter)
    val translationShort = bible.translation(translationCode)?.short ?: translationCode

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val works = bible.commentaryWorks()
            val counts = bible.commentaryWorkCounts()
            val covering = bible.commentary(book, chapter, verse).map { it.work }
            Triple(works, counts, covering)
        }
        availableWorks = loaded.first
        workCounts = loaded.second
        if (workId == null || workId !in loaded.first) {
            workId = DesktopCommentary.pickInitialWork(loaded.first, loaded.third, workId ?: initial.work)
        }
    }

    LaunchedEffect(workId, book, chapter, verse, translationCode) {
        val currentWork = workId ?: return@LaunchedEffect
        dataLoaded = false
        val loaded = withContext(Dispatchers.IO) {
            StudyLoad(
                entries = bible.commentaryForWork(currentWork, book, chapter, verse),
                chapterEntries = bible.commentaryChapterForWork(currentWork, book, chapter),
                neighbors = bible.commentaryNeighbors(currentWork, book, chapter, verse),
                verseWorks = bible.commentary(book, chapter, verse).map { it.work }.distinct(),
                verseText = bible.verseText(translationCode, book, chapter, verse) ?: ""
            )
        }
        entries = loaded.entries
        chapterEntries = loaded.chapterEntries
        neighbors = loaded.neighbors
        verseWorks = loaded.verseWorks
        verseText = loaded.verseText
        dataLoaded = true
        val updated = DesktopCommentary.addRecent(recent, currentWork, book, chapter, verse)
        if (updated != recent) {
            recent = updated
            withContext(Dispatchers.IO) {
                try {
                    store.setSetting(DesktopCommentary.RECENT_SETTING, DesktopCommentary.encodeRecent(updated))
                } catch (_: Exception) {
                    // A failed write leaves the previous recent list on disk.
                }
            }
        }
    }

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
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                bible.searchCommentary(query, limit = 40, work = if (thisWorkOnly) currentWork else null)
            }
            searchResults = found
            searchBusy = false
        }
    }

    val works = availableWorks
    val currentWork = workId?.let { DesktopCommentary.work(it) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.widthIn(max = 1100.dp).fillMaxWidth()) {
            Text(
                "Study desk",
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = DesktopType.title,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                "Commentaries beside the text. Choose a work, follow the notes, or search inside the library.",
                color = c.muted,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        // Jump by reference and find inside commentaries.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = refInput,
                    onValueChange = { refInput = it },
                    singleLine = true,
                    modifier = Modifier
                        .width(230.dp)
                        .semantics {
                            contentDescription = "Jump to a Bible reference"
                        }
                        .onPreviewKeyEvent { event ->
                            if (DesktopCommentary.shouldSubmitOnEnter(
                                    event.type == KeyEventType.KeyDown,
                                    event.key == Key.Enter
                                )
                            ) {
                                if (parsedRef != null) jumpToReference()
                                true
                            } else {
                                false
                            }
                        },
                    placeholder = { Text("Jump to John 3:16", fontSize = DesktopType.body) },
                    textStyle = TextStyle(fontSize = DesktopType.body, color = c.ink),
                    colors = studyFieldColors()
                )
                StudyDeskButton(
                    label = "Go",
                    description = if (parsedRef != null) {
                        "Jump to ${parsedRef.label(books)}"
                    } else {
                        "Jump to reference"
                    },
                    primary = true,
                    enabled = parsedRef != null
                ) { jumpToReference() }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    singleLine = true,
                    modifier = Modifier
                        .width(250.dp)
                        .semantics {
                            contentDescription = "Search inside commentaries"
                        }
                        .onPreviewKeyEvent { event ->
                            if (DesktopCommentary.shouldSubmitOnEnter(
                                    event.type == KeyEventType.KeyDown,
                                    event.key == Key.Enter
                                )
                            ) {
                                if (!searchBusy && searchInput.isNotBlank()) runSearch()
                                true
                            } else {
                                false
                            }
                        },
                    placeholder = { Text("Find in commentaries", fontSize = DesktopType.body) },
                    textStyle = TextStyle(fontSize = DesktopType.body, color = c.ink),
                    colors = studyFieldColors()
                )
                StudyToggleChip(
                    label = "This work",
                    selected = searchThisWorkOnly,
                    description = "Search only in the selected commentary work"
                ) { searchThisWorkOnly = true }
                StudyToggleChip(
                    label = "All works",
                    selected = !searchThisWorkOnly,
                    description = "Search in every commentary work"
                ) { searchThisWorkOnly = false }
                StudyDeskButton(
                    label = if (searchBusy) "Searching…" else "Search",
                    description = "Search commentaries",
                    primary = true,
                    enabled = !searchBusy && searchInput.isNotBlank()
                ) { runSearch() }
            }
        }

        if (works == null) {
            StudyCard {
                Text("Opening the commentary library…", color = c.muted, fontSize = DesktopType.body)
            }
            return@Column
        }
        if (works.isEmpty() || currentWork == null) {
            StudyCard {
                SectionLabel("Commentary library")
                Text(
                    "No commentaries in this library",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "This Bible library does not include any commentary text. Open another library or rebuild it with the commentary data.",
                    color = c.muted,
                    fontSize = DesktopType.body,
                    lineHeight = 22.sp
                )
            }
            return@Column
        }

        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Library pane: recently read + works grouped by era.
            Column(
                Modifier
                    .width(310.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (recent.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionLabel("Recently read")
                        recent.forEach { item ->
                            val label = DesktopCommentary.recentLabel(books, item)
                            StudyRow(
                                title = DesktopCommentary.workName(item.work),
                                subtitle = DesktopCommentary.referenceLabel(
                                    books, item.book, item.chapter, item.verse
                                ),
                                description = "Open $label in the Study desk",
                                selected = false,
                                onClick = {
                                    openWorkAt(item.work, item.book, item.chapter, item.verse)
                                }
                            )
                        }
                    }
                }
                val grouped: List<CommentaryGroup> = DesktopCommentary.groupedWorks(works)
                grouped.forEach { group ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionLabel(group.era.label)
                        group.works.forEach { info ->
                            StudyWorkRow(
                                info = info,
                                count = workCounts[info.id],
                                selected = info.id == workId,
                                onClick = {
                                    if (info.id != workId) {
                                        workId = info.id
                                        searchResults = null
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Reading / search pane.
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val results = searchResults
                if (results != null) {
                    SearchResultsPane(
                        books = books,
                        query = searchedQuery,
                        scopeLabel = if (searchedThisWorkOnly) {
                            "in ${DesktopCommentary.workName(workId ?: "")}"
                        } else {
                            "in all works"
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
                    // Work header + reference + neighbours.
                    StudyCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    currentWork.title,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${currentWork.author} · ${currentWork.dates} · ${currentWork.license}",
                                    color = c.muted,
                                    fontSize = DesktopType.caption,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Text(
                                    currentWork.about,
                                    color = c.muted,
                                    fontSize = DesktopType.caption,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            StudyDeskButton(
                                label = "Open in reader",
                                description = "Open $referenceLabel in the reader",
                                primary = false
                            ) { onOpenReader(book, chapter, verse) }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudyDeskButton(
                                label = neighbors.previous?.let { "← ${it.label(books)}" } ?: "← Previous",
                                description = neighbors.previous?.let {
                                    "Previous note at ${it.label(books)}"
                                } ?: "No previous note in this work",
                                enabled = neighbors.previous != null
                            ) { openNeighbor(neighbors.previous) }
                            StudyDeskButton(
                                label = neighbors.next?.let { "${it.label(books)} →" } ?: "Next →",
                                description = neighbors.next?.let {
                                    "Next note at ${it.label(books)}"
                                } ?: "No next note in this work",
                                enabled = neighbors.next != null
                            ) { openNeighbor(neighbors.next) }
                        }
                    }

                    StudyCard {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                referenceLabel,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                translationShort,
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        if (verseText.isNotBlank()) {
                            Text(
                                verseText,
                                color = c.ink.copy(alpha = 0.82f),
                                fontFamily = ReadingFont,
                                fontSize = 15.5.sp,
                                lineHeight = 23.sp
                            )
                        }
                        val others = DesktopCommentary.sortWorks(verseWorks.filter { it != workId })
                        if (others.isNotEmpty()) {
                            Text(
                                "Also at this verse",
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                others.forEach { other ->
                                    StudyToggleChip(
                                        label = DesktopCommentary.workName(other),
                                        selected = false,
                                        description = "Show ${DesktopCommentary.workName(other)} at $referenceLabel"
                                    ) { openWorkAt(other, book, chapter, verse) }
                                }
                            }
                        }
                    }

                    if (!dataLoaded) {
                        StudyCard {
                            Text("Loading the note…", color = c.muted, fontSize = DesktopType.body)
                        }
                    } else if (entries.isEmpty()) {
                        StudyCard {
                            SectionLabel("No note here")
                            Text(
                                "${currentWork.shortName} has no note on $referenceLabel.",
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (neighbors.next != null || neighbors.previous != null) {
                                    "Use Previous or Next to reach the nearest note, or choose another work at this verse."
                                } else {
                                    "This work has no notes in this part of the Bible. Choose another work from the library."
                                },
                                color = c.muted,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (neighbors.next != null) {
                                    StudyDeskButton(
                                        label = "Next note · ${neighbors.next!!.label(books)}",
                                        description = "Go to the next note at ${neighbors.next!!.label(books)}",
                                        primary = true
                                    ) { openNeighbor(neighbors.next) }
                                } else if (neighbors.previous != null) {
                                    StudyDeskButton(
                                        label = "Previous note · ${neighbors.previous!!.label(books)}",
                                        description = "Go to the previous note at ${neighbors.previous!!.label(books)}",
                                        primary = true
                                    ) { openNeighbor(neighbors.previous) }
                                }
                            }
                        }
                    } else {
                        StudyCard {
                            entries.forEachIndexed { index, entry ->
                                if (index > 0) {
                                    Spacer(Modifier.heightIn(min = 4.dp))
                                }
                                Text(
                                    DesktopCommentary.rangeLabel(entry),
                                    color = c.accent,
                                    fontSize = DesktopType.caption,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    entry.body,
                                    color = c.ink.copy(alpha = 0.92f),
                                    fontFamily = ReadingFont,
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }

                    // Chapter overview for the selected work.
                    StudyCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                SectionLabel("Chapter overview")
                                Text(
                                    "$chapterLabel · ${chapterEntries.size} " +
                                        if (chapterEntries.size == 1) "note" else "notes",
                                    color = c.muted,
                                    fontSize = DesktopType.caption
                                )
                            }
                            StudyDeskButton(
                                label = if (showOverview) "Hide overview" else "Show overview",
                                description = if (showOverview) {
                                    "Hide the chapter overview for $chapterLabel"
                                } else {
                                    "Show the chapter overview for $chapterLabel"
                                }
                            ) { showOverview = !showOverview }
                        }
                        if (showOverview) {
                            if (chapterEntries.isEmpty()) {
                                Text(
                                    "${currentWork.shortName} has no notes in $chapterLabel.",
                                    color = c.muted,
                                    fontSize = DesktopType.body
                                )
                            } else {
                                chapterEntries.forEach { entry ->
                                    val label = DesktopCommentary.rangeLabel(entry)
                                    val description = "Open ${currentWork.shortName} at $chapterLabel:$label"
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
                                            .clip(RoundedCornerShape(DesktopMetrics.rowRadius))
                                            .background(
                                                if (entry.verseStart == verse) c.selection else c.surfaceAlt.copy(alpha = 0.55f)
                                            )
                                            .controlFocusRing(RoundedCornerShape(DesktopMetrics.rowRadius))
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = description
                                                selected = entry.verseStart == verse
                                            }
                                            .clickable(role = Role.Button) {
                                                verse = entry.verseStart
                                                showOverview = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            DesktopCommentary.referenceLabel(
                                                books, entry.book, entry.chapter, entry.verseStart
                                            ),
                                            color = c.accent,
                                            fontSize = DesktopType.caption,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            DesktopCommentary.plainSnippet(entry.body, 150),
                                            color = c.muted,
                                            fontSize = DesktopType.caption,
                                            lineHeight = 18.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        "${currentWork.attribution} ${currentWork.sourceUrl}".trim(),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

private data class StudyLoad(
    val entries: List<CommentaryEntry>,
    val chapterEntries: List<CommentaryEntry>,
    val neighbors: CommentaryNeighbors,
    val verseWorks: List<String>,
    val verseText: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultsPane(
    books: List<com.btaylor.emmaus.data.Book>,
    query: String,
    scopeLabel: String,
    results: List<CommentaryEntry>,
    onOpen: (CommentaryEntry) -> Unit,
    onClear: () -> Unit
) {
    val c = Emmaus.colors
    StudyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Search results",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "“$query” $scopeLabel · ${results.size} " + if (results.size == 1) "match" else "matches",
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
            }
            StudyDeskButton(label = "Back to reading", description = "Back to the reading pane") { onClear() }
        }
        if (results.isEmpty()) {
            Text(
                "No matches",
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "None of the bundled commentaries mention “$query”. Try fewer words, or search all works instead of just this one.",
                color = c.muted,
                fontSize = DesktopType.body,
                lineHeight = 22.sp
            )
        } else {
            results.forEach { entry ->
                val work = DesktopCommentary.work(entry.work)
                val label = DesktopCommentary.referenceLabel(books, entry.book, entry.chapter, entry.verseStart)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
                        .clip(RoundedCornerShape(DesktopMetrics.rowRadius))
                        .background(c.surfaceAlt.copy(alpha = 0.55f))
                        .controlFocusRing(RoundedCornerShape(DesktopMetrics.rowRadius))
                        .semantics {
                            role = Role.Button
                            contentDescription = "Open ${work.shortName} at $label"
                        }
                        .clickable(role = Role.Button) { onOpen(entry) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            work.shortName,
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            label,
                            color = c.muted,
                            fontSize = DesktopType.caption
                        )
                        Text(
                            DesktopCommentary.plainSnippet(entry.body, 220),
                            color = c.ink.copy(alpha = 0.9f),
                            fontFamily = ReadingFont,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp)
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
    val description = buildString {
        append("${info.title}, ${info.author}, ${info.dates}. ${info.about}")
        if (count != null) append(", $count notes")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(DesktopMetrics.rowRadius))
            .background(if (selected) c.selection else c.surface)
            .border(0.7.dp, if (selected) c.accent.copy(alpha = 0.45f) else c.border, RoundedCornerShape(DesktopMetrics.rowRadius))
            .controlFocusRing(RoundedCornerShape(DesktopMetrics.rowRadius))
            .semantics {
                role = Role.Button
                contentDescription = description
                this.selected = selected
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            info.title,
            color = if (selected) c.accent else c.ink,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "${info.author} · ${info.dates}",
            color = c.muted,
            fontSize = DesktopType.caption
        )
        Text(
            info.about,
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 17.sp
        )
        if (count != null) {
            Text(
                "$count notes · ${info.license}",
                color = c.muted.copy(alpha = 0.85f),
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun StudyRow(
    title: String,
    subtitle: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(DesktopMetrics.rowRadius))
            .background(if (selected) c.selection else c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.rowRadius))
            .controlFocusRing(RoundedCornerShape(DesktopMetrics.rowRadius))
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
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, fontSize = DesktopType.label, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.muted, fontSize = DesktopType.caption)
        }
    }
}

@Composable
internal fun StudyDeskButton(
    label: String,
    description: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (primary && enabled) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !enabled -> c.muted.copy(alpha = 0.6f)
                primary -> c.background
                else -> c.ink.copy(alpha = 0.9f)
            },
            fontSize = DesktopType.label,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun StudyToggleChip(
    label: String,
    selected: Boolean,
    description: String,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (selected) c.selection else c.surfaceAlt)
            .border(0.7.dp, if (selected) c.accent.copy(alpha = 0.5f) else c.border, RoundedCornerShape(99.dp))
            .controlFocusRing()
            .semantics {
                role = Role.Tab
                this.selected = selected
                contentDescription = description
            }
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) c.accent else c.ink.copy(alpha = 0.9f),
            fontSize = DesktopType.label,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun StudyCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun studyFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
