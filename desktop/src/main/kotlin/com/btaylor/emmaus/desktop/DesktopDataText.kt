package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.audio.ReadingSpeed
import com.btaylor.emmaus.data.GuidedPath
import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.MilestoneCategory
import com.btaylor.emmaus.data.PlanDefinition
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind

/**
 * Display text for the shared data models, mirroring Android's `ui/DataText.kt`.
 * Ids, stored values and data formats never change here: only what the user
 * sees is mapped through `DesktopStrings` so the UI follows the app language.
 */

internal fun planName(definition: PlanDefinition): String = when (definition.id) {
    "bible-year" -> DesktopStrings.text(DesktopStringKeys.plans_bible_year_name)
    "nt-90" -> DesktopStrings.text(DesktopStringKeys.plans_nt_90_name)
    "gospels-60" -> DesktopStrings.text(DesktopStringKeys.plans_gospels_60_name)
    "psalms-proverbs-31" -> DesktopStrings.text(DesktopStringKeys.plans_psalms_proverbs_31_name)
    "paul-30" -> DesktopStrings.text(DesktopStringKeys.plans_paul_30_name)
    "wisdom-30" -> DesktopStrings.text(DesktopStringKeys.plans_wisdom_30_name)
    "custom" -> DesktopStrings.text(DesktopStringKeys.plans_custom_name)
    else -> definition.name
}

internal fun planSubtitle(definition: PlanDefinition): String = when (definition.id) {
    "bible-year" -> DesktopStrings.text(DesktopStringKeys.plans_bible_year_subtitle)
    "nt-90" -> DesktopStrings.text(DesktopStringKeys.plans_nt_90_subtitle)
    "gospels-60" -> DesktopStrings.text(DesktopStringKeys.plans_gospels_60_subtitle)
    "psalms-proverbs-31" -> DesktopStrings.text(DesktopStringKeys.plans_psalms_proverbs_31_subtitle)
    "paul-30" -> DesktopStrings.text(DesktopStringKeys.plans_paul_30_subtitle)
    "wisdom-30" -> DesktopStrings.text(DesktopStringKeys.plans_wisdom_30_subtitle)
    "custom" -> planScopeLabel(definition.bookRange)
    else -> definition.subtitle
}

internal fun planScopeLabel(scope: IntRange): String = when (scope) {
    1..66 -> DesktopStrings.text(DesktopStringKeys.plans_scope_whole_bible)
    40..66 -> DesktopStrings.text(DesktopStringKeys.plans_scope_new_testament)
    1..39 -> DesktopStrings.text(DesktopStringKeys.plans_scope_old_testament)
    40..43 -> DesktopStrings.text(DesktopStringKeys.plans_scope_gospels)
    19..20 -> DesktopStrings.text(DesktopStringKeys.plans_scope_psalms_proverbs)
    45..57 -> DesktopStrings.text(DesktopStringKeys.plans_scope_paul)
    18..22 -> DesktopStrings.text(DesktopStringKeys.plans_scope_wisdom)
    else -> DesktopStrings.text(DesktopStringKeys.plans_scope_books, scope.first, scope.last)
}

internal fun milestoneCategoryLabel(category: MilestoneCategory): String = when (category) {
    MilestoneCategory.RHYTHM -> DesktopStrings.text(DesktopStringKeys.milestone_category_rhythm)
    MilestoneCategory.SCRIPTURE -> DesktopStrings.text(DesktopStringKeys.milestone_category_scripture)
    MilestoneCategory.STUDY -> DesktopStrings.text(DesktopStringKeys.milestone_category_study)
    MilestoneCategory.PATHS -> DesktopStrings.text(DesktopStringKeys.milestone_category_paths)
}

