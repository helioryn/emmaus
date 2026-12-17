package com.btaylor.emmaus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.ActivityRhythm
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.ReadingLocation
import com.btaylor.emmaus.data.refLabel
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val last = vm.user.lastReading ?: ReadingLocation(vm.bookId, vm.chapter)
    val lastBook = vm.bible.book(last.book)
    val preview = remember(last.book, last.chapter, vm.translationCode) {
        vm.versePreview(last.book, last.chapter)
    }
    val daily = remember(vm.translationCode) { vm.dailyVerse() }
    val recentReads = vm.recentReadings(6).drop(1)
    val recentNotes = vm.recentNotes(3)
    val greeting = when (LocalTime.now().hour) {
        in 0..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))

    Column(Modifier.fillMaxSize().background(c.background)) {
        HomeTopBar(
            greeting = greeting,
            date = date,
            streak = vm.streak,
            onSearch = { vm.screen = Screen.SEARCH },
            onSettings = { vm.settingsOpen = true }
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 4.dp,
                bottom = 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ContinueCard(
                    book = lastBook,
                    chapter = last.chapter,
                    preview = preview,
                    translation = vm.activeTranslation.short,
                    onOpen = { vm.open(last.book, last.chapter) }
                )
            }

            item {
                VerseOfDayCard(
                    reference = refLabel(vm.bible.book(daily.book), daily.chapter, daily.verse),
                    text = daily.text,
                    onOpen = { vm.open(daily.book, daily.chapter, daily.verse) }
                )
            }

            item {
                if (vm.user.notes.isEmpty() && vm.user.highlights.isEmpty() && vm.user.bookmarks.isEmpty()) {
                    StartHereCard(role = vm.user.setting("role"))
                } else StatsRow(
                    chapters = vm.user.chaptersRead,
                    notes = vm.user.notes.size,
                    bookmarks = vm.user.bookmarks.size
                )
            }

            item { RhythmHeroCard(vm) }

            item { FollowHomeCard(vm) }

            item { HomePlanCard(vm) }
            item { HomeSermonsCard(vm) }

            if (recentReads.isNotEmpty()) {
                item {
                    Column {
                        SectionLabel("Jump back in")
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recentReads, key = { "${it.book}-${it.chapter}" }) { location ->
                                val book = vm.bible.book(location.book)
                                Column(
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.surface)
                                        .border(0.6.dp, c.border, RoundedCornerShape(10.dp))
                                        .clickable { vm.open(location.book, location.chapter) }
                                        .padding(horizontal = 13.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        book?.name ?: "Book",
                                        color = c.ink,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text("Chapter ${location.chapter}", color = c.muted, fontSize = 9.5.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (recentNotes.isNotEmpty()) {
                item { RecentNotesCard(vm, recentNotes) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedButton(
                        onClick = { vm.bookPickerOpen = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Icon(Icons.Outlined.MenuBook, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Browse books", color = c.ink, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = { vm.screen = Screen.SEARCH },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Search", color = c.ink, fontSize = 11.5.sp)
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun HomeTopBar(
    greeting: String,
    date: String,
    streak: Int,
    onSearch: () -> Unit,
    onSettings: () -> Unit
) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    greeting,
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(date, color = c.muted, fontSize = 11.5.sp)
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(c.surface)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (streak > 0) c.accent else c.muted.copy(alpha = 0.5f),
                    modifier = Modifier.width(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (streak == 1) "1 day" else "$streak days",
                    color = c.ink,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            IconButton(onClick = onSearch) {
                Icon(Icons.Outlined.Search, contentDescription = "Search", tint = c.muted)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = c.muted)
            }
        }
    }
}

@Composable
private fun ContinueCard(
    book: Book?,
    chapter: Int,
    preview: String,
    translation: String,
    onOpen: () -> Unit
) {
    val c = Emmaus.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(c.surface, c.accent.copy(alpha = 0.10f))
                )
            )
            .border(0.7.dp, c.border, shape)
            .clickable(onClick = onOpen)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "CONTINUE READING",
                color = c.accent,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.ArrowForward, contentDescription = null, tint = c.accent, modifier = Modifier.width(17.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                book?.name ?: "Scripture",
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(9.dp))
            Text(
                "$chapter",
                color = c.accent.copy(alpha = 0.85f),
                fontFamily = ReadingFont,
                fontSize = 29.sp,
                fontWeight = FontWeight.Light
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            preview,
            color = c.muted,
            fontFamily = ReadingFont,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmmausPill(translation)
            Spacer(Modifier.width(8.dp))
            Text(
                "${book?.chapters ?: 0} chapters in this book",
                color = c.muted.copy(alpha = 0.75f),
                fontSize = 9.5.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                "Continue →",
                color = c.accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun VerseOfDayCard(reference: String, text: String, onOpen: () -> Unit) {
    val c = Emmaus.colors
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.7.dp, c.border, shape)
            .clickable(onClick = onOpen)
            .padding(17.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Verse for today")
            Spacer(Modifier.weight(1f))
            Text(reference, color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(9.dp))
        Text(
            text,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 16.sp,
            lineHeight = 23.sp
        )
        Spacer(Modifier.height(8.dp))
        Row {
            Spacer(Modifier.weight(1f))
            Text("Open passage →", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun StartHereCard(role: String) {
    val c = Emmaus.colors
    val tips = if (role == "study" || role == "teach") {
        listOf(
            "Tap a word in the text for its Strong's number, original form and every occurrence.",
            "Tap a verse number to open cross-references and commentary.",
            "Open Library, then Word study, to explore a Hebrew or Greek word directly."
        )
    } else {
        listOf(
            "Tap a verse number to see its cross-references and commentary.",
            "Search finds any word in the translation you are reading.",
            "Pick a reading plan in Library when you want a path through Scripture."
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text("START HERE", color = c.muted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
        tips.forEach { tip ->
            Text(
                tip,
                color = c.ink,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 9.dp)
            )
        }
    }
}

@Composable
private fun StatsRow(chapters: Int, notes: Int, bookmarks: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard(chapters, "Chapters", Modifier.weight(1f))
        StatCard(notes, "Notes", Modifier.weight(1f))
        StatCard(bookmarks, "Bookmarks", Modifier.weight(1f))
    }
}

/**
 * The hero Rhythm card: lit lanterns for the last fortnight, streak and year
 * progress. All local, from activity days in `user.json`.
 */
@Composable
private fun RhythmHeroCard(vm: AppViewModel) {
    val c = Emmaus.colors
    val user = vm.user
    val days = user.readingDaysThisYear
    val elapsed = LocalDate.now().dayOfYear
    val fraction = if (elapsed > 0) (days.toFloat() / elapsed).coerceIn(0f, 1f) else 0f
    val recent = user.recentActivityDays(14)
    val best = remember(user.activityDays.size, user.activityDays.keys.toList()) {
        ActivityRhythm.stats(user.activityDays.keys).bestStreak
    }
    val progress = vm.milestoneProgress()
    val next = progress.filter { !it.earned }.minByOrNull { it.remaining.toFloat() / it.target.coerceAtLeast(1) }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(c.surface, c.accent.copy(alpha = 0.09f))))
            .border(0.7.dp, c.accent.copy(alpha = 0.22f), shape)
            .clickable { vm.screen = Screen.JOURNEY }
            .padding(17.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Reading rhythm")
            Spacer(Modifier.weight(1f))
            Text("$days of $elapsed days", color = c.muted, fontSize = 9.5.sp)
            Spacer(Modifier.width(4.dp))
            Text("→", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(52.dp)) {
            val count = recent.size
            if (count == 0) return@Canvas
            val step = size.width / (count - 1).coerceAtLeast(1)
            val mid = size.height * 0.6f
            val path = Path()
            for (i in 0 until count) {
                val wave = if (i == 0) 0f else ((i % 2).toFloat() - 0.5f) * size.height * 0.2f
                val x = i * step
                val y = mid + wave
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = c.border.copy(alpha = 0.8f), style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round))
            for (i in 0 until count) {
                val wave = if (i == 0) 0f else ((i % 2).toFloat() - 0.5f) * size.height * 0.2f
                val x = i * step
                val y = mid + wave
                if (recent[i].read) {
                    drawCircle(color = c.accent.copy(alpha = 0.16f), radius = 9.dp.toPx(), center = Offset(x, y - 7.dp.toPx()))
                    drawCircle(color = c.accent, radius = 3.2.dp.toPx(), center = Offset(x, y - 7.dp.toPx()))
                } else {
                    drawCircle(color = c.surface, radius = 2.8.dp.toPx(), center = Offset(x, y))
                    drawCircle(color = c.border, radius = 2.8.dp.toPx(), center = Offset(x, y), style = Stroke(width = 1.dp.toPx()))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActivityStat(user.streak, "day streak", Modifier.weight(1f))
            ActivityStat(best, "best streak", Modifier.weight(1f))
            ActivityStat(user.readingDaysTotal, "days read", Modifier.weight(1f))
        }
        next?.let { item ->
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.accent.copy(alpha = 0.07f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("NEXT MARK", color = c.accent, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(7.dp))
                Text(
                    "${item.milestone.title} · ${item.remaining} to go",
                    color = c.ink.copy(alpha = 0.85f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

/** Threads you're following plus the next guided path, all one tap away. */
@Composable
private fun FollowHomeCard(vm: AppViewModel) {
    val c = Emmaus.colors
    val user = vm.user
    val active = user.activeThread
    val path = GuidedPaths.all.firstOrNull { !user.isPathComplete(it) } ?: GuidedPaths.all.firstOrNull()
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .border(0.7.dp, c.border, shape)
            .clickable { vm.screen = Screen.FOLLOW }
            .padding(17.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Follow")
            Spacer(Modifier.weight(1f))
            Text("${user.threads.size} ${if (user.threads.size == 1) "thread" else "threads"}", color = c.muted, fontSize = 9.5.sp)
            Spacer(Modifier.width(4.dp))
            Text("→", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            active?.title ?: "Follow a thread through Scripture",
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (active != null && active.stops.isNotEmpty()) {
                active.stops.takeLast(3).joinToString("  ·  ") { loc ->
                    refLabel(vm.bible.book(loc.book), loc.chapter, loc.verse ?: 1)
                }
            } else {
                "Tap a cross-reference in Study and it is saved as you go."
            },
            color = c.muted,
            fontSize = 10.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        path?.let { item ->
            val done = user.completedPathStops(item)
            val total = item.stops.size
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accent.copy(alpha = 0.07f))
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("GUIDED PATH", color = c.accent, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.0.sp)
                    Text(
                        item.title,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Text(
                    if (user.isPathComplete(item)) "Complete ✓" else "$done of $total",
                    color = c.muted,
                    fontSize = 9.5.sp
                )
            }
        }
    }
}

@Composable
private fun ActivityStat(value: Int, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(
            "$value",
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(label, color = c.muted, fontSize = 8.5.sp)
    }
}

@Composable
private fun StatCard(value: Int, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surface)
            .border(0.6.dp, c.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            "$value",
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(label, color = c.muted, fontSize = 9.sp)
    }
}

@Composable
private fun RecentNotesCard(vm: AppViewModel, notes: List<BookNote>) {
    val c = Emmaus.colors
    val formatter = SimpleDateFormat("MMM d", Locale.getDefault())
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionLabel("Recent notes")
            Spacer(Modifier.weight(1f))
            Text(
                "All notes",
                color = c.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { vm.screen = Screen.NOTEBOOK }
            )
        }
        notes.forEachIndexed { index, note ->
            HorizontalDivider(color = c.border.copy(alpha = 0.5f), modifier = Modifier.padding(horizontal = 13.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { vm.openNote(note.book, note.chapter, note.verse) }
                    .padding(horizontal = 13.dp, vertical = 9.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    refLabel(vm.bible.book(note.book), note.chapter, note.verse),
                    color = c.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(100.dp)
                )
                Text(
                    note.body,
                    color = c.muted,
                    fontFamily = ReadingFont,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (note.updated > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        formatter.format(Date(note.updated)),
                        color = c.muted.copy(alpha = 0.55f),
                        fontSize = 8.5.sp
                    )
                }
            }
        }
    }
}


@Composable
private fun HomeSermonsCard(vm: AppViewModel) {
    val c = Emmaus.colors
    val latest = vm.user.sermons.firstOrNull()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .clickable { vm.screen = Screen.SERMONS }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Sermons")
            Spacer(Modifier.weight(1f))
            Text("${vm.user.sermons.size}", color = c.muted, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            latest?.displayTitle ?: "Prepare a sermon",
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            latest?.let { "${it.reference.ifBlank { "No text" }} · ${it.status.replaceFirstChar { c -> c.uppercase() }}" }
                ?: "Start from a template; the text and study tools are here.",
            color = c.muted,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun HomePlanCard(vm: AppViewModel) {
    val c = Emmaus.colors
    val definition = vm.planDefinition(vm.activePlanId) ?: PlanLibrary.definitions.first()
    val completed = vm.planCompleted(definition)
    val next = vm.currentPlanDay(definition)
    val fraction = if (definition.days == 0) 0f else completed.toFloat() / definition.days
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
            .clickable {
                vm.selectPlan(definition)
                vm.openPlanId = definition.id
                vm.screen = Screen.PLANS
            }
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Reading plan")
            Spacer(Modifier.weight(1f))
            Text("$completed / ${definition.days} days", color = c.muted, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(definition.name, color = c.ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (next != null) "Day ${next.day} · ${next.label}" else "Plan complete",
                color = c.muted,
                fontSize = 10.5.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.Outlined.ArrowForward, contentDescription = null, tint = c.accent, modifier = Modifier.width(16.dp))
        }
    }
}
