package com.btaylor.emmaus.data

import java.time.LocalDate

/** Markdown copy of the notebook; kept pure so it can be tested without Android. */
object NoteExport {
    fun markdown(
        notes: List<BookNote>,
        bookmarkKeys: List<String>,
        bookName: (Int) -> String,
        today: LocalDate = LocalDate.now(),
        noteTags: Map<String, List<String>> = emptyMap(),
        highlights: Map<String, Int> = emptyMap(),
        highlightName: (Int) -> String = { "colour ${it + 1}" },
        backlinks: Map<String, List<String>> = emptyMap()
    ): String {
        val out = StringBuilder("# Emmaus Study Notes\n\n")
        out.append("_Exported ${today}_\n\n")

        val grouped = notes.groupBy { it.book }
        for (book in grouped.keys.sorted()) {
            out.append("## ${bookName(book)}\n\n")
            grouped[book]?.sortedWith(compareBy({ it.chapter }, { it.verse }))?.forEach { note ->
                out.append("### ${bookName(note.book)} ${note.chapter}:${note.verse}\n\n")
                out.append(note.body.trim())
                val key = "${note.book}-${note.chapter}-${note.verse}"
                val tags = noteTags[key].orEmpty().filter { it.isNotBlank() }
                if (tags.isNotEmpty()) {
                    out.append("\n\nTags: ").append(tags.joinToString(" ") { "#$it" })
                }
                val links = backlinks[key].orEmpty().filter { it.isNotBlank() }
                if (links.isNotEmpty()) {
                    out.append("\n\nMentioned in: ").append(links.joinToString(", "))
                }
                out.append("\n\n")
            }
        }

        if (highlights.isNotEmpty()) {
            val keys = highlights.keys.sortedWith(
                compareBy(
                    { parseKey(it)?.first ?: Int.MAX_VALUE },
                    { parseKey(it)?.second ?: Int.MAX_VALUE },
                    { parseKey(it)?.third ?: Int.MAX_VALUE }
                )
            )
            val lines = keys.mapNotNull { key ->
                val (book, chapter, verse) = parseKey(key) ?: return@mapNotNull null
                val index = highlights[key] ?: return@mapNotNull null
                "- ${bookName(book)} $chapter:$verse — ${highlightName(index)}"
            }
            if (lines.isNotEmpty()) {
                out.append("## Highlights\n\n")
                for (line in lines) out.append(line).append("\n")
                out.append("\n")
            }
        }

        if (bookmarkKeys.isNotEmpty()) {
            out.append("## Bookmarks\n\n")
            for (key in bookmarkKeys) {
                val parts = key.split("-")
                if (parts.size != 3) continue
                val book = parts[0].toIntOrNull() ?: continue
                val chapter = parts[1].toIntOrNull() ?: continue
                val verse = parts[2].toIntOrNull() ?: continue
                out.append("- ${bookName(book)} $chapter:$verse\n")
            }
        }
        return out.toString()
    }

    private fun parseKey(key: String): Triple<Int, Int, Int>? {
        val parts = key.split("-")
        if (parts.size != 3) return null
        val book = parts[0].toIntOrNull() ?: return null
        val chapter = parts[1].toIntOrNull() ?: return null
        val verse = parts[2].toIntOrNull() ?: return null
        return Triple(book, chapter, verse)
    }
}
