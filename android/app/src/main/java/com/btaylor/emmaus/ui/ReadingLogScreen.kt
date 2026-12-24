package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.BookProgress
import com.btaylor.emmaus.data.ComicBookNames
import com.btaylor.emmaus.data.ReadingLogEntry
import com.btaylor.emmaus.data.ReadingLogModel
import com.btaylor.emmaus.data.ReferenceParser
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Compact card for Journey that previews "Bible read so far" and opens the
 * full reading log. Matches the desktop Journey card.
 */
@Composable
fun ReadingLogSummaryCard(vm: AppViewModel) {
    val c = Emmaus.colors
    val user = vm.user
    val books = vm.bible.books
    val today = LocalDate.now()
    val progress = user.readingProgress(books)
    val stats = user.readingStats(books, today)
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.6.dp, c.border, shape)
            .clickable(role = Role.Button) { vm.screen = Screen.READING_LOG }
            .semantics {
                role = Role.Button
                contentDescription = vm.text(
                    R.string.journey_reading_log_progress,
                    progress.percentLabel
                )
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.reading_log_title))
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.journey_reading_log_progress, progress.percentLabel),
                color = c.muted,
                fontSize = 9.5.sp
            )
        }
        Text(
            stringResource(
                R.string.journey_reading_log_counts,
                progress.chaptersRead,
                progress.totalChapters,
                progress.booksFinished,
                progress.books.size
            ),
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        LinearProgressIndicator(
            progress = { progress.fraction },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogStat("${stats.daysThisMonth}", stringResource(R.string.reading_log_days_this_month), Modifier.weight(1f))
            LogStat("${stats.chaptersThisMonth}", stringResource(R.string.reading_log_chapters_this_month), Modifier.weight(1f))
            LogStat("${stats.currentStreak}", stringResource(R.string.reading_log_current_streak), Modifier.weight(1f))
        }
        Text(
            stringResource(R.string.journey_reading_log_hint),
            color = c.muted,
            fontSize = 10.sp,
            lineHeight = 15.sp
        )
    }
}