internal fun milestoneTitle(milestone: Milestone): String = when (milestone.id) {
    "first_light" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_light)
    "week_road" -> DesktopStrings.text(DesktopStringKeys.milestone_title_week_road)
    "month_manna" -> DesktopStrings.text(DesktopStringKeys.milestone_title_month_manna)
    "hundred_days" -> DesktopStrings.text(DesktopStringKeys.milestone_title_hundred_days)
    "year_word" -> DesktopStrings.text(DesktopStringKeys.milestone_title_year_word)
    "full_week" -> DesktopStrings.text(DesktopStringKeys.milestone_title_full_week)
    "steady_pace" -> DesktopStrings.text(DesktopStringKeys.milestone_title_steady_pace)
    "comeback" -> DesktopStrings.text(DesktopStringKeys.milestone_title_comeback)
    "seven_in_row" -> DesktopStrings.text(DesktopStringKeys.milestone_title_seven_in_row)
    "thirty_in_row" -> DesktopStrings.text(DesktopStringKeys.milestone_title_thirty_in_row)
    "first_book" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_book)
    "five_books" -> DesktopStrings.text(DesktopStringKeys.milestone_title_five_books)
    "ten_books" -> DesktopStrings.text(DesktopStringKeys.milestone_title_ten_books)
    "both_testaments" -> DesktopStrings.text(DesktopStringKeys.milestone_title_both_testaments)
    "four_witnesses" -> DesktopStrings.text(DesktopStringKeys.milestone_title_four_witnesses)
    "new_testament" -> DesktopStrings.text(DesktopStringKeys.milestone_title_new_testament)
    "old_testament" -> DesktopStrings.text(DesktopStringKeys.milestone_title_old_testament)
    "songs_wisdom" -> DesktopStrings.text(DesktopStringKeys.milestone_title_songs_wisdom)
    "many_voices" -> DesktopStrings.text(DesktopStringKeys.milestone_title_many_voices)
    "library_grows" -> DesktopStrings.text(DesktopStringKeys.milestone_title_library_grows)
    "first_note" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_note)
    "scribe_10" -> DesktopStrings.text(DesktopStringKeys.milestone_title_scribe_10)
    "scribe_50" -> DesktopStrings.text(DesktopStringKeys.milestone_title_scribe_50)
    "first_highlight" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_highlight)
    "highlight_25" -> DesktopStrings.text(DesktopStringKeys.milestone_title_highlight_25)
    "first_bookmark" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_bookmark)
    "bookmark_10" -> DesktopStrings.text(DesktopStringKeys.milestone_title_bookmark_10)
    "first_word_study" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_word_study)
    "first_parsing" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_parsing)
    "first_thread" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_thread)
    "five_threads" -> DesktopStrings.text(DesktopStringKeys.milestone_title_five_threads)
    "first_sermon" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_sermon)
    "three_sermons" -> DesktopStrings.text(DesktopStringKeys.milestone_title_three_sermons)
    "first_plan" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_plan)
    "three_plans" -> DesktopStrings.text(DesktopStringKeys.milestone_title_three_plans)
    "first_path" -> DesktopStrings.text(DesktopStringKeys.milestone_title_first_path)
    "three_paths" -> DesktopStrings.text(DesktopStringKeys.milestone_title_three_paths)
    else -> milestone.title
}

internal fun milestoneDetail(milestone: Milestone): String = when (milestone.id) {
    "first_light" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_light)
    "week_road" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_week_road)
    "month_manna" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_month_manna)
    "hundred_days" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_hundred_days)
    "year_word" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_year_word)
    "full_week" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_full_week)
    "steady_pace" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_steady_pace)
    "comeback" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_comeback)
    "seven_in_row" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_seven_in_row)
    "thirty_in_row" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_thirty_in_row)
    "first_book" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_book)
    "five_books" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_five_books)
    "ten_books" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_ten_books)
    "both_testaments" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_both_testaments)
    "four_witnesses" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_four_witnesses)
    "new_testament" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_new_testament)
    "old_testament" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_old_testament)
    "songs_wisdom" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_songs_wisdom)
    "many_voices" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_many_voices)
    "library_grows" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_library_grows)
    "first_note" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_note)
    "scribe_10" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_scribe_10)
    "scribe_50" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_scribe_50)
    "first_highlight" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_highlight)
    "highlight_25" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_highlight_25)
    "first_bookmark" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_bookmark)
    "bookmark_10" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_bookmark_10)
    "first_word_study" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_word_study)
    "first_parsing" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_parsing)
    "first_thread" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_thread)
    "five_threads" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_five_threads)
    "first_sermon" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_sermon)
    "three_sermons" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_three_sermons)
    "first_plan" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_plan)
    "three_plans" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_three_plans)
    "first_path" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_first_path)
    "three_paths" -> DesktopStrings.text(DesktopStringKeys.milestone_detail_three_paths)
    else -> milestone.detail
}

