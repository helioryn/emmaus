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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.SheetTab
import com.btaylor.emmaus.data.CommentaryCatalog
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.StrongsEntry
import com.btaylor.emmaus.data.TrailLocation
import com.btaylor.emmaus.data.refLabel
import androidx.compose.runtime.CompositionLocalProvider

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudySheet(vm: AppViewModel) {
    val c = Emmaus.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { vm.sheetOpen = false },
        sheetState = sheet,
        containerColor = c.surface
    ) {
        StudySheetBody(vm, Modifier.fillMaxWidth().fillMaxHeight())
    }
}

/**
 * The study panel without the modal wrapper, so tablets can dock it beside the
 * reader. [modifier] carries the height the caller wants.
 */
@Composable
fun StudySheetBody(vm: AppViewModel, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    val verse = vm.selectedVerse ?: return
    val context = LocalContext.current

    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * vm.panelScale)
    ) {
    Column(modifier) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        refLabel(vm.activeBook, vm.chapter, verse),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        vm.bible.verseText(vm.translationCode, vm.bookId, vm.chapter, verse) ?: "",
                        color = c.muted,
                        fontFamily = ReadingFont,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        maxLines = 3
                    )
                }
                IconButton(onClick = { vm.toggleBookmark(verse) }) {
                    Icon(
                        if (vm.isBookmarked(verse)) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = stringResource(R.string.common_action_bookmark),
                        tint = if (vm.isBookmarked(verse)) c.accent else c.muted
                    )
                }
                Text(
                    "A−",
                    color = c.muted,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.adjustPanelScale(-0.1f) }
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                )
                Text(
                    "A+",
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.adjustPanelScale(0.1f) }
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                )
                IconButton(onClick = { vm.sheetOpen = false }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.common_action_close), tint = c.muted)
                }
            }

            TabRow(
                selectedTabIndex = SheetTab.entries.indexOf(vm.sheetTab),
                containerColor = c.surface,
                contentColor = c.accent,
                divider = { HorizontalDivider(color = c.border.copy(alpha = 0.7f)) }
            ) {
                SheetTab.entries.forEach { tab ->
                    Tab(
                        selected = vm.sheetTab == tab,
                        onClick = { vm.selectTab(tab) },
                        text = { Text(sheetTabLabel(tab), fontSize = 9.5.sp, fontWeight = if (vm.sheetTab == tab) FontWeight.SemiBold else FontWeight.Normal) }
                    )
                }
            }

            Box(Modifier.weight(1f)) {
                when (vm.sheetTab) {
                    SheetTab.STUDY -> StudyTab(vm, verse, context)
                    SheetTab.WORD -> WordTab(vm)
                    SheetTab.ORIGINAL -> OriginalTab(vm)
                    SheetTab.COMPARE -> CompareTab(vm, verse)
                    SheetTab.NOTES -> NotesTab(vm, verse)
                }
            }
        }
    }
    }

@Composable
private fun sheetTabLabel(tab: SheetTab): String = when (tab) {
    SheetTab.STUDY -> stringResource(R.string.sheet_tab_study)
    SheetTab.WORD -> stringResource(R.string.sheet_tab_word)
    SheetTab.ORIGINAL -> stringResource(R.string.sheet_tab_original)
    SheetTab.COMPARE -> stringResource(R.string.sheet_tab_compare)
    SheetTab.NOTES -> stringResource(R.string.sheet_tab_notes)
}

