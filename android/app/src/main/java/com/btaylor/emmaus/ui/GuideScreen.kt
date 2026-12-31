package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R

/**
 * The feature guide: every major feature, in plain language, reachable from
 * Settings and the Library. Sections are localized strings so the guide
 * follows the app language.
 */
@Composable
fun GuideScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    val sections = listOf(
        R.string.guide_reading_title to R.string.guide_reading_body,
        R.string.guide_position_title to R.string.guide_position_body,
        R.string.guide_study_title to R.string.guide_study_body,
        R.string.guide_word_title to R.string.guide_word_body,
        R.string.guide_saved_title to R.string.guide_saved_body,
        R.string.guide_guides_title to R.string.guide_guides_body,
        R.string.guide_search_title to R.string.guide_search_body,
        R.string.guide_plans_title to R.string.guide_plans_body,
        R.string.guide_journey_title to R.string.guide_journey_body,
        R.string.guide_memory_title to R.string.guide_memory_body,
        R.string.guide_translations_title to R.string.guide_translations_body,
        R.string.guide_listen_title to R.string.guide_listen_body,
        R.string.guide_themes_title to R.string.guide_themes_body,
        R.string.guide_privacy_title to R.string.guide_privacy_body
    )
    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier.statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)
        ) {
            Text(
                stringResource(R.string.guide_title),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.guide_subtitle),
                color = c.muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            items(sections, key = { it.first }) { (title, body) ->
                Column(
                    Modifier.fillMaxWidth().glassCard(16.dp).padding(16.dp)
                ) {
                    Text(
                        stringResource(title),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(body),
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}
