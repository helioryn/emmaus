package com.btaylor.emmaus.data

/** One passage on the reader's trail. */
data class TrailLocation(val book: Int, val chapter: Int, val verse: Int? = null)

/**
 * The path of passages a reader has followed out of the passage they were
 * studying. Kept for the session only, like the Mac app: nothing is written to
 * storage until "Save to note".
 */
object Trail {
    /** Appends [location], skipping a repeat of the passage already at the end. */
    fun add(trail: List<TrailLocation>, location: TrailLocation): List<TrailLocation> =
        if (trail.lastOrNull() == location) trail else trail + location

    /**
     * One bullet per passage. [label] supplies the reference, so this stays free
     * of book names and can be tested without a library.
     */
    fun markdown(trail: List<TrailLocation>, label: (TrailLocation) -> String): String =
        trail.joinToString("\n") { "• " + label(it) }

    /** The note body with the trail appended under a "Trail" heading. */
    fun noteBody(
        existing: String,
        trail: List<TrailLocation>,
        label: (TrailLocation) -> String
    ): String = if (trail.isEmpty()) existing else existing + "\n\nTrail\n" + markdown(trail, label)
}