@Composable
private fun StudyTab(vm: AppViewModel, verse: Int, context: android.content.Context) {
    val c = Emmaus.colors
    Column(
        Modifier.fillMaxHeight()
            .verticalScroll(remember(vm.bookId, vm.chapter, verse) { androidx.compose.foundation.ScrollState(0) })
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Deep-study order: save actions for this verse, its words, cross
        // references, commentary, then personal thread and external links.
        VerseSaveActions(vm, verse)
        if (vm.studyWords.isNotEmpty()) {
            WordsInVerse(vm)
        }

        if (vm.crossRefs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(R.string.study_cross_references))
                    Spacer(Modifier.weight(1f))
                    Text("${vm.crossRefs.size}", color = c.muted, fontSize = 9.5.sp)
                }
                vm.crossRefs.take(18).forEach { ref ->
                    CrossRefRow(vm, ref) {
                        vm.follow(ref.toBook, ref.toChapter, ref.toVerseStart)
                        vm.open(ref.toBook, ref.toChapter, ref.toVerseStart)
                        vm.sheetOpen = false
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(stringResource(R.string.study_commentary))
                Spacer(Modifier.weight(1f))
                if (vm.commentary.isNotEmpty()) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { menu = true }) {
                            Text(
                                workName(vm.selectedWork),
                                color = c.accent,
                                fontSize = 10.sp
                            )
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            vm.commentaryWorks().forEach { w ->
                                DropdownMenuItem(
                                    text = { Text(workName(w), fontSize = 11.sp) },
                                    onClick = { menu = false; vm.preferenceWork(w) }
                                )
                            }
                        }
                    }
                }
            }
            val reference = refLabel(vm.activeBook, vm.chapter, verse)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                    .clickable(role = Role.Button) {
                        vm.openStudyDesk(vm.bookId, vm.chapter, verse, vm.selectedWork)
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = vm.text(
                            R.string.desktop_reader_open_study_desk_a11y,
                            reference
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.desktop_nav_study),
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text("→", color = c.muted, fontSize = 12.sp)
            }
            if (vm.commentary.isEmpty()) {
                Text(
                    stringResource(R.string.desktop_reader_no_commentary),
                    color = c.muted,
                    fontSize = 10.sp
                )
            } else {
                vm.commentaryForSelected().forEach { entry ->
                    CommentaryBlock(vm, entry, c.ink, c.muted, c.surfaceAlt)
                }
            }
        }

        TrailSection(vm)

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SectionLabel(stringResource(R.string.study_theologians))
            listOf(
                "Desiring God" to stringResource(R.string.study_theologian_desiring_god),
                "Ligonier" to stringResource(R.string.study_theologian_ligonier),
                "Bible Hub" to stringResource(R.string.study_theologian_bible_hub)
            ).forEach { (name, subtitle) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceAlt)
                        .clickable {
                            vm.openUrl(context, vm.theologianUrl(name))
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(subtitle, color = c.muted, fontSize = 9.5.sp)
                    }
                    Text("↗", color = c.muted, fontSize = 12.sp)
                }
            }
            Text(
                stringResource(R.string.study_macarthur_note),
                color = c.muted.copy(alpha = 0.8f),
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        Spacer(Modifier.height(30.dp))
    }
}

