package com.btaylor.emmaus.desktop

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ChapterData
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
 * Every section is the authors' own text stored in the shared `bible.db`
 * (`chapter_guides`, `book_guides`, `guide_sources`); sections with no source
 * coverage are omitted, and chapters with no rows at all show an honest empty
 * state. Attributions are shown verbatim in English as legal notices.
 */
@Composable
fun DesktopChapterGuidesScreen(
    bible: DesktopBible,
    translationCode: String,
    initialBook: Int,
    initialChapter: Int,
    onOpenReader: (Int, Int, Int) -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    var book by remember {
        mutableStateOf(if (books.any { it.id == initialBook }) initialBook else books.firstOrNull()?.id ?: 1)
    }
    var chapter by remember { mutableStateOf(initialChapter.coerceAtLeast(1)) }
    val selectedBook = books.firstOrNull { it.id == book }
    val chapterCount = (selectedBook?.chapters ?: 1).coerceAtLeast(1)
    val activeChapter = chapter.coerceIn(1, chapterCount)

    var load by remember { mutableStateOf<GuideLoad?>(null) }
    var bookMenu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf(false) }
    var revealed by remember(book, activeChapter) { mutableStateOf(setOf<Int>()) }

    LaunchedEffect(book, activeChapter, translationCode) {
        load = null
        load = withContext(Dispatchers.IO) {
            GuideLoad(
                chapterRows = bible.chapterGuides(book, activeChapter),
                bookRows = bible.bookGuides(book),
                connections = bible.chapterConnections(book, activeChapter),
                sources = bible.guideSources(),
                chapterData = bible.chapter(translationCode, book, activeChapter),
                guidesAvailable = bible.guidesAvailable()
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 30.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_nav_chapter_guides),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_guides_subtitle),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            GuideCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box {
                        GuidePicker(
                            label = DesktopStrings.text(DesktopStringKeys.desktop_guides_book_label),
                            value = selectedBook?.name ?: "",
                            description = DesktopStrings.text(DesktopStringKeys.desktop_guides_book_a11y) +
                                ": " + (selectedBook?.name ?: ""),
                            onClick = { bookMenu = true }
                        )
                        DropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                            books.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.name, fontSize = DesktopType.body) },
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
                            label = DesktopStrings.text(DesktopStringKeys.desktop_guides_chapter_label),
                            value = activeChapter.toString(),
                            description = DesktopStrings.text(
                                DesktopStringKeys.desktop_guides_chapter_a11y,
                                selectedBook?.name ?: ""
                            ) + ": $activeChapter",
                            onClick = { chapterMenu = true }
                        )
                        DropdownMenu(expanded = chapterMenu, onDismissRequest = { chapterMenu = false }) {
                            (1..chapterCount).forEach { number ->
                                DropdownMenuItem(
                                    text = { Text(number.toString(), fontSize = DesktopType.body) },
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
                        DesktopStrings.text(DesktopStringKeys.desktop_guides_loading),
                        color = c.muted,
                        fontSize = DesktopType.body
                    )
                }
                return@Column
            }

            val chapterSections = DesktopChapterGuides.chapterSections(data.chapterRows)
            val whatHappens = chapterSections[DesktopChapterGuides.WHAT_HAPPENS].orEmpty()
            val outline = chapterSections[DesktopChapterGuides.OUTLINE].orEmpty()
            val questions = chapterSections[DesktopChapterGuides.QUESTION].orEmpty()
            val christ = data.bookRows.filter { it.section == DesktopChapterGuides.CHRIST }
            val timeline = data.bookRows.filter { it.section == DesktopChapterGuides.TIMELINE }

            if (!DesktopChapterGuides.hasGuideContent(data.chapterRows, data.bookRows)) {
                GuideCard {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_guides_no_guide_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (data.guidesAvailable) {
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_guides_no_guide_body,
                                DesktopChapterGuides.passageLabel(books, book, activeChapter, null)
                            )
                        } else {
                            DesktopStrings.text(DesktopStringKeys.guides_library_old_body)
                        },
                        color = c.muted,
                        fontSize = DesktopType.body,
                        lineHeight = 22.sp
                    )
                }
            } else {
                if (whatHappens.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_section_what_happens)) {
                        whatHappens.forEach { row ->
                            Text(
                                row.body,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 17.sp,
                                lineHeight = 27.sp
                            )
                        }
                    }
                }

                if (outline.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_section_outline)) {
                        outline.forEach { row ->
                            val label = DesktopChapterGuides.outlinePrefix(row.detail)
                            val described = DesktopStrings.text(
                                DesktopStringKeys.desktop_guides_outline_a11y,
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
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    row.body,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp
                                )
                            }
                        }
                    }
                }

                if (questions.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_section_questions)) {
                        questions.forEachIndexed { index, row ->
                            val number = DesktopChapterGuides.questionNumber(index)
                            val open = row.position in revealed
                            val questionLabel = DesktopStrings.text(
                                DesktopStringKeys.desktop_guides_question_label,
                                number
                            )
                            val a11y = DesktopStrings.text(
                                DesktopStringKeys.desktop_guides_question_a11y,
                                number,
                                row.body
                            )
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    questionLabel,
                                    color = c.accent,
                                    fontSize = DesktopType.caption,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    row.body,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 17.sp,
                                    lineHeight = 25.sp,
                                    modifier = Modifier.semantics { contentDescription = a11y }
                                )
                                val parsed = DesktopChapterGuides.parseRange(row.detail)
                                val maxVerse = data.chapterData?.verses?.lastOrNull()?.number ?: 0
                                val range = DesktopChapterGuides.resolveRange(parsed, maxVerse)
                                val reference = DesktopChapterGuides.passageLabel(books, book, activeChapter, range)
                                GuidePill(
                                    label = DesktopStrings.text(
                                        if (open) {
                                            DesktopStringKeys.desktop_guides_hide_passage
                                        } else {
                                            DesktopStringKeys.desktop_guides_show_passage
                                        }
                                    ),
                                    description = DesktopStrings.text(
                                        if (open) {
                                            DesktopStringKeys.desktop_guides_hide_passage_a11y
                                        } else {
                                            DesktopStringKeys.desktop_guides_show_passage_a11y
                                        },
                                        row.body
                                    ),
                                    enabled = data.chapterData != null && range != null,
                                    stateDescription = DesktopA11y.toggleState(open)
                                ) {
                                    revealed = if (open) revealed - row.position else revealed + row.position
                                }
                                if (open) {
                                    val chapterData = data.chapterData
                                    if (chapterData == null) {
                                        Text(
                                            DesktopStrings.text(
                                                DesktopStringKeys.desktop_guides_passage_unavailable,
                                                bible.translation(translationCode)?.short ?: translationCode
                                            ),
                                            color = c.muted,
                                            fontSize = DesktopType.caption
                                        )
                                    } else if (range == null) {
                                        Text(
                                            DesktopStrings.text(DesktopStringKeys.desktop_guides_passage_loading),
                                            color = c.muted,
                                            fontSize = DesktopType.caption
                                        )
                                    } else {
                                        Text(
                                            DesktopStrings.text(
                                                DesktopStringKeys.desktop_guides_passage_reference,
                                                reference
                                            ),
                                            color = c.muted,
                                            fontSize = DesktopType.caption
                                        )
                                        val verses = chapterData.verses.filter { it.number in range }
                                        if (verses.isEmpty()) {
                                            Text(
                                                DesktopStrings.text(
                                                    DesktopStringKeys.desktop_guides_passage_unavailable,
                                                    bible.translation(translationCode)?.short ?: translationCode
                                                ),
                                                color = c.muted,
                                                fontSize = DesktopType.caption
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
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text(
                                                            verse.number.toString(),
                                                            color = c.accent,
                                                            fontSize = DesktopType.caption,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.widthIn(min = 22.dp)
                                                        )
                                                        Text(
                                                            verse.text,
                                                            color = c.ink,
                                                            fontFamily = ReadingFont,
                                                            fontSize = 16.sp,
                                                            lineHeight = 24.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (index != questions.lastIndex) Spacer(Modifier.padding(top = 4.dp))
                        }
                    }
                }

                if (timeline.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_section_timeline)) {
                        timeline.forEach { row ->
                            Text(
                                row.body,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 16.sp,
                                lineHeight = 25.sp
                            )
                        }
                    }
                }

                if (christ.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_section_christ)) {
                        christ.forEach { row ->
                            DesktopChapterGuides.paragraphs(row.body).forEach { paragraph ->
                                Text(
                                    paragraph,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 16.sp,
                                    lineHeight = 26.sp
                                )
                            }
                        }
                    }
                }

                val used = data.chapterRows.map { it.source } + data.bookRows.map { it.source }
                val attributions = DesktopChapterGuides.attributionsFor(
                    sources = data.sources,
                    usedSourceIds = used,
                    hasConnections = data.connections.isNotEmpty()
                )
                if (attributions.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_sources_heading)) {
                        attributions.forEach { line ->
                            Text(
                                line,
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }
            }

            // Connections come from cross_refs, present even in libraries
            // too old to have guide tables, so they render either way.
                if (data.connections.isNotEmpty()) {
                    GuideSection(DesktopStrings.text(DesktopStringKeys.desktop_guides_section_connections)) {
                        data.connections.forEach { connection ->
                            val range = if (connection.verseStart <= connection.verseEnd) {
                                connection.verseStart..connection.verseEnd
                            } else {
                                connection.verseEnd..connection.verseStart
                            }
                            val label = DesktopChapterGuides.passageLabel(
                                books,
                                connection.book,
                                connection.chapter,
                                range
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = DesktopChapterGuides.MIN_TARGET_DP.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceAlt.copy(alpha = 0.45f))
                                    .controlFocusRing(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) {
                                        onOpenReader(connection.book, connection.chapter, range.first)
                                    }
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = DesktopStrings.text(
                                            DesktopStringKeys.desktop_guides_connection_a11y,
                                            label
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    label,
                                    color = c.accent,
                                    fontSize = DesktopType.label,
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun GuideSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    GuideCard {
        Text(
            title,
            color = Emmaus.colors.accent,
            fontSize = DesktopType.eyebrow,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
            modifier = Modifier.semantics {
                heading()
                contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_guides_a11y_section, title)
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
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Row(
        Modifier
            .heightIn(min = DesktopChapterGuides.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceAlt)
            .controlFocusRing(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = c.muted, fontSize = DesktopType.caption)
        Text(
            value,
            color = c.ink,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold
        )
        Text("▾", color = c.muted, fontSize = DesktopType.caption)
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
            .heightIn(min = DesktopChapterGuides.MIN_TARGET_DP.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (enabled) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = description
                if (stateDescription != null) this.stateDescription = stateDescription
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) c.background else c.muted.copy(alpha = 0.55f),
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold
        )
    }
}
