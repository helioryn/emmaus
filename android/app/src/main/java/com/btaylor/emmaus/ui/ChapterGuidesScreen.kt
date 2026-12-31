package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.BookGuideRow
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.ChapterGuides
import com.btaylor.emmaus.data.GuideConnection
import com.btaylor.emmaus.data.GuideRow
import com.btaylor.emmaus.data.GuideSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class GuideLoad(
    val chapterRows: List<GuideRow>,
    val bookRows: List<BookGuideRow>,
    val connections: List<GuideConnection>,
    val sources: Map<String, GuideSource>,
    val chapterData: ChapterData?,
    val guidesAvailable: Boolean
)

/**
 * Chapter guides: pick a book and chapter to see the public-domain guide —
 * Matthew Henry's chapter introduction and outline, per-chapter study questions
 * with a "Show passage" reveal, top cross-reference connections, and the book
 * timeline and "Christ in this book" note (Scofield 1917, Hodgkin 1909).
 *
 * Mirrors the desktop screen: every section is the authors' own text stored in
 * the shared `bible.db` (`chapter_guides`, `book_guides`, `guide_sources`);
 * sections with no source coverage are omitted, and chapters with no rows at
 * all show an honest empty state. Attributions are shown verbatim in English
 * as legal notices.
 */
@Composable
fun ChapterGuidesScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val bible = vm.bible
    val books = remember { bible.books }
    val initial = vm.guidesRequest
    var book by remember {
        mutableStateOf(if (books.any { it.id == initial.book }) initial.book else books.firstOrNull()?.id ?: 1)
    }
    var chapter by remember { mutableStateOf(initial.chapter.coerceAtLeast(1)) }
    val selectedBook = books.firstOrNull { it.id == book }
    val chapterCount = (selectedBook?.chapters ?: 1).coerceAtLeast(1)
    val activeChapter = chapter.coerceIn(1, chapterCount)

    var load by remember { mutableStateOf<GuideLoad?>(null) }
    var bookMenu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf(false) }
    var revealed by remember(book, activeChapter) { mutableStateOf(setOf<Int>()) }
    val translationShort = bible.translation(vm.translationCode)?.short ?: vm.translationCode

    LaunchedEffect(book, activeChapter, vm.translationCode) {
        load = null
        load = withContext(Dispatchers.IO) {
            GuideLoad(
                chapterRows = bible.chapterGuides(book, activeChapter),
                bookRows = bible.bookGuides(book),
                connections = bible.chapterConnections(book, activeChapter),
                sources = bible.guideSources(),
                chapterData = bible.chapter(vm.translationCode, book, activeChapter),
                guidesAvailable = bible.guidesAvailable()
            )
        }
    }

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
                stringResource(R.string.desktop_nav_chapter_guides),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.desktop_guides_subtitle),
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
            GuideCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        GuidePicker(
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(R.string.desktop_guides_book_label),
                            value = selectedBook?.name ?: "",
                            description = stringResource(R.string.desktop_guides_book_a11y) +
                                ": " + (selectedBook?.name ?: ""),
                            onClick = { bookMenu = true }
                        )
                        DropdownMenu(
                            expanded = bookMenu,
                            onDismissRequest = { bookMenu = false },
                            containerColor = c.surface
                        ) {
                            books.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.name, color = c.ink, fontSize = 12.sp) },
                                    onClick = {
                                        book = item.id
                                        chapter = 1
                                        bookMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        GuidePicker(
                            label = stringResource(R.string.desktop_guides_chapter_label),
                            value = activeChapter.toString(),
                            description = stringResource(
                                R.string.desktop_guides_chapter_a11y,
                                selectedBook?.name ?: ""
                            ) + ": $activeChapter",
                            onClick = { chapterMenu = true }
                        )
                        DropdownMenu(
                            expanded = chapterMenu,
                            onDismissRequest = { chapterMenu = false },
                            containerColor = c.surface
                        ) {
                            (1..chapterCount).forEach { number ->
                                DropdownMenuItem(
                                    text = { Text(number.toString(), color = c.ink, fontSize = 12.sp) },
                                    onClick = {
                                        chapter = number
                                        chapterMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            val data = load
            if (data == null) {
                GuideCard {
                    Text(
                        stringResource(R.string.desktop_guides_loading),
                        color = c.muted,
                        fontSize = 12.sp
                    )
                }
                return@Column
            }

            val chapterSections = ChapterGuides.chapterSections(data.chapterRows)
            val whatHappens = chapterSections[ChapterGuides.WHAT_HAPPENS].orEmpty()
            val outline = chapterSections[ChapterGuides.OUTLINE].orEmpty()
            val questions = chapterSections[ChapterGuides.QUESTION].orEmpty()
            val christ = data.bookRows.filter { it.section == ChapterGuides.CHRIST }
            val timeline = data.bookRows.filter { it.section == ChapterGuides.TIMELINE }

            if (!ChapterGuides.hasGuideContent(data.chapterRows, data.bookRows)) {
                GuideCard {
                    Text(
                        stringResource(R.string.desktop_guides_no_guide_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        if (data.guidesAvailable) {
                            stringResource(
                                R.string.desktop_guides_no_guide_body,
                                ChapterGuides.passageLabel(books, book, activeChapter, null)
                            )
                        } else {
                            stringResource(R.string.guides_library_old_body)
                        },
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            } else {
                if (whatHappens.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_section_what_happens)) {
                        whatHappens.forEach { row ->
                            Text(
                                row.body,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 15.sp,
                                lineHeight = 24.sp
                            )
                        }
                    }
                }

                if (outline.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_section_outline)) {
                        outline.forEach { row ->
                            val label = ChapterGuides.outlinePrefix(row.detail)
                            val described = stringResource(
                                R.string.desktop_guides_outline_a11y,
                                row.detail?.trim().orEmpty(),
                                row.body
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.semantics(mergeDescendants = true) {
                                    contentDescription = described
                                }
                            ) {
                                Text(
                                    label,
                                    color = c.accent,
                                    fontFamily = ReadingFont,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    row.body,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }
                    }
                }

                if (questions.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_section_questions)) {
                        questions.forEachIndexed { index, row ->
                            val number = ChapterGuides.questionNumber(index)
                            val open = row.position in revealed
                            val questionLabel = stringResource(
                                R.string.desktop_guides_question_label,
                                number
                            )
                            val questionA11y = stringResource(
                                R.string.desktop_guides_question_a11y,
                                number,
                                row.body
                            )
                            val openState = stringResource(
                                if (open) R.string.desktop_a11y_on else R.string.desktop_a11y_off
                            )
                            val parsed = ChapterGuides.parseRange(row.detail)
                            val maxVerse = data.chapterData?.verses?.lastOrNull()?.number ?: 0
                            val range = ChapterGuides.resolveRange(parsed, maxVerse)
                            val reference = ChapterGuides.passageLabel(
                                books,
                                book,
                                activeChapter,
                                range
                            )
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    questionLabel,
                                    color = c.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    row.body,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.semantics { contentDescription = questionA11y }
                                )
                                GuidePill(
                                    label = stringResource(
                                        if (open) {
                                            R.string.desktop_guides_hide_passage
                                        } else {
                                            R.string.desktop_guides_show_passage
                                        }
                                    ),
                                    description = stringResource(
                                        if (open) {
                                            R.string.desktop_guides_hide_passage_a11y
                                        } else {
                                            R.string.desktop_guides_show_passage_a11y
                                        },
                                        row.body
                                    ),
                                    enabled = data.chapterData != null && range != null,
                                    stateDescription = openState
                                ) {
                                    revealed = if (open) revealed - row.position else revealed + row.position
                                }
                                if (open) {
                                    val chapterData = data.chapterData
                                    if (chapterData == null) {
                                        Text(
                                            stringResource(
                                                R.string.desktop_guides_passage_unavailable,
                                                translationShort
                                            ),
                                            color = c.muted,
                                            fontSize = 10.sp
                                        )
                                    } else if (range == null) {
                                        Text(
                                            stringResource(R.string.desktop_guides_passage_loading),
                                            color = c.muted,
                                            fontSize = 10.sp
                                        )
                                    } else {
                                        Text(
                                            stringResource(
                                                R.string.desktop_guides_passage_reference,
                                                reference
                                            ),
                                            color = c.muted,
                                            fontSize = 10.sp
                                        )
                                        val verses = chapterData.verses.filter { it.number in range }
                                        if (verses.isEmpty()) {
                                            Text(
                                                stringResource(
                                                    R.string.desktop_guides_passage_unavailable,
                                                    translationShort
                                                ),
                                                color = c.muted,
                                                fontSize = 10.sp
                                            )
                                        } else {
                                            Column(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                                                    .padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                verses.forEach { verse ->
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            verse.number.toString(),
                                                            color = c.accent,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.widthIn(min = 22.dp)
                                                        )
                                                        Text(
                                                            verse.text,
                                                            color = c.ink,
                                                            fontFamily = ReadingFont,
                                                            fontSize = 14.sp,
                                                            lineHeight = 21.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (timeline.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_section_timeline)) {
                        timeline.forEach { row ->
                            Text(
                                row.body,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }

                if (christ.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_section_christ)) {
                        christ.forEach { row ->
                            ChapterGuides.paragraphs(row.body).forEach { paragraph ->
                                Text(
                                    paragraph,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 14.sp,
                                    lineHeight = 23.sp
                                )
                            }
                        }
                    }
                }

                val used = data.chapterRows.map { it.source } + data.bookRows.map { it.source }
                val attributions = ChapterGuides.attributionsFor(
                    sources = data.sources,
                    usedSourceIds = used,
                    hasConnections = data.connections.isNotEmpty()
                )
                if (attributions.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_sources_heading)) {
                        attributions.forEach { line ->
                            Text(
                                line,
                                color = c.muted,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }

            // Connections come from cross_refs, present even in libraries
            // too old to have guide tables, so they render either way.
                if (data.connections.isNotEmpty()) {
                    GuideSection(stringResource(R.string.desktop_guides_section_connections)) {
                        data.connections.forEach { connection ->
                            val range = ChapterGuides.connectionRange(connection)
                            val label = ChapterGuides.passageLabel(
                                books,
                                connection.book,
                                connection.chapter,
                                range
                            )
                            val connectionA11y = stringResource(
                                R.string.desktop_guides_connection_a11y,
                                label
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = ChapterGuides.MIN_TARGET_DP.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceAlt.copy(alpha = 0.45f))
                                    .clickable(role = Role.Button) {
                                        vm.open(connection.book, connection.chapter, range.first)
                                    }
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = connectionA11y
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    label,
                                    color = c.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

        }
    }
}

@Composable
private fun GuideCard(content: @Composable ColumnScope.() -> Unit) {
    val c = Emmaus.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.6.dp, c.border, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun GuideSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Emmaus.colors
    val sectionA11y = stringResource(R.string.desktop_guides_a11y_section, title)
    GuideCard {
        Text(
            title,
            color = c.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp,
            modifier = Modifier.semantics {
                heading()
                contentDescription = sectionA11y
            }
        )
        content()
    }
}

@Composable
private fun GuidePicker(
    label: String,
    value: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Row(
        modifier
            .heightIn(min = ChapterGuides.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceAlt)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = c.muted, fontSize = 10.sp)
        Text(
            value,
            color = c.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Text("▾", color = c.muted, fontSize = 10.sp)
    }
}

@Composable
private fun GuidePill(
    label: String,
    description: String,
    enabled: Boolean = true,
    stateDescription: String? = null,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .heightIn(min = ChapterGuides.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (enabled) c.accent else c.surfaceAlt)
            .semantics {
                role = Role.Button
                contentDescription = description
                if (stateDescription != null) this.stateDescription = stateDescription
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) c.background else c.muted.copy(alpha = 0.55f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
