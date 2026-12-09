package com.btaylor.emmaus.data

/**
 * A back/forward list of passages, mirroring the macOS reader's history.
 *
 * Entries are kept oldest first with [current] pointing at the passage on
 * screen. Pushing after going back drops the forward entries, and the list is
 * capped so it cannot grow without bound.
 */
class PassageHistory(private val limit: Int = 100) {
    data class Entry(val book: Int, val chapter: Int, val verse: Int? = null)

    private val entries = ArrayDeque<Entry>()
    private var index = -1

    val current: Entry? get() = entries.getOrNull(index)
    val size: Int get() = entries.size
    val canGoBack: Boolean get() = index > 0
    val canGoForward: Boolean get() = index >= 0 && index < entries.lastIndex

    /** Resets the list so [entry] is the only thing in it. */
    fun start(entry: Entry) {
        entries.clear()
        entries.addLast(entry)
        index = 0
    }

    /** Records a new destination, dropping anything that was ahead of the cursor. */
    fun push(entry: Entry) {
        if (entries.isEmpty()) {
            start(entry)
            return
        }
        while (entries.size > index + 1) entries.removeLast()
        if (entries.last() != entry) {
            entries.addLast(entry)
            while (entries.size > limit) entries.removeFirst()
        }
        index = entries.lastIndex
    }

    fun back(): Entry? {
        if (!canGoBack) return null
        index -= 1
        return entries[index]
    }

    fun forward(): Entry? {
        if (!canGoForward) return null
        index += 1
        return entries[index]
    }
}
