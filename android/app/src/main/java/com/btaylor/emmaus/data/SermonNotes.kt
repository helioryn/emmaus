package com.btaylor.emmaus.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One entry captured during a service: free text, optionally tagged with a kind. */
data class SermonNoteEntry(
    val id: String = UUID.randomUUID().toString(),
    val kind: String = SermonNotes.KIND_NOTE,
    val text: String = "",
    val created: Long = 0L
)

/**
 * A during-service sermon note. Distinct from the [Sermon] preparation desk:
 * this is the live capture flow (free text as the sermon goes, verse chips,
 * main points, to-dos, questions and prayers, optional slide/bulletin photos).
 * Everything stays on this device in `user.json` under `sermonNotes`.
 */
data class SermonNote(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val series: String = "",
    val preacher: String = "",
    val church: String = "",
    val dateISO: String = "",
    val entries: List<SermonNoteEntry> = emptyList(),
    val photos: List<String> = emptyList(),
    val updated: Double = 0.0
) {
    /** True when there is nothing worth keeping. */
    val isEmpty: Boolean
        get() = title.isBlank() && entries.isEmpty() && photos.isEmpty() &&
            series.isBlank() && preacher.isBlank() && church.isBlank()
}

/** A Bible reference shown as a chip inside a sermon note entry. */
data class SermonVerseRef(
    val book: Int,
    val chapter: Int,
    val verse: Int? = null,
    val endVerse: Int? = null
)

/** A piece of an entry's text: plain words or a recognized verse chip. */
sealed interface SermonSegment {
    data class Text(val text: String) : SermonSegment
    data class Chip(
        val reference: SermonVerseRef,
        val label: String,
        val start: Int,
        val end: Int
    ) : SermonSegment
}

/** Why typed text that looks like a reference did not become a chip. */
enum class SermonReferenceIssue { BAD_CHAPTER, MISSING_VERSE, BAD_RANGE }

/**
 * Pure, shared sermon-notes model and helpers. Used by Android directly and
 * synced into the desktop build (like [Sermon] and [NoteExport]); mirrors the
 * macOS Swift port so every platform reads the same `sermonNotes` JSON.
 *
 * Reference recognition reuses [ReferenceParser] for book names, short names
 * and abbreviations, then adds a verse-range suffix (`John 3:16-18`), a
 * verse-existence check and a lenient scanner for references inside free text.
 */
object SermonNotes {
    const val KIND_NOTE = "note"
    const val KIND_POINT = "point"
    const val KIND_TODO = "todo"
    const val KIND_QUESTION = "question"
    const val KIND_PRAYER = "prayer"

    /** Kinds in display/export order. */
    val KINDS = listOf(KIND_NOTE, KIND_POINT, KIND_TODO, KIND_QUESTION, KIND_PRAYER)

    /** Longest verse range a single chip may cover. */
    const val MAX_RANGE_VERSES = 50

    fun normalizeKind(raw: String?): String =
        raw?.trim()?.lowercase()?.takeIf { it in KINDS } ?: KIND_NOTE

    // Typed prefix shortcuts: "* " main point, "[ ] " to-do, "? " question, "! " prayer.
    private val PREFIXES = listOf(
        KIND_POINT to "* ",
        KIND_TODO to "[ ] ",
        KIND_TODO to "[] ",
        KIND_TODO to "- [ ] ",
        KIND_QUESTION to "? ",
        KIND_PRAYER to "! "
    )

    /**
     * Splits a typed prefix shortcut from [raw]. Returns the kind implied by the
     * prefix (or null when there is none) and the remaining text.
     */
    fun parsePrefix(raw: String): Pair<String?, String> {
        val trimmedStart = raw.trimStart()
        for ((kind, prefix) in PREFIXES) {
            if (trimmedStart.length >= prefix.length &&
                trimmedStart.substring(0, prefix.length).equals(prefix, ignoreCase = true)
            ) {
                return kind to trimmedStart.substring(prefix.length)
            }
        }
        return null to raw
    }

    /** Appends an entry, applying a prefix shortcut when present. Blank text is ignored. */
    fun addEntry(
        note: SermonNote,
        kind: String,
        raw: String,
        now: Long = System.currentTimeMillis()
    ): SermonNote {
        val (prefixKind, body) = parsePrefix(raw)
        val text = body.trim()
        if (text.isEmpty()) return note
        val entry = SermonNoteEntry(
            id = UUID.randomUUID().toString(),
            kind = prefixKind ?: normalizeKind(kind),
            text = text,
            created = now.coerceAtLeast(0L)
        )
        return note.copy(entries = note.entries + entry)
    }