/** The thread of passages followed from this one, saved automatically. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrailSection(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceAlt.copy(alpha = 0.55f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.study_thread))
            Spacer(Modifier.weight(1f))
            if (vm.trail.isNotEmpty()) {
                Text(
                    stringResource(R.string.study_save_to_note),
                    color = c.accent,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.saveTrailToNotes() }
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                )
                Text(
                    stringResource(R.string.common_action_clear),
                    color = c.muted,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.clearTrail() }
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                )
            }
        }
        if (vm.trail.isEmpty()) {
            Text(
                stringResource(R.string.study_follow_from_verse),
                color = c.accent,
                fontSize = 10.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.addCurrentToTrail() }
                    .padding(vertical = 5.dp)
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                vm.trail.forEachIndexed { index, location ->
                    TrailChip(vm, index + 1, location)
                }
            }
        }
    }
}

@Composable
private fun TrailChip(vm: AppViewModel, number: Int, location: TrailLocation) {
    val c = Emmaus.colors
    Row(
        Modifier
            .clip(CircleShape)
            .background(c.surface)
            .clickable {
                vm.open(location.book, location.chapter, location.verse)
                vm.sheetOpen = false
            }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$number", color = c.accent, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Text(
            refLabel(vm.bible.book(location.book), location.chapter, location.verse ?: 1),
            color = c.ink.copy(alpha = 0.9f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun CrossRefRow(vm: AppViewModel, ref: CrossRef, onClick: () -> Unit) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(c.surfaceAlt.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    refLabel(vm.bible.book(ref.toBook), ref.toChapter, ref.toVerseStart),
                    color = c.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (ref.votes > 0) {
                    Spacer(Modifier.width(5.dp))
                    Text("${ref.votes}", color = c.muted.copy(alpha = 0.65f), fontSize = 8.5.sp)
                }
            }
            if (ref.preview.isNotBlank()) {
                Text(
                    ref.preview,
                    color = c.muted,
                    fontSize = 10.5.sp,
                    fontFamily = ReadingFont,
                    maxLines = 2
                )
            }
        }
        Text("↗", color = c.muted.copy(alpha = 0.4f), fontSize = 10.sp)
    }
}

private fun workName(work: String): String = CommentaryCatalog.shortName(work)

@Composable
private fun CommentaryBlock(vm: AppViewModel, entry: CommentaryEntry, ink: Color, muted: Color, surface: Color) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(surface)
            .padding(12.dp)
    ) {
        Text(
            refLabel(vm.bible.book(entry.book), entry.chapter, entry.verseStart),
            color = muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(entry.body, color = ink.copy(alpha = 0.92f), fontSize = 12.sp, fontFamily = ReadingFont, lineHeight = 18.sp)
    }
}

@Composable
private fun WordTab(vm: AppViewModel) {
    val c = Emmaus.colors
    val entry = vm.selectedStrongs
    val query = vm.wordTextQuery
    if (entry == null && query != null) {
        WordTextLookup(vm, query)
        return
    }
    Column(
        Modifier.fillMaxHeight()
            .verticalScroll(remember(vm.bookId, vm.chapter, vm.selectedVerse, entry?.id) {
                androidx.compose.foundation.ScrollState(0)
            })
    ) {
        // Exactly the word the reader deliberately picked, surface first.
        vm.selectedWordSurface?.let { surface ->
            Text(
                "\u00ab$surface\u00bb",
                color = c.ink,
                fontSize = 20.sp,
                fontFamily = ReadingFont,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        if (vm.selectedWordIds.size > 1) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                vm.selectedWordIds.forEach { id ->
                    Text(
                        id,
                        color = if (entry?.id == id) Color.White else c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (entry?.id == id) c.accent else c.surfaceAlt)
                            .clickable { vm.openStrongs(id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
        if (entry != null) {
            StrongsDetail(vm, entry, vm.selectedWordParsing()) { b, ch, v ->
                vm.open(b, ch, v)
                vm.sheetOpen = false
            }
        } else if (vm.selectedWordIds.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.study_no_lexicon_entry,
                    vm.selectedWordIds.joinToString(", ")
                ),
                color = c.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            WordHint(vm)
        }
        if (vm.studyWords.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WordsInVerse(vm)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Deliberate word picker: every tagged word in the verse, by entry. */
@Composable
private fun WordsInVerse(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(stringResource(R.string.study_words_in_verse))
        vm.studyWords.forEach { w ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (w.id == vm.selectedStrongs?.id) c.accent.copy(alpha = 0.10f)
                        else c.surfaceAlt
                    )
                    .clickable { vm.openStrongs(w.id) }
                    .padding(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(w.id, color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(40.dp))
                Text(w.lemma, color = c.ink, fontSize = 15.sp, fontFamily = ReadingFont)
                Spacer(Modifier.width(6.dp))
                Text(w.translit, color = c.muted, fontSize = 10.sp, fontFamily = ReadingFont, fontStyle = FontStyle.Italic)
                Spacer(Modifier.weight(1f))
                Text(w.gloss, color = c.muted, fontSize = 9.5.sp, maxLines = 1)
            }
        }
    }
}

