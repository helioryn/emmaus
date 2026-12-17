package com.btaylor.emmaus.data

/** One passage on a thread the reader is following. */
data class TrailLocation(val book: Int, val chapter: Int, val verse: Int? = null)

/**
 * The passages a reader has followed out of the passage they were studying.
 * Kept as a persistent thread by the apps, and also saveable into a note.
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

    /** The note body with the thread appended under a "Thread" heading. */
    fun noteBody(
        existing: String,
        trail: List<TrailLocation>,
        label: (TrailLocation) -> String
    ): String = if (trail.isEmpty()) existing else existing + "\n\nThread\n" + markdown(trail, label)
}
