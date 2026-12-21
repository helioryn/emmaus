package com.btaylor.emmaus.ui

import android.content.Context
import com.btaylor.emmaus.R
import com.btaylor.emmaus.data.GuidedPath
import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.MilestoneCategory
import com.btaylor.emmaus.data.PlanDefinition

/**
 * Display text for the shared data models. Ids, stored values and data formats
 * never change here: only what the user sees is mapped to string resources.
 */

fun planName(context: Context, definition: PlanDefinition): String = when (definition.id) {
    "bible-year" -> context.getString(R.string.plans_bible_year_name)
    "nt-90" -> context.getString(R.string.plans_nt_90_name)
    "gospels-60" -> context.getString(R.string.plans_gospels_60_name)
    "psalms-proverbs-31" -> context.getString(R.string.plans_psalms_proverbs_31_name)
    "paul-30" -> context.getString(R.string.plans_paul_30_name)
    "wisdom-30" -> context.getString(R.string.plans_wisdom_30_name)
    "custom" -> context.getString(R.string.plans_custom_name)
    else -> definition.name
}

fun planSubtitle(context: Context, definition: PlanDefinition): String = when (definition.id) {
    "bible-year" -> context.getString(R.string.plans_bible_year_subtitle)
    "nt-90" -> context.getString(R.string.plans_nt_90_subtitle)
    "gospels-60" -> context.getString(R.string.plans_gospels_60_subtitle)
    "psalms-proverbs-31" -> context.getString(R.string.plans_psalms_proverbs_31_subtitle)
    "paul-30" -> context.getString(R.string.plans_paul_30_subtitle)
    "wisdom-30" -> context.getString(R.string.plans_wisdom_30_subtitle)
    "custom" -> planScopeLabel(context, definition.bookRange)
    else -> definition.subtitle
}

fun planScopeLabel(context: Context, scope: IntRange): String = when (scope) {
    1..66 -> context.getString(R.string.plans_scope_whole_bible)
    40..66 -> context.getString(R.string.plans_scope_new_testament)
    1..39 -> context.getString(R.string.plans_scope_old_testament)
    40..43 -> context.getString(R.string.plans_scope_gospels)
    19..20 -> context.getString(R.string.plans_scope_psalms_proverbs)
    45..57 -> context.getString(R.string.plans_scope_paul)
    18..22 -> context.getString(R.string.plans_scope_wisdom)
    else -> context.getString(R.string.plans_scope_books, scope.first, scope.last)
}

fun milestoneCategoryLabel(context: Context, category: MilestoneCategory): String = when (category) {
    MilestoneCategory.RHYTHM -> context.getString(R.string.milestone_category_rhythm)
    MilestoneCategory.SCRIPTURE -> context.getString(R.string.milestone_category_scripture)
    MilestoneCategory.STUDY -> context.getString(R.string.milestone_category_study)
    MilestoneCategory.PATHS -> context.getString(R.string.milestone_category_paths)
}

fun milestoneTitle(context: Context, milestone: Milestone): String = when (milestone.id) {
    "first_light" -> context.getString(R.string.milestone_title_first_light)
    "week_road" -> context.getString(R.string.milestone_title_week_road)
    "month_manna" -> context.getString(R.string.milestone_title_month_manna)
    "hundred_days" -> context.getString(R.string.milestone_title_hundred_days)
    "year_word" -> context.getString(R.string.milestone_title_year_word)
    "full_week" -> context.getString(R.string.milestone_title_full_week)
    "steady_pace" -> context.getString(R.string.milestone_title_steady_pace)
    "comeback" -> context.getString(R.string.milestone_title_comeback)
    "seven_in_row" -> context.getString(R.string.milestone_title_seven_in_row)
    "thirty_in_row" -> context.getString(R.string.milestone_title_thirty_in_row)
    "first_book" -> context.getString(R.string.milestone_title_first_book)
    "five_books" -> context.getString(R.string.milestone_title_five_books)
    "ten_books" -> context.getString(R.string.milestone_title_ten_books)
    "both_testaments" -> context.getString(R.string.milestone_title_both_testaments)
    "four_witnesses" -> context.getString(R.string.milestone_title_four_witnesses)
    "new_testament" -> context.getString(R.string.milestone_title_new_testament)
    "old_testament" -> context.getString(R.string.milestone_title_old_testament)
    "songs_wisdom" -> context.getString(R.string.milestone_title_songs_wisdom)
    "many_voices" -> context.getString(R.string.milestone_title_many_voices)
    "library_grows" -> context.getString(R.string.milestone_title_library_grows)
    "first_note" -> context.getString(R.string.milestone_title_first_note)
    "scribe_10" -> context.getString(R.string.milestone_title_scribe_10)
    "scribe_50" -> context.getString(R.string.milestone_title_scribe_50)
    "first_highlight" -> context.getString(R.string.milestone_title_first_highlight)
    "highlight_25" -> context.getString(R.string.milestone_title_highlight_25)
    "first_bookmark" -> context.getString(R.string.milestone_title_first_bookmark)
    "bookmark_10" -> context.getString(R.string.milestone_title_bookmark_10)
    "first_word_study" -> context.getString(R.string.milestone_title_first_word_study)
    "first_parsing" -> context.getString(R.string.milestone_title_first_parsing)
    "first_thread" -> context.getString(R.string.milestone_title_first_thread)
    "five_threads" -> context.getString(R.string.milestone_title_five_threads)
    "first_sermon" -> context.getString(R.string.milestone_title_first_sermon)
    "three_sermons" -> context.getString(R.string.milestone_title_three_sermons)
    "first_plan" -> context.getString(R.string.milestone_title_first_plan)
    "three_plans" -> context.getString(R.string.milestone_title_three_plans)
    "first_path" -> context.getString(R.string.milestone_title_first_path)
    "three_paths" -> context.getString(R.string.milestone_title_three_paths)
    else -> milestone.title
}

