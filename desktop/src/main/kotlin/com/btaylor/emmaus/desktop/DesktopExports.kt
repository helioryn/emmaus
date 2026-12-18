package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.Handout
import com.btaylor.emmaus.data.HandoutInputs
import com.btaylor.emmaus.data.NoteExport
import java.io.File
import java.time.LocalDate

/**
 * Pure builders and file helpers for the desktop exports: notebook Markdown,
 * chapter handouts (Markdown and PDF) and JSON backups. Text formats go through
 * the shared Android/macOS builders so Linux output stays compatible.
 */
object DesktopExports {
    fun notesMarkdown(
        notes: List<BookNote>,
        bookmarkKeys: List<String>,
        highlights: Map<String, Int>,
        noteTags: Map<String, List<String>>,
        allNotes: List<BookNote>,
        bookName: (Int) -> String,
        today: LocalDate = LocalDate.now()
    ): String = NoteExport.markdown(
        notes = notes,
        bookmarkKeys = bookmarkKeys,
        bookName = bookName,
        today = today,
        noteTags = noteTags,
        highlights = highlights,
        highlightName = { index -> DesktopHighlights.name(index) },
        backlinks = backlinks(allNotes, bookName)
    )

    /**
     * For each note key ("book-chapter-verse"), the references of other notes
     * that mention it by label, matching the Notebook's "Mentioned in your notes".
     */
    fun backlinks(notes: List<BookNote>, bookName: (Int) -> String): Map<String, List<String>> {
        val out = linkedMapOf<String, List<String>>()
        for (target in notes) {
            val key = "${target.book}-${target.chapter}-${target.verse}"
            val label = "${bookName(target.book)} ${target.chapter}:${target.verse}"
            if (label.length <= 3) continue
            val sources = notes
                .filter { other ->
                    val otherKey = "${other.book}-${other.chapter}-${other.verse}"
                    otherKey != key && other.body.contains(label, ignoreCase = true)
                }
                .sortedWith(compareBy({ it.book }, { it.chapter }, { it.verse }))
                .map { "${bookName(it.book)} ${it.chapter}:${it.verse}" }
                .distinct()
            if (sources.isNotEmpty()) out[key] = sources
        }
        return out
    }

    fun handoutInputs(
        reference: String,
        translationName: String,
        credit: String,
        verses: List<Pair<Int, String>>,
        notes: Map<Int, String>,
        exportedOn: LocalDate = LocalDate.now()
    ): HandoutInputs = HandoutInputs(
        reference = reference,
        translationName = translationName,
        credit = credit,
        verses = verses,
        notes = notes,
        exportedOn = exportedOn
    )

    fun handoutMarkdown(inputs: HandoutInputs): String = Handout.chapter(inputs)

    // Filenames and export path validation

    /** Cleans a suggested filename base and appends [extension], keeping it bounded per path segment. */
    fun safeFileName(base: String, extension: String, fallback: String): String {
        val cleaned = base
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.', ' ')
            .take(80)
            .trim()
            .trimEnd('.', ' ')
        return "${cleaned.ifBlank { fallback }}.$extension"
    }

    fun notesFileName(): String = "Emmaus Notes.md"

    fun noteFileName(bookName: String, chapter: Int, verse: Int): String =
        safeFileName("Emmaus Note - $bookName $chapter.$verse", "md", "Emmaus Note")

    fun handoutFileName(reference: String, extension: String): String {
        val base = reference.trim().takeIf { it.isNotEmpty() }?.let { "$it Handout" }
            ?: "Chapter Handout"
        return safeFileName(base, extension, "Chapter Handout")
    }

    /** Clear validation for an export destination, or null when it can be written. */
    fun exportError(target: File?, kind: String, extension: String, example: String): String? {
        if (target == null) return "Choose where to save the $kind."
        val path = target.path.trim()
        if (path.isEmpty()) return "Choose where to save the $kind."
        if (target.isDirectory) {
            return "That path is a folder. Choose a file name ending in .$extension."
        }
        if (path.endsWith("/") || target.name.isBlank()) {
            return "Choose a file name, for example $example."
        }
        val parent = target.absoluteFile.parentFile
        if (parent == null || !parent.exists()) {
            return "The folder does not exist: ${parent?.path ?: path}"
        }
        if (!parent.isDirectory) {
            return "That folder path is not a folder: ${parent.path}"
        }
        return null
    }

    fun markdownExportError(target: File?): String? =
        exportError(target, "Markdown file", "md", "Handout.md")

    fun pdfExportError(target: File?): String? =
        exportError(target, "PDF file", "pdf", "Handout.pdf")

    fun backupExportError(target: File?): String? =
        exportError(target, "backup file", "json", "Emmaus-backup.json")

    fun writeText(
        text: String,
        target: File,
        kind: String = "Markdown file",
        extension: String = "md",
        example: String = "Handout.md"
    ): String? {
        exportError(target, kind, extension, example)?.let { return it }
        return try {
            target.writeText(text, Charsets.UTF_8)
            null
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            "Could not save ${target.name}: $reason"
        }
    }

    fun writeHandoutMarkdown(inputs: HandoutInputs, target: File): String? {
        markdownExportError(target)?.let { return it }
        return writeText(
            Handout.chapter(inputs),
            target,
            "Markdown file",
            "md",
            "Handout.md"
        )
    }

    fun writeHandoutPdf(inputs: HandoutInputs, target: File): String? {
        pdfExportError(target)?.let { return it }
        return try {
            target.writeBytes(DesktopHandoutPdf.bytes(inputs))
            null
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            "Could not save ${target.name}: $reason"
        }
    }

    fun writeBackup(text: String, target: File): String? {
        backupExportError(target)?.let { return it }
        return writeText(text, target, "backup file", "json", "Emmaus-backup.json")
    }
}
