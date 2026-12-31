package com.btaylor.emmaus.data

/**
 * Pure resolver for where the reader lands when a chapter is opened.
 *
 * The rule the owner asked for: remember exactly where the person was in
 * every chapter, so jumping back and forth (next/previous, history, tabs)
 * returns to the exact scroll position. The only thing that outranks the
 * saved position is an explicit verse target (search hit, note, cross
 * reference, typed reference) for this navigation.
 */
object ReadingPosition {
    /**
     * @param saved persisted (firstVisibleItemIndex, offsetPx) for the chapter, if any.
     * @param targetVerseIndex 0-based index into the chapter's verses for an
     *   explicit verse target, or null for a plain chapter open.
     * @param verseCount number of verses in the chapter (heading is item 0,
     *   footer is item verseCount + 1 in the reader list).
     */
    fun resolve(
        saved: Pair<Int, Int>?,
        targetVerseIndex: Int?,
        verseCount: Int
    ): Pair<Int, Int> {
        if (targetVerseIndex != null && targetVerseIndex in 0 until verseCount) {
            // Verse n sits at list item n + 1 (item 0 is the chapter heading).
            return (targetVerseIndex + 1) to 0
        }
        if (saved == null) return 0 to 0
        return clamp(saved, verseCount)
    }

    /** Saved values come from disk and may be stale or malformed; never trust them raw. */
    fun clamp(saved: Pair<Int, Int>, verseCount: Int): Pair<Int, Int> {
        val maxIndex = (verseCount + 1).coerceAtLeast(0)
        return saved.first.coerceIn(0, maxIndex) to saved.second.coerceAtLeast(0)
    }
}
