package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.TopicEntry
import com.btaylor.emmaus.data.Translation
import com.btaylor.emmaus.data.TrailLocation
import java.io.File

private enum class DesktopScreen(val title: String) {
    HOME("Home"), READ("Read"), SEARCH("Search"), JOURNEY("Journey"), FOLLOW("Follow"),
    DICTIONARY("Dictionary"), TOPICS("Topics"),
    PLANS("Reading plans"), SERMONS("Sermons"), NOTES("Notes")
}

@Composable
fun DesktopApp(dbPath: String? = null) {
    val resolution = remember(dbPath) { DesktopLibrary.resolve(dbPath, System.getenv("EMMAUS_DB")) }
    var libraryPath by remember { mutableStateOf(resolution.existing?.path) }
    val activePath = libraryPath
    if (activePath == null) {
        val target = remember { DesktopLibrary.standardTarget(File(System.getProperty("user.home"))) }
        DesktopFirstRunScreen(
            explicitPath = resolution.explicit?.path,
            target = target,
            onLibraryReady = { libraryPath = it }
        )
    } else {
        DesktopMain(activePath)
    }
}

@Composable
private fun DesktopMain(dbPath: String) {
    val bible = remember(dbPath) { DesktopBible(dbPath) }
    val store = remember { DesktopUserStore() }
    DisposableEffect(Unit) { onDispose { bible.close() } }
    LaunchedEffect(Unit) {
        store.updateBooks(bible.books)
        store.refreshMilestones(bible.books)
    }

    var screen by remember { mutableStateOf(DesktopScreen.HOME) }
    var translationCode by remember { mutableStateOf("BSB") }
    var bookId by remember { mutableStateOf(43) }
    var chapter by remember { mutableStateOf(1) }
    var data by remember { mutableStateOf<ChapterData?>(null) }
    var selectedVerse by remember { mutableStateOf<Int?>(null) }
    var panelScale by remember { mutableStateOf(1f) }

    LaunchedEffect(translationCode, bookId, chapter) {
        val loaded = bible.chapter(translationCode, bookId, chapter)
        data = loaded
        selectedVerse = null
        if (loaded != null && loaded.verses.isNotEmpty()) {
            store.updateBooks(bible.books)
            store.recordTranslationUse(translationCode)
            store.recordRead(bookId, chapter)
        }
    }

    fun open(book: Int, ch: Int, verse: Int? = null) {
        bookId = book
        chapter = ch
        selectedVerse = verse
        screen = DesktopScreen.READ
    }

    DesktopTheme {
        val c = Emmaus.colors
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize().background(c.background)) {
                Sidebar(screen) { screen = it }
                Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (screen) {
                        DesktopScreen.HOME -> DesktopHomeScreen(
                            store = store,
                            bible = bible,
                            onContinue = { b, ch -> open(b, ch, null) },
                            onOpenJourney = { screen = DesktopScreen.JOURNEY },
                            onOpenFollow = { screen = DesktopScreen.FOLLOW }
                        )
                        DesktopScreen.JOURNEY -> DesktopJourneyScreen(store, bible) {
                            screen = DesktopScreen.HOME
                        }
                        DesktopScreen.FOLLOW -> DesktopFollowScreen(
                            store = store,
                            bible = bible,
                            currentBook = bookId,
                            currentChapter = chapter,
                            onOpen = { b, ch, v -> open(b, ch, v) },
                            onBack = { screen = DesktopScreen.HOME }
                        )
                        DesktopScreen.READ -> Reader(
                            bible = bible,
                            translationCode = translationCode,
                            onTranslation = { translationCode = it },
                            bookId = bookId,
                            chapter = chapter,
                            data = data,
                            selectedVerse = selectedVerse,
                            panelScale = panelScale,
                            onPanelScale = { panelScale = (panelScale + it).coerceIn(0.85f, 1.5f) },
                            onSelectVerse = { selectedVerse = it },
                            onOpen = { b, ch, v -> open(b, ch, v) },
                            onFollow = { b, ch, v ->
                                store.followLocation(TrailLocation(b, ch, v))
                                store.refreshMilestones(bible.books)
                            },
                            onBook = { bookId = it; chapter = 1 },
                            onChapter = { chapter = it }
                        )
                        DesktopScreen.SEARCH -> SearchScreen(bible, translationCode) { b, ch, v ->
                            open(b, ch, v)
                        }
                        DesktopScreen.DICTIONARY -> DictionaryScreen(bible)
                        DesktopScreen.TOPICS -> TopicsScreen(bible)
                        else -> ComingSoon(screen.title)
                    }
                }
            }
            store.celebrationQueue.firstOrNull()?.let { milestone ->
                DesktopMilestoneCelebration(milestone) { store.dismissCelebration() }
            }
        }
    }
}

