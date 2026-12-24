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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ComicBookNames
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Compact card for Journey that previews "Bible read so far" and opens the
 * full reading log.
 */
@Composable
fun ReadingLogSummaryCard(
    store: DesktopUserStore,
    bible: DesktopBible,
    onOpenLog: () -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val today = LocalDate.now()
    val progress = store.readingProgress(books)
    val stats = store.readingStats(books, today)
    val shape = RoundedCornerShape(DesktopMetrics.cardRadius)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.7.dp, c.border, shape)
            .controlFocusRing(shape)
            .semantics { role = Role.Button }
            .clickable(
                role = Role.Button,
                onClickLabel = DesktopStrings.text(DesktopStringKeys.desktop_reading_log_summary_a11y)
            ) { onOpenLog() }
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(DesktopStrings.text(DesktopStringKeys.reading_log_title))
            Spacer(Modifier.weight(1f))
            Text(
                DesktopStrings.text(DesktopStringKeys.desktop_reading_log_progress_link, progress.percentLabel),
                color = c.muted,
                fontSize = DesktopType.caption
            )
        }
        Text(
            DesktopStrings.text(
                DesktopStringKeys.desktop_reading_log_chapters_line,
                progress.chaptersRead,
                progress.totalChapters,
                progress.booksFinished,
                progress.books.size
            ),
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold
        )
        LinearProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DesktopStat("${stats.daysThisMonth}", DesktopStrings.text(DesktopStringKeys.reading_log_days_this_month), Modifier.weight(1f))
            DesktopStat("${stats.chaptersThisMonth}", DesktopStrings.text(DesktopStringKeys.reading_log_chapters_this_month), Modifier.weight(1f))
            DesktopStat("${stats.currentStreak}", DesktopStrings.text(DesktopStringKeys.journey_day_streak), Modifier.weight(1f))
        }
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_reading_log_summary_note),
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 19.sp
        )
    }
}

