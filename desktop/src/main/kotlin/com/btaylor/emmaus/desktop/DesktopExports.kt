package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.Handout
import com.btaylor.emmaus.data.HandoutInputs
import com.btaylor.emmaus.data.NoteExport
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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
        highlightName = { index -> highlightColourName(index) },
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

    fun notesFileName(): String = DesktopStrings.text(DesktopStringKeys.desktop_export_notes_filename)

    fun noteFileName(bookName: String, chapter: Int, verse: Int): String = safeFileName(
        DesktopStrings.text(DesktopStringKeys.desktop_export_note_filename_base, bookName, chapter, verse),
        "md",
        DesktopStrings.text(DesktopStringKeys.desktop_export_note_filename_fallback)
    )

    fun handoutFileName(reference: String, extension: String): String {
        val fallback = DesktopStrings.text(DesktopStringKeys.desktop_export_handout_filename_fallback)
        val base = reference.trim().takeIf { it.isNotEmpty() }?.let {
            DesktopStrings.text(DesktopStringKeys.desktop_export_handout_filename_base, it)
        } ?: fallback
        return safeFileName(base, extension, fallback)
    }

    /** Clear validation for an export destination, or null when it can be written. */
    fun exportError(target: File?, kind: String, extension: String, example: String): String? {
        if (target == null) {
            return DesktopStrings.text(DesktopStringKeys.desktop_export_choose_where, kind)
        }
        val path = target.path.trim()
        if (path.isEmpty()) {
            return DesktopStrings.text(DesktopStringKeys.desktop_export_choose_where, kind)
        }
        if (target.isDirectory) {
            return DesktopStrings.text(DesktopStringKeys.desktop_export_path_is_folder, extension)
        }
        if (path.endsWith("/") || target.name.isBlank()) {
            return DesktopStrings.text(DesktopStringKeys.desktop_export_choose_name_example, example)
        }
        val parent = target.absoluteFile.parentFile
        if (parent == null || !parent.exists()) {
            return DesktopStrings.text(DesktopStringKeys.desktop_export_folder_missing, parent?.path ?: path)
        }
        if (!parent.isDirectory) {
            return DesktopStrings.text(DesktopStringKeys.desktop_export_folder_not_folder, parent.path)
        }
        return null
    }

    fun markdownExportError(target: File?): String? = exportError(
        target,
        DesktopStrings.text(DesktopStringKeys.desktop_export_kind_markdown),
        "md",
        DesktopStrings.text(DesktopStringKeys.desktop_export_example_handout_md)
    )

    fun pdfExportError(target: File?): String? = exportError(
        target,
        DesktopStrings.text(DesktopStringKeys.desktop_export_kind_pdf),
        "pdf",
        DesktopStrings.text(DesktopStringKeys.desktop_export_example_handout_pdf)
    )

    fun backupExportError(target: File?): String? = exportError(
        target,
        DesktopStrings.text(DesktopStringKeys.desktop_export_kind_backup),
        "json",
        DesktopStrings.text(DesktopStringKeys.desktop_export_example_backup)
    )

    fun writeText(
        text: String,
        target: File,
        kind: String = DesktopStrings.text(DesktopStringKeys.desktop_export_kind_markdown),
        extension: String = "md",
        example: String = DesktopStrings.text(DesktopStringKeys.desktop_export_example_handout_md)
    ): String? {
        exportError(target, kind, extension, example)?.let { return it }
        return writeBytesAtomically(text.toByteArray(Charsets.UTF_8), target)
    }

    fun writeHandoutMarkdown(inputs: HandoutInputs, target: File): String? {
        markdownExportError(target)?.let { return it }
        return writeText(
            Handout.chapter(inputs),
            target,
            DesktopStrings.text(DesktopStringKeys.desktop_export_kind_markdown),
            "md",
            DesktopStrings.text(DesktopStringKeys.desktop_export_example_handout_md)
        )
    }

    fun writeHandoutPdf(inputs: HandoutInputs, target: File): String? {
        pdfExportError(target)?.let { return it }
        val bytes = try {
            DesktopHandoutPdf.bytes(inputs)
        } catch (error: Exception) {
            return saveError(target, error)
        }
        return writeBytesAtomically(bytes, target)
    }

    fun writeBackup(text: String, target: File): String? {
        backupExportError(target)?.let { return it }
        return writeText(
            text,
            target,
            DesktopStrings.text(DesktopStringKeys.desktop_export_kind_backup),
            "json",
            DesktopStrings.text(DesktopStringKeys.desktop_export_example_backup)
        )
    }

    /**
     * Writes to a sibling temp file and renames it over [target], so a failed
     * export never truncates or corrupts an existing file. The temp file is
     * removed on any failure.
     */
    internal fun writeBytesAtomically(bytes: ByteArray, target: File): String? {
        val destination = target.absoluteFile
        val parent = destination.parentFile
        val temp = File(
            parent,
            ".${destination.name}.tmp-${ProcessHandle.current().pid()}-${System.nanoTime()}"
        )
        return try {
            temp.writeBytes(bytes)
            try {
                Files.move(
                    temp.toPath(),
                    destination.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temp.toPath(),
                    destination.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            null
        } catch (error: Exception) {
            saveError(target, error)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun saveError(target: File, error: Exception): String {
        val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        return DesktopStrings.text(DesktopStringKeys.desktop_export_save_failed, target.name, reason)
    }
}