    fun removeEntry(note: SermonNote, entryId: String): SermonNote =
        note.copy(entries = note.entries.filterNot { it.id == entryId })

    fun updateEntry(note: SermonNote, entryId: String, text: String): SermonNote =
        note.copy(entries = note.entries.map { if (it.id == entryId) it.copy(text = text) else it })

    fun setEntryKind(note: SermonNote, entryId: String, kind: String): SermonNote {
        val clean = normalizeKind(kind)
        return note.copy(entries = note.entries.map { if (it.id == entryId) it.copy(kind = clean) else it })
    }

    fun addPhoto(note: SermonNote, path: String): SermonNote {
        val clean = path.trim()
        if (clean.isEmpty() || clean in note.photos) return note
        return note.copy(photos = note.photos + clean)
    }

    fun removePhoto(note: SermonNote, path: String): SermonNote =
        note.copy(photos = note.photos.filterNot { it == path })

    /** True when [draft] differs from [stored] and should be written (ignores `updated`). */
    fun needsSave(draft: SermonNote, stored: SermonNote?): Boolean =
        stored == null || draft.copy(updated = 0.0) != stored.copy(updated = 0.0)

    // Reference scanning and chips

    private val ANCHOR = Regex("""(\d{1,3})(?:\s*[:.]\s*(\d{1,3})(?:\s*[-–—]\s*(\d{1,3}))?)?""")
    private val TOKEN = Regex("""[A-Za-z0-9.]+""")

    // Short lowercase aliases that double as ordinary English words ("I am 6").
    // They still match when written capitalized ("Am 6") or with a verse.
    private val AMBIGUOUS_LOWERCASE = setOf(
        "am", "is", "de", "la", "na", "ob", "ho", "jo", "da", "ro", "ga", "ep", "le", "ex"
    )

    /** Display label for a chip: "John 3:16", "John 3:16–18" or "Psalms 23". */
    fun refLabel(reference: SermonVerseRef, books: List<Book>): String {
        val name = books.firstOrNull { it.id == reference.book }?.name
            ?: ComicBookNames[reference.book]
            ?: "Book ${reference.book}"
        val verse = reference.verse ?: return "$name ${reference.chapter}"
        val end = reference.endVerse
        return if (end != null && end != verse) {
            "$name ${reference.chapter}:$verse–$end"
        } else {
            "$name ${reference.chapter}:$verse"
        }
    }

    /**
     * Splits [text] into plain text and verse chips. Invalid references and
     * out-of-range references stay plain text. When [hasVerse] is given, every
     * verse in a chip (and every verse of its range) must exist in the library.
     */
    fun splitSegments(
        text: String,
        books: List<Book>,
        hasVerse: ((book: Int, chapter: Int, verse: Int) -> Boolean)? = null
    ): List<SermonSegment> {
        if (text.isEmpty()) return emptyList()
        val segments = mutableListOf<SermonSegment>()
        var cursor = 0
        for (match in ANCHOR.findAll(text)) {
            val anchorStart = match.range.first
            val anchorEnd = match.range.last + 1
            if (anchorStart < cursor) continue
            if (!boundaryBefore(text, anchorStart)) continue
            if (!boundaryAfter(text, anchorEnd)) continue
            val chapterRaw = match.groupValues[1]
            val verseRaw = match.groupValues[2]
            val endRaw = match.groupValues[3]
            val chip = resolveChip(
                text = text,
                anchorStart = anchorStart,
                anchorEnd = anchorEnd,
                chapterRaw = chapterRaw,
                verseRaw = verseRaw,
                endRaw = endRaw,
                books = books,
                hasVerse = hasVerse
            ) ?: continue
            if (chip.start > cursor) segments += SermonSegment.Text(text.substring(cursor, chip.start))
            segments += chip
            cursor = chip.end
        }
        if (cursor < text.length) segments += SermonSegment.Text(text.substring(cursor))
        return segments
    }

    /** Every verse chip in [text], in order. */
    fun chips(
        text: String,
        books: List<Book>,
        hasVerse: ((book: Int, chapter: Int, verse: Int) -> Boolean)? = null
    ): List<SermonSegment.Chip> = splitSegments(text, books, hasVerse).filterIsInstance<SermonSegment.Chip>()

