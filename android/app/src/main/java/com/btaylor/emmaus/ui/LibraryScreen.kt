package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.annotation.StringRes
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen

private data class LibraryEntry(
    val screen: Screen,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    val icon: ImageVector
)

private val libraryEntries = listOf(
    LibraryEntry(
        Screen.NOTEBOOK,
        R.string.library_saved_title,
        R.string.library_saved_subtitle,
        Icons.Outlined.BookmarkBorder
    ),
    LibraryEntry(
        Screen.STUDY,
        R.string.desktop_nav_study,
        R.string.library_study_desk_subtitle,
        Icons.Outlined.MenuBook
    ),
    LibraryEntry(
        Screen.JOURNEY,
        R.string.library_journey_title,
        R.string.library_journey_subtitle,
        Icons.Outlined.Timeline
    ),
    LibraryEntry(
        Screen.GUIDES,
        R.string.desktop_nav_chapter_guides,
        R.string.library_chapter_guides_subtitle,
        Icons.Outlined.Explore
    ),
    LibraryEntry(
        Screen.FOLLOW,
        R.string.library_follow_title,
        R.string.library_follow_subtitle,
        Icons.Outlined.Explore
    ),
    LibraryEntry(
        Screen.MEMORY,
        R.string.library_memory_title,
        R.string.library_memory_subtitle,
        Icons.Outlined.School
    ),
    LibraryEntry(
        Screen.SERMONS,
        R.string.library_sermons_title,
        R.string.library_sermons_subtitle,
        Icons.Outlined.MenuBook
    ),
    LibraryEntry(
        Screen.SERMON_NOTES,
        R.string.sermon_notes_title,
        R.string.sermon_notes_subtitle,
        Icons.AutoMirrored.Outlined.EventNote
    ),
    LibraryEntry(
        Screen.WORD,
        R.string.library_word_study_title,
        R.string.library_word_study_subtitle,
        Icons.Outlined.Translate
    ),
    LibraryEntry(
        Screen.DICTIONARY,
        R.string.dictionary_title,
        R.string.library_dictionary_subtitle,
        Icons.Outlined.MenuBook
    ),
    LibraryEntry(
        Screen.TOPICS,
        R.string.topics_title,
        R.string.library_topics_subtitle,
        Icons.Outlined.FormatListBulleted
    ),
    LibraryEntry(
        Screen.PLANS,
        R.string.library_plans_title,
        R.string.library_plans_subtitle,
        Icons.Outlined.CalendarMonth
    ),
    LibraryEntry(
        Screen.PACKS,
        R.string.library_packs_title,
        R.string.library_packs_subtitle,
        Icons.Outlined.CloudDownload
    )
)

@Composable
fun LibraryScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)) {
            Text(stringResource(R.string.library_title), color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.library_subtitle),
                color = c.muted,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(libraryEntries, key = { it.screen.name }) { entry ->
                LibraryRow(entry) {
                    when (entry.screen) {
                        Screen.STUDY -> vm.openStudyDesk()
                        Screen.GUIDES -> vm.openChapterGuides()
                        else -> vm.screen = entry.screen
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(entry: LibraryEntry, onClick: () -> Unit) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(entry.icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(entry.title), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(entry.subtitle), color = c.muted, fontSize = 10.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.muted)
    }
}