internal fun pathTitle(path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> DesktopStrings.text(DesktopStringKeys.path_emmaus_road_title)
    "anxious-days" -> DesktopStrings.text(DesktopStringKeys.path_anxious_days_title)
    "sermon-mount" -> DesktopStrings.text(DesktopStringKeys.path_sermon_mount_title)
    "heroes-of-faith" -> DesktopStrings.text(DesktopStringKeys.path_heroes_of_faith_title)
    "i-am" -> DesktopStrings.text(DesktopStringKeys.path_i_am_title)
    "romans-road" -> DesktopStrings.text(DesktopStringKeys.path_romans_road_title)
    else -> path.title
}

internal fun pathSubtitle(path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> DesktopStrings.text(DesktopStringKeys.path_emmaus_road_subtitle)
    "anxious-days" -> DesktopStrings.text(DesktopStringKeys.path_anxious_days_subtitle)
    "sermon-mount" -> DesktopStrings.text(DesktopStringKeys.path_sermon_mount_subtitle)
    "heroes-of-faith" -> DesktopStrings.text(DesktopStringKeys.path_heroes_of_faith_subtitle)
    "i-am" -> DesktopStrings.text(DesktopStringKeys.path_i_am_subtitle)
    "romans-road" -> DesktopStrings.text(DesktopStringKeys.path_romans_road_subtitle)
    else -> path.subtitle
}

internal fun pathIntro(path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> DesktopStrings.text(DesktopStringKeys.path_emmaus_road_intro)
    "anxious-days" -> DesktopStrings.text(DesktopStringKeys.path_anxious_days_intro)
    "sermon-mount" -> DesktopStrings.text(DesktopStringKeys.path_sermon_mount_intro)
    "heroes-of-faith" -> DesktopStrings.text(DesktopStringKeys.path_heroes_of_faith_intro)
    "i-am" -> DesktopStrings.text(DesktopStringKeys.path_i_am_intro)
    "romans-road" -> DesktopStrings.text(DesktopStringKeys.path_romans_road_intro)
    else -> path.intro
}

internal fun pathCompletionTitle(path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> DesktopStrings.text(DesktopStringKeys.path_emmaus_road_completion_title)
    "anxious-days" -> DesktopStrings.text(DesktopStringKeys.path_anxious_days_completion_title)
    "sermon-mount" -> DesktopStrings.text(DesktopStringKeys.path_sermon_mount_completion_title)
    "heroes-of-faith" -> DesktopStrings.text(DesktopStringKeys.path_heroes_of_faith_completion_title)
    "i-am" -> DesktopStrings.text(DesktopStringKeys.path_i_am_completion_title)
    "romans-road" -> DesktopStrings.text(DesktopStringKeys.path_romans_road_completion_title)
    else -> path.completionTitle
}

internal fun pathCompletionLine(path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> DesktopStrings.text(DesktopStringKeys.path_emmaus_road_completion_line)
    "anxious-days" -> DesktopStrings.text(DesktopStringKeys.path_anxious_days_completion_line)
    "sermon-mount" -> DesktopStrings.text(DesktopStringKeys.path_sermon_mount_completion_line)
    "heroes-of-faith" -> DesktopStrings.text(DesktopStringKeys.path_heroes_of_faith_completion_line)
    "i-am" -> DesktopStrings.text(DesktopStringKeys.path_i_am_completion_line)
    "romans-road" -> DesktopStrings.text(DesktopStringKeys.path_romans_road_completion_line)
    else -> path.completionLine
}