/**
 * Reading log and "Bible read so far": day-by-day chapters read (in-app,
 * hand-added, and dated from the older history map), month/year totals,
 * streaks and a 66-book fill-in grid. Opened from Journey.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingLogScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val user = vm.user
    val books = vm.bible.books
    val today = LocalDate.now()
    var showAdd by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3200)
            notice = null
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
        ) {
            Text(
                stringResource(R.string.reading_log_back),
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.screen = Screen.JOURNEY }
                    .padding(vertical = 5.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.reading_log_title),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.reading_log_subtitle),
                color = c.muted,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
            notice?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.accent.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }

        val stats = user.readingStats(books, today)
        val progress = user.readingProgress(books)
        val entries = user.readingLogEntries()
        val days = ReadingLogModel.days(entries, books)

        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                LogCard {
                    SectionLabel(stringResource(R.string.reading_log_rhythm))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LogStat("${stats.daysThisMonth}", stringResource(R.string.reading_log_days_this_month), Modifier.weight(1f))
                        LogStat("${stats.chaptersThisMonth}", stringResource(R.string.reading_log_chapters_this_month), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LogStat("${stats.daysThisYear}", stringResource(R.string.reading_log_days_this_year), Modifier.weight(1f))
                        LogStat("${stats.chaptersThisYear}", stringResource(R.string.reading_log_chapters_this_year), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LogStat("${stats.currentStreak}", stringResource(R.string.reading_log_current_streak), Modifier.weight(1f))
                        LogStat("${stats.bestStreak}", stringResource(R.string.reading_log_best_streak), Modifier.weight(1f))
                    }
                    Text(
                        stringResource(R.string.reading_log_rhythm_hint),
                        color = c.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            item {
                LogCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(stringResource(R.string.reading_log_bible_so_far))
                        Spacer(Modifier.weight(1f))
                        Text(
                            progress.percentLabel,
                            color = c.accent,
                            fontFamily = ReadingFont,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        stringResource(
                            R.string.journey_reading_log_counts,
                            progress.chaptersRead,
                            progress.totalChapters,
                            progress.booksFinished,
                            progress.books.size
                        ),
                        color = c.ink.copy(alpha = 0.88f),
                        fontSize = 12.sp
                    )
                    LinearProgressIndicator(
                        progress = { progress.fraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = c.accent,
                        trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Text(
                        stringResource(R.string.reading_log_progress_hint),
                        color = c.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        progress.books.forEach { item ->
                            BookProgressTile(item) {
                                vm.open(item.book.id, 1)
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
                            SectionLabel(stringResource(R.string.reading_log_elsewhere_title))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.reading_log_elsewhere_body),
                                color = c.muted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                        LogButton(
                            label = stringResource(R.string.reading_log_add_reading),
                            description = stringResource(R.string.reading_log_add_reading),
                            primary = true
                        ) { showAdd = true }
                    }
                }
            }

            item {
                Column {
                    SectionLabel(stringResource(R.string.reading_log_day_by_day))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.reading_log_earlier_hint),
                        color = c.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                }
            }

            if (days.isEmpty()) {
                item {
                    LogCard {
                        Text(
                            stringResource(R.string.reading_log_empty),
                            color = c.muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                items(days, key = { it.date.toString() }) { day ->
                    LogCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ReadingLogModel.dayLabel(day.date, today),
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(day.date.toString(), color = c.muted, fontSize = 9.5.sp)
                            Spacer(Modifier.weight(1f))
                            Text(
                                pluralStringResource(R.plurals.reading_log_chapters_count, day.chapterCount, day.chapterCount),
                                color = c.muted,
                                fontSize = 9.5.sp
                            )
                        }
                        day.entries.forEach { entry ->
                            val bookName = books.firstOrNull { it.id == entry.book }?.name
                                ?: ComicBookNames[entry.book]
                                ?: "Book ${entry.book}"
                            val label = "$bookName ${entry.chapter}"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    label,
                                    color = c.ink,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(ReadingLogModel.sourceLabel(entry.source), color = c.muted, fontSize = 9.5.sp)
                                if (entry.source == ReadingLogEntry.SOURCE_MANUAL) {
                                    Box(
                                        Modifier
                                            .heightIn(min = 44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = vm.text(
                                                    R.string.reading_log_remove_a11y,
                                                    label,
                                                    entry.date.toString()
                                                )
                                            }
                                            .clickable(role = Role.Button) {
                                                user.removeManualReading(entry.date, entry.book, entry.chapter)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            stringResource(R.string.memory_remove),
                                            color = c.accent,
                                            fontSize = 10.sp,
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
        val parsedDate = ReadingLogModel.parseDate(dateText)
        val dateError = when {
            dateText.isBlank() -> vm.text(R.string.reading_log_date_error)
            parsedDate == null -> vm.text(R.string.reading_log_date_error)
            parsedDate.isAfter(today) -> vm.text(R.string.reading_log_date_future)
            else -> null
        }
        val parsedRef = remember(refText, books) { ReferenceParser.parse(refText, books) }
        val refError = when {
            refText.isBlank() -> null
            parsedRef == null -> vm.text(R.string.reading_log_ref_error)
            else -> null
        }
        val refBookName = parsedRef?.let { ref ->
            books.firstOrNull { it.id == ref.book }?.name ?: ComicBookNames[ref.book] ?: "Book ${ref.book}"
        }

        fun submitAdd() {
            val date = ReadingLogModel.parseDate(dateText) ?: return
            if (date.isAfter(today)) return
            val ref = parsedRef ?: return
            val added = user.addManualReading(date, ref.book, ref.chapter)
            val label = "$refBookName ${ref.chapter}"
            notice = if (added) {
                vm.text(R.string.reading_log_added_notice, label, date.toString())
            } else {
                vm.text(R.string.reading_log_already_notice, label, date.toString())
            }
            showAdd = false
        }

        Dialog(onDismissRequest = { showAdd = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(18.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(R.string.reading_log_title),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.reading_log_dialog_body),
                    color = c.muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = vm.text(R.string.reading_log_date_a11y) },
                    label = { Text(stringResource(R.string.reading_log_date_label)) },
                    singleLine = true,
                    isError = dateError != null,
                    textStyle = TextStyle(fontSize = 14.sp, color = c.ink),
                    colors = logFieldColors()
                )
                if (dateError != null) {
                    Text(dateError, color = c.red, fontSize = 10.sp)
                }
                OutlinedTextField(
                    value = refText,
                    onValueChange = { refText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = vm.text(R.string.reading_log_reference_a11y) },
                    label = { Text(stringResource(R.string.memory_reference)) },
                    placeholder = { Text(stringResource(R.string.reading_log_reference_placeholder), fontSize = 12.sp) },
                    singleLine = true,
                    isError = refError != null,
                    textStyle = TextStyle(fontSize = 14.sp, color = c.ink),
                    colors = logFieldColors()
                )
                when {
                    refError != null -> Text(refError, color = c.red, fontSize = 10.sp)
                    parsedRef != null -> Text(
                        if (parsedDate != null && !parsedDate.isAfter(today)) {
                            vm.text(
                                R.string.reading_log_logs_preview,
                                "${refBookName ?: "Book ${parsedRef.book}"} ${parsedRef.chapter}",
                                parsedDate.toString()
                            )
                        } else {
                            "${refBookName ?: "Book ${parsedRef.book}"} ${parsedRef.chapter}"
                        },
                        color = c.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                    else -> Text(
                        stringResource(R.string.reading_log_reference_hint),
                        color = c.muted,
                        fontSize = 10.sp
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    LogButton(
                        label = stringResource(R.string.common_action_cancel),
                        description = stringResource(R.string.common_action_cancel)
                    ) { showAdd = false }
                    LogButton(
                        label = stringResource(R.string.reading_log_add_reading),
                        description = stringResource(R.string.reading_log_add_reading),
                        primary = true,
                        enabled = dateError == null && parsedRef != null
                    ) { submitAdd() }
                }
            }
        }
    }
}

@Composable
private fun BookProgressTile(item: BookProgress, onClick: () -> Unit) {
    val c = Emmaus.colors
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
    val description = stringResource(
        R.string.reading_log_book_a11y,
        book.name,
        read,
        item.totalChapters
    )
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
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            book.short,
            color = foreground,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "$read/${item.totalChapters}",
            color = if (item.complete) c.background.copy(alpha = 0.9f) else c.muted,
            fontSize = 9.sp
        )
    }
}

@Composable
private fun LogCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .border(0.6.dp, c.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun LogStat(value: String, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(
            value,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(label, color = c.muted, fontSize = 8.5.sp)
    }
}

@Composable
private fun LogButton(
    label: String,
    description: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (primary) c.accent else c.surfaceAlt)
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
                !enabled -> c.muted.copy(alpha = 0.5f)
                primary -> c.background
                else -> c.ink.copy(alpha = 0.9f)
            },
            fontSize = 11.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun logFieldColors(): androidx.compose.material3.TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
