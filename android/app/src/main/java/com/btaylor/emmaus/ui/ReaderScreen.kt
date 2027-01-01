package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyListState
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.Token
import com.btaylor.emmaus.data.Verse
import com.btaylor.emmaus.data.WordRun
import com.btaylor.emmaus.data.WordRuns

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(vm: AppViewModel, listState: LazyListState) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxSize().background(c.background)) {
        ReaderTopBar(vm)
        when {
            vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.accent)
            }
            vm.chapterData == null -> Box(Modifier.fillMaxSize().padding(30.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (vm.needsPack(vm.translationCode)) {
                        Text(
                            stringResource(R.string.reader_not_installed, vm.activeTranslation.short),
                            color = c.ink,
                            fontFamily = ReadingFont,
                            fontSize = 22.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.reader_not_installed_body),
                            color = c.muted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(onClick = { vm.screen = Screen.PACKS }) {
                            Text(stringResource(R.string.library_packs_title))
                        }
                    } else {
                        Text(stringResource(R.string.reader_chapter_unavailable), color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(vm.error ?: stringResource(R.string.reader_chapter_unavailable_body), color = c.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                    }
                    OutlinedButton(onClick = { vm.changeTranslation("KJV") }) { Text(stringResource(R.string.reader_open_kjv)) }
                }
            }
            else -> {
                val data = vm.chapterData!!
                val wide = LocalConfiguration.current.screenWidthDp >= 720
                val layoutDirection = LocalLayoutDirection.current
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = if (wide) 40.dp else 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    // Taps that miss a verse (the gaps and the space below) clear the selection.
                    // Horizontal swipe changes chapter: swipe left for next,
                    // right for previous (mirrored in RTL). Each chapter
                    // restores its exact saved position, so swiping back and
                    // forth returns to precisely where the reader left off.
                    modifier = Modifier.fillMaxSize().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { vm.clearSelection() }
                        .pointerInput(vm.bookId, vm.chapter, layoutDirection) {
                            val threshold = 72.dp.toPx()
                            var total = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { total = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    total += dragAmount
                                    if (kotlin.math.abs(total) > threshold) change.consume()
                                },
                                onDragEnd = {
                                    val rtl = layoutDirection == LayoutDirection.Rtl
                                    when {
                                        total < -threshold -> if (rtl) vm.previousChapter() else vm.nextChapter()
                                        total > threshold -> if (rtl) vm.nextChapter() else vm.previousChapter()
                                    }
                                    total = 0f
                                },
                                onDragCancel = { total = 0f }
                            )
                        }
                ) {
                    item(key = "heading") { ChapterHeading(vm) }
                    items(data.verses, key = { "${data.book}-${data.chapter}-${it.number}" }) { verse ->
                        VerseRow(
                            vm = vm,
                            verse = verse,
                            selected = vm.selectedVerse == verse.number,
                            highlight = vm.highlight(verse.number),
                            bookmarked = vm.isBookmarked(verse.number),
                            hasNote = vm.note(verse.number).isNotBlank(),
                            speaking = vm.tts.currentVerse == verse.number,
                            // Tap a verse: study panel for that verse.
                            // Long-press a word: deliberate word selection.
                            onSelect = { vm.selectVerse(verse.number) },
                            onWord = { run ->
                                vm.selectedVerse = verse.number
                                if (run.strongs.isEmpty()) vm.lookupWord(run.text)
                                else vm.selectWord(verse.number, run)
                            },
                            parallel = vm.parallelVerses[verse.number],
                            glosses = vm.chapterGlosses[verse.number].orEmpty()
                        )
                    }
                    item(key = "footer") { ChapterFooter(vm) }
                }
            }
        }
    }
}