    /** Rewrites recognized references into their canonical label ("john 3:16-18" -> "John 3:16–18"). */
    fun normalizeReferences(
        text: String,
        books: List<Book>,
        hasVerse: ((book: Int, chapter: Int, verse: Int) -> Boolean)? = null
    ): String = splitSegments(text, books, hasVerse).joinToString("") { segment ->
        when (segment) {
            is SermonSegment.Text -> segment.text
            is SermonSegment.Chip -> segment.label
        }
    }

    private fun boundaryBefore(text: String, start: Int): Boolean {
        if (start <= 0) return true
        val prev = text[start - 1]
        return !prev.isLetterOrDigit()
    }

    private fun boundaryAfter(text: String, end: Int): Boolean {
        if (end >= text.length) return true
        val next = text[end]
        if (next.isLetterOrDigit() || next == ':' || next == '.') return false
        // "John 3-4" (chapters) and "John 3:16-4:2" are not chip shapes we support:
        // leave the whole fragment as plain text instead of splitting it oddly.
        val rest = text.substring(end)
        if (Regex("""^\s*[-–—]\s*\d""").containsMatchIn(rest)) return false
        if (Regex("""^\s*[:.]\s*\d""").containsMatchIn(rest)) return false
        return true
    }

    private fun resolveChip(
        text: String,
        anchorStart: Int,
        anchorEnd: Int,
        chapterRaw: String,
        verseRaw: String,
        endRaw: String,
        books: List<Book>,
        hasVerse: ((Int, Int, Int) -> Boolean)?
    ): SermonSegment.Chip? {
        val prefix = text.substring(0, anchorStart).trimEnd()
        val tokens = TOKEN.findAll(prefix).toList().takeLast(5)
        if (tokens.isEmpty()) return null
        val chapter = chapterRaw.toIntOrNull() ?: return null
        if (chapter < 1) return null
        val verse = verseRaw.toIntOrNull()
        if (verseRaw.isNotEmpty() && (verse == null || verse < 1)) return null
        val endVerseRaw = endRaw.toIntOrNull()
        if (endRaw.isNotEmpty() && (endVerseRaw == null || endVerseRaw < 1)) return null

        for (k in tokens.size downTo 1) {
            val token = tokens[tokens.size - k]
            val candidateStart = token.range.first
            val rawBookToken = text.substring(candidateStart, anchorStart).trim()
            // Skip ambiguous lowercase chapter-only words ("I am 6 years old").
            if (verse == null && rawBookToken.none { it.isUpperCase() } &&
                rawBookToken.lowercase().replace(".", "") in AMBIGUOUS_LOWERCASE
            ) {
                continue
            }
            val parseInput = rawBookToken + " " + chapterRaw + if (verseRaw.isNotEmpty()) ":$verseRaw" else ""
            val parsed = ReferenceParser.parse(parseInput, books) ?: continue
            var resolvedChapter = chapter
            var resolvedVerse: Int? = verse
            if (verse == null && parsed.verse != null && parsed.chapter == 1 && parsed.verse == chapter) {
                // Single-chapter book cited as "Jude 3" / "2 John 5".
                resolvedChapter = 1
                resolvedVerse = chapter
            }
            val bookChapters = books.firstOrNull { it.id == parsed.book }?.chapters ?: 0
            if (bookChapters > 0 && resolvedChapter > bookChapters) continue
            val endVerse = if (resolvedVerse != null && endVerseRaw != null) endVerseRaw else null
            if (resolvedVerse != null && endVerse != null) {
                if (endVerse < resolvedVerse) continue
                if (endVerse - resolvedVerse + 1 > MAX_RANGE_VERSES) continue
            }
            if (hasVerse != null && resolvedVerse != null) {
                val last = endVerse ?: resolvedVerse
                var allExist = true
                for (n in resolvedVerse..last) {
                    if (!hasVerse(parsed.book, resolvedChapter, n)) {
                        allExist = false
                        break
                    }
                }
                if (!allExist) continue
            }
            val reference = SermonVerseRef(parsed.book, resolvedChapter, resolvedVerse, endVerse)
            return SermonSegment.Chip(
                reference = reference,
                label = refLabel(reference, books),
                start = candidateStart,
                end = anchorEnd
            )
        }
        return null
    }

