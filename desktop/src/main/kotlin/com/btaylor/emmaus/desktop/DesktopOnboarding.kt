package com.btaylor.emmaus.desktop

/** One page of the welcome tour. */
data class OnboardingStep(
    val title: String,
    val body: String,
    val points: List<String> = emptyList()
)

/**
 * Short first-run tour describing only what the desktop preview actually does.
 * Completion uses the Android/macOS-compatible `settings.onboarded` flag.
 */
object DesktopOnboarding {
    const val KEY = DesktopSettings.KEY_ONBOARDED

    /**
     * Tour pages. [isWindows] swaps the Linux speech-engine sentence for an
     * honest "not in the Windows preview yet" note.
     */
    fun steps(isWindows: Boolean = DesktopPlatform.isWindows()): List<OnboardingStep> = listOf(
        OnboardingStep(
            title = s(DesktopStringKeys.app_tagline),
            body = s(DesktopStringKeys.desktop_tour_welcome_body),
            points = listOf(
                s(DesktopStringKeys.onboarding_feature_offline_title),
                s(DesktopStringKeys.onboarding_feature_notes_title)
            )
        ),
        OnboardingStep(
            title = s(DesktopStringKeys.desktop_tour_read_title),
            body = if (isWindows) {
                s(DesktopStringKeys.desktop_tour_read_body_windows)
            } else {
                s(DesktopStringKeys.desktop_tour_read_body_linux)
            },
            points = if (isWindows) {
                listOf(
                    s(DesktopStringKeys.desktop_tour_read_point_history),
                    s(DesktopStringKeys.desktop_tour_read_point_search),
                    s(DesktopStringKeys.desktop_tour_read_point_read_aloud_windows)
                )
            } else {
                listOf(
                    s(DesktopStringKeys.desktop_tour_read_point_history),
                    s(DesktopStringKeys.desktop_tour_read_point_search),
                    s(DesktopStringKeys.desktop_tour_read_point_read_aloud_linux)
                )
            }
        ),
        OnboardingStep(
            title = s(DesktopStringKeys.desktop_tour_notes_title),
            body = s(DesktopStringKeys.desktop_tour_notes_body),
            points = listOf(
                s(DesktopStringKeys.desktop_tour_notes_point_stay),
                s(DesktopStringKeys.desktop_tour_notes_point_export)
            )
        ),
        OnboardingStep(
            title = s(DesktopStringKeys.desktop_tour_more_title),
            body = s(DesktopStringKeys.desktop_tour_more_body),
            points = listOf(
                s(DesktopStringKeys.desktop_tour_more_point_packs),
                s(DesktopStringKeys.desktop_tour_more_point_plans),
                s(DesktopStringKeys.desktop_tour_more_point_sermons),
                s(DesktopStringKeys.desktop_tour_more_point_export)
            )
        ),
        OnboardingStep(
            title = s(DesktopStringKeys.onboarding_appearance_title),
            body = s(DesktopStringKeys.desktop_tour_make_body),
            points = listOf(
                s(DesktopStringKeys.desktop_tour_make_point_updates),
                s(DesktopStringKeys.desktop_tour_make_point_replay)
            )
        )
    )

    private fun s(key: String): String = DesktopStrings.text(key)

    fun isDone(store: DesktopUserStore): Boolean = DesktopSettings.loadOnboarded(store)

    fun markDone(store: DesktopUserStore) = DesktopSettings.saveOnboarded(store, true)
}