@Composable
private fun ReaderTopBar(vm: AppViewModel) {
    val c = Emmaus.colors
    var translationMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier.weight(1f).clickable { vm.bookPickerOpen = true }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        vm.activeBook?.name ?: stringResource(R.string.app_name),
                        color = c.ink,
                        fontSize = 19.sp,
                        fontFamily = ReadingFont,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.reader_go_to_book),
                        tint = c.muted,
                        modifier = Modifier.width(18.dp)
                    )
                }
                Text(
                    stringResource(R.string.reader_chapter_summary, vm.chapter, vm.activeTranslation.short),
                    color = c.muted,
                    fontSize = 10.sp,
                    modifier = Modifier.clickable { vm.bookPickerOpen = true }
                )
            }
            Box {
                Text(
                    vm.activeTranslation.short,
                    color = c.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .clickable { translationMenu = true }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
                DropdownMenu(expanded = translationMenu, onDismissRequest = { translationMenu = false }) {
                    vm.bible.translations.forEach { tr ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (vm.needsPack(tr.code)) {
                                            R.string.reader_translation_entry_not_installed
                                        } else {
                                            R.string.reader_translation_entry
                                        },
                                        tr.short,
                                        tr.name
                                    ),
                                    fontSize = 12.sp
                                )
                            },
                            onClick = {
                                translationMenu = false
                                vm.changeTranslation(tr.code)
                            }
                        )
                    }
                }
            }
            IconButton(onClick = { vm.screen = Screen.SEARCH }) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.app_tab_search), tint = c.muted)
            }
            IconButton(onClick = { vm.toggleSpeech() }) {
                Icon(
                    if (vm.tts.speaking) Icons.Outlined.StopCircle else Icons.Outlined.Headphones,
                    contentDescription = stringResource(R.string.common_action_read_aloud),
                    tint = if (vm.tts.speaking) c.accent else c.muted
                )
            }
            IconButton(onClick = { vm.settingsOpen = true }) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings_title), tint = c.muted)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { vm.goBackInHistory() },
                enabled = vm.canGoBackInHistory,
                modifier = Modifier.width(30.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.common_action_back),
                    tint = if (vm.canGoBackInHistory) c.muted else c.muted.copy(alpha = 0.3f)
                )
            }
            IconButton(
                onClick = { vm.goForwardInHistory() },
                enabled = vm.canGoForwardInHistory,
                modifier = Modifier.width(30.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = stringResource(R.string.reader_forward),
                    tint = if (vm.canGoForwardInHistory) c.muted else c.muted.copy(alpha = 0.3f)
                )
            }
            Text(
                stringResource(
                    if (vm.activeTranslation.hasStrongs) R.string.reader_tap_hint_strongs
                    else R.string.reader_tap_hint
                ),
                color = c.muted.copy(alpha = 0.85f),
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = { vm.previousChapter() }, modifier = Modifier.width(34.dp)) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(R.string.reader_previous), tint = c.muted)
            }
            IconButton(onClick = { vm.nextChapter() }, modifier = Modifier.width(34.dp)) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.reader_next), tint = c.muted)
            }
        }
    }
}