/**
 * Reading log and "Bible read so far": day-by-day chapters read (in-app,
 * hand-added, and dated from the older history map), month/year totals,
 * streaks and a 66-book fill-in grid. Auxiliary screen opened from Journey.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopReadingLogScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    onBack: () -> Unit,
    onOpen: (Int, Int, Int?) -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val today = LocalDate.now()
    var showAdd by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3200)
            notice = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .fillMaxHeight(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 30.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_back),
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .controlFocusRing(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = DesktopStrings.text(
                                    DesktopStringKeys.desktop_reading_log_back_a11y
                                )
                            }
                            .clickable(role = Role.Button, onClick = onBack)
                            .padding(vertical = 6.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_subtitle),
                        color = c.muted,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    notice?.let { message ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            message,
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accent.copy(alpha = 0.08f))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                                .semantics { contentDescription = message }
                        )
                    }
                }
            }

            item {
                val stats = store.readingStats(books, today)
                LogCard {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.reading_log_rhythm))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DesktopStat("${stats.daysThisMonth}", DesktopStrings.text(DesktopStringKeys.reading_log_days_this_month), Modifier.weight(1f))
                        DesktopStat("${stats.chaptersThisMonth}", DesktopStrings.text(DesktopStringKeys.reading_log_chapters_this_month), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DesktopStat("${stats.daysThisYear}", DesktopStrings.text(DesktopStringKeys.reading_log_days_this_year), Modifier.weight(1f))
                        DesktopStat("${stats.chaptersThisYear}", DesktopStrings.text(DesktopStringKeys.reading_log_chapters_this_year), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DesktopStat("${stats.currentStreak}", DesktopStrings.text(DesktopStringKeys.reading_log_current_streak), Modifier.weight(1f))
                        DesktopStat("${stats.bestStreak}", DesktopStrings.text(DesktopStringKeys.reading_log_best_streak), Modifier.weight(1f))
                    }
                    Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_rhythm_hint),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
            }

            item {
                val progress = store.readingProgress(books)
                LogCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(DesktopStrings.text(DesktopStringKeys.reading_log_bible_so_far))
                        Spacer(Modifier.weight(1f))
                        Text(
                            progress.percentLabel,
                            color = c.accent,
                            fontFamily = ReadingFont,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        DesktopStrings.text(
                            DesktopStringKeys.desktop_reading_log_chapters_line,
                            progress.chaptersRead,
                            progress.totalChapters,
                            progress.booksFinished,
                            progress.books.size
                        ),
                        color = c.ink.copy(alpha = 0.88f),
                        fontSize = DesktopType.body
                    )
                    LinearProgressIndicator(
                        progress = { progress.fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = c.accent,
                        trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_progress_hint),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        progress.books.forEach { item ->
                            val book = item.book
                            val read = item.chaptersRead
                            val background = when {
                                item.complete -> c.accent
                                read > 0 -> c.accent.copy(alpha = 0.10f + 0.30f * item.fraction)
                                else -> c.surfaceAlt
                            }
                            val foreground = when {
                                item.complete -> c.background
                                read > 0 -> c.ink
                                else -> c.muted
                            }
                            Column(
                                Modifier
                                    .width(76.dp)
                                    .heightIn(min = 46.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(background)
                                    .border(
                                        0.6.dp,
                                        if (read > 0) c.accent.copy(alpha = 0.40f) else c.border,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .controlFocusRing(RoundedCornerShape(9.dp))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = DesktopStrings.text(
                                            DesktopStringKeys.reading_log_book_a11y,
                                            book.name,
                                            read,
                                            item.totalChapters
                                        )
                                    }
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = DesktopStrings.text(
                                            DesktopStringKeys.desktop_reading_log_open_book_a11y,
                                            book.name
                                        )
                                    ) { onOpen(book.id, 1, null) }
                                    .padding(horizontal = 7.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    book.short,
                                    color = foreground,
                                    fontSize = DesktopType.eyebrow,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "$read/${item.totalChapters}",
                                    color = if (item.complete) c.background.copy(alpha = 0.9f) else c.muted,
                                    fontSize = DesktopType.eyebrow
                                )
                            }
                        }
                    }
                }
            }

            item {
                LogCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            SectionLabel(DesktopStrings.text(DesktopStringKeys.reading_log_elsewhere_title))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                DesktopStrings.text(DesktopStringKeys.reading_log_elsewhere_body),
                                color = c.muted,
                                fontSize = DesktopType.body,
                                lineHeight = 21.sp
                            )
                        }
                        DesktopActionPill(
                            DesktopStrings.text(DesktopStringKeys.reading_log_add_reading),
                            primary = true
                        ) { showAdd = true }
                    }
                }
            }

            val days = DesktopReadingLog.days(store.readingLogEntries(), books)
            item {
                Column {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.reading_log_day_by_day))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_earlier_hint),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
            }
            if (days.isEmpty()) {
                item {
                    LogCard {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.reading_log_empty),
                            color = c.muted,
                            fontSize = DesktopType.body,
                            lineHeight = 22.sp
                        )
                    }
                }
            } else {
                items(days, key = { it.date.toString() }) { day ->
                    LogCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                DesktopReadingLog.dayLabel(day.date, today),
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                day.date.toString(),
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                DesktopStrings.plural(DesktopStringKeys.reading_log_chapters_count, day.chapterCount),
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                        }
                        day.entries.forEach { entry ->
                            val bookName = books.firstOrNull { it.id == entry.book }?.name
                                ?: ComicBookNames[entry.book]
                                ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, entry.book)
                            val label = "$bookName ${entry.chapter}"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    label,
                                    color = c.ink,
                                    fontSize = DesktopType.body,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    DesktopReadingLog.sourceLabel(entry.source),
                                    color = c.muted,
                                    fontSize = DesktopType.caption
                                )
                                if (entry.source == ReadingLogEntry.SOURCE_MANUAL) {
                                    Box(
                                        Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .controlFocusRing(RoundedCornerShape(8.dp))
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = DesktopStrings.text(
                                                    DesktopStringKeys.reading_log_remove_a11y,
                                                    label,
                                                    entry.date.toString()
                                                )
                                            }
                                            .clickable(role = Role.Button) {
                                                store.removeManualReading(entry.date, entry.book, entry.chapter)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_action),
                                            color = c.accent,
                                            fontSize = DesktopType.caption,
                                            fontWeight = FontWeight.SemiBold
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

    if (showAdd) {
        var dateText by remember { mutableStateOf(today.toString()) }
        var refText by remember { mutableStateOf("") }
        val parsedDate = DesktopReadingLog.parseDate(dateText)
        val dateError = when {
            dateText.isBlank() -> DesktopStrings.text(DesktopStringKeys.reading_log_date_error)
            parsedDate == null -> DesktopStrings.text(DesktopStringKeys.reading_log_date_error)
            parsedDate.isAfter(today) -> DesktopStrings.text(DesktopStringKeys.reading_log_date_future)
            else -> null
        }
        val parsedRef = remember(refText, books) { DesktopReferenceParser.parse(refText, books) }
        val refError = when {
            refText.isBlank() -> null
            parsedRef == null -> DesktopStrings.text(DesktopStringKeys.reading_log_ref_error)
            else -> null
        }
        val refBookName = parsedRef?.let { ref ->
            books.firstOrNull { it.id == ref.book }?.name
                ?: ComicBookNames[ref.book]
                ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, ref.book)
        }

        fun submitAdd() {
            val date = DesktopReadingLog.parseDate(dateText) ?: return
            if (date.isAfter(today)) return
            val ref = parsedRef ?: return
            val added = store.addManualReading(date, ref.book, ref.chapter)
            val name = books.firstOrNull { it.id == ref.book }?.name
                ?: ComicBookNames[ref.book]
                ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, ref.book)
            val reference = "$name ${ref.chapter}"
            notice = if (added) {
                DesktopStrings.text(DesktopStringKeys.reading_log_added_notice, reference, date.toString())
            } else {
                DesktopStrings.text(DesktopStringKeys.reading_log_already_notice, reference, date.toString())
            }
            showAdd = false
        }

        Dialog(onDismissRequest = { showAdd = false }) {
            Column(
                Modifier
                    .widthIn(min = 340.dp, max = 520.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .semantics {
                        paneTitle = DesktopA11y.dialogTitle(
                            DesktopStrings.text(DesktopStringKeys.desktop_reading_log_add_dialog_title)
                        )
                    }
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_reading_log_add_dialog_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.reading_log_dialog_body),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = DesktopStrings.text(DesktopStringKeys.reading_log_date_a11y)
                        },
                    label = { Text(DesktopStrings.text(DesktopStringKeys.reading_log_date_label)) },
                    singleLine = true,
                    isError = dateError != null,
                    textStyle = TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
                    colors = logFieldColors()
                )
                if (dateError != null) {
                    Text(dateError, color = c.red, fontSize = DesktopType.caption)
                }
                OutlinedTextField(
                    value = refText,
                    onValueChange = { refText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = DesktopStrings.text(DesktopStringKeys.reading_log_reference_a11y)
                        },
                    label = { Text(DesktopStrings.text(DesktopStringKeys.memory_reference)) },
                    placeholder = {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.reading_log_reference_placeholder),
                            fontSize = DesktopType.body
                        )
                    },
                    singleLine = true,
                    isError = refError != null,
                    textStyle = TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
                    colors = logFieldColors()
                )
                when {
                    refError != null -> Text(refError, color = c.red, fontSize = DesktopType.caption)
                    parsedRef != null -> {
                        val reference = "${refBookName ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, parsedRef.book)} ${parsedRef.chapter}"
                        val preview = if (parsedDate != null && !parsedDate.isAfter(today)) {
                            DesktopStrings.text(DesktopStringKeys.reading_log_logs_preview, reference, parsedDate.toString())
                        } else {
                            DesktopStrings.text(DesktopStringKeys.desktop_reading_log_logs_preview_no_date, reference)
                        }
                        Text(
                            preview,
                            color = c.accent,
                            fontSize = DesktopType.caption,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    else -> Text(
                        DesktopStrings.text(DesktopStringKeys.reading_log_reference_hint),
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_cancel)) { showAdd = false }
                    DesktopActionPill(
                        label = DesktopStrings.text(DesktopStringKeys.desktop_reading_log_add_dialog_title),
                        primary = true,
                        enabled = dateError == null && parsedRef != null
                    ) { submitAdd() }
                }
            }
        }
    }
}

@Composable
private fun LogCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun logFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