    /**
     * Inline feedback for the composer: non-null when [input] ends with text
     * that looks like a Bible reference but is not a valid chip. Callers map the
     * issue to a localized hint. Ordinary prose returns null.
     */
    fun referenceHint(
        input: String,
        books: List<Book>,
        hasVerse: ((book: Int, chapter: Int, verse: Int) -> Boolean)? = null
    ): SermonReferenceIssue? {
        val text = input.trimEnd()
        if (text.isEmpty()) return null
        val match = ANCHOR.findAll(text).lastOrNull() ?: return null
        val anchorStart = match.range.first
        val anchorEnd = match.range.last + 1
        // Allow trailing sentence punctuation after the reference.
        val trailing = text.substring(anchorEnd)
        if (trailing.isNotBlank() && trailing.any { it.isLetterOrDigit() }) return null
        if (!boundaryBefore(text, anchorStart)) return null
        if (anchorEnd < text.length && text[anchorEnd] == ':') return null
        val chapterRaw = match.groupValues[1]
        val verseRaw = match.groupValues[2]
        val endRaw = match.groupValues[3]
        val chapter = chapterRaw.toIntOrNull() ?: return null
        val verse = verseRaw.toIntOrNull()
        val endVerse = endRaw.toIntOrNull()
        // A chip would be valid here, so there is nothing to hint.
        val last = if (verse != null && endVerse != null) endVerse else verse
        if (last != null && last < (verse ?: 1)) return SermonReferenceIssue.BAD_RANGE
        if (verse != null && last != null && last - verse + 1 > MAX_RANGE_VERSES) {
            return SermonReferenceIssue.BAD_RANGE
        }

        val prefix = text.substring(0, anchorStart).trimEnd()
        val tokens = TOKEN.findAll(prefix).toList().takeLast(5)
        if (tokens.isEmpty()) return null
        val aliases = ReferenceParser.aliasMap(books)
        var resolvedBook: Int? = null
        for (k in tokens.size downTo 1) {
            val token = tokens[tokens.size - k]
            val original = text.substring(token.range.first, anchorStart).trim()
            val raw = original.lowercase().replace(".", "").replace(Regex("\\s+"), " ")
            if (raw.isEmpty()) continue
            if (verse == null && original.none { it.isUpperCase() } && raw in AMBIGUOUS_LOWERCASE) continue
            val normalized = if (raw.first() in "123" && !raw.contains(' ')) {
                raw.first() + " " + raw.drop(1)
            } else {
                raw
            }
            val id = aliases[normalized] ?: aliases[normalized.replace(" ", "")]
            if (id != null) {
                resolvedBook = id
                break
            }
        }
        if (resolvedBook == null) return null
        val maxChapter = books.firstOrNull { it.id == resolvedBook }?.chapters ?: 0
        var ch = chapter
        var v = verse
        if (verse == null && maxChapter == 1 && chapter > 1) {
            ch = 1
            v = chapter
        }
        if (maxChapter > 0 && ch > maxChapter) return SermonReferenceIssue.BAD_CHAPTER
        if (ch < 1) return SermonReferenceIssue.BAD_CHAPTER
        if (v != null && endVerse != null && endVerse < v) return SermonReferenceIssue.BAD_RANGE
        if (v != null && hasVerse != null) {
            val stop = endVerse ?: v
            for (n in v..stop) {
                if (!hasVerse(resolvedBook, ch, n)) return SermonReferenceIssue.MISSING_VERSE
            }
        }
        return null
    }

    /**
     * Replaces the chip at [start, end) in [text] with a range ending at
     * [newEndVerse] (same chapter; null or the start verse collapses to one
     * verse). Returns null when the new range is invalid or the text no longer
     * contains that chip exactly.
     */
    fun setChipRange(
        text: String,
        start: Int,
        end: Int,
        reference: SermonVerseRef,
        newEndVerse: Int?,
        books: List<Book>,
        hasVerse: ((book: Int, chapter: Int, verse: Int) -> Boolean)? = null
    ): String? {
        if (start < 0 || end > text.length || start >= end) return null
        val verse = reference.verse ?: return null
        if (start > 0 && !boundaryBefore(text, start)) return null
        val chapter = reference.chapter
        val bookChapters = books.firstOrNull { it.id == reference.book }?.chapters ?: 0
        if (bookChapters > 0 && chapter > bookChapters) return null
        val target = newEndVerse?.takeIf { it != verse }
        if (target != null) {
            if (target < verse) return null
            if (target - verse + 1 > MAX_RANGE_VERSES) return null
        }
        if (hasVerse != null) {
            val stop = target ?: verse
            for (n in verse..stop) {
                if (!hasVerse(reference.book, chapter, n)) return null
            }
        }
        val updated = SermonVerseRef(reference.book, chapter, verse, target)
        return text.replaceRange(start, end, refLabel(updated, books))
    }

