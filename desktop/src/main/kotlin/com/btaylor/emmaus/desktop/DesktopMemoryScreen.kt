package com.btaylor.emmaus.desktop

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Memory practice: saved verses with a gentle spaced review, first-letter
 * prompts with reveal steps, and an optional recall self-check. Local-only;
 * verse text comes from the installed library in the translation chosen here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopMemoryScreen(
    store: DesktopUserStore,
    bible: DesktopBible,
    translationCode: String
) {
    val c = Emmaus.colors
    val books = remember { bible.books }
    val today = LocalDate.now()
    val installed = remember(bible.translations) { bible.translations.filter { bible.isInstalled(it.code) } }
    var chosenTranslation by remember { mutableStateOf(translationCode) }
    LaunchedEffect(translationCode) {
        chosenTranslation = translationCode
    }
    var translationMenu by remember { mutableStateOf(false) }
    var referenceInput by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeIsError by remember { mutableStateOf(false) }
    var practiceKey by remember { mutableStateOf<String?>(null) }
    var reviewRevealedKey by remember { mutableStateOf<String?>(null) }
    var reviewNotice by remember { mutableStateOf<String?>(null) }

    val saved = store.memorySavedOrdered()
    val due = store.memoryDue(today)
    val reviewedToday = store.memoryReviewedToday(today)
    val reviewStreak = store.memoryReviewStreak(today)
    val parsedRef = remember(referenceInput, books) { DesktopReferenceParser.parse(referenceInput, books) }
    val selectedPractice = DesktopMemory.practiceTarget(saved, due, practiceKey)
    val selectedKey = selectedPractice?.key
    // Practice state is keyed on the verse actually shown, not just on the
    // optional chip choice, so grading the default due verse (or removing it)
    // never shows the previous verse's reveal stage, typing or recall message.
    var stage by remember(selectedKey) { mutableStateOf(RevealStage.FIRST_LETTERS) }
    var typed by remember(selectedKey) { mutableStateOf("") }
    var recall by remember(selectedKey) { mutableStateOf<RecallResult?>(null) }

    LaunchedEffect(notice, noticeIsError) {
        if (notice != null && !noticeIsError) {
            delay(3200)
            notice = null
        }
    }

    fun referenceError(book: Int, chapter: Int, verse: Int, endVerse: Int? = null): String? =
        DesktopMemory.validateReference(
            book = books.firstOrNull { it.id == book },
            chapter = chapter,
            verse = verse,
            endVerse = endVerse,
            translation = chosenTranslation,
            translationInstalled = bible.isInstalled(chosenTranslation),
            hasVerse = { number -> bible.hasVerse(chosenTranslation, book, chapter, number) }
        )

    fun saveReference() {
        val ref = parsedRef ?: return
        val verse = ref.verse ?: return
        val label = ref.label(books)
        val error = referenceError(ref.book, ref.chapter, verse)
        if (error != null) {
            notice = error
            noticeIsError = true
            return
        }
        val added = store.addMemoryVerse(ref.book, ref.chapter, verse, null, chosenTranslation, today)
        notice = if (added) {
            "Saved $label ($chosenTranslation) for memory practice."
        } else {
            "$label is already saved."
        }
        noticeIsError = false
        if (added) {
            referenceInput = ""
            practiceKey = DesktopMemory.verseKey(ref.book, ref.chapter, verse)
        }
    }

    fun addStarter(starter: StarterVerse) {
        val error = referenceError(starter.book, starter.chapter, starter.verse, starter.endVerse)
        if (error != null) {
            notice = error
            noticeIsError = true
            return
        }
        val added = store.addMemoryVerse(
            starter.book,
            starter.chapter,
            starter.verse,
            starter.endVerse,
            chosenTranslation,
            today
        )
        notice = if (added) {
            "Saved ${starter.label} ($chosenTranslation) for memory practice."
        } else {
            "${starter.label} is already saved."
        }
        noticeIsError = false
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 860.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 30.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    "Memory",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "Hide the words a little at a time and let them sink in. Nothing is scored, " +
                        "and everything stays on this device.",
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            MemoryCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DesktopStat("${due.size}", "due today", Modifier.weight(1f))
                    DesktopStat("$reviewedToday", "reviewed today", Modifier.weight(1f))
                    DesktopStat("$reviewStreak", "review streak", Modifier.weight(1f))
                    DesktopStat("${saved.size}", "saved", Modifier.weight(1f))
                }
            }

            // Review queue
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Due today")
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (due.isEmpty()) "All clear" else "${due.size} to review",
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                val top = due.firstOrNull()
                if (top == null) {
                    Text(
                        if (saved.isEmpty()) {
                            "Nothing to review yet. Save a verse below to begin."
                        } else {
                            "Nothing is due today. Come back tomorrow, or practise any saved verse below."
                        },
                        color = c.muted,
                        fontSize = DesktopType.body,
                        lineHeight = 22.sp
                    )
                } else {
                    val textState = rememberVerseText(
                        bible,
                        top.translation,
                        top.book,
                        top.chapter,
                        top.verse,
                        top.endVerse
                    )
                    val ready = textState.ready
                    val missing = textState.isMissing
                    val label = top.label(books)
                    val revealed = reviewRevealedKey == top.key
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                label,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                translationLine(top.translation, ready?.fallbackFrom, ready?.translation) +
                                    " · ${MemorySchedule.dueLabel(top, today)}",
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                        }
                        if (!missing) {
                            MemoryButton(
                                label = if (revealed) "Hide verse" else "Show verse",
                                description = if (revealed) "Hide $label" else "Show $label",
                                enabled = ready != null
                            ) {
                                reviewRevealedKey = if (revealed) null else top.key
                            }
                        }
                    }
                    when {
                        ready != null -> {
                            val shown = if (revealed) {
                                ready.text
                            } else {
                                MemoryPrompt.render(ready.text, RevealStage.FIRST_LETTERS)
                            }
                            Text(
                                shown,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 21.sp,
                                lineHeight = 30.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                                    .padding(14.dp)
                                    .semantics {
                                        contentDescription = (if (revealed) "Verse" else "First-letter prompt") +
                                            " for $label. $shown"
                                    }
                            )
                        }
                        missing -> {
                            Text(
                                "Verse text isn't available for this reference.",
                                color = c.red,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp,
                                modifier = Modifier.semantics {
                                    contentDescription = "Verse text isn't available for $label"
                                }
                            )
                            Text(
                                "The reference may be out of range for this translation, or the verse " +
                                    "is missing from the library. Remove it so today's queue can continue.",
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                lineHeight = 19.sp
                            )
                            MemoryButton(
                                label = "Remove from memory practice",
                                description = "Remove $label from memory practice",
                                primary = true
                            ) {
                                store.removeMemoryVerse(top.book, top.chapter, top.verse, top.endVerse)
                                reviewRevealedKey = null
                                reviewNotice = "Removed $label from memory practice."
                            }
                        }
                        else -> {
                            Text("Loading verse text…", color = c.muted, fontSize = DesktopType.label)
                        }
                    }
                    if (!missing) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MemoryGrade.entries.forEach { grade ->
                                MemoryButton(
                                    label = grade.label,
                                    description = "${grade.label} for $label: ${grade.detail}",
                                    primary = grade == MemoryGrade.GOOD,
                                    enabled = ready != null
                                ) {
                                    val updated = store.reviewMemoryVerse(top.key, grade, today)
                                    reviewRevealedKey = null
                                    reviewNotice = when (grade) {
                                        MemoryGrade.AGAIN -> "$label stays in today's queue."
                                        else -> "$label next due ${updated?.due ?: today}."
                                    }
                                    if (selectedKey == top.key) {
                                        // Keep a manual practice selection in step with the review.
                                        typed = ""
                                        recall = null
                                        stage = RevealStage.FIRST_LETTERS
                                    }
                                }
                            }
                        }
                        Text(
                            "Rate how well you remembered it. Again brings it back later today; " +
                                "there is no penalty.",
                            color = c.muted,
                            fontSize = DesktopType.caption,
                            lineHeight = 19.sp
                        )
                    }
                    reviewNotice?.let { message ->
                        Text(
                            message,
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.semantics { contentDescription = message }
                        )
                    }
                }
            }

            // Practice
            MemoryCard {
                SectionLabel("Practice")
                if (saved.isEmpty()) {
                    Text(
                        "Save a verse below and it will appear here for first-letter practice.",
                        color = c.muted,
                        fontSize = DesktopType.body,
                        lineHeight = 22.sp
                    )
                } else if (selectedPractice != null) {
                    val verse = selectedPractice
                    val label = verse.label(books)
                    val textState = rememberVerseText(
                        bible,
                        verse.translation,
                        verse.book,
                        verse.chapter,
                        verse.verse,
                        verse.endVerse
                    )
                    val ready = textState.ready
                    val missing = textState.isMissing
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        saved.forEach { item ->
                            MemoryButton(
                                label = item.label(books),
                                description = "Practise ${item.label(books)}",
                                active = item.key == verse.key
                            ) {
                                practiceKey = item.key
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                label,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                translationLine(verse.translation, ready?.fallbackFrom, ready?.translation) +
                                    " · ${MemorySchedule.dueLabel(verse, today)}",
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                        }
                    }
                    when {
                        ready != null -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RevealStage.entries.forEach { option ->
                                    MemoryButton(
                                        label = option.label,
                                        description = "Show ${option.label.lowercase()} for $label",
                                        active = stage == option,
                                        stateDescription = if (stage == option) "Shown" else null
                                    ) {
                                        stage = option
                                    }
                                }
                            }
                            val prompt = MemoryPrompt.render(ready.text, stage)
                            Text(
                                prompt,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 26.sp,
                                lineHeight = 37.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                                    .padding(18.dp)
                                    .semantics {
                                        contentDescription = MemoryPrompt.accessibilityLabel(label, stage) +
                                            ". $prompt"
                                    }
                            )
                            if (stage != RevealStage.FULL) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MemoryButton(
                                        label = "Next hint",
                                        description = "Reveal the next hint for $label",
                                        primary = true
                                    ) {
                                        stage = MemoryPrompt.nextStage(stage)
                                    }
                                    MemoryButton(
                                        label = "Full verse",
                                        description = "Show the full verse for $label"
                                    ) {
                                        stage = RevealStage.FULL
                                    }
                                }
                            } else {
                                Text(
                                    "This is the whole verse. Hide it again whenever you are ready to try from memory.",
                                    color = c.muted,
                                    fontSize = DesktopType.caption,
                                    lineHeight = 19.sp
                                )
                            }
                            OutlinedTextField(
                                value = typed,
                                onValueChange = {
                                    typed = it
                                    recall = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { contentDescription = "Type from memory for $label" },
                                label = { Text("Type from memory (optional self-check)") },
                                placeholder = { Text("Start typing the verse as you remember it", fontSize = DesktopType.body) },
                                textStyle = TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
                                colors = memoryFieldColors()
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemoryButton(
                                    label = "Check",
                                    description = "Compare what you typed with $label",
                                    primary = true,
                                    enabled = typed.isNotBlank()
                                ) {
                                    recall = MemoryRecall.check(typed, ready.text)
                                }
                                MemoryButton(
                                    label = "Clear",
                                    description = "Clear the self-check and go back to first letters"
                                ) {
                                    typed = ""
                                    recall = null
                                    stage = RevealStage.FIRST_LETTERS
                                }
                            }
                            recall?.let { result ->
                                Text(
                                    result.message,
                                    color = if (result.perfect) c.accent else c.ink.copy(alpha = 0.85f),
                                    fontSize = DesktopType.body,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.semantics { contentDescription = result.message }
                                )
                            }
                        }
                        missing -> {
                            Text(
                                "Verse text isn't available for this reference.",
                                color = c.red,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp,
                                modifier = Modifier.semantics {
                                    contentDescription = "Verse text isn't available for $label"
                                }
                            )
                            Text(
                                "Remove it if the reference is wrong or the verse is missing from your library.",
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                lineHeight = 19.sp
                            )
                            MemoryButton(
                                label = "Remove from memory practice",
                                description = "Remove $label from memory practice",
                                primary = true
                            ) {
                                store.removeMemoryVerse(verse.book, verse.chapter, verse.verse, verse.endVerse)
                                if (practiceKey == verse.key) practiceKey = null
                            }
                        }
                        else -> {
                            Text("Loading verse text…", color = c.muted, fontSize = DesktopType.label)
                        }
                    }
                }
            }

            // Add a verse
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Add a verse")
                    Spacer(Modifier.weight(1f))
                    Box {
                        Text(
                            "Translation: ${bible.translation(chosenTranslation)?.short ?: chosenTranslation} ▾",
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent.copy(alpha = 0.10f))
                                .controlFocusRing()
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Translation for new memory verses: " +
                                        "${bible.translation(chosenTranslation)?.short ?: chosenTranslation}. Change translation"
                                }
                                .clickable(role = Role.Button) { translationMenu = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                        DropdownMenu(
                            expanded = translationMenu,
                            onDismissRequest = { translationMenu = false },
                            containerColor = c.surface
                        ) {
                            installed.forEach { tr ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${tr.short} — ${tr.name}",
                                            color = c.ink,
                                            fontSize = DesktopType.body
                                        )
                                    },
                                    onClick = {
                                        translationMenu = false
                                        chosenTranslation = tr.code
                                        if (noticeIsError) {
                                            notice = null
                                            noticeIsError = false
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = referenceInput,
                        onValueChange = {
                            referenceInput = it
                            if (noticeIsError) {
                                notice = null
                                noticeIsError = false
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Verse reference to save for memory practice" },
                        label = { Text("Reference") },
                        placeholder = { Text("John 3:16 or Psalm 23:1", fontSize = DesktopType.body) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
                        colors = memoryFieldColors()
                    )
                    MemoryButton(
                        label = "Save verse",
                        description = "Save the verse for memory practice",
                        primary = true,
                        enabled = parsedRef?.verse != null
                    ) {
                        saveReference()
                    }
                }
                val hint = when {
                    referenceInput.isBlank() -> "Enter a verse like John 3:16 or Psalm 23:1."
                    parsedRef == null || parsedRef.verse == null ->
                        "Try a book, chapter and verse — for example John 3:16, Romans 8:28 or Ps 23:1."
                    else -> "Will save ${parsedRef.label(books)} ($chosenTranslation) for memory practice."
                }
                Text(
                    hint,
                    color = if (parsedRef?.verse != null || referenceInput.isBlank()) c.muted else c.red,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
                notice?.let { message ->
                    Text(
                        message,
                        color = if (noticeIsError) c.red else c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 20.sp,
                        modifier = Modifier.semantics { contentDescription = message }
                    )
                }
                Spacer(Modifier.height(2.dp))
                SectionLabel("Starter verses")
                Text(
                    "Optional. The verse text comes from your installed library in the translation chosen above.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
                MemoryStarters.all.forEach { starter ->
                    val already = saved.any { it.key == starter.key }
                    val previewState = rememberVerseText(
                        bible,
                        chosenTranslation,
                        starter.book,
                        starter.chapter,
                        starter.verse,
                        starter.endVerse
                    )
                    val preview = previewState.ready
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                starter.label,
                                color = c.ink,
                                fontSize = DesktopType.body,
                                fontWeight = FontWeight.Medium
                            )
                            when {
                                preview != null -> {
                                    Text(
                                        preview.text,
                                        color = c.muted,
                                        fontSize = DesktopType.caption,
                                        lineHeight = 18.sp,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    if (preview.fallbackFrom != null) {
                                        Text(
                                            "Showing ${preview.translation}; ${preview.fallbackFrom} is not available here.",
                                            color = c.muted,
                                            fontSize = DesktopType.caption,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                                previewState.isMissing -> Text(
                                    "Not available in $chosenTranslation.",
                                    color = c.muted,
                                    fontSize = DesktopType.caption,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        MemoryButton(
                            label = if (already) "Saved ✓" else "Add",
                            description = if (already) "${starter.label} is already saved"
                            else "Add ${starter.label} to memory practice",
                            enabled = !already
                        ) {
                            addStarter(starter)
                        }
                    }
                }
            }

            // Saved verses
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Saved verses")
                    Spacer(Modifier.weight(1f))
                    Text("${saved.size}", color = c.muted, fontSize = DesktopType.caption)
                }
                if (saved.isEmpty()) {
                    Text(
                        "No saved verses yet. Add one above, pick a starter, or choose Memorise " +
                            "on any verse in the reader.",
                        color = c.muted,
                        fontSize = DesktopType.body,
                        lineHeight = 22.sp
                    )
                } else {
                    saved.forEach { verse ->
                        val label = verse.label(books)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    label,
                                    color = c.ink,
                                    fontFamily = ReadingFont,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "${verse.translation} · ${MemorySchedule.dueLabel(verse, today)}" +
                                        if (verse.reps > 0) " · reviewed ${verse.reps}×" else "",
                                    color = c.muted,
                                    fontSize = DesktopType.caption
                                )
                            }
                            MemoryButton(
                                label = "Practise",
                                description = "Practise $label"
                            ) {
                                practiceKey = verse.key
                            }
                            MemoryButton(
                                label = "Remove",
                                description = "Remove $label from memory practice"
                            ) {
                                store.removeMemoryVerse(verse.book, verse.chapter, verse.verse, verse.endVerse)
                                if (practiceKey == verse.key) practiceKey = null
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Loading state for [rememberVerseText]; once loaded it holds a [VerseText]. */
private sealed interface VerseTextLoad {
    data object Loading : VerseTextLoad
    data class Loaded(val verse: VerseText) : VerseTextLoad

    val ready: VerseText.Ready?
        get() = (this as? Loaded)?.verse as? VerseText.Ready
    val isMissing: Boolean
        get() = (this as? Loaded)?.verse == VerseText.Missing
}

/** Honest translation caption: says so when a KJV fallback is shown for a missing pack. */
private fun translationLine(stored: String, fallbackFrom: String?, shown: String?): String =
    if (fallbackFrom != null && shown != null) "$shown (fallback; $fallbackFrom unavailable)"
    else stored

/**
 * Loads a verse (or short range) off the UI thread. Tries the stored
 * translation first, then falls back to KJV, keeping loading, ready (with the
 * real translation shown) and missing distinct so the UI never jams on a bad
 * reference or pretends a fallback is the stored translation.
 */
@Composable
private fun rememberVerseText(
    bible: DesktopBible,
    translation: String,
    book: Int,
    chapter: Int,
    verse: Int,
    endVerse: Int?
): VerseTextLoad {
    var state by remember(translation, book, chapter, verse, endVerse) {
        mutableStateOf<VerseTextLoad>(VerseTextLoad.Loading)
    }
    LaunchedEffect(translation, book, chapter, verse, endVerse) {
        state = VerseTextLoad.Loading
        state = withContext(Dispatchers.IO) {
            val loaded = DesktopMemory.loadVerseText(translation) { code ->
                val end = endVerse ?: verse
                if (end < verse) return@loadVerseText null
                val parts = (verse..end).mapNotNull { number ->
                    bible.verseText(code, book, chapter, number)?.trim()?.takeIf { it.isNotEmpty() }
                }
                if (parts.size == end - verse + 1) parts.joinToString(" ") else null
            }
            VerseTextLoad.Loaded(loaded)
        }
    }
    return state
}

@Composable
private fun MemoryCard(content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
    }
}

@Composable
private fun MemoryButton(
    label: String,
    description: String,
    primary: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
    stateDescription: String? = null,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    val filled = primary || active
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (filled) c.accent else c.surfaceAlt)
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
            color = when {
                !enabled -> c.muted.copy(alpha = 0.5f)
                filled -> c.background
                else -> c.ink.copy(alpha = 0.9f)
            },
            fontSize = DesktopType.label,
            fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun memoryFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
