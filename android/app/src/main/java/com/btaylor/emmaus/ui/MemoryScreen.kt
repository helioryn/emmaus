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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.BibleDb
import com.btaylor.emmaus.data.MemoryGrade
import com.btaylor.emmaus.data.MemoryPractice
import com.btaylor.emmaus.data.MemoryPrompt
import com.btaylor.emmaus.data.MemoryRecall
import com.btaylor.emmaus.data.MemorySchedule
import com.btaylor.emmaus.data.MemoryStarters
import com.btaylor.emmaus.data.MemoryVerse
import com.btaylor.emmaus.data.RecallResult
import com.btaylor.emmaus.data.ReferenceParser
import com.btaylor.emmaus.data.RevealStage
import com.btaylor.emmaus.data.StarterVerse
import com.btaylor.emmaus.data.VerseText
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Memory practice: saved verses with a gentle spaced review, first-letter
 * prompts with reveal steps, and an optional recall self-check. Local-only;
 * verse text comes from the installed library in the translation chosen here.
 * Matches desktop Slice A behaviour and the shared `user.json` keys.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val user = vm.user
    val bible = vm.bible
    val books = bible.books
    val today = LocalDate.now()
    val installed = remember(bible.translations) { bible.translations.filter { bible.isInstalled(it.code) } }
    var chosenTranslation by remember { mutableStateOf(vm.translationCode) }
    LaunchedEffect(vm.translationCode) { chosenTranslation = vm.translationCode }
    var translationMenu by remember { mutableStateOf(false) }
    var referenceInput by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var noticeIsError by remember { mutableStateOf(false) }
    var practiceKey by remember { mutableStateOf<String?>(null) }
    var reviewRevealedKey by remember { mutableStateOf<String?>(null) }
    var reviewNotice by remember { mutableStateOf<String?>(null) }

    val saved = user.memorySavedOrdered()
    val due = user.memoryDue(today)
    val reviewedToday = user.memoryReviewedToday(today)
    val reviewStreak = user.memoryReviewStreak(today)
    val parsedRef = remember(referenceInput, books) { ReferenceParser.parse(referenceInput, books) }
    val selectedPractice = MemoryPractice.practiceTarget(saved, due, practiceKey)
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
        MemoryPractice.validateReference(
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
        val label = verseReferenceLabel(ref.book, chapter = ref.chapter, verse = verse, books = books)
        val error = referenceError(ref.book, ref.chapter, verse)
        if (error != null) {
            notice = error
            noticeIsError = true
            return
        }
        val added = user.addMemoryVerse(ref.book, ref.chapter, verse, null, chosenTranslation, today)
        notice = if (added) {
            vm.text(R.string.memory_saved_notice, label, chosenTranslation)
        } else {
            vm.text(R.string.memory_already_saved, label)
        }
        noticeIsError = false
        if (added) {
            referenceInput = ""
            practiceKey = MemoryPractice.verseKey(ref.book, ref.chapter, verse)
        }
    }

    fun addStarter(starter: StarterVerse) {
        val error = referenceError(starter.book, starter.chapter, starter.verse, starter.endVerse)
        if (error != null) {
            notice = error
            noticeIsError = true
            return
        }
        val added = user.addMemoryVerse(
            starter.book,
            starter.chapter,
            starter.verse,
            starter.endVerse,
            chosenTranslation,
            today
        )
        notice = if (added) {
            vm.text(R.string.memory_saved_notice, starter.label, chosenTranslation)
        } else {
            vm.text(R.string.memory_already_saved, starter.label)
        }
        noticeIsError = false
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
                stringResource(R.string.library_memory_title),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.memory_subtitle),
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
                .padding(start = 18.dp, end = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MemoryCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryStat("${due.size}", stringResource(R.string.memory_due_today), Modifier.weight(1f))
                    MemoryStat("$reviewedToday", stringResource(R.string.memory_reviewed_today), Modifier.weight(1f))
                    MemoryStat("$reviewStreak", stringResource(R.string.memory_review_streak), Modifier.weight(1f))
                    MemoryStat("${saved.size}", stringResource(R.string.memory_saved), Modifier.weight(1f))
                }
            }

            // Review queue
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(R.string.memory_due_today))
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (due.isEmpty()) stringResource(R.string.memory_all_clear)
                        else pluralStringResource(R.plurals.memory_to_review, due.size, due.size),
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                }
                val top = due.firstOrNull()
                if (top == null) {
                    Text(
                        stringResource(
                            if (saved.isEmpty()) R.string.memory_queue_empty_new
                            else R.string.memory_queue_empty_done
                        ),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                } else {
                    val label = top.label(books)
                    val text = rememberVerseText(
                        bible,
                        top.translation,
                        top.book,
                        top.chapter,
                        top.verse,
                        top.endVerse
                    )
                    val ready = text as? VerseText.Ready
                    val missing = text is VerseText.Missing
                    val revealed = reviewRevealedKey == top.key
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                label,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                translationLine(top.translation, ready) +
                                    " · ${MemorySchedule.dueLabel(top, today)}",
                                color = c.muted,
                                fontSize = 9.5.sp
                            )
                        }
                        if (!missing) {
                            MemoryButton(
                                label = stringResource(
                                    if (revealed) R.string.memory_hide_verse else R.string.memory_show_verse
                                ),
                                description = stringResource(
                                    if (revealed) R.string.memory_a11y_hide else R.string.memory_a11y_show,
                                    label
                                ),
                                enabled = ready != null
                            ) {
                                reviewRevealedKey = if (revealed) null else top.key
                            }
                        }
                    }
                    when {
                        ready != null -> {
                            val shown = if (revealed) ready.text
                            else MemoryPrompt.render(ready.text, RevealStage.FIRST_LETTERS)
                            Text(
                                shown,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 17.sp,
                                lineHeight = 25.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                                    .padding(14.dp)
                                    .semantics {
                                        contentDescription =
                                            (if (revealed) "Verse" else "First-letter prompt") +
                                            " for $label. $shown"
                                    }
                            )
                        }
                        missing -> {
                            Text(
                                stringResource(R.string.memory_missing_title),
                                color = c.red,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                            Text(
                                stringResource(R.string.memory_missing_body),
                                color = c.muted,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                            MemoryButton(
                                label = stringResource(R.string.memory_remove_from_practice),
                                description = stringResource(R.string.memory_remove_a11y, label),
                                primary = true
                            ) {
                                user.removeMemoryVerse(top.book, top.chapter, top.verse, top.endVerse)
                                reviewRevealedKey = null
                                reviewNotice = vm.text(R.string.memory_removed_notice, label)
                            }
                        }
                        else -> Text("…", color = c.muted, fontSize = 11.sp)
                    }
                    if (!missing) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MemoryGrade.entries.forEach { grade ->
                                MemoryButton(
                                    label = grade.label,
                                    description = grade.label,
                                    primary = grade == MemoryGrade.GOOD,
                                    enabled = ready != null
                                ) {
                                    val updated = user.reviewMemoryVerse(top.key, grade, today)
                                    reviewRevealedKey = null
                                    reviewNotice = when (grade) {
                                        MemoryGrade.AGAIN -> vm.text(R.string.memory_again_notice, label)
                                        else -> vm.text(
                                            R.string.memory_next_due_notice,
                                            label,
                                            updated?.due?.toString() ?: today.toString()
                                        )
                                    }
                                    if (selectedKey == top.key) {
                                        typed = ""
                                        recall = null
                                        stage = RevealStage.FIRST_LETTERS
                                    }
                                }
                            }
                        }
                        Text(
                            stringResource(R.string.memory_grade_hint),
                            color = c.muted,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                    }
                    reviewNotice?.let { message ->
                        Text(message, color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Practice
            MemoryCard {
                SectionLabel(stringResource(R.string.memory_practice))
                if (saved.isEmpty()) {
                    Text(
                        stringResource(R.string.memory_practice_empty),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                } else if (selectedPractice != null) {
                    val verse = selectedPractice
                    val label = verse.label(books)
                    val text = rememberVerseText(
                        bible,
                        verse.translation,
                        verse.book,
                        verse.chapter,
                        verse.verse,
                        verse.endVerse
                    )
                    val ready = text as? VerseText.Ready
                    val missing = text is VerseText.Missing
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        saved.forEach { item ->
                            MemoryButton(
                                label = item.label(books),
                                description = "${stringResource(R.string.memory_practise)} ${item.label(books)}",
                                active = item.key == verse.key
                            ) { practiceKey = item.key }
                        }
                    }
                    Text(
                        label,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        translationLine(verse.translation, ready) +
                            " · ${MemorySchedule.dueLabel(verse, today)}",
                        color = c.muted,
                        fontSize = 9.5.sp
                    )
                    when {
                        ready != null -> {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RevealStage.entries.forEach { option ->
                                    MemoryButton(
                                        label = revealStageLabel(option),
                                        description = revealStageLabel(option),
                                        active = stage == option,
                                        stateDescription = if (stage == option) "Shown" else null
                                    ) { stage = option }
                                }
                            }
                            val prompt = MemoryPrompt.render(ready.text, stage)
                            Text(
                                prompt,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 22.sp,
                                lineHeight = 32.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surfaceAlt.copy(alpha = 0.55f))
                                    .padding(18.dp)
                                    .semantics {
                                        contentDescription = promptDescription(vm, label, stage) + ". $prompt"
                                    }
                            )
                            if (stage != RevealStage.FULL) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MemoryButton(
                                        label = stringResource(R.string.memory_next_hint),
                                        description = stringResource(R.string.memory_next_hint),
                                        primary = true
                                    ) { stage = MemoryPrompt.nextStage(stage) }
                                    MemoryButton(
                                        label = stringResource(R.string.memory_stage_full),
                                        description = stringResource(R.string.memory_stage_full)
                                    ) { stage = RevealStage.FULL }
                                }
                            } else {
                                Text(
                                    stringResource(R.string.memory_full_verse_note),
                                    color = c.muted,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp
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
                                        contentDescription = memoryA11y(
                                            vm,
                                            R.string.memory_type_a11y,
                                            label
                                        )
                                    },
                                label = { Text(stringResource(R.string.memory_type_label)) },
                                placeholder = { Text(stringResource(R.string.memory_type_placeholder), fontSize = 12.sp) },
                                textStyle = TextStyle(fontSize = 14.sp, color = c.ink),
                                colors = memoryFieldColors()
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemoryButton(
                                    label = stringResource(R.string.memory_check),
                                    description = stringResource(R.string.memory_check),
                                    primary = true,
                                    enabled = typed.isNotBlank()
                                ) { recall = MemoryRecall.check(typed, ready.text) }
                                MemoryButton(
                                    label = stringResource(R.string.common_action_clear),
                                    description = stringResource(R.string.common_action_clear)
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
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        missing -> {
                            Text(
                                stringResource(R.string.memory_missing_title),
                                color = c.red,
                                fontSize = 12.sp,
                                lineHeight = 18.sp
                            )
                            Text(
                                stringResource(R.string.memory_missing_practice_body),
                                color = c.muted,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                            MemoryButton(
                                label = stringResource(R.string.memory_remove_from_practice),
                                description = stringResource(R.string.memory_remove_a11y, label),
                                primary = true
                            ) {
                                user.removeMemoryVerse(verse.book, verse.chapter, verse.verse, verse.endVerse)
                                if (practiceKey == verse.key) practiceKey = null
                            }
                        }
                        else -> Text("…", color = c.muted, fontSize = 11.sp)
                    }
                }
            }

            // Add a verse
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(R.string.memory_add_verse))
                    Spacer(Modifier.weight(1f))
                    Box {
                        Text(
                            stringResource(
                                R.string.memory_translation_picker,
                                bible.translation(chosenTranslation)?.short ?: chosenTranslation
                            ) + " ▾",
                            color = c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent.copy(alpha = 0.10f))
                                .heightIn(min = 44.dp)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = memoryA11y(
                                        vm,
                                        R.string.memory_translation_a11y,
                                        bible.translation(chosenTranslation)?.short ?: chosenTranslation
                                    )
                                }
                                .clickable(role = Role.Button) { translationMenu = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                        DropdownMenu(
                            expanded = translationMenu,
                            onDismissRequest = { translationMenu = false },
                            containerColor = c.surface
                        ) {
                            installed.forEach { tr ->
                                DropdownMenuItem(
                                    text = { Text("${tr.short} — ${tr.name}", color = c.ink, fontSize = 12.sp) },
                                    onClick = {
                                        translationMenu = false
                                        chosenTranslation = tr.code
                                        if (noticeIsError) {
                                            notice = null
                                            noticeIsError = false
                                        }
                                    }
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
                                contentDescription = memoryA11y(
                                    vm,
                                    R.string.memory_reference_a11y,
                                    ""
                                )
                            },
                        label = { Text(stringResource(R.string.memory_reference)) },
                        placeholder = { Text(stringResource(R.string.memory_reference_placeholder), fontSize = 12.sp) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = c.ink),
                        colors = memoryFieldColors()
                    )
                    MemoryButton(
                        label = stringResource(R.string.memory_save_verse),
                        description = stringResource(R.string.memory_save_a11y),
                        primary = true,
                        enabled = parsedRef?.verse != null
                    ) { saveReference() }
                }
                val hint = when {
                    referenceInput.isBlank() -> stringResource(R.string.memory_reference_hint_empty)
                    parsedRef == null || parsedRef.verse == null -> stringResource(R.string.memory_reference_hint_try)
                    else -> stringResource(
                        R.string.memory_reference_hint_save,
                        verseReferenceLabel(parsedRef.book, parsedRef.chapter, parsedRef.verse, books),
                        chosenTranslation
                    )
                }
                Text(
                    hint,
                    color = if (parsedRef?.verse != null || referenceInput.isBlank()) c.muted else c.red,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
                notice?.let { message ->
                    Text(
                        message,
                        color = if (noticeIsError) c.red else c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp
                    )
                }
                Spacer(Modifier.height(2.dp))
                SectionLabel(stringResource(R.string.memory_starter_verses))
                Text(
                    stringResource(R.string.memory_starters_body),
                    color = c.muted,
                    fontSize = 10.sp,
                    lineHeight = 15.sp
                )
                MemoryStarters.all.forEach { starter ->
                    val already = saved.any { it.key == starter.key }
                    val previewText = rememberVerseText(
                        bible,
                        chosenTranslation,
                        starter.book,
                        starter.chapter,
                        starter.verse,
                        starter.endVerse
                    )
                    val preview = previewText as? VerseText.Ready
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                starter.label,
                                color = c.ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            when {
                                preview != null -> {
                                    Text(
                                        preview.text,
                                        color = c.muted,
                                        fontSize = 10.sp,
                                        lineHeight = 15.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (preview.fallbackFrom != null) {
                                        Text(
                                            vm.text(
                                                R.string.memory_translation_fallback,
                                                preview.translation,
                                                preview.fallbackFrom
                                            ),
                                            color = c.muted,
                                            fontSize = 10.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                                previewText is VerseText.Missing -> Text(
                                    stringResource(R.string.memory_starter_not_available, chosenTranslation),
                                    color = c.muted,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                        MemoryButton(
                            label = if (already) stringResource(R.string.memory_starter_saved)
                            else stringResource(R.string.common_action_add),
                            description = if (already) {
                                vm.text(R.string.memory_already_saved, starter.label)
                            } else {
                                stringResource(R.string.memory_a11y_show, starter.label)
                            },
                            enabled = !already
                        ) { addStarter(starter) }
                    }
                }
            }

            // Saved verses
            MemoryCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(stringResource(R.string.memory_saved_verses))
                    Spacer(Modifier.weight(1f))
                    Text("${saved.size}", color = c.muted, fontSize = 9.5.sp)
                }
                if (saved.isEmpty()) {
                    Text(
                        stringResource(R.string.memory_saved_empty),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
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
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "${verse.translation} · ${MemorySchedule.dueLabel(verse, today)}" +
                                        if (verse.reps > 0) {
                                            " · " + stringResource(R.string.memory_reviewed_times, verse.reps)
                                        } else "",
                                    color = c.muted,
                                    fontSize = 9.5.sp
                                )
                            }
                            MemoryButton(
                                label = stringResource(R.string.memory_practise),
                                description = "${stringResource(R.string.memory_practise)} $label"
                            ) { practiceKey = verse.key }
                            MemoryButton(
                                label = stringResource(R.string.memory_remove),
                                description = stringResource(R.string.memory_remove_a11y, label)
                            ) {
                                user.removeMemoryVerse(verse.book, verse.chapter, verse.verse, verse.endVerse)
                                if (practiceKey == verse.key) practiceKey = null
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun translationLine(stored: String, ready: VerseText.Ready?): String =
    if (ready?.fallbackFrom != null) {
        "${ready.translation} (fallback; ${ready.fallbackFrom} unavailable)"
    } else {
        stored
    }

private fun verseReferenceLabel(book: Int, chapter: Int, verse: Int, books: List<com.btaylor.emmaus.data.Book>): String {
    val name = books.firstOrNull { it.id == book }?.name
        ?: com.btaylor.emmaus.data.ComicBookNames[book]
        ?: "Book $book"
    return "$name $chapter:$verse"
}

@Composable
private fun revealStageLabel(stage: RevealStage): String = stringResource(
    when (stage) {
        RevealStage.FIRST_LETTERS -> R.string.memory_stage_first_letters
        RevealStage.PEEK_WORDS -> R.string.memory_stage_peek_words
        RevealStage.FULL -> R.string.memory_stage_full
    }
)

private fun promptDescription(
    vm: AppViewModel,
    reference: String,
    stage: RevealStage
): String {
    val res = when (stage) {
        RevealStage.FIRST_LETTERS -> R.string.memory_prompt_a11y_first
        RevealStage.PEEK_WORDS -> R.string.memory_prompt_a11y_peek
        RevealStage.FULL -> R.string.memory_prompt_a11y_full
    }
    return vm.text(res, reference)
}

private fun memoryA11y(vm: AppViewModel, res: Int, arg: String): String =
    if (arg.isEmpty()) vm.text(res) else vm.text(res, arg)

private fun loadVerseTextFor(
    bible: BibleDb,
    translation: String,
    book: Int,
    chapter: Int,
    verse: Int,
    endVerse: Int?
): VerseText = MemoryPractice.loadVerseText(translation) { code ->
    val end = endVerse ?: verse
    if (end < verse) return@loadVerseText null
    val parts = (verse..end).mapNotNull { number ->
        bible.verseText(code, book, chapter, number)?.trim()?.takeIf { it.isNotEmpty() }
    }
    if (parts.size == end - verse + 1) parts.joinToString(" ") else null
}

@Composable
private fun rememberVerseText(
    bible: BibleDb,
    translation: String,
    book: Int,
    chapter: Int,
    verse: Int,
    endVerse: Int?
): VerseText = remember(translation, book, chapter, verse, endVerse) {
    loadVerseTextFor(bible, translation, book, chapter, verse, endVerse)
}

@Composable
private fun MemoryCard(content: @Composable () -> Unit) {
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
private fun MemoryStat(value: String, label: String, modifier: Modifier = Modifier) {
    val c = Emmaus.colors
    Column(modifier) {
        Text(
            value,
            color = c.ink,
            fontFamily = ReadingFont,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(label, color = c.muted, fontSize = 8.5.sp)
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
            fontSize = 11.sp,
            fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun memoryFieldColors(): androidx.compose.material3.TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Emmaus.colors.surface,
    unfocusedContainerColor = Emmaus.colors.surface,
    focusedTextColor = Emmaus.colors.ink,
    unfocusedTextColor = Emmaus.colors.ink,
    cursorColor = Emmaus.colors.accent,
    focusedIndicatorColor = Emmaus.colors.accent,
    unfocusedIndicatorColor = Emmaus.colors.border
)