    /** Distinct chips referenced anywhere in [note], in first-seen order. */
    fun referencedVerses(
        note: SermonNote,
        books: List<Book>,
        hasVerse: ((book: Int, chapter: Int, verse: Int) -> Boolean)? = null
    ): List<Pair<SermonVerseRef, String>> {
        val out = linkedMapOf<SermonVerseRef, String>()
        for (entry in note.entries) {
            for (chip in chips(entry.text, books, hasVerse)) {
                out.putIfAbsent(chip.reference, chip.label)
            }
        }
        return out.map { it.key to it.value }
    }

    /**
     * Which sermon notes mention each verse, keyed by the shared verse key
     * ("book-chapter-verse"). Used by the Notebook's "Also in sermon notes"
     * backlinks. Ranges are expanded up to [MAX_RANGE_VERSES].
     */
    fun backlinks(notes: List<SermonNote>, books: List<Book>): Map<String, List<String>> {
        val out = linkedMapOf<String, MutableList<String>>()
        for (note in notes) {
            val title = note.title.trim().ifBlank { "Sermon note" }
            for ((reference, _) in referencedVerses(note, books)) {
                val start = reference.verse ?: continue
                val end = reference.endVerse ?: start
                if (end < start || end - start + 1 > MAX_RANGE_VERSES) continue
                for (v in start..end) {
                    val key = verseKey(reference.book, reference.chapter, v)
                    val list = out.getOrPut(key) { mutableListOf() }
                    if (title !in list) list += title
                }
            }
        }
        return out
    }

    /** Notes grouped by service date (newest date first), each newest edit first. */
    fun groupByDate(notes: List<SermonNote>): List<Pair<String, List<SermonNote>>> {
        val sorted = notes.sortedWith(
            compareByDescending<SermonNote> { it.dateISO }.thenByDescending { it.updated }
        )
        return sorted.groupBy { it.dateISO }.map { (date, items) -> date to items }
    }

    /** Distinct non-blank values for one tag field ("series", "preacher" or "church"). */
    fun tagValues(notes: List<SermonNote>, field: String): List<String> {
        val values = notes.mapNotNull { note ->
            when (field) {
                "series" -> note.series
                "preacher" -> note.preacher
                "church" -> note.church
                else -> ""
            }.trim().takeIf { it.isNotEmpty() }
        }
        return values.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    /** True when [note] carries [value] in the given tag [field]. */
    fun hasTag(note: SermonNote, field: String, value: String): Boolean =
        when (field) {
            "series" -> note.series.trim()
            "preacher" -> note.preacher.trim()
            "church" -> note.church.trim()
            else -> ""
        }.equals(value.trim(), ignoreCase = true)

    // JSON (shared `sermonNotes` array in user.json)

    fun toJson(note: SermonNote): JSONObject = JSONObject().apply {
        put("id", note.id)
        put("title", note.title)
        put("series", note.series)
        put("preacher", note.preacher)
        put("church", note.church)
        put("dateISO", note.dateISO)
        put("entries", JSONArray(note.entries.map { entry ->
            JSONObject().apply {
                put("id", entry.id)
                put("kind", entry.kind)
                put("text", entry.text)
                put("created", entry.created)
            }
        }))
        put("photos", JSONArray(note.photos))
        put("updated", note.updated)
    }

    fun fromJson(obj: JSONObject): SermonNote? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val entries = mutableListOf<SermonNoteEntry>()
        obj.optJSONArray("entries")?.let { array ->
            for (i in 0 until array.length()) {
                val entry = array.optJSONObject(i) ?: continue
                val text = entry.optString("text")
                if (text.isBlank()) continue
                entries += SermonNoteEntry(
                    id = entry.optString("id").ifBlank { UUID.randomUUID().toString() },
                    kind = normalizeKind(entry.optString("kind")),
                    text = text,
                    created = entry.optLong("created", 0L).coerceAtLeast(0L)
                )
            }
        }
        val photos = mutableListOf<String>()
        obj.optJSONArray("photos")?.let { array ->
            for (i in 0 until array.length()) {
                val path = array.optString(i).trim()
                if (path.isNotEmpty() && path !in photos) photos += path
            }
        }
        val updated = obj.optDouble("updated", 0.0)
        return SermonNote(
            id = id,
            title = obj.optString("title"),
            series = obj.optString("series"),
            preacher = obj.optString("preacher"),
            church = obj.optString("church"),
            dateISO = obj.optString("dateISO"),
            entries = entries,
            photos = photos,
            updated = if (!updated.isFinite() || updated < 0.0) 0.0 else updated
        )
    }