@Composable
private fun Sidebar(current: DesktopScreen, onPick: (DesktopScreen) -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .width(196.dp)
            .fillMaxHeight()
            .background(c.surfaceAlt)
            .padding(horizontal = 10.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text("Emmaus", color = c.ink, fontFamily = ReadingFont, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp))
        Text("Scripture, opened.", color = c.muted, fontSize = 9.5.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
        Spacer(Modifier.height(14.dp))
        DesktopScreen.entries.forEach { item ->
            val active = item == current
            Text(
                item.title,
                color = if (active) c.background else c.ink.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) c.accent else Color.Transparent)
                    .clickable { onPick(item) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        Text("1.0.2 · Linux preview", color = c.muted, fontSize = 9.sp, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun Reader(
    bible: DesktopBible,
    translationCode: String,
    onTranslation: (String) -> Unit,
    bookId: Int,
    chapter: Int,
    data: ChapterData?,
    selectedVerse: Int?,
    panelScale: Float,
    onPanelScale: (Float) -> Unit,
    onSelectVerse: (Int?) -> Unit,
    onOpen: (Int, Int, Int?) -> Unit,
    onFollow: (Int, Int, Int?) -> Unit,
    onBook: (Int) -> Unit,
    onChapter: (Int) -> Unit
) {
    val c = Emmaus.colors
    var bookMenu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf(false) }
    var translationMenu by remember { mutableStateOf(false) }
    val book = bible.book(bookId)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Text(
                    book?.name ?: "Book",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { bookMenu = true }.padding(4.dp)
                )
                DropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                    bible.books.forEach { b ->
                        DropdownMenuItem(
                            text = { Text("${b.name}", fontSize = 12.sp) },
                            onClick = { bookMenu = false; onBook(b.id) }
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Box {
                Text(
                    "Chapter $chapter",
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { chapterMenu = true }.padding(6.dp)
                )
                DropdownMenu(expanded = chapterMenu, onDismissRequest = { chapterMenu = false }) {
                    (1..(book?.chapters ?: 1)).forEach { n ->
                        DropdownMenuItem(text = { Text("Chapter $n", fontSize = 12.sp) }, onClick = { chapterMenu = false; onChapter(n) })
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Box {
                Text(
                    bible.translation(translationCode)?.short ?: translationCode,
                    color = c.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .clickable { translationMenu = true }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
                DropdownMenu(expanded = translationMenu, onDismissRequest = { translationMenu = false }) {
                    bible.translations.forEach { tr ->
                        DropdownMenuItem(
                            text = { Text("${tr.short} — ${tr.name}", fontSize = 12.sp) },
                            onClick = { translationMenu = false; onTranslation(tr.code) }
                        )
                    }
                }
            }
            IconButton(onClick = { if (chapter > 1) onChapter(chapter - 1) else if (bookId > 1) onOpen(bookId - 1, bible.book(bookId - 1)?.chapters ?: 1, null) }) {
                Text("‹", color = c.muted, fontSize = 22.sp)
            }
            IconButton(onClick = { if (chapter < (book?.chapters ?: 1)) onChapter(chapter + 1) else if (bookId < 66) onOpen(bookId + 1, 1, null) }) {
                Text("›", color = c.muted, fontSize = 22.sp)
            }
        }
        HorizontalDivider(color = c.border.copy(alpha = 0.7f))
        Row(Modifier.fillMaxSize()) {
            if (data == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("This chapter is not available in ${bible.translation(translationCode)?.short}.", color = c.muted, fontSize = 13.sp)
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight().padding(horizontal = 34.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item {
                        Column(Modifier.padding(bottom = 14.dp)) {
                            Text(
                                listOfNotNull(book?.genre?.takeIf { it.isNotBlank() }?.uppercase(), if (book?.testament == "OT") "OLD TESTAMENT" else "NEW TESTAMENT").joinToString("  ·  "),
                                color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.3.sp
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(book?.name ?: "", color = c.ink, fontFamily = ReadingFont, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(10.dp))
                                Text("$chapter", color = c.accent.copy(alpha = 0.85f), fontFamily = ReadingFont, fontSize = 38.sp, fontWeight = FontWeight.Light)
                            }
                            HorizontalDivider(color = c.accent.copy(alpha = 0.25f), modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    items(data.verses, key = { it.number }) { verse ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selectedVerse == verse.number) c.selection else Color.Transparent)
                                .clickable { onSelectVerse(if (selectedVerse == verse.number) null else verse.number) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "${verse.number}",
                                color = c.accent.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(24.dp).padding(top = 4.dp)
                            )
                            Text(
                                verse.text,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 17.sp,
                                lineHeight = 27.sp
                            )
                        }
                    }
                }
                if (selectedVerse != null) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
                    StudyPanel(
                        bible = bible,
                        translationCode = translationCode,
                        bookId = bookId,
                        chapter = chapter,
                        verse = selectedVerse,
                        panelScale = panelScale,
                        onPanelScale = onPanelScale,
                        onOpen = onOpen,
                        onFollow = onFollow,
                        onClose = { onSelectVerse(null) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyPanel(
    bible: DesktopBible,
    translationCode: String,
    bookId: Int,
    chapter: Int,
    verse: Int,
    panelScale: Float,
    onPanelScale: (Float) -> Unit,
    onOpen: (Int, Int, Int?) -> Unit,
    onFollow: (Int, Int, Int?) -> Unit,
    onClose: () -> Unit
) {
    val c = Emmaus.colors
    val density = LocalDensity.current
    val crossRefs = remember(bookId, chapter, verse) { bible.crossReferences(bookId, chapter, verse, 18) }
    val commentary = remember(bookId, chapter, verse) { bible.commentary(bookId, chapter, verse) }
    val interlinear = remember(bookId, chapter, verse) { bible.interlinear(bookId, chapter, verse) }
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * panelScale)
    ) {
    Column(
        Modifier.width(380.dp).fillMaxHeight().background(c.surface).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${bible.book(bookId)?.name ?: ""} $chapter:$verse",
                    color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold
                )
                Text(
                    bible.verseText(translationCode, bookId, chapter, verse) ?: "",
                    color = c.muted, fontFamily = ReadingFont, fontSize = 11.5.sp, lineHeight = 16.sp
                )
            }
            Text("A−", color = c.muted, fontSize = 10.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onPanelScale(-0.1f) }.padding(4.dp))
            Text("A+", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onPanelScale(0.1f) }.padding(4.dp))
            Text("Close", color = c.muted, fontSize = 10.5.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClose).padding(5.dp))
        }
        if (crossRefs.isNotEmpty()) {
            SectionLabel("Cross references")
            crossRefs.forEach { ref ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surfaceAlt.copy(alpha = 0.55f))
                        .clickable {
                            onFollow(ref.toBook, ref.toChapter, ref.toVerseStart)
                            onOpen(ref.toBook, ref.toChapter, ref.toVerseStart)
                        }
                        .padding(9.dp)
                ) {
                    Text(
                        "${bible.book(ref.toBook)?.name ?: ""} ${ref.toChapter}:${ref.toVerseStart}",
                        color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (ref.preview.isNotBlank()) {
                        Text(ref.preview, color = c.muted, fontFamily = ReadingFont, fontSize = 10.5.sp, maxLines = 2)
                    }
                }
            }
        }
        if (commentary.isNotEmpty()) {
            SectionLabel("Commentary")
            commentary.groupBy { it.work }.forEach { (work, entries) ->
                Text(work.replace("-", " "), color = c.muted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                entries.take(2).forEach { entry ->
                    Text(entry.body, color = c.ink.copy(alpha = 0.9f), fontFamily = ReadingFont, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }
        if (interlinear.isNotEmpty()) {
            SectionLabel(if (interlinear.first().isHebrew) "Hebrew" else "Greek")
            interlinear.forEach { word ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(word.text, color = c.ink, fontFamily = ReadingFont, fontSize = if (word.isHebrew) 18.sp else 14.sp, modifier = Modifier.width(84.dp))
                    Column(Modifier.weight(1f)) {
                        Text(word.translit, color = c.accent.copy(alpha = 0.85f), fontFamily = ReadingFont, fontSize = 10.5.sp, fontStyle = FontStyle.Italic)
                        Text(word.gloss, color = c.muted, fontSize = 10.sp)
                    }
                    Text(word.strongs, color = c.accent, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(30.dp))
    }
    }
}

@Composable
private fun SearchScreen(bible: DesktopBible, translationCode: String, onOpen: (Int, Int, Int) -> Unit) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }

    LaunchedEffect(query, translationCode) {
        if (query.isBlank()) {
            results = emptyList(); searched = false
        } else {
            results = bible.search(query, translationCode)
            searched = true
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("Search", color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
        Text("Every word of the offline library", color = c.muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Word, phrase, or reference…", fontSize = 13.sp) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surface,
                focusedIndicatorColor = c.accent,
                unfocusedIndicatorColor = c.border
            )
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (searched) "${results.size} results in ${bible.translation(translationCode)?.short}" else "Searching ${bible.translation(translationCode)?.short}",
            color = c.muted, fontSize = 9.5.sp
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(results, key = { "${it.book}-${it.chapter}-${it.verse}" }) { hit ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surface)
                        .clickable { onOpen(hit.book, hit.chapter, hit.verse) }
                        .padding(11.dp)
                ) {
                    Text(
                        "${bible.book(hit.book)?.name ?: ""} ${hit.chapter}:${hit.verse}",
                        color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        highlightSnippet(hit.snippet, c.accent),
                        color = c.ink.copy(alpha = 0.9f), fontFamily = ReadingFont, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3
                    )
                }
            }
        }
    }
}

private fun highlightSnippet(snippet: String, accent: Color): AnnotatedString = buildAnnotatedString {
    var rest = snippet
    while (rest.isNotEmpty()) {
        val open = rest.indexOf('⟦')
        if (open < 0) { append(rest); break }
        append(rest.substring(0, open))
        val after = rest.substring(open + 1)
        val close = after.indexOf('⟧')
        if (close < 0) { append(after); break }
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)) {
            append(after.substring(0, close))
        }
        rest = after.substring(close + 1)
    }
}

@Composable
private fun DictionaryScreen(bible: DesktopBible) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    var source by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<DictionaryEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<DictionaryEntry?>(null) }
    val sources = remember { bible.dictionarySources() }

    LaunchedEffect(query, source) {
        entries = bible.dictionarySearch(query, source)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("Dictionary", color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
        Text("Easton, Smith and Hitchcock", color = c.muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Word or subject…", fontSize = 13.sp) }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                focusedIndicatorColor = c.accent, unfocusedIndicatorColor = c.border
            )
        )
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("All", source == null) { source = null }
            sources.forEach { name -> Chip(name, source == name) { source = name } }
        }
        Text("${entries.size} entries", color = c.muted, fontSize = 9.5.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(entries, key = { it.id }) { entry ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surface)
                        .clickable { selected = entry }.padding(11.dp)
                ) {
                    Row {
                        Text(entry.headword, color = c.ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(entry.source, color = c.muted, fontSize = 8.5.sp)
                    }
                    Text(entry.body, color = c.muted, fontSize = 11.sp, maxLines = 2)
                }
            }
        }
    }
    selected?.let { entry ->
        Dialog(onDismissRequest = { selected = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(18.dp)) {
                Row {
                    Text(entry.headword, color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("Close", color = c.accent, fontSize = 11.sp, modifier = Modifier.clickable { selected = null }.padding(5.dp))
                }
                Text(entry.body, color = c.ink.copy(alpha = 0.92f), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.verticalScroll(rememberScrollState()))
            }
        }
    }
}

@Composable
private fun TopicsScreen(bible: DesktopBible) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    val sections = remember { bible.topicSections() }
    var section by remember { mutableStateOf(sections.firstOrNull() ?: "") }
    var entries by remember { mutableStateOf<List<TopicEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<TopicEntry?>(null) }

    LaunchedEffect(query, section) {
        entries = if (query.isBlank()) bible.topics(section) else bible.topicSearch(query)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text("Topics", color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
        Text("Nave's Topical Bible", color = c.muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Subject or word…", fontSize = 13.sp) }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                focusedIndicatorColor = c.accent, unfocusedIndicatorColor = c.border
            )
        )
        if (query.isBlank()) {
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sections.forEach { name -> Chip(name, section == name) { section = name } }
            }
        }
        Text("${entries.size} subjects", color = c.muted, fontSize = 9.5.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(entries, key = { it.id }) { entry ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surface)
                        .clickable { selected = entry }.padding(11.dp)
                ) {
                    Text(entry.subject, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(entry.entry.replace("\n", " "), color = c.muted, fontSize = 11.sp, maxLines = 2)
                }
            }
        }
    }
    selected?.let { entry ->
        Dialog(onDismissRequest = { selected = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(18.dp)) {
                Row {
                    Text(entry.subject, color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("Close", color = c.accent, fontSize = 11.sp, modifier = Modifier.clickable { selected = null }.padding(5.dp))
                }
                Text(entry.entry, color = c.ink.copy(alpha = 0.92f), fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.verticalScroll(rememberScrollState()))
            }
        }
    }
}

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (active) c.background else c.muted,
        fontSize = 10.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (active) c.accent else c.surface)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun ComingSoon(title: String) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(title, color = c.ink, fontFamily = ReadingFont, fontSize = 24.sp)
        Text("Coming to the Linux build next.", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
