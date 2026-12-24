package com.btaylor.emmaus.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
    val text = vm.chapterData?.verses?.firstOrNull { it.number == verse }?.text.orEmpty()
    val reference = "${vm.bible.book(vm.bookId)?.name ?: ""} ${vm.chapter}:$verse"
    val copyText = stringResource(
        R.string.common_share_reference_text,
        reference,
        vm.activeTranslation.name,
        text
    )
    val copiedLabel = stringResource(R.string.verse_actions_verse_copied)

    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(c.surface)
            .border(1.dp, c.muted.copy(alpha = 0.2f), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (choosingColor) {
            c.highlights.forEachIndexed { index, color ->
                Box(
                    Modifier
                        .padding(horizontal = 5.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(color)
                        .clickable {
                            vm.setHighlight(verse, index)
                            choosingColor = false
                        }
                )
            }
            IconButton(onClick = {
                vm.setHighlight(verse, null)
                choosingColor = false
            }) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.verse_actions_remove_highlight),
                    tint = c.muted
                )
            }
        } else {
            ActionIcon(
                Icons.Outlined.Info,
                stringResource(R.string.verse_actions_study),
                c.accent
            ) { vm.selectVerse(verse) }
            ActionIcon(
                Icons.Outlined.Create,
                stringResource(R.string.verse_actions_add_note),
                c.accent
            ) {
                vm.selectVerse(verse)
                vm.sheetTab = SheetTab.NOTES
            }
            val bookmarked = vm.isBookmarked(verse)
            ActionIcon(
                if (bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                stringResource(
                    if (bookmarked) R.string.verse_actions_remove_bookmark else R.string.common_action_bookmark
                ),
                c.accent
            ) { vm.toggleBookmark(verse) }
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
                Icons.Outlined.FormatColorFill,
                stringResource(R.string.verse_actions_highlight),
                c.accent
            ) { choosingColor = true }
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

@Composable
private fun ActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = description, tint = tint)
    }
}