    /** Reads a `sermonNotes` array, skipping malformed items and de-duplicating by id. */
    fun parseArray(array: JSONArray?): List<SermonNote> {
        if (array == null) return emptyList()
        val byId = linkedMapOf<String, SermonNote>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = runCatching { fromJson(obj) }.getOrNull() ?: continue
            byId[parsed.id] = parsed
        }
        return byId.values.sortedByDescending { it.updated }
    }

    fun toJsonArray(notes: List<SermonNote>): JSONArray =
        JSONArray(notes.map { toJson(it) })

    // Export

    private fun escapeHeadline(raw: String): String {
        val singleLine = raw.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        val out = StringBuilder(singleLine.length + 8)
        for (ch in singleLine) {
            if (ch in "\\`*_{}[]<>#") out.append('\\')
            out.append(ch)
        }
        return out.toString()
    }

    private fun singleLine(raw: String): String = raw.replace(Regex("[\\r\\n\\t]+"), " ").trim()

    /** Deterministic Markdown export for one sermon note; safe for any title. */
    fun markdown(note: SermonNote, books: List<Book>): String {
        val out = StringBuilder()
        val title = escapeHeadline(note.title).ifBlank { "Untitled sermon note" }
        out.append("# ").append(title).append("\n\n")
        val series = escapeHeadline(note.series)
        if (series.isNotEmpty()) out.append("*").append(series).append("*\n\n")
        val preacher = escapeHeadline(note.preacher)
        val church = escapeHeadline(note.church)
        if (preacher.isNotEmpty() || church.isNotEmpty()) {
            out.append("**").append(preacher.ifEmpty { "—" })
            if (church.isNotEmpty()) out.append(" · ").append(church)
            out.append("**\n\n")
        }
        val date = escapeHeadline(note.dateISO)
        if (date.isNotEmpty()) out.append("**Date:** ").append(date).append("\n\n")

        fun entriesOf(kind: String) = note.entries.filter { normalizeKind(it.kind) == kind && it.text.isNotBlank() }

        val points = entriesOf(KIND_POINT)
        if (points.isNotEmpty()) {
            out.append("## Main points\n\n")
            points.forEachIndexed { index, entry ->
                out.append(index + 1).append(". ").append(singleLine(entry.text)).append("\n")
            }
            out.append("\n")
        }
        val notes = entriesOf(KIND_NOTE)
        if (notes.isNotEmpty()) {
            out.append("## Notes\n\n")
            for (entry in notes) {
                out.append(canonicalText(entry.text, books).trim()).append("\n\n")
            }
        }
        val todos = entriesOf(KIND_TODO)
        if (todos.isNotEmpty()) {
            out.append("## To-dos\n\n")
            for (entry in todos) out.append("- [ ] ").append(singleLine(entry.text)).append("\n")
            out.append("\n")
        }
        val questions = entriesOf(KIND_QUESTION)
        if (questions.isNotEmpty()) {
            out.append("## Questions\n\n")
            for (entry in questions) out.append("- ").append(singleLine(entry.text)).append("\n")
            out.append("\n")
        }
        val prayers = entriesOf(KIND_PRAYER)
        if (prayers.isNotEmpty()) {
            out.append("## Prayers\n\n")
            for (entry in prayers) out.append("- ").append(singleLine(entry.text)).append("\n")
            out.append("\n")
        }
        val photos = note.photos.filter { it.isNotBlank() }
        if (photos.isNotEmpty()) {
            out.append("## Photos\n\n")
            for (path in photos) out.append("- ").append(singleLine(path)).append("\n")
            out.append("\n")
        }
        return out.toString().trimEnd() + "\n"
    }

    private fun canonicalText(text: String, books: List<Book>): String =
        normalizeReferences(text, books)

    /** Pretty-printed JSON for a single note (export/share). */
    fun exportJson(note: SermonNote): String = toJson(note).toString(2)
}