/**
 * Labeled save actions at the top of the study panel: highlight colours,
 * bookmark, and note, with visible state — no icon guessing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerseSaveActions(vm: AppViewModel, verse: Int) {
    val c = Emmaus.colors
    val current = vm.highlight(verse)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SaveChip(
                label = stringResource(
                    if (vm.isBookmarked(verse)) R.string.verse_actions_remove_bookmark
                    else R.string.common_action_bookmark
                ),
                active = vm.isBookmarked(verse)
            ) { vm.toggleBookmark(verse) }
            SaveChip(
                label = stringResource(
                    if (vm.note(verse).isBlank()) R.string.verse_actions_add_note
                    else R.string.verse_actions_edit_note
                ),
                active = vm.note(verse).isNotBlank()
            ) { vm.selectTab(SheetTab.NOTES) }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.verse_actions_highlight),
                color = c.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            c.highlights.forEachIndexed { index, color ->
                val name = highlightColorName(index)
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .then(
                            if (current == index) Modifier.border(
                                2.dp, c.accent, CircleShape
                            ) else Modifier
                        )
                        .clickable { vm.setHighlight(verse, index) }
                        .semantics {
                            contentDescription = name
                            selected = current == index
                            role = Role.Button
                        }
                )
            }
            if (current != null) {
                Text(
                    stringResource(R.string.desktop_verse_no_highlight),
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { vm.setHighlight(verse, null) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun SaveChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        if (active) "$label \u2713" else label,
        color = if (active) Color.White else c.accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) c.accent else c.surfaceAlt)
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@Composable
private fun highlightColorName(index: Int): String = stringResource(
    when (index) {
        0 -> R.string.study_color_amber
        1 -> R.string.study_color_rose
        2 -> R.string.study_color_sage
        3 -> R.string.study_color_sky
        else -> R.string.study_color_lilac
    }
)

/** Any word, tagged or not: dictionary entries and where else it occurs in the text. */
@Composable
private fun WordTextLookup(vm: AppViewModel, query: String) {
    val c = Emmaus.colors
    Column(
        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text(stringResource(R.string.study_lookup_query, query), color = c.ink, fontSize = 21.sp, fontFamily = ReadingFont, fontWeight = FontWeight.SemiBold)
        Text(
            pluralStringResource(
                R.plurals.study_verses_in_translation,
                vm.wordTextHits.size,
                vm.wordTextHits.size,
                vm.activeTranslation.short
            ),
            color = c.muted,
            fontSize = 10.sp
        )
        val matching = vm.wordTextDictionary.filter { it.headword.contains(query, ignoreCase = true) }
        // Only entries that actually match the tapped word; never arbitrary
        // dictionary entries presented under it.
        val dictionary = matching
        if (dictionary.isNotEmpty()) {
            SectionLabel(stringResource(R.string.dictionary_title))
            dictionary.take(3).forEach { entry ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(c.surfaceAlt)
                        .clickable { vm.dictionaryDetail = entry }
                        .padding(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.headword, color = c.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(entry.source, color = c.muted, fontSize = 8.5.sp)
                    }
                    Text(entry.body, color = c.muted, fontSize = 10.5.sp, maxLines = 3, modifier = Modifier.padding(top = 2.dp))
                    Text(stringResource(R.string.study_read_full_entry), color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
        if (vm.wordTextHits.isNotEmpty()) {
            SectionLabel(stringResource(R.string.study_occurrences))
            vm.wordTextHits.take(12).forEach { hit ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            vm.open(hit.book, hit.chapter, hit.verse)
                            vm.sheetOpen = false
                        }
                        .padding(vertical = 5.dp)
                ) {
                    Text(
                        "${vm.bible.book(hit.book)?.name ?: ""} ${hit.chapter}:${hit.verse}",
                        color = c.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        hit.snippet.replace("⟦", "").replace("⟧", ""),
                        color = c.ink.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        maxLines = 2
                    )
                }
            }
        }
        if (!vm.activeTranslation.hasStrongs) {
            Text(
                stringResource(R.string.study_not_tagged),
                color = c.muted,
                fontSize = 9.5.sp
            )
            Text(
                stringResource(R.string.reader_open_kjv),
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.changeTranslation("KJV") }
                    .padding(vertical = 6.dp, horizontal = 4.dp)
            )
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun WordHint(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(
        Modifier.fillMaxHeight().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(R.string.study_tap_a_word), color = c.ink, fontSize = 20.sp, fontFamily = ReadingFont)
        Text(
            stringResource(R.string.study_tap_a_word_body),
            color = c.muted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
        )
        if (!vm.activeTranslation.hasStrongs) {
            Text(
                stringResource(R.string.study_strongs_kjv_only),
                color = c.muted,
                fontSize = 9.5.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

/** Full entry text, in a scrollable overlay. */
@Composable
fun DictionaryDetailDialog(vm: AppViewModel) {
    val c = Emmaus.colors
    val entry = vm.dictionaryDetail ?: return
    androidx.compose.ui.window.Dialog(onDismissRequest = { vm.dictionaryDetail = null }) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(entry.headword, color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(entry.source, color = c.muted, fontSize = 9.5.sp)
                }
                Text(
                    stringResource(R.string.common_action_close),
                    color = c.accent,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { vm.dictionaryDetail = null }
                        .padding(6.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(entry.body, color = c.ink.copy(alpha = 0.92f), fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun OriginalTab(vm: AppViewModel) {
    val c = Emmaus.colors
    val isHebrew = vm.interlinear.firstOrNull()?.isHebrew == true
    Column(
        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(if (isHebrew) R.string.study_hebrew_interlinear else R.string.study_greek_interlinear))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                vm.speakWord(vm.interlinear.joinToString(" ") { it.text }, if (isHebrew) "he" else "grc")
            }) {
                Icon(Icons.Outlined.VolumeUp, contentDescription = stringResource(R.string.study_read), tint = c.accent)
            }
        }
        if (vm.interlinear.isEmpty()) {
            Text(stringResource(R.string.study_no_interlinear), color = c.muted, fontSize = 11.sp)
        } else {
            vm.interlinear.forEach { word ->
                InterlinearRow(vm, word)
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun InterlinearRow(vm: AppViewModel, word: InterlinearWord) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceAlt.copy(alpha = 0.6f))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top
    ) {
        IconButton(onClick = { vm.speakWord(word.text, word.lang) }) {
            Icon(Icons.Outlined.VolumeUp, contentDescription = stringResource(R.string.study_read_word), tint = c.muted)
        }
        Text(
            word.text,
            color = c.ink,
            fontSize = if (word.isHebrew) 19.sp else 15.sp,
            fontFamily = ReadingFont,
            modifier = Modifier.width(88.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(word.translit, color = c.accent.copy(alpha = 0.85f), fontSize = 11.sp, fontFamily = ReadingFont, fontStyle = FontStyle.Italic)
            Text(word.gloss, color = c.muted, fontSize = 10.5.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            word.strongs.split(' ', ',', '/', ';').map { it.trim() }
                .filter { it.isNotEmpty() }.forEach { id ->
                    Text(
                        id,
                        color = c.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { vm.openStrongs(id) }
                            .padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }
            Text(word.morph, color = c.muted.copy(alpha = 0.7f), fontSize = 8.sp)
        }
    }
}

@Composable
private fun CompareTab(vm: AppViewModel, verse: Int) {
    val c = Emmaus.colors
    Column(
        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionLabel(stringResource(R.string.study_compare_translations))
        vm.bible.translations.filter { it.langCode == "en" }.forEach { tr ->
            val text = vm.bible.verseText(tr.code, vm.bookId, vm.chapter, verse) ?: return@forEach
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.surfaceAlt)
                    .padding(11.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmmausPill(tr.short)
                    Spacer(Modifier.width(6.dp))
                    Text(tr.name, color = c.muted, fontSize = 9.sp, maxLines = 1)
                }
                Spacer(Modifier.height(4.dp))
                Text(text, color = c.ink.copy(alpha = 0.92f), fontSize = 12.5.sp, fontFamily = ReadingFont, lineHeight = 18.sp)
            }
        }
        Text(
            stringResource(R.string.study_compare_note),
            color = c.muted.copy(alpha = 0.8f),
            fontSize = 9.sp,
            lineHeight = 13.sp
        )
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun NotesTab(vm: AppViewModel, verse: Int) {    val c = Emmaus.colors
    var text by remember(verse, vm.bookId, vm.chapter) { mutableStateOf(vm.note(verse)) }
    Column(
        Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.study_your_note))
            Spacer(Modifier.weight(1f))
            if (text.isNotBlank()) {
                Text(
                    stringResource(R.string.common_action_clear),
                    color = c.red.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    modifier = Modifier.clickable {
                        text = ""
                        vm.saveNote(verse, "")
                    }
                )
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                vm.saveNote(verse, it)
            },
            modifier = Modifier.fillMaxWidth().height(160.dp),
            placeholder = { Text(stringResource(R.string.study_note_placeholder), fontSize = 12.sp) },
            textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 13.sp, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surfaceAlt,
                unfocusedContainerColor = c.surfaceAlt,
                focusedIndicatorColor = c.accent,
                unfocusedIndicatorColor = c.border
            )
        )
        Text(stringResource(R.string.study_saved_automatically), color = c.muted, fontSize = 9.sp)

        TagSection(vm, verse)
        BacklinksSection(vm, verse)

        SectionLabel(stringResource(R.string.study_highlight))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val names = listOf(
                stringResource(R.string.study_color_amber),
                stringResource(R.string.study_color_rose),
                stringResource(R.string.study_color_sage),
                stringResource(R.string.study_color_sky),
                stringResource(R.string.study_color_lilac)
            )
            val fallbackColor = stringResource(R.string.study_color_fallback)
            (0..4).forEach { i ->
                val active = vm.highlight(verse) == i
                val name = names.getOrElse(i) { fallbackColor }
                val highlightDescription = stringResource(R.string.study_highlight_color, name)
                Box(
                    Modifier
                        .width(28.dp)
                        .height(28.dp)
                        .clip(CircleShape)
                        .background(c.highlights.getOrElse(i) { c.accent })
                        .then(if (active) Modifier.background(c.accent.copy(alpha = 0.28f), CircleShape) else Modifier)
                        .clickable { vm.setHighlight(verse, i) }
                        .semantics {
                            contentDescription = highlightDescription
                            this.selected = active
                        }
                )
            }
            Text(
                stringResource(R.string.common_action_clear),
                color = c.muted,
                fontSize = 10.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.setHighlight(verse, null) }
                    .padding(horizontal = 6.dp, vertical = 7.dp)
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.common_action_bookmark), color = c.ink, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.toggleBookmark(verse) }) {
                Text(
                    stringResource(if (vm.isBookmarked(verse)) R.string.study_bookmarked else R.string.study_add_bookmark),
                    color = c.accent,
                    fontSize = 11.sp
                )
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSection(vm: AppViewModel, verse: Int) {
    val c = Emmaus.colors
    val tags = vm.noteTags(verse)
    var input by remember(verse, vm.bookId, vm.chapter) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(stringResource(R.string.study_tags))
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                tags.forEach { tag ->
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(c.surfaceAlt)
                            .padding(start = 8.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tag, color = c.ink.copy(alpha = 0.9f), fontSize = 9.5.sp)
                        Text(
                            "×",
                            color = c.muted,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { vm.removeNoteTag(verse, tag) }
                                .padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.study_add_tag_placeholder), fontSize = 11.sp) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = ReadingFont, fontSize = 12.sp, color = c.ink),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceAlt,
                    unfocusedContainerColor = c.surfaceAlt,
                    focusedIndicatorColor = c.accent,
                    unfocusedIndicatorColor = c.border
                )
            )
            TextButton(
                enabled = input.isNotBlank(),
                onClick = {
                    vm.addNoteTag(verse, input)
                    input = ""
                }
            ) {
                Text(stringResource(R.string.common_action_add), color = if (input.isNotBlank()) c.accent else c.muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun BacklinksSection(vm: AppViewModel, verse: Int) {
    val c = Emmaus.colors
    val mentions = vm.notesMentioning(verse)
    if (mentions.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        SectionLabel(stringResource(R.string.study_mentioned_in_notes))
        mentions.forEach { note ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.surfaceAlt)
                    .clickable {
                        vm.open(note.book, note.chapter, note.verse)
                        vm.sheetOpen = false
                    }
                    .padding(8.dp)
            ) {
                Text(
                    refLabel(vm.bible.book(note.book), note.chapter, note.verse),
                    color = c.accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    note.body.replace("\n", " "),
                    color = c.muted,
                    fontSize = 10.5.sp,
                    maxLines = 2
                )
            }
        }
    }
}