@Composable
private fun ChapterHeading(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(Modifier.padding(bottom = 12.dp)) {
        val testament = stringResource(
            if (vm.activeBook?.testament == "OT") R.string.testament_old else R.string.testament_new
        ).uppercase()
        Text(
            listOfNotNull(
                vm.activeBook?.genre?.takeIf { it.isNotBlank() }?.uppercase(),
                testament
            ).joinToString("  ·  "),
            color = c.accent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.3.sp
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                vm.activeBook?.name ?: "",
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 32.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "${vm.chapter}",
                color = c.accent.copy(alpha = 0.85f),
                fontFamily = ReadingFont,
                fontSize = 38.sp,
                fontWeight = FontWeight.Light
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(c.accent.copy(alpha = 0.55f), c.accent.copy(alpha = 0.02f))
                    )
                )
        )
        // Chapter guide for the chapter on screen, where a reader wants it.
        Text(
            stringResource(R.string.reader_chapter_guide),
            color = c.accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(50))
                .background(c.accent.copy(alpha = 0.10f))
                .clickable { vm.openChapterGuides(vm.bookId, vm.chapter) }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun VerseRow(
    vm: AppViewModel,
    verse: Verse,
    selected: Boolean,
    highlight: Int?,
    bookmarked: Boolean = false,
    hasNote: Boolean = false,
    speaking: Boolean,
    onSelect: () -> Unit,
    onWord: (WordRun) -> Unit,
    parallel: String? = null,
    glosses: List<String> = emptyList()
) {
    val c = Emmaus.colors
    // Highlight stays visible while selected; selection is shown with a
    // border instead of painting over the highlight colour.
    val background = when {
        speaking -> c.accent.copy(alpha = 0.16f)
        highlight != null -> c.highlights.getOrNull(highlight) ?: Color.Transparent
        selected -> c.selection
        else -> Color.Transparent
    }
    val runs = remember(verse, vm.showStrongs, vm.redLetter, vm.verseNumbers) {
        WordRuns.build(verse).let { all -> if (vm.verseNumbers) all else all.filterNot { it.verseNumber } }
    }
    val direction = if (vm.activeTranslation.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val wide = LocalConfiguration.current.screenWidthDp >= 720
    val showParallel = !parallel.isNullOrBlank()

    @Composable
    fun Words(modifier: Modifier) {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            runs.forEach { run ->
                WordChip(vm = vm, run = run, onSelect = onSelect, onWord = onWord)
            }
        }
    }

    val parallelStyle = TextStyle(
        fontFamily = ReadingFont,
        fontSize = (vm.fontSize - 3).sp,
        lineHeight = (vm.fontSize + 1).sp
    )
    val verseDescription = if (showParallel) {
        stringResource(R.string.reader_verse_desc_parallel, verse.number, verse.text, vm.parallelCode, parallel.orEmpty())
    } else {
        stringResource(R.string.reader_verse_desc, verse.number, verse.text)
    }
    val savedSuffix = buildString {
        if (bookmarked) append(", ").append(stringResource(R.string.reader_verse_bookmarked))
        if (highlight != null) append(", ").append(stringResource(R.string.reader_verse_highlighted))
        if (hasNote) append(", ").append(stringResource(R.string.reader_verse_has_note))
    }
    val selectLabel = stringResource(R.string.reader_select_verse)

    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        val container = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .then(
                if (selected) Modifier.border(1.5.dp, c.accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                else Modifier
            )
            .clickable(onClick = onSelect)
            // One TalkBack stop per verse; word study stays in the study sheet.
            .clearAndSetSemantics {
                contentDescription = verseDescription + savedSuffix
                this.selected = selected
                onClick(label = selectLabel) {
                    onSelect()
                    true
                }
            }
            .padding(horizontal = 11.dp, vertical = 7.dp)

        Column(container) {
            if (bookmarked || hasNote) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (bookmarked) {
                        Icon(
                            Icons.Filled.Bookmark,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.height(14.dp).width(14.dp)
                        )
                    }
                    if (hasNote) {
                        Icon(
                            Icons.Outlined.Create,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.height(14.dp).width(14.dp)
                        )
                    }
                }
            }
            when {
                !showParallel -> Words(Modifier.fillMaxWidth())
                wide -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Words(Modifier.weight(1f))
                    Text(
                        parallel.orEmpty(),
                        color = c.muted,
                        style = parallelStyle,
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    Words(Modifier.fillMaxWidth())
                    Text(
                        parallel.orEmpty(),
                        color = c.muted,
                        style = parallelStyle,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            if (glosses.isNotEmpty()) {
                Text(
                    glosses.joinToString(" · "),
                    color = c.muted,
                    fontFamily = ReadingFont,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(start = 13.dp, top = 3.dp, bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun WordChip(vm: AppViewModel, run: WordRun, onSelect: () -> Unit, onWord: (WordRun) -> Unit) {
    val c = Emmaus.colors
    val isTagged = vm.showStrongs && run.strongs.isNotEmpty() && !run.verseNumber
    val color = when {
        run.verseNumber -> c.accent.copy(alpha = 0.8f)
        run.red && vm.redLetter -> c.red
        else -> c.ink
    }
    val base = Modifier
        .padding(vertical = if (run.verseNumber) 0.dp else 1.dp)
        .then(if (isTagged) Modifier.dottedUnderline(c.accent.copy(alpha = 0.35f)) else Modifier)
    Text(
        text = run.text,
        // Tap selects the verse; word selection is deliberate (long-press),
        // so an ordinary tap can never auto-select a word.
        modifier = base.combinedClickable(
            onClick = onSelect,
            onLongClick = { if (!run.verseNumber) onWord(run) }
        ),
        style = TextStyle(
            color = color,
            fontFamily = if (vm.serif) ReadingFont else FontFamily.SansSerif,
            fontSize = if (run.verseNumber) 11.sp else vm.fontSize.sp,
            lineHeight = (if (run.verseNumber) 16 else vm.fontSize + vm.lineSpacing).sp,
            fontWeight = if (run.verseNumber || run.heading) FontWeight.SemiBold else FontWeight.Normal,
            fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal
        )
    )
}


@Composable
private fun ChapterFooter(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 26.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { vm.previousChapter() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.reader_previous_chapter, vm.chapter - 1), color = c.ink)
            }
            OutlinedButton(onClick = { vm.nextChapter() }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.reader_next_chapter, vm.chapter + 1), color = c.ink)
            }
        }
    }
}
