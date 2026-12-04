package com.btaylor.emmaus.data

/** Matching the pastor's own notes against a search query. */
object NoteSearch {
    /**
     * Notes whose text contains [query], in the order given (the store hands
     * them over most recently edited first). A one-letter query matches
     * everything, so it is ignored.
     */
    fun matching(notes: List<BookNote>, query: String, limit: Int = 12): List<BookNote> {
        if (query.trim().length < 2) return emptyList()
        return notes.filter { it.body.contains(query, ignoreCase = true) }.take(limit)
    }
}
