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
            title = "Scripture, opened.",
            body = "A study Bible that lives on this computer: four bundled translations " +
                "(KJV, BSB, Hebrew and Greek), commentary, cross-references and notes. " +
                "No account, no ads, no telemetry.",
            points = listOf(
                "Works offline, always",
                "Your notes stay yours"
            )
        ),
        OnboardingStep(
            title = "Read and study.",
            body = if (isWindows) {
                "Open any book or jump to a reference like John 3:16. Select a verse for " +
                    "cross-references, commentary and the interlinear, or search across your " +
                    "installed translations."
            } else {
                "Open any book or jump to a reference like John 3:16. Select a verse for " +
                    "cross-references, commentary and the interlinear, search across your installed " +
                    "translations, or read aloud offline with a local speech engine."
            },
            points = if (isWindows) {
                listOf(
                    "Back and forward passage history",
                    "Search scopes, commentary, dictionary and topics",
                    "Read aloud is not available in the Windows preview yet"
                )
            } else {
                listOf(
                    "Back and forward passage history",
                    "Search scopes, commentary, dictionary and topics",
                    "Read aloud with Speech Dispatcher or espeak-ng when installed"
                )
            }
        ),
        OnboardingStep(
            title = "Your notes and marks.",
            body = "Select a verse to write a note with tags, highlight it in one of five colours " +
                "or bookmark it. Notebook gathers everything with search and backlinks; tap a " +
                "verse to jump back to it.",
            points = listOf(
                "Notes, highlights and bookmarks stay on this computer",
                "Export a chapter handout as Markdown or PDF"
            )
        ),
        OnboardingStep(
            title = "Translations, plans and sermons.",
            body = "38 more translations install as free packs with checksum verification. " +
                "Reading plans keep your place with Today's Reading, and the sermon desk drafts, " +
                "shapes and exports Markdown.",
            points = listOf(
                "Translations & packs in the sidebar",
                "Six built-in reading plans plus a custom builder",
                "Sermon templates, outline and Markdown export",
                "Notes, sermon and backup JSON export/import in Settings"
            )
        ),
        OnboardingStep(
            title = "Make it yours.",
            body = "Settings holds themes, reading appearance, read-aloud speed, backup/import " +
                "and data locations. About has licences and attribution. Update checks are " +
                "manual (or an optional daily check) and open GitHub Releases; nothing installs " +
                "automatically.",
            points = listOf(
                "Settings → Updates checks for a newer release",
                "Show welcome tour in Settings or About replays this tour"
            )
        )
    )

    fun isDone(store: DesktopUserStore): Boolean = DesktopSettings.loadOnboarded(store)

    fun markDone(store: DesktopUserStore) = DesktopSettings.saveOnboarded(store, true)
}