fun milestoneDetail(context: Context, milestone: Milestone): String = when (milestone.id) {
    "first_light" -> context.getString(R.string.milestone_detail_first_light)
    "week_road" -> context.getString(R.string.milestone_detail_week_road)
    "month_manna" -> context.getString(R.string.milestone_detail_month_manna)
    "hundred_days" -> context.getString(R.string.milestone_detail_hundred_days)
    "year_word" -> context.getString(R.string.milestone_detail_year_word)
    "full_week" -> context.getString(R.string.milestone_detail_full_week)
    "steady_pace" -> context.getString(R.string.milestone_detail_steady_pace)
    "comeback" -> context.getString(R.string.milestone_detail_comeback)
    "seven_in_row" -> context.getString(R.string.milestone_detail_seven_in_row)
    "thirty_in_row" -> context.getString(R.string.milestone_detail_thirty_in_row)
    "first_book" -> context.getString(R.string.milestone_detail_first_book)
    "five_books" -> context.getString(R.string.milestone_detail_five_books)
    "ten_books" -> context.getString(R.string.milestone_detail_ten_books)
    "both_testaments" -> context.getString(R.string.milestone_detail_both_testaments)
    "four_witnesses" -> context.getString(R.string.milestone_detail_four_witnesses)
    "new_testament" -> context.getString(R.string.milestone_detail_new_testament)
    "old_testament" -> context.getString(R.string.milestone_detail_old_testament)
    "songs_wisdom" -> context.getString(R.string.milestone_detail_songs_wisdom)
    "many_voices" -> context.getString(R.string.milestone_detail_many_voices)
    "library_grows" -> context.getString(R.string.milestone_detail_library_grows)
    "first_note" -> context.getString(R.string.milestone_detail_first_note)
    "scribe_10" -> context.getString(R.string.milestone_detail_scribe_10)
    "scribe_50" -> context.getString(R.string.milestone_detail_scribe_50)
    "first_highlight" -> context.getString(R.string.milestone_detail_first_highlight)
    "highlight_25" -> context.getString(R.string.milestone_detail_highlight_25)
    "first_bookmark" -> context.getString(R.string.milestone_detail_first_bookmark)
    "bookmark_10" -> context.getString(R.string.milestone_detail_bookmark_10)
    "first_word_study" -> context.getString(R.string.milestone_detail_first_word_study)
    "first_parsing" -> context.getString(R.string.milestone_detail_first_parsing)
    "first_thread" -> context.getString(R.string.milestone_detail_first_thread)
    "five_threads" -> context.getString(R.string.milestone_detail_five_threads)
    "first_sermon" -> context.getString(R.string.milestone_detail_first_sermon)
    "three_sermons" -> context.getString(R.string.milestone_detail_three_sermons)
    "first_plan" -> context.getString(R.string.milestone_detail_first_plan)
    "three_plans" -> context.getString(R.string.milestone_detail_three_plans)
    "first_path" -> context.getString(R.string.milestone_detail_first_path)
    "three_paths" -> context.getString(R.string.milestone_detail_three_paths)
    else -> milestone.detail
}

fun pathTitle(context: Context, path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> context.getString(R.string.path_emmaus_road_title)
    "anxious-days" -> context.getString(R.string.path_anxious_days_title)
    "sermon-mount" -> context.getString(R.string.path_sermon_mount_title)
    "heroes-of-faith" -> context.getString(R.string.path_heroes_of_faith_title)
    "i-am" -> context.getString(R.string.path_i_am_title)
    "romans-road" -> context.getString(R.string.path_romans_road_title)
    else -> path.title
}

fun pathSubtitle(context: Context, path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> context.getString(R.string.path_emmaus_road_subtitle)
    "anxious-days" -> context.getString(R.string.path_anxious_days_subtitle)
    "sermon-mount" -> context.getString(R.string.path_sermon_mount_subtitle)
    "heroes-of-faith" -> context.getString(R.string.path_heroes_of_faith_subtitle)
    "i-am" -> context.getString(R.string.path_i_am_subtitle)
    "romans-road" -> context.getString(R.string.path_romans_road_subtitle)
    else -> path.subtitle
}