internal fun pathStopPrompt(path: GuidedPath, index: Int): String {
    val key = when (path.id) {
        "emmaus-road" -> listOf(
            DesktopStringKeys.path_emmaus_road_stop_1, DesktopStringKeys.path_emmaus_road_stop_2,
            DesktopStringKeys.path_emmaus_road_stop_3, DesktopStringKeys.path_emmaus_road_stop_4,
            DesktopStringKeys.path_emmaus_road_stop_5, DesktopStringKeys.path_emmaus_road_stop_6,
            DesktopStringKeys.path_emmaus_road_stop_7
        )
        "anxious-days" -> listOf(
            DesktopStringKeys.path_anxious_days_stop_1, DesktopStringKeys.path_anxious_days_stop_2,
            DesktopStringKeys.path_anxious_days_stop_3, DesktopStringKeys.path_anxious_days_stop_4,
            DesktopStringKeys.path_anxious_days_stop_5, DesktopStringKeys.path_anxious_days_stop_6,
            DesktopStringKeys.path_anxious_days_stop_7, DesktopStringKeys.path_anxious_days_stop_8,
            DesktopStringKeys.path_anxious_days_stop_9
        )
        "sermon-mount" -> listOf(
            DesktopStringKeys.path_sermon_mount_stop_1, DesktopStringKeys.path_sermon_mount_stop_2,
            DesktopStringKeys.path_sermon_mount_stop_3, DesktopStringKeys.path_sermon_mount_stop_4,
            DesktopStringKeys.path_sermon_mount_stop_5, DesktopStringKeys.path_sermon_mount_stop_6,
            DesktopStringKeys.path_sermon_mount_stop_7
        )
        "heroes-of-faith" -> listOf(
            DesktopStringKeys.path_heroes_of_faith_stop_1, DesktopStringKeys.path_heroes_of_faith_stop_2,
            DesktopStringKeys.path_heroes_of_faith_stop_3, DesktopStringKeys.path_heroes_of_faith_stop_4,
            DesktopStringKeys.path_heroes_of_faith_stop_5, DesktopStringKeys.path_heroes_of_faith_stop_6,
            DesktopStringKeys.path_heroes_of_faith_stop_7
        )
        "i-am" -> listOf(
            DesktopStringKeys.path_i_am_stop_1, DesktopStringKeys.path_i_am_stop_2,
            DesktopStringKeys.path_i_am_stop_3, DesktopStringKeys.path_i_am_stop_4,
            DesktopStringKeys.path_i_am_stop_5, DesktopStringKeys.path_i_am_stop_6,
            DesktopStringKeys.path_i_am_stop_7
        )
        "romans-road" -> listOf(
            DesktopStringKeys.path_romans_road_stop_1, DesktopStringKeys.path_romans_road_stop_2,
            DesktopStringKeys.path_romans_road_stop_3, DesktopStringKeys.path_romans_road_stop_4,
            DesktopStringKeys.path_romans_road_stop_5, DesktopStringKeys.path_romans_road_stop_6,
            DesktopStringKeys.path_romans_road_stop_7, DesktopStringKeys.path_romans_road_stop_8
        )
        else -> emptyList()
    }
    return key.getOrNull(index)?.let { DesktopStrings.text(it) }
        ?: path.stops.getOrNull(index)?.prompt.orEmpty()
}

internal fun sermonStatusLabel(status: String): String = when (status) {
    "draft" -> DesktopStrings.text(DesktopStringKeys.sermons_status_draft)
    "ready" -> DesktopStrings.text(DesktopStringKeys.sermons_status_ready)
    "preached" -> DesktopStrings.text(DesktopStringKeys.sermons_status_preached)
    else -> status.replaceFirstChar { it.uppercase() }
}

internal fun sermonDisplayTitle(title: String): String =
    title.ifBlank { DesktopStrings.text(DesktopStringKeys.sermons_untitled) }

/** Localized label for a search scope chip/summary, mirroring the shared model text. */
internal fun searchScopeLabel(scope: SearchScope, bookName: String?): String = when (scope.kind) {
    SearchScopeKind.ALL -> DesktopStrings.text(DesktopStringKeys.common_action_all)
    SearchScopeKind.OLD -> DesktopStrings.text(DesktopStringKeys.testament_old)
    SearchScopeKind.NEW -> DesktopStrings.text(DesktopStringKeys.testament_new)
    SearchScopeKind.BOOK -> bookName ?: DesktopStrings.text(DesktopStringKeys.home_book_fallback)
}

/** Localized label for a highlight palette index (stored values stay numeric). */
internal fun highlightColourName(index: Int): String = when (index) {
    0 -> DesktopStrings.text(DesktopStringKeys.study_color_amber)
    1 -> DesktopStrings.text(DesktopStringKeys.study_color_rose)
    2 -> DesktopStrings.text(DesktopStringKeys.study_color_sage)
    3 -> DesktopStrings.text(DesktopStringKeys.study_color_sky)
    4 -> DesktopStrings.text(DesktopStringKeys.study_color_lilac)
    else -> (index + 1).toString()
}

/** Localized display name for one of the shared read-aloud speed presets. */
internal fun readingSpeedPresetName(preset: ReadingSpeed.Preset): String = when (preset.multiplier) {
    0.6f -> DesktopStrings.text(DesktopStringKeys.settings_slower)
    0.75f -> DesktopStrings.text(DesktopStringKeys.desktop_speed_default)
    1.0f -> DesktopStrings.text(DesktopStringKeys.desktop_speed_original)
    1.25f -> DesktopStrings.text(DesktopStringKeys.settings_faster)
    else -> preset.name
}
