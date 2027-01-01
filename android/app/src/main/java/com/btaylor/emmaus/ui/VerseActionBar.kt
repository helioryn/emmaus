package com.btaylor.emmaus.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.SheetTab
import kotlin.math.roundToInt

/**
 * Floating actions for the selected verse. Each one reuses an existing view-model
 * action; the bar only arranges them where the thumb can reach.
 */
@Composable
fun VerseActionBar(vm: AppViewModel) {
    val c = Emmaus.colors
    val context = LocalContext.current
    val verse = vm.selectedVerse ?: return
    var choosingColor by remember(verse) { mutableStateOf(false) }
    val lastVerse = vm.chapterData?.verses?.lastOrNull()?.number ?: verse
    var rangeEnd by remember(verse, lastVerse) { mutableStateOf(verse.toFloat()) }
    val text = vm.chapterData?.verses?.firstOrNull { it.number == verse }?.text.orEmpty()
    val reference = "${vm.bible.book(vm.bookId)?.name ?: ""} ${vm.chapter}:$verse"
    val copyText = stringResource(
        R.string.common_share_reference_text,
        reference,
        vm.activeTranslation.name,
        text
    )
    val copiedLabel = stringResource(R.string.verse_actions_verse_copied)

    Column(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface)
            .border(1.dp, c.muted.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Reference first, then labeled actions — no icon guessing.
        Text(
            reference,
            color = c.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (choosingColor) {
            if (lastVerse > verse) {
                Text(
                    "${stringResource(R.string.study_highlight)} $verse–${rangeEnd.roundToInt()}",
                    color = c.muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Slider(
                    value = rangeEnd,
                    onValueChange = { rangeEnd = it },
                    valueRange = verse.toFloat()..lastVerse.toFloat(),
                    steps = (lastVerse - verse - 1).coerceAtLeast(0)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                val names = listOf(
                    stringResource(R.string.study_color_amber),
                    stringResource(R.string.study_color_rose),
                    stringResource(R.string.study_color_sage),
                    stringResource(R.string.study_color_sky),
                    stringResource(R.string.study_color_lilac)
                )
                c.highlights.forEachIndexed { index, color ->
                    val name = names.getOrElse(index) { "" }
                    val description = stringResource(R.string.study_highlight_color, name)
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .then(
                                if (vm.highlight(verse) == index) {
                                    Modifier.border(2.5.dp, c.accent, CircleShape)
                                } else Modifier
                            )
                            .clickable {
                                vm.setHighlightRange(verse, rangeEnd.roundToInt(), index)
                                choosingColor = false
                            }
                            .semantics {
                                contentDescription = description
                                selected = vm.highlight(verse) == index
                                role = Role.Button
                            }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                LabeledChip(stringResource(R.string.desktop_verse_no_highlight), active = false) {
                    vm.setHighlightRange(verse, rangeEnd.roundToInt(), null)
                    choosingColor = false
                }
                LabeledChip(stringResource(R.string.common_action_close), active = false) {
                    choosingColor = false
                }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                LabeledChip(
                    stringResource(
                        if (vm.note(verse).isBlank()) R.string.verse_actions_add_note
                        else R.string.verse_actions_edit_note
                    ),
                    active = vm.note(verse).isNotBlank()
                ) {
                    vm.selectVerse(verse)
                    vm.sheetTab = SheetTab.NOTES
                }
                LabeledChip(
                    stringResource(R.string.verse_actions_highlight),
                    active = vm.highlight(verse) != null
                ) { choosingColor = true }
                LabeledChip(
                    stringResource(
                        if (vm.isBookmarked(verse)) R.string.verse_actions_remove_bookmark
                        else R.string.common_action_bookmark
                    ),
                    active = vm.isBookmarked(verse)
                ) { vm.toggleBookmark(verse) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ActionIcon(
                    Icons.Outlined.Info,
                    stringResource(R.string.verse_actions_study),
                    c.accent
                ) { vm.selectVerse(verse) }
                val savedForMemory = vm.user.isMemoryVerse(vm.bookId, vm.chapter, verse)
                ActionIcon(
                    if (savedForMemory) Icons.Filled.School else Icons.Outlined.School,
                    stringResource(
                        if (savedForMemory) R.string.verse_actions_remove_memorise
                        else R.string.verse_actions_memorise
                    ),
                    c.accent
                ) { vm.toggleMemoryForVerse(vm.bookId, vm.chapter, verse) }
                ActionIcon(
                    Icons.Outlined.VolumeUp,
                    stringResource(R.string.common_action_read_aloud),
                    c.accent
                ) {
                    vm.tts.speakChapter(listOf(verse to text), vm.activeTranslation.langCode)
                }
                ActionIcon(
                    Icons.Outlined.Share,
                    stringResource(R.string.common_action_share_verse),
                    c.accent
                ) { VerseCard.share(context, vm, verse) }
                ActionIcon(
                    Icons.Outlined.ContentCopy,
                    stringResource(R.string.verse_actions_copy_verse),
                    c.accent
                ) {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText(reference, copyText))
                    vm.toast = copiedLabel
                }
            }
        }
    }
}

@Composable
private fun LabeledChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        if (active) "$label \u2713" else label,
        color = if (active) androidx.compose.ui.graphics.Color.White else c.accent,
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
private fun ActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    // No mystery icons: every action carries a small visible label.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = description, tint = tint)
        Text(
            description,
            color = tint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
