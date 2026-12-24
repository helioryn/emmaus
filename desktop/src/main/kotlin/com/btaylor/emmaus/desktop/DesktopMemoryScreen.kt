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
            DesktopStrings.text(DesktopStringKeys.memory_saved_notice, label, chosenTranslation)
        } else {
            DesktopStrings.text(DesktopStringKeys.memory_already_saved, label)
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
            DesktopStrings.text(DesktopStringKeys.memory_saved_notice, starter.label, chosenTranslation)
        } else {
            DesktopStrings.text(DesktopStringKeys.memory_already_saved, starter.label)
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
                    DesktopStrings.text(DesktopStringKeys.desktop_nav_memory),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.memory_subtitle),
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            MemoryCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DesktopStat("${due.size}", DesktopStrings.text(DesktopStringKeys.memory_due_today), Modifier.weight(1f))
                    DesktopStat("$reviewedToday", DesktopStrings.text(DesktopStringKeys.memory_reviewed_today), Modifier.weight(1f))
                    DesktopStat("$reviewStreak", DesktopStrings.text(DesktopStringKeys.memory_review_streak), Modifier.weight(1f))
                    DesktopStat("${saved.size}", DesktopStrings.text(DesktopStringKeys.memory_saved), Modifier.weight(1f))
                }
            }

            // Review queue
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.desktop_memory_due_heading))
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (due.isEmpty()) {
                            DesktopStrings.text(DesktopStringKeys.memory_all_clear)
                        } else {
                            DesktopStrings.plural(DesktopStringKeys.memory_to_review, due.size)
                        },
                        color = c.muted,
                        fontSize = DesktopType.caption
                    )
                }
                val top = due.firstOrNull()
                if (top == null) {
                    Text(
                        if (saved.isEmpty()) {
                            DesktopStrings.text(DesktopStringKeys.memory_queue_empty_new)
                        } else {
                            DesktopStrings.text(DesktopStringKeys.memory_queue_empty_done)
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
                                label = if (revealed) {
                                    DesktopStrings.text(DesktopStringKeys.memory_hide_verse)
                                } else {
                                    DesktopStrings.text(DesktopStringKeys.memory_show_verse)
                                },
                                description = if (revealed) {
                                    DesktopStrings.text(DesktopStringKeys.memory_a11y_hide, label)
                                } else {
                                    DesktopStrings.text(DesktopStringKeys.memory_a11y_show, label)
                                },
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
                                        val promptLabel = DesktopStrings.text(
                                            if (revealed) {
                                                DesktopStringKeys.desktop_memory_prompt_a11y_verse
                                            } else {
                                                DesktopStringKeys.memory_prompt_a11y_first
                                            },
                                            label
                                        )
                                        contentDescription = "$promptLabel. $shown"
                                    }
                            )
                        }
                        missing -> {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.memory_missing_title),
                                color = c.red,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp,
                                modifier = Modifier.semantics {
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.desktop_memory_missing_title_ref,
                                        label
                                    )
                                }
                            )
                            Text(
                                DesktopStrings.text(DesktopStringKeys.memory_missing_body),
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                lineHeight = 19.sp
                            )
                            MemoryButton(
                                label = DesktopStrings.text(DesktopStringKeys.memory_remove_from_practice),
                                description = DesktopStrings.text(DesktopStringKeys.memory_remove_a11y, label),
                                primary = true
                            ) {
                                store.removeMemoryVerse(top.book, top.chapter, top.verse, top.endVerse)
                                reviewRevealedKey = null
                                reviewNotice = DesktopStrings.text(DesktopStringKeys.memory_removed_notice, label)
                            }
                        }
                        else -> {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_memory_loading_text),
                                color = c.muted,
                                fontSize = DesktopType.label
                            )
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
                                    description = DesktopStrings.text(
                                        DesktopStringKeys.desktop_memory_grade_a11y,
                                        grade.label,
                                        label,
                                        grade.detail
                                    ),
                                    primary = grade == MemoryGrade.GOOD,
                                    enabled = ready != null
                                ) {
                                    val updated = store.reviewMemoryVerse(top.key, grade, today)
                                    reviewRevealedKey = null
                                    reviewNotice = when (grade) {
                                        MemoryGrade.AGAIN -> DesktopStrings.text(
                                            DesktopStringKeys.memory_again_notice,
                                            label
                                        )
                                        else -> DesktopStrings.text(
                                            DesktopStringKeys.memory_next_due_notice,
                                            label,
                                            (updated?.due ?: today).toString()
                                        )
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
                            DesktopStrings.text(DesktopStringKeys.memory_grade_hint),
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
                SectionLabel(DesktopStrings.text(DesktopStringKeys.memory_practice))
                if (saved.isEmpty()) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.memory_practice_empty),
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
                                description = DesktopStrings.text(
                                    DesktopStringKeys.desktop_memory_practise_a11y,
                                    item.label(books)
                                ),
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
                                        description = DesktopStrings.text(
                                            DesktopStringKeys.desktop_memory_show_stage_a11y,
                                            option.label.lowercase(),
                                            label
                                        ),
                                        active = stage == option,
                                        stateDescription = if (stage == option) {
                                            DesktopStrings.text(DesktopStringKeys.desktop_memory_shown_state)
                                        } else {
                                            null
                                        }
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
                                        label = DesktopStrings.text(DesktopStringKeys.memory_next_hint),
                                        description = DesktopStrings.text(
                                            DesktopStringKeys.desktop_memory_reveal_hint_a11y,
                                            label
                                        ),
                                        primary = true
                                    ) {
                                        stage = MemoryPrompt.nextStage(stage)
                                    }
                                    MemoryButton(
                                        label = DesktopStrings.text(DesktopStringKeys.memory_stage_full),
                                        description = DesktopStrings.text(
                                            DesktopStringKeys.desktop_memory_show_full_a11y,
                                            label
                                        )
                                    ) {
                                        stage = RevealStage.FULL
                                    }
                                }
                            } else {
                                Text(
                                    DesktopStrings.text(DesktopStringKeys.memory_full_verse_note),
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
                                    .semantics {
                                        contentDescription = DesktopStrings.text(
                                            DesktopStringKeys.memory_type_a11y,
                                            label
                                        )
                                    },
                                label = { Text(DesktopStrings.text(DesktopStringKeys.memory_type_label)) },
                                placeholder = {
                                    Text(
                                        DesktopStrings.text(DesktopStringKeys.memory_type_placeholder),
                                        fontSize = DesktopType.body
                                    )
                                },
                                textStyle = TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
                                colors = memoryFieldColors()
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemoryButton(
                                    label = DesktopStrings.text(DesktopStringKeys.memory_check),
                                    description = DesktopStrings.text(
                                        DesktopStringKeys.desktop_memory_check_a11y,
                                        label
                                    ),
                                    primary = true,
                                    enabled = typed.isNotBlank()
                                ) {
                                    recall = MemoryRecall.check(typed, ready.text)
                                }
                                MemoryButton(
                                    label = DesktopStrings.text(DesktopStringKeys.common_action_clear),
                                    description = DesktopStrings.text(
                                        DesktopStringKeys.desktop_memory_clear_check_a11y
                                    )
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
                                DesktopStrings.text(DesktopStringKeys.memory_missing_title),
                                color = c.red,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp,
                                modifier = Modifier.semantics {
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.desktop_memory_missing_title_ref,
                                        label
                                    )
                                }
                            )
                            Text(
                                DesktopStrings.text(DesktopStringKeys.memory_missing_practice_body),
                                color = c.muted,
                                fontSize = DesktopType.caption,
                                lineHeight = 19.sp
                            )
                            MemoryButton(
                                label = DesktopStrings.text(DesktopStringKeys.memory_remove_from_practice),
                                description = DesktopStrings.text(DesktopStringKeys.memory_remove_a11y, label),
                                primary = true
                            ) {
                                store.removeMemoryVerse(verse.book, verse.chapter, verse.verse, verse.endVerse)
                                if (practiceKey == verse.key) practiceKey = null
                            }
                        }
                        else -> {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_memory_loading_text),
                                color = c.muted,
                                fontSize = DesktopType.label
                            )
                        }
                    }
                }
            }

            // Add a verse
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.memory_add_verse))
                    Spacer(Modifier.weight(1f))
                    Box {
                        val chosenShort = bible.translation(chosenTranslation)?.short ?: chosenTranslation
                        Text(
                            DesktopStrings.text(DesktopStringKeys.memory_translation_picker, chosenShort) + " ▾",
                            color = c.accent,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent.copy(alpha = 0.10f))
                                .controlFocusRing()
                                .semantics {
                                    role = Role.Button
                                    contentDescription = DesktopStrings.text(
                                        DesktopStringKeys.memory_translation_a11y,
                                        chosenShort
                                    )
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
                                            DesktopStrings.text(
                                                DesktopStringKeys.reader_translation_entry,
                                                tr.short,
                                                tr.name
                                            ),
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
                            .semantics {
                                contentDescription = DesktopStrings.text(DesktopStringKeys.memory_reference_a11y)
                            },
                        label = { Text(DesktopStrings.text(DesktopStringKeys.memory_reference)) },
                        placeholder = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.memory_reference_placeholder),
                                fontSize = DesktopType.body
                            )
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
                        colors = memoryFieldColors()
                    )
                    MemoryButton(
                        label = DesktopStrings.text(DesktopStringKeys.memory_save_verse),
                        description = DesktopStrings.text(DesktopStringKeys.memory_save_a11y),
                        primary = true,
                        enabled = parsedRef?.verse != null
                    ) {
                        saveReference()
                    }
                }
                val hint = when {
                    referenceInput.isBlank() ->
                        DesktopStrings.text(DesktopStringKeys.memory_reference_hint_empty)
                    parsedRef == null || parsedRef.verse == null ->
                        DesktopStrings.text(DesktopStringKeys.memory_reference_hint_try)
                    else -> DesktopStrings.text(
                        DesktopStringKeys.memory_reference_hint_save,
                        parsedRef.label(books),
                        chosenTranslation
                    )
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
                SectionLabel(DesktopStrings.text(DesktopStringKeys.memory_starter_verses))
                Text(
                    DesktopStrings.text(DesktopStringKeys.memory_starters_body),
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
                                            DesktopStrings.text(
                                                DesktopStringKeys.desktop_memory_showing_fallback,
                                                preview.translation,
                                                preview.fallbackFrom
                                            ),
                                            color = c.muted,
                                            fontSize = DesktopType.caption,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                                previewState.isMissing -> Text(
                                    DesktopStrings.text(
                                        DesktopStringKeys.memory_starter_not_available,
                                        chosenTranslation
                                    ),
                                    color = c.muted,
                                    fontSize = DesktopType.caption,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        MemoryButton(
                            label = if (already) {
                                DesktopStrings.text(DesktopStringKeys.memory_starter_saved)
                            } else {
                                DesktopStrings.text(DesktopStringKeys.common_action_add)
                            },
                            description = if (already) {
                                DesktopStrings.text(DesktopStringKeys.desktop_memory_starter_already_a11y, starter.label)
                            } else {
                                DesktopStrings.text(DesktopStringKeys.desktop_memory_add_starter_a11y, starter.label)
                            },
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
                    SectionLabel(DesktopStrings.text(DesktopStringKeys.memory_saved_verses))
                    Spacer(Modifier.weight(1f))
                    Text("${saved.size}", color = c.muted, fontSize = DesktopType.caption)
                }
                if (saved.isEmpty()) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.memory_saved_empty),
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
                                        if (verse.reps > 0) {
                                            " · " + DesktopStrings.text(
                                                DesktopStringKeys.memory_reviewed_times,
                                                verse.reps
                                            )
                                        } else {
                                            ""
                                        },
                                    color = c.muted,
                                    fontSize = DesktopType.caption
                                )
                            }
                            MemoryButton(
                                label = DesktopStrings.text(DesktopStringKeys.memory_practise),
                                description = DesktopStrings.text(
                                    DesktopStringKeys.desktop_memory_practise_a11y,
                                    label
                                )
                            ) {
                                practiceKey = verse.key
                            }
                            MemoryButton(
                                label = DesktopStrings.text(DesktopStringKeys.desktop_notebook_remove_action),
                                description = DesktopStrings.text(DesktopStringKeys.memory_remove_a11y, label)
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
    if (fallbackFrom != null && shown != null) {
        DesktopStrings.text(DesktopStringKeys.memory_translation_fallback, shown, fallbackFrom)
    } else {
        stored
    }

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
