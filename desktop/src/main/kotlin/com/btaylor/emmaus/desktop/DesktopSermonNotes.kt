package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNotes
import java.io.File

/**
 * Desktop helpers around the shared [SermonNotes] model: Markdown/JSON export
 * file names and atomic writes (via [DesktopExports]), plus local photo copies
 * stored beside `user.json` in `sermon-photos/`. Nothing leaves this device.
 */
object DesktopSermonNotes {
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    val PHOTO_FOLDER = "sermon-photos"

    fun markdown(note: SermonNote, books: List<Book>): String = SermonNotes.markdown(note, books)

    fun json(note: SermonNote): String = SermonNotes.exportJson(note)

    fun fileBase(note: SermonNote): String {
        val title = note.title.trim().ifBlank { "Sermon note" }
        val date = note.dateISO.trim()
        return if (date.isNotEmpty()) "$title $date" else title
    }

    fun markdownFileName(note: SermonNote): String =
        DesktopExports.safeFileName(fileBase(note), "md", "Sermon note")

    fun jsonFileName(note: SermonNote): String =
        DesktopExports.safeFileName(fileBase(note), "json", "Sermon note")

    fun writeMarkdown(note: SermonNote, books: List<Book>, target: File): String? =
        DesktopExports.writeText(
            markdown(note, books),
            target,
            "Markdown file",
            "md",
            "Sermon note.md"
        )

    fun writeJson(note: SermonNote, target: File): String? =
        DesktopExports.writeText(json(note), target, "JSON file", "json", "Sermon note.json")

    fun photoDirectory(store: DesktopUserStore): File =
        File(store.storageFile.absoluteFile.parentFile, PHOTO_FOLDER)

    /**
     * Copies a picked image next to `user.json` and returns its stored path.
     * Only image extensions are accepted; returns null when the source is
     * missing or the copy fails.
     */
    fun importPhoto(
        source: File,
        store: DesktopUserStore,
        now: Long = System.currentTimeMillis()
    ): String? {
        if (!source.isFile) return null
        val extension = source.extension.lowercase().takeIf { it in IMAGE_EXTENSIONS } ?: return null
        val directory = photoDirectory(store)
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val name = "photo-$now-${System.nanoTime().toString(16)}.$extension"
        val target = File(directory, name)
        return try {
            source.copyTo(target, overwrite = false)
            DesktopPlatform.restrictFile(target)
            target.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Removes a photo copy owned by Emmaus (inside this store's `sermon-photos/`
     * folder). Files from other paths are left untouched.
     */
    fun removeOwnedPhoto(path: String, store: DesktopUserStore): Boolean {
        val file = try {
            File(path).canonicalFile
        } catch (_: Exception) {
            return false
        }
        val directory = try {
            photoDirectory(store).canonicalFile
        } catch (_: Exception) {
            return false
        }
        if (file.parentFile != directory) return false
        return file.delete()
    }
}
