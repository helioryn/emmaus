package com.btaylor.emmaus.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.data.ActivityRhythm
import com.btaylor.emmaus.data.DailyVerse
import com.btaylor.emmaus.data.GuidedPath
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.MilestoneCategory
import com.btaylor.emmaus.data.MilestoneProgress
import com.btaylor.emmaus.data.TrailLocation
import com.btaylor.emmaus.data.refLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun DesktopHomeScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    translationCode: String,
    onContinue: (Int, Int) -> Unit,
    onOpenReference: (SearchReference) -> Unit,
    onOpenJourney: () -> Unit,
    onOpenFollow: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenPacks: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenSermons: () -> Unit
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val last = store.lastReading
    val progress = store.progress(books)
    val next = progress.filter { !it.earned }.minByOrNull { it.remaining.toFloat() / it.target.coerceAtLeast(1) }
    var referenceQuery by remember { mutableStateOf("") }
    var showGoTo by remember { mutableStateOf(false) }
    val parsedReference = remember(referenceQuery, books) {
        DesktopReferenceParser.parse(referenceQuery, books)
    }
    val today = LocalDate.now()
    var dailyVerse by remember(translationCode) { mutableStateOf<DailyVerse?>(null) }
    LaunchedEffect(translationCode, today) {
        dailyVerse = withContext(Dispatchers.IO) {
            DesktopDailyVerse.resolve(today, translationCode) { code, book, chapter, verse ->
                bible.verseText(code, book, chapter, verse)
            }
        }
    }
    val recentReads = store.recentReadings(6)
    fun goToParsedReference() {
        val reference = parsedReference ?: return
        onOpenReference(reference)
        referenceQuery = ""
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 26.dp)
    ) {
        Text("Home", color = c.ink, fontFamily = ReadingFont, fontSize = DesktopType.title, fontWeight = FontWeight.SemiBold)
        Text(
            "Welcome back. Your reading, rhythm and threads stay on this device.",
            color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(Modifier.height(20.dp))
        val continueBookName = last?.let { bible.book(it.book)?.name } ?: "John"
        val continueChapter = last?.chapter ?: 1
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                .background(Brush.linearGradient(listOf(c.surface, c.accent.copy(alpha = 0.10f))))
                .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
                .semantics {
                    role = Role.Button
                    contentDescription = "Continue reading $continueBookName $continueChapter"
                }
                .clickable(role = Role.Button) {
                    val loc = last
                    if (loc != null) onContinue(loc.book, loc.chapter) else onContinue(43, 1)
                }
                .padding(22.dp)
        ) {
            Text("CONTINUE READING", color = c.accent, fontSize = DesktopType.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(8.dp))
            val bookName = continueBookName
            val chapter = continueChapter
            Text("$bookName $chapter", color = c.ink, fontFamily = ReadingFont, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Open where you left off →", color = c.muted, fontSize = 14.5.sp)
        }
        Spacer(Modifier.height(16.dp))

        // Today's Reading for the active plan (or an invitation to choose one)
        TodayReadingCard(
            store = store,
            bible = bible,
            onOpenPlans = onOpenPlans,
            onOpenReference = onOpenReference
        )
        Spacer(Modifier.height(16.dp))

        // Verse for today (deterministic daily reference, same list as Android/macOS)
        dailyVerse?.let { daily ->
            val dailyReference = refLabel(bible.book(daily.book), daily.chapter, daily.verse)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                    .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .semantics {
                        role = Role.Button
                        contentDescription = "Open verse for today: $dailyReference. ${daily.text}"
                    }
                    .clickable(role = Role.Button) {
                        onOpenReference(SearchReference(daily.book, daily.chapter, daily.verse))
                    }
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Verse for today")
                    Spacer(Modifier.weight(1f))
                    Text(
                        refLabel(bible.book(daily.book), daily.chapter, daily.verse),
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    daily.text.ifBlank { "Open the passage to read today's verse." },
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 17.sp,
                    lineHeight = 25.sp
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    Spacer(Modifier.weight(1f))
                    Text("Open passage →", color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Jump Back In (recent passages from persisted history)
        if (recentReads.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                    .padding(18.dp)
            ) {
                SectionLabel("Jump back in")
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recentReads.forEach { location ->
                        val book = bible.book(location.book)
                        Text(
                            "${book?.short ?: "Book"} ${location.chapter}",
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent.copy(alpha = 0.09f))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Open ${book?.name ?: "Book"} ${location.chapter}"
                                }
                                .clickable(role = Role.Button) {
                                    onContinue(location.book, location.chapter)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Go to reference
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                .padding(18.dp)
        ) {
            SectionLabel("Go to reference")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = referenceQuery,
                    onValueChange = { referenceQuery = it },
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Go to Bible reference" }
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                                goToParsedReference()
                                true
                            } else {
                                false
                            }
                        },
                    placeholder = { Text("John 3:16, Ps 23…", fontSize = 15.5.sp) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontSize = DesktopType.bodyLarge,
                        color = c.ink
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = c.background,
                        unfocusedContainerColor = c.background,
                        focusedIndicatorColor = c.accent,
                        unfocusedIndicatorColor = c.border
                    )
                )
                Spacer(Modifier.width(8.dp))
                DesktopActionPill("Go", primary = true, enabled = parsedReference != null) {
                    goToParsedReference()
                }
            }
            if (referenceQuery.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (parsedReference != null) {
                        "Go to ${parsedReference.label(books)}"
                    } else {
                        "Try a book name and chapter, like John 3:16 or Ps 23."
                    },
                    color = if (parsedReference != null) c.accent else c.red,
                    fontSize = DesktopType.label,
                    fontWeight = if (parsedReference != null) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        // Reading Rhythm hero
        val recent = store.recentActivityDays(14)
        val daysThisYear = store.readingDaysThisYear
        val elapsed = java.time.LocalDate.now().dayOfYear
        val fraction = if (elapsed > 0) (daysThisYear.toFloat() / elapsed).coerceIn(0f, 1f) else 0f
        val rhythm = ActivityRhythm.stats(store.activityDays.keys)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                .background(Brush.linearGradient(listOf(c.surface, c.accent.copy(alpha = 0.09f))))
                .border(0.7.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(DesktopMetrics.cardRadius))
                .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
                .semantics {
                    role = Role.Button
                    contentDescription = "Open Journey: reading rhythm"
                }
                .clickable(role = Role.Button, onClick = onOpenJourney)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Reading rhythm")
                Spacer(Modifier.weight(1f))
                Text("$daysThisYear of $elapsed days  →", color = c.muted, fontSize = DesktopType.caption)
            }
            Spacer(Modifier.height(12.dp))
            Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                val count = recent.size
                if (count > 1) {
                    val step = size.width / (count - 1)
                    val mid = size.height * 0.58f
                    val path = Path()
                    for (i in 0 until count) {
                        val wave = if (i == 0) 0f else (if (i % 2 == 0) 1f else -1f) * size.height * 0.15f
                        val x = i * step
                        val y = mid + wave
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = c.border.copy(alpha = 0.8f), style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round))
                }
                if (count > 0) {
                    val step = size.width / (count - 1).coerceAtLeast(1)
                    val mid = size.height * 0.58f
                    for (i in 0 until count) {
                        val wave = if (i == 0) 0f else (if (i % 2 == 0) 1f else -1f) * size.height * 0.15f
                        val x = i * step
                        val y = mid + wave
                        if (recent[i].read) {
                            drawCircle(c.accent.copy(alpha = 0.16f), radius = 10.dp.toPx(), center = Offset(x, y - 6.dp.toPx()))
                            drawCircle(c.accent, radius = 3.4.dp.toPx(), center = Offset(x, y - 6.dp.toPx()))
                        } else {
                            drawCircle(c.surface, radius = 2.8.dp.toPx(), center = Offset(x, y))
                            drawCircle(c.border, radius = 2.8.dp.toPx(), center = Offset(x, y), style = Stroke(width = 1.dp.toPx()))
                        }
                    }
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = c.accent,
                trackColor = c.border.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DesktopStat("${store.streak}", "day streak", Modifier.weight(1f))
                DesktopStat("${rhythm.bestStreak}", "best streak", Modifier.weight(1f))
                DesktopStat("${store.readingDaysTotal}", "days read", Modifier.weight(1f))
            }
            next?.let { item ->
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.accent.copy(alpha = 0.07f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("NEXT MARK", color = c.accent, fontSize = DesktopType.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
                    Spacer(Modifier.width(9.dp))
                    Text("${item.milestone.title} · ${item.remaining} to go", color = c.ink.copy(alpha = 0.85f), fontSize = DesktopType.label)
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Follow card
        val active = store.activeThread
        val path = GuidedPaths.all.firstOrNull { !store.isPathComplete(it) } ?: GuidedPaths.all.firstOrNull()
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                .controlFocusRing(RoundedCornerShape(DesktopMetrics.cardRadius))
                .semantics {
                    role = Role.Button
                    contentDescription = "Open Follow: threads and guided paths"
                }
                .clickable(role = Role.Button, onClick = onOpenFollow)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Follow")
                Spacer(Modifier.weight(1f))
                val threadsLabel = if (store.threads.size == 1) "thread" else "threads"
                Text("${store.threads.size} $threadsLabel  →", color = c.muted, fontSize = DesktopType.caption)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                active?.title ?: "Follow a thread through Scripture",
                color = c.ink, fontFamily = ReadingFont, fontSize = 22.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (active != null && active.stops.isNotEmpty()) {
                    active.stops.takeLast(3).joinToString("  ·  ") { loc ->
                        refLabel(bible.book(loc.book), loc.chapter, loc.verse ?: 1)
                    }
                } else {
                    "Click a cross-reference in Study and it is saved as you go."
                },
                color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            path?.let { item ->
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.accent.copy(alpha = 0.07f))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("GUIDED PATH", color = c.accent, fontSize = DesktopType.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.1.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(item.title, color = c.ink, fontFamily = ReadingFont, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        if (store.isPathComplete(item)) "Complete ✓"
                        else "${store.completedPathStops(item)} of ${item.stops.size}",
                        color = c.muted, fontSize = DesktopType.caption
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Quick actions
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
                .padding(18.dp)
        ) {
            SectionLabel("Quick actions")
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DesktopActionPill("Go to reference") { showGoTo = true }
                DesktopActionPill("Search", onClick = onOpenSearch)
                DesktopActionPill("Plans", onClick = onOpenPlans)
                DesktopActionPill("Sermons", onClick = onOpenSermons)
                DesktopActionPill("Notes", onClick = onOpenNotes)
                DesktopActionPill("Packs", onClick = onOpenPacks)
                DesktopActionPill("Settings", onClick = onOpenSettings)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
    if (showGoTo) {
        ReferenceJumpDialog(
            bible = bible,
            onDismiss = { showGoTo = false },
            onGo = { reference -> onOpenReference(reference) }
        )
    }
}

@Composable
private fun DesktopStat(value: String, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(value, color = c.ink, fontFamily = ReadingFont, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = c.muted, fontSize = DesktopType.caption)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopJourneyScreen(store: DesktopUserStore, bible: DesktopBible, onBack: () -> Unit) {
    val c = Emmaus.colors
    var view by remember { mutableStateOf(store.setting("journeyView", "road").let { if (it == "garden") "garden" else "road" }) }
    var selected by remember { mutableStateOf<MilestoneProgress?>(null) }
    val showBackfill = remember { store.backfillCount > 0 && store.setting("milestonesBackfillSeen") != "1" }
    LaunchedEffect(Unit) {
        if (showBackfill) store.setSetting("milestonesBackfillSeen", "1")
    }
    val progress = store.progress(bible.books)
    val rhythm = ActivityRhythm.stats(store.activityDays.keys)
    val next = progress.filter { !it.earned }.minByOrNull { it.remaining.toFloat() / it.target.coerceAtLeast(1) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 30.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("← Home", color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .controlFocusRing(RoundedCornerShape(8.dp))
                        .semantics { role = Role.Button; contentDescription = "Back to Home" }
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(vertical = 6.dp))
                Spacer(Modifier.height(4.dp))
                Text("Journey", color = c.ink, fontFamily = ReadingFont, fontSize = 31.sp, fontWeight = FontWeight.SemiBold)
                Text("Your rhythm, your garden, and the marks along the way.", color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        item {
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(c.surfaceAlt).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("road" to "Road", "garden" to "Garden").forEach { (id, label) ->
                    val active = view == id
                    Text(
                        label,
                        color = if (active) c.background else c.muted,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (active) c.accent else Color.Transparent)
                            .controlFocusRing()
                            .selectable(
                                selected = active,
                                role = Role.Tab,
                                onClick = {
                                    view = id
                                    store.setSetting("journeyView", id)
                                }
                            )
                            .semantics {
                                role = Role.Tab
                                this.selected = active
                                contentDescription = "$label view"
                                stateDescription = DesktopA11y.selectedState(active)
                            }
                            .padding(horizontal = 22.dp, vertical = 9.dp)
                    )
                }
            }
        }
        item {
            if (view == "road") {
                val recent = store.recentActivityDays(14)
                val daysThisYear = store.readingDaysThisYear
                val elapsed = java.time.LocalDate.now().dayOfYear
                val fraction = if (elapsed > 0) (daysThisYear.toFloat() / elapsed).coerceIn(0f, 1f) else 0f
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(DesktopMetrics.cardRadius)).background(c.surface)
                        .border(0.7.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(DesktopMetrics.cardRadius)).padding(22.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("The road")
                        Spacer(Modifier.weight(1f))
                        Text("$daysThisYear of $elapsed days this year", color = c.muted, fontSize = DesktopType.caption)
                    }
                    Spacer(Modifier.height(14.dp))
                    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                        val count = recent.size
                        if (count > 1) {
                            val step = size.width / (count - 1)
                            val mid = size.height * 0.58f
                            val path = Path()
                            for (i in 0 until count) {
                                val wave = if (i == 0) 0f else (if (i % 2 == 0) 1f else -1f) * size.height * 0.16f
                                if (i == 0) path.moveTo(i * step, mid + wave) else path.lineTo(i * step, mid + wave)
                            }
                            drawPath(path, color = c.border.copy(alpha = 0.8f), style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round))
                        }
                        if (count > 0) {
                            val step = size.width / (count - 1).coerceAtLeast(1)
                            val mid = size.height * 0.58f
                            for (i in 0 until count) {
                                val wave = if (i == 0) 0f else (if (i % 2 == 0) 1f else -1f) * size.height * 0.16f
                                val x = i * step
                                val y = mid + wave
                                if (recent[i].read) {
                                    drawCircle(c.accent.copy(alpha = 0.16f), radius = 11.dp.toPx(), center = Offset(x, y - 7.dp.toPx()))
                                    drawCircle(c.accent, radius = 3.5.dp.toPx(), center = Offset(x, y - 7.dp.toPx()))
                                } else {
                                    drawCircle(c.surface, radius = 3.dp.toPx(), center = Offset(x, y))
                                    drawCircle(c.border, radius = 3.dp.toPx(), center = Offset(x, y), style = Stroke(width = 1.dp.toPx()))
                                }
                            }
                        }
                    }
                    Text("14 days · each lantern is a day you opened the Word.", color = c.muted, fontSize = DesktopType.caption)
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = c.accent, trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DesktopStat("${store.streak}", "day streak", Modifier.weight(1f))
                        DesktopStat("${rhythm.bestStreak}", "best streak", Modifier.weight(1f))
                        DesktopStat("${store.readingDaysTotal}", "days read", Modifier.weight(1f))
                    }
                    next?.let { item ->
                        Spacer(Modifier.height(12.dp))
                        Text("Next mark: ${item.milestone.title} · ${item.remaining} to go", color = c.muted, fontSize = DesktopType.label)
                    }
                }
            } else {
                val daysThisYear = store.readingDaysThisYear
                val shown = min(daysThisYear, 60)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(DesktopMetrics.cardRadius)).background(c.surface)
                        .border(0.7.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(DesktopMetrics.cardRadius)).padding(22.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("The garden")
                        Spacer(Modifier.weight(1f))
                        Text("$daysThisYear days this year", color = c.muted, fontSize = DesktopType.caption)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (daysThisYear == 0) "Open a chapter and the first sprout appears."
                        else "Every day you read plants something. Nothing ever wilts.",
                        color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                        val baseY = size.height * 0.86f
                        if (shown == 0) {
                            drawLine(c.border.copy(alpha = 0.7f), Offset(size.width * 0.08f, baseY), Offset(size.width * 0.92f, baseY), 1.4.dp.toPx(), StrokeCap.Round)
                            return@Canvas
                        }
                        val cols = 12
                        val rows = ((shown + cols - 1) / cols).coerceAtLeast(1)
                        val rowGap = size.height * 0.62f / rows.coerceAtLeast(1)
                        val colGap = size.width * 0.84f / (cols - 1)
                        for (i in 0 until shown) {
                            val row = i / cols
                            val col = i % cols
                            val x = size.width * 0.08f + col * colGap + if (row % 2 == 1) colGap * 0.35f else 0f
                            if (x > size.width * 0.95f) continue
                            val y = baseY - row * rowGap
                            val height = 16.dp.toPx() + (i % 3) * 3.dp.toPx()
                            val sway = ((i * 37) % 11 - 5) * 0.7f
                            drawLine(c.accent.copy(alpha = 0.55f), Offset(x, y), Offset(x + sway, y - height), 1.4.dp.toPx(), StrokeCap.Round)
                            drawOval(c.accent.copy(alpha = 0.6f), Offset(x - 6.dp.toPx(), y - height * 0.72f), Size(7.dp.toPx(), 3.6.dp.toPx()))
                            drawOval(c.accent.copy(alpha = 0.45f), Offset(x + sway - 1.dp.toPx(), y - height * 0.9f), Size(7.dp.toPx(), 3.6.dp.toPx()))
                            if (i % 5 == 0) drawCircle(c.accent.copy(alpha = 0.9f), 1.6.dp.toPx(), Offset(x + sway, y - height - 1.dp.toPx()))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DesktopStat("${store.streak}", "day streak", Modifier.weight(1f))
                        DesktopStat("${store.readingDaysTotal}", "days read", Modifier.weight(1f))
                        DesktopStat("${store.chaptersRead}", "chapters", Modifier.weight(1f))
                    }
                }
            }
        }
        if (showBackfill && store.backfillCount > 0) {
            item {
                val noun = if (store.backfillCount == 1) "mark" else "marks"
                Text(
                    "Quietly added: ${store.backfillCount} $noun you had already earned from your earlier reading.",
                    color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.accent.copy(alpha = 0.08f)).padding(14.dp)
                )
            }
        }
        MilestoneCategory.entries.forEach { category ->
            val items = progress.filter { it.milestone.category == category }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel(category.label)
                        Spacer(Modifier.weight(1f))
                        Text("${items.count { it.earned }} of ${items.size}", color = c.muted, fontSize = DesktopType.caption)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items.forEach { item ->
                            val earned = item.earned
                            Column(
                                Modifier.width(146.dp).clip(RoundedCornerShape(14.dp))
                                    .background(if (earned) c.surface else c.surface.copy(alpha = 0.55f))
                                    .border(0.6.dp, if (earned) c.accent.copy(alpha = 0.35f) else c.border, RoundedCornerShape(14.dp))
                                    .controlFocusRing(RoundedCornerShape(14.dp))
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = if (earned) {
                                            "${item.milestone.title}, earned"
                                        } else {
                                            "${item.milestone.title}, ${item.current} of ${item.target}"
                                        }
                                    }
                                    .clickable(role = Role.Button) { selected = item }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .background(if (earned) c.accent.copy(alpha = 0.14f) else c.surfaceAlt)
                                        .border(1.dp, if (earned) c.accent.copy(alpha = 0.6f) else c.border, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        item.milestone.title.take(1).uppercase(),
                                        color = if (earned) c.accent else c.muted,
                                        fontFamily = ReadingFont, fontSize = 18.sp, fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    item.milestone.title,
                                    color = if (earned) c.ink else c.muted,
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    lineHeight = 17.sp
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    if (earned) "Earned" else "${item.current} / ${item.target}",
                                    color = if (earned) c.accent else c.muted,
                                    fontSize = DesktopType.eyebrow, fontWeight = if (earned) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    selected?.let { item ->
        Dialog(onDismissRequest = { selected = null }) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .semantics { paneTitle = DesktopA11y.dialogTitle("Milestone: ${item.milestone.title}") }
                    .background(c.surface)
                    .border(0.7.dp, c.border, RoundedCornerShape(20.dp))
                    .padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.12f))
                        .border(1.2.dp, c.accent.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.milestone.title.take(1).uppercase(), color = c.accent, fontFamily = ReadingFont, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    item.milestone.title,
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(6.dp))
                Text(item.milestone.detail, color = c.muted, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                if (!item.earned) {
                    Spacer(Modifier.height(10.dp))
                    Text("${item.current} of ${item.target} · ${item.remaining} to go", color = c.muted, fontSize = DesktopType.label)
                }
                Spacer(Modifier.height(14.dp))
                Text("Close", color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .controlFocusRing()
                        .semantics {
                            role = Role.Button
                            contentDescription = "Close milestone details"
                        }
                        .clickable(role = Role.Button) { selected = null }
                        .padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopFollowScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    currentBook: Int,
    currentChapter: Int,
    onOpen: (Int, Int, Int?) -> Unit,
    onBack: () -> Unit
) {
    val c = Emmaus.colors
    var selectedPath by remember { mutableStateOf<GuidedPath?>(null) }
    var renaming by remember { mutableStateOf<com.btaylor.emmaus.data.SavedThread?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp)) {
        Text("← Home", color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                .controlFocusRing(RoundedCornerShape(8.dp))
                .semantics { role = Role.Button; contentDescription = "Back to Home" }
                .clickable(role = Role.Button, onClick = onBack)
                .padding(vertical = 6.dp))
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Follow", color = c.ink, fontFamily = ReadingFont, fontSize = 31.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Text("Follow a thread through Scripture, or walk a guided path.", color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                "Add current passage to thread",
                color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(99.dp))
                    .background(c.accent.copy(alpha = 0.10f))
                    .controlFocusRing()
                    .semantics {
                        role = Role.Button
                        contentDescription = "Add current passage ${refLabel(bible.book(currentBook), currentChapter, 1)} to thread"
                    }
                    .clickable(role = Role.Button) {
                        store.followLocation(TrailLocation(currentBook, currentChapter))
                        store.refreshMilestones(bible.books)
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        val path = selectedPath
        if (path != null) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("← All paths", color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .controlFocusRing(RoundedCornerShape(8.dp))
                            .semantics { role = Role.Button; contentDescription = "Back to all guided paths" }
                            .clickable(role = Role.Button) { selectedPath = null }
                            .padding(vertical = 6.dp))
                }
                item {
                    val done = store.completedPathStops(path)
                    val total = path.stops.size
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(DesktopMetrics.cardRadius)).background(c.surface)
                            .border(0.7.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(DesktopMetrics.cardRadius)).padding(22.dp)
                    ) {
                        Text(path.title, color = c.ink, fontFamily = ReadingFont, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(path.subtitle, color = c.accent, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(10.dp))
                        Text(path.intro, color = c.muted, fontSize = DesktopType.body, lineHeight = 23.sp)
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { if (total == 0) 0f else done.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.accent, trackColor = c.border.copy(alpha = 0.55f)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("$done of $total stops", color = c.muted, fontSize = DesktopType.caption)
                        if (store.isPathComplete(path)) {
                            Spacer(Modifier.height(10.dp))
                            Text(path.completionTitle, color = c.accent, fontFamily = ReadingFont, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            Text(path.completionLine, color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
                items(path.stops.size) { index ->
                    val stop = path.stops[index]
                    val checked = store.isPathStopDone(path.id, index)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface)
                            .border(0.6.dp, if (checked) c.accent.copy(alpha = 0.3f) else c.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 44dp touch target around the 30dp stop marker so the
                        // tick is easy to hit on a high-resolution desktop.
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .controlFocusRing(CircleShape)
                                .toggleable(
                                    value = checked,
                                    role = Role.Checkbox,
                                    onValueChange = {
                                        store.togglePathStop(path.id, index)
                                        store.refreshMilestones(bible.books)
                                    }
                                )
                                .semantics {
                                    role = Role.Checkbox
                                    contentDescription = "Stop ${index + 1}, ${refLabel(bible.book(stop.book), stop.chapter, stop.verse ?: 1)}"
                                    stateDescription = if (checked) "Completed" else "Not completed"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape)
                                    .background(if (checked) c.accent.copy(alpha = 0.16f) else c.surfaceAlt)
                                    .border(1.dp, if (checked) c.accent.copy(alpha = 0.6f) else c.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (checked) "✓" else "${index + 1}",
                                    color = if (checked) c.accent else c.muted,
                                    fontSize = if (checked) 14.sp else 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(refLabel(bible.book(stop.book), stop.chapter, stop.verse ?: 1), color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.SemiBold)
                            if (stop.prompt.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(stop.prompt, color = c.ink, fontFamily = ReadingFont, fontSize = 15.5.sp, lineHeight = 22.sp)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Open →",
                            color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                .controlFocusRing(RoundedCornerShape(8.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Open ${refLabel(bible.book(stop.book), stop.chapter, stop.verse ?: 1)}"
                                }
                                .clickable(role = Role.Button) {
                                    store.setPathStop(path.id, index, true)
                                    store.refreshMilestones(bible.books)
                                    onOpen(stop.book, stop.chapter, stop.verse)
                                }.padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Threads")
                        Spacer(Modifier.weight(1f))
                        if (store.activeThread != null) {
                            Text("New thread", color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                    .controlFocusRing(RoundedCornerShape(8.dp))
                                    .semantics { role = Role.Button; contentDescription = "Start a new thread" }
                                    .clickable(role = Role.Button) { store.endActiveThread() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                val active = store.activeThread
                if (active == null) {
                    item {
                        Text(
                            "Select a verse in Read, open the study panel and click a cross-reference (or Add current passage to thread above) to begin a thread. Threads save as you go.",
                            color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(16.dp)
                        )
                    }
                } else {
                    item { DesktopThreadCard(store, bible, active, active = true, onRename = { renaming = active }) }
                }
                items(store.threads.filter { it.id != store.activeThreadId }, key = { it.id }) { thread ->
                    DesktopThreadCard(store, bible, thread, active = false, onRename = { renaming = thread })
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    SectionLabel("Guided paths")
                }
                items(GuidedPaths.all, key = { it.id }) { item ->
                    val done = store.completedPathStops(item)
                    val total = item.stops.size
                    val complete = store.isPathComplete(item)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface)
                            .border(0.6.dp, if (complete) c.accent.copy(alpha = 0.4f) else c.border, RoundedCornerShape(14.dp))
                            .controlFocusRing(RoundedCornerShape(14.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Open guided path ${item.title}, $done of $total stops"
                            }
                            .clickable(role = Role.Button) { selectedPath = item }.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, color = c.ink, fontFamily = ReadingFont, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(if (complete) "✓" else "$done / $total", color = if (complete) c.accent else c.muted, fontSize = DesktopType.caption)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(item.subtitle, color = c.muted, fontSize = DesktopType.caption)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { if (total == 0) 0f else done.toFloat() / total },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            color = c.accent, trackColor = c.border.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
    }
    renaming?.let { thread ->
        var title by remember(thread.id) { mutableStateOf(thread.title) }
        Dialog(onDismissRequest = { renaming = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .semantics { paneTitle = DesktopA11y.dialogTitle("Rename thread") }
                    .background(c.surface)
                    .padding(24.dp)
            ) {
                Text(
                    "Rename thread",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = title, onValueChange = { title = it }, singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceAlt, unfocusedContainerColor = c.surfaceAlt,
                        focusedTextColor = c.ink, unfocusedTextColor = c.ink, cursorColor = c.accent
                    ),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Thread name" }
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    Text("Cancel", color = c.muted, fontSize = DesktopType.label,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp))
                            .controlFocusRing()
                            .semantics { role = Role.Button; contentDescription = "Cancel renaming thread" }
                            .clickable(role = Role.Button) { renaming = null }
                            .padding(horizontal = 14.dp, vertical = 9.dp))
                    Text("Save", color = c.background, fontSize = DesktopType.label, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp))
                            .background(c.accent)
                            .controlFocusRing()
                            .semantics { role = Role.Button; contentDescription = "Save thread name" }
                            .clickable(role = Role.Button) {
                                store.renameThread(thread.id, title)
                                renaming = null
                            }.padding(horizontal = 16.dp, vertical = 9.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopThreadCard(
    store: DesktopUserStore,
    bible: DesktopBible,
    thread: com.btaylor.emmaus.data.SavedThread,
    active: Boolean,
    onRename: () -> Unit
) {
    val c = Emmaus.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (active) c.accent.copy(alpha = 0.06f) else c.surface)
            .border(0.7.dp, if (active) c.accent.copy(alpha = 0.35f) else c.border, RoundedCornerShape(14.dp))
            .semantics {
                role = Role.Button
                this.selected = active
                stateDescription = if (active) "Following" else "Not following"
                contentDescription = if (active) "Thread ${thread.title}, following" else "Activate thread ${thread.title}"
            }
            .clickable(enabled = !active, role = Role.Button) { store.activateThread(thread.id) }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(thread.title, color = c.ink, fontFamily = ReadingFont, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (active) {
                Text("Following", color = c.accent, fontSize = DesktopType.caption, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            Text("Rename", color = c.muted, fontSize = DesktopType.caption,
                modifier = Modifier.clip(RoundedCornerShape(7.dp))
                    .controlFocusRing(RoundedCornerShape(7.dp))
                    .semantics { role = Role.Button; contentDescription = "Rename thread ${thread.title}" }
                    .clickable(role = Role.Button, onClick = onRename)
                    .padding(horizontal = 8.dp, vertical = 6.dp))
            Text("Delete", color = c.muted, fontSize = DesktopType.caption,
                modifier = Modifier.clip(RoundedCornerShape(7.dp))
                    .controlFocusRing(RoundedCornerShape(7.dp))
                    .semantics { role = Role.Button; contentDescription = "Delete thread ${thread.title}" }
                    .clickable(role = Role.Button) { store.deleteThread(thread.id) }
                    .padding(horizontal = 8.dp, vertical = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        if (thread.stops.isEmpty()) {
            Text("No stops yet", color = c.muted, fontSize = DesktopType.label)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                thread.stops.forEachIndexed { index, location ->
                    val stopRef = refLabel(bible.book(location.book), location.chapter, location.verse ?: 1)
                    Row(
                        Modifier.clip(CircleShape).background(c.surfaceAlt)
                            .controlFocusRing(CircleShape)
                            .semantics {
                                role = Role.Button
                                contentDescription = "Open thread ${thread.title} at $stopRef"
                            }
                            .clickable(role = Role.Button) { store.activateThread(thread.id) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${index + 1}", color = c.accent, fontSize = DesktopType.eyebrow, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(5.dp))
                        Text(stopRef, color = c.ink.copy(alpha = 0.9f), fontSize = DesktopType.caption)
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopMilestoneCelebration(milestone: Milestone, onDismiss: () -> Unit) {
    val c = Emmaus.colors
    val scale = remember(milestone.id) { Animatable(0.7f) }
    val progress = remember(milestone.id) { Animatable(0f) }
    val sparkles = remember(milestone.id) {
        val random = Random(milestone.id.hashCode())
        List(34) {
            Triple(random.nextFloat() * 6.283f, 0.35f + random.nextFloat() * 0.7f, 0.05f + random.nextFloat() * 0.18f)
        }
    }
    LaunchedEffect(milestone.id) {
        scale.animateTo(1f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 260f))
        progress.animateTo(1f, animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing))
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.32f))
            .semantics {
                role = Role.Button
                contentDescription = "Dismiss milestone celebration"
            }
            .clickable(role = Role.Button, onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = progress.value
            if (t <= 0f || t >= 1f) return@Canvas
            val center = Offset(size.width / 2f, size.height * 0.42f)
            val unit = min(size.width, size.height)
            val colors = listOf(c.accent, c.selection, c.red.copy(alpha = 0.7f))
            sparkles.forEachIndexed { index, (angle, distance, drop) ->
                val d = distance * unit * (0.25f + t * 1.0f)
                val x = center.x + cos(angle) * d
                val y = center.y + sin(angle) * d + t * t * drop * unit
                val alpha = (1f - t).coerceIn(0f, 1f)
                val w = 0.012f * unit
                val h = 0.02f * unit
                rotate(t * 360f * (index % 3 + 1), Offset(x, y)) {
                    drawRoundRect(
                        color = colors[index % colors.size].copy(alpha = alpha),
                        topLeft = Offset(x - w / 2, y - h / 2),
                        size = Size(w, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.3f)
                    )
                }
            }
        }
        Column(
            Modifier.width(400.dp).clip(RoundedCornerShape(24.dp)).background(c.surface)
                .border(0.8.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                .semantics {
                    role = Role.Button
                    contentDescription = "Dismiss milestone celebration"
                }
                .clickable(role = Role.Button, onClick = onDismiss)
                .padding(horizontal = 28.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(104.dp).scale(scale.value).clip(CircleShape)
                    .background(c.accent.copy(alpha = 0.12f))
                    .border(1.4.dp, c.accent.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(milestone.title.take(1).uppercase(), color = c.accent, fontFamily = ReadingFont, fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(18.dp))
            Text("A NEW MARK", color = c.accent, fontSize = DesktopType.eyebrow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.6.sp)
            Spacer(Modifier.height(8.dp))
            Text(milestone.title, color = c.ink, fontFamily = ReadingFont, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(milestone.detail, color = c.muted, fontSize = 15.5.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            Text("Click anywhere to continue", color = c.muted, fontSize = DesktopType.caption)
        }
    }
}