fun pathIntro(context: Context, path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> context.getString(R.string.path_emmaus_road_intro)
    "anxious-days" -> context.getString(R.string.path_anxious_days_intro)
    "sermon-mount" -> context.getString(R.string.path_sermon_mount_intro)
    "heroes-of-faith" -> context.getString(R.string.path_heroes_of_faith_intro)
    "i-am" -> context.getString(R.string.path_i_am_intro)
    "romans-road" -> context.getString(R.string.path_romans_road_intro)
    else -> path.intro
}

fun pathCompletionTitle(context: Context, path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> context.getString(R.string.path_emmaus_road_completion_title)
    "anxious-days" -> context.getString(R.string.path_anxious_days_completion_title)
    "sermon-mount" -> context.getString(R.string.path_sermon_mount_completion_title)
    "heroes-of-faith" -> context.getString(R.string.path_heroes_of_faith_completion_title)
    "i-am" -> context.getString(R.string.path_i_am_completion_title)
    "romans-road" -> context.getString(R.string.path_romans_road_completion_title)
    else -> path.completionTitle
}

fun pathCompletionLine(context: Context, path: GuidedPath): String = when (path.id) {
    "emmaus-road" -> context.getString(R.string.path_emmaus_road_completion_line)
    "anxious-days" -> context.getString(R.string.path_anxious_days_completion_line)
    "sermon-mount" -> context.getString(R.string.path_sermon_mount_completion_line)
    "heroes-of-faith" -> context.getString(R.string.path_heroes_of_faith_completion_line)
    "i-am" -> context.getString(R.string.path_i_am_completion_line)
    "romans-road" -> context.getString(R.string.path_romans_road_completion_line)
    else -> path.completionLine
}

fun pathStopPrompt(context: Context, path: GuidedPath, index: Int): String {
    val key = when (path.id) {
        "emmaus-road" -> listOf(
            R.string.path_emmaus_road_stop_1, R.string.path_emmaus_road_stop_2,
            R.string.path_emmaus_road_stop_3, R.string.path_emmaus_road_stop_4,
            R.string.path_emmaus_road_stop_5, R.string.path_emmaus_road_stop_6,
            R.string.path_emmaus_road_stop_7
        )
        "anxious-days" -> listOf(
            R.string.path_anxious_days_stop_1, R.string.path_anxious_days_stop_2,
            R.string.path_anxious_days_stop_3, R.string.path_anxious_days_stop_4,
            R.string.path_anxious_days_stop_5, R.string.path_anxious_days_stop_6,
            R.string.path_anxious_days_stop_7, R.string.path_anxious_days_stop_8,
            R.string.path_anxious_days_stop_9
        )
        "sermon-mount" -> listOf(
            R.string.path_sermon_mount_stop_1, R.string.path_sermon_mount_stop_2,
            R.string.path_sermon_mount_stop_3, R.string.path_sermon_mount_stop_4,
            R.string.path_sermon_mount_stop_5, R.string.path_sermon_mount_stop_6,
            R.string.path_sermon_mount_stop_7
        )
        "heroes-of-faith" -> listOf(
            R.string.path_heroes_of_faith_stop_1, R.string.path_heroes_of_faith_stop_2,
            R.string.path_heroes_of_faith_stop_3, R.string.path_heroes_of_faith_stop_4,
            R.string.path_heroes_of_faith_stop_5, R.string.path_heroes_of_faith_stop_6,
            R.string.path_heroes_of_faith_stop_7
        )
        "i-am" -> listOf(
            R.string.path_i_am_stop_1, R.string.path_i_am_stop_2,
            R.string.path_i_am_stop_3, R.string.path_i_am_stop_4,
            R.string.path_i_am_stop_5, R.string.path_i_am_stop_6,
            R.string.path_i_am_stop_7
        )
        "romans-road" -> listOf(
            R.string.path_romans_road_stop_1, R.string.path_romans_road_stop_2,
            R.string.path_romans_road_stop_3, R.string.path_romans_road_stop_4,
            R.string.path_romans_road_stop_5, R.string.path_romans_road_stop_6,
            R.string.path_romans_road_stop_7, R.string.path_romans_road_stop_8
        )
        else -> emptyList()
    }
    return key.getOrNull(index)?.let { context.getString(it) }
        ?: path.stops.getOrNull(index)?.prompt.orEmpty()
}

fun sermonStatusLabel(context: Context, status: String): String = when (status) {
    "draft" -> context.getString(R.string.sermons_status_draft)
    "ready" -> context.getString(R.string.sermons_status_ready)
    "preached" -> context.getString(R.string.sermons_status_preached)
    else -> status.replaceFirstChar { it.uppercase() }
}

fun sermonDisplayTitle(context: Context, title: String): String =
    title.ifBlank { context.getString(R.string.sermons_untitled) }
