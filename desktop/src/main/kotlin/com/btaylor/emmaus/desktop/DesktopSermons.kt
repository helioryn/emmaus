package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SermonBuilder
import com.btaylor.emmaus.data.SermonPoint
import com.btaylor.emmaus.data.SermonTemplate
import java.io.File
import java.util.UUID

/**
 * Desktop sermon desk helpers built on the synced Android/desktop [Sermon]
 * model. The editor, Markdown export and the tests all go through these pure
 * functions so the preview matches Android and macOS semantics.
 */
object DesktopSermons {
    val STATUSES = listOf("draft", "ready", "preached")
    val TEMPLATES: List<SermonTemplate> get() = SermonTemplate.entries

    fun templateOf(sermon: Sermon): SermonTemplate = SermonTemplate.from(sermon.template)

    fun statusLabel(status: String): String =
        sermonStatusLabel(status.trim().ifBlank { "draft" })

    /** Live word count and speaking time from the shared model (130 wpm, 1 min floor). */
    fun wordStats(sermon: Sermon): Pair<Int, Int> = SermonBuilder.wordStats(sermon)

    /** A copy of [sermon] with fresh ids, ready to save as a separate sermon. */
    fun duplicate(sermon: Sermon): Sermon = sermon.copy(
        id = UUID.randomUUID().toString(),
        title = if (sermon.title.isBlank()) {
            ""
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_sermons_copy_title, sermon.title)
        },
        points = sermon.points.map { point -> point.copy(id = UUID.randomUUID().toString()) },
        updated = 0.0
    )

    /**
     * True when [draft] has content that differs from [stored] and should be
     * saved. The `updated` edit timestamp is ignored, so opening and closing an
     * unchanged sermon does not re-stamp it or move it up the list.
     */
    fun needsSave(draft: Sermon, stored: Sermon?): Boolean =
        stored == null || draft.copy(updated = 0.0) != stored.copy(updated = 0.0)

    // Outline editing helpers (immutable updates used by the editor and tests).

    fun withPointAdded(sermon: Sermon): Sermon =
        sermon.copy(points = sermon.points + SermonPoint())

    fun withPointRemoved(sermon: Sermon, index: Int): Sermon {
        if (index !in sermon.points.indices) return sermon
        return sermon.copy(points = sermon.points.filterIndexed { i, _ -> i != index })
    }

    /** Moves a point up (-1) or down (+1); out-of-range moves leave the sermon unchanged. */
    fun withPointMoved(sermon: Sermon, index: Int, delta: Int): Sermon {
        val target = index + delta
        if (index !in sermon.points.indices || target !in sermon.points.indices || delta == 0) return sermon
        val next = sermon.points.toMutableList()
        val point = next.removeAt(index)
        next.add(target, point)
        return sermon.copy(points = next)
    }

    fun withPointUpdated(sermon: Sermon, index: Int, point: SermonPoint): Sermon {
        if (index !in sermon.points.indices) return sermon
        return sermon.copy(points = sermon.points.mapIndexed { i, current -> if (i == index) point else current })
    }

    /**
     * Single-line structural text: collapse line breaks/tabs so a heading or
     * reference cannot inject a new Markdown block, then escape the inline
     * Markdown punctuation that would otherwise change formatting. Body text in
     * sections is left as the author wrote it.
     */
    fun escapeInline(raw: String): String {
        val singleLine = raw.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        val out = StringBuilder(singleLine.length + 8)
        for (ch in singleLine) {
            if (ch in "\\`*_{}[]<>#") out.append('\\')
            out.append(ch)
        }
        return out.toString()
    }

    /**
     * Deterministic Markdown handout matching `SermonBuilder.markdown` (same
     * sections/order as Android and macOS), with structural fields escaped so
     * user text cannot break the document shape.
     */
    fun markdown(sermon: Sermon, translationName: String): String {
        val out = StringBuilder()
        val title = escapeInline(sermon.title)
            .ifBlank { DesktopStrings.text(DesktopStringKeys.sermons_untitled) }
        out.append("# ").append(title).append("\n\n")
        val series = escapeInline(sermon.series)
        if (series.isNotEmpty()) out.append("*").append(series).append("*\n\n")
        val reference = escapeInline(sermon.reference)
        if (reference.isNotEmpty()) {
            val translation = escapeInline(translationName)
                .ifBlank { DesktopStrings.text(DesktopStringKeys.desktop_sermons_markdown_bible) }
            out.append("**")
                .append(DesktopStrings.text(DesktopStringKeys.sermons_text_label))
                .append(":** ")
                .append(reference).append(" · ").append(translation).append("\n\n")
        }
        val date = escapeInline(sermon.dateISO)
        if (date.isNotEmpty()) {
            out.append("**")
                .append(DesktopStrings.text(DesktopStringKeys.desktop_sermons_markdown_date))
                .append(":** ")
                .append(date).append("\n\n")
        }

        fun section(heading: String, body: String) {
            val trimmed = body.trim()
            if (trimmed.isEmpty()) return
            out.append("## ").append(heading).append("\n\n")
                .append(trimmed).append("\n\n")
        }

        section(DesktopStrings.text(DesktopStringKeys.sermons_field_big_idea), sermon.bigIdea)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_fallen_condition), sermon.fallenCondition)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_christ_connection), sermon.christConnection)
        val filled = sermon.points.filter {
            it.heading.isNotBlank() || it.notes.isNotBlank() || it.reference.isNotBlank()
        }
        if (filled.isNotEmpty()) {
            out.append("## ").append(DesktopStrings.text(DesktopStringKeys.sermons_outline)).append("\n\n")
            filled.forEachIndexed { index, point ->
                val heading = escapeInline(point.heading).ifBlank {
                    DesktopStrings.text(DesktopStringKeys.desktop_sermons_markdown_point, index + 1)
                }
                out.append("### ").append(index + 1).append(". ").append(heading).append("\n\n")
                val pointReference = escapeInline(point.reference)
                if (pointReference.isNotEmpty()) out.append("*").append(pointReference).append("*\n\n")
                val notes = point.notes.trim()
                if (notes.isNotEmpty()) out.append(notes).append("\n\n")
                val transition = escapeInline(point.transition)
                if (transition.isNotEmpty()) out.append("*").append(transition).append("*\n\n")
            }
        }
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_introduction), sermon.introduction)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_illustration), sermon.illustration)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_application), sermon.application)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_response), sermon.response)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_conclusion), sermon.conclusion)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_prayer), sermon.prayer)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_audience), sermon.audience)
        section(DesktopStrings.text(DesktopStringKeys.desktop_sermons_study_context), sermon.context)
        section(DesktopStrings.text(DesktopStringKeys.desktop_sermons_study_observations), sermon.observation)
        section(DesktopStrings.text(DesktopStringKeys.desktop_sermons_study_interpretation), sermon.interpretation)
        section(DesktopStrings.text(DesktopStringKeys.sermons_field_notes), sermon.notes)
        return out.toString()
    }

    /** A safe Markdown filename for [title], always ending in `.md`. */
    fun exportFileName(title: String): String {
        val cleaned = title
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.', ' ')
            .take(80)
            .trim()
        return "${cleaned.ifBlank {
            DesktopStrings.text(DesktopStringKeys.sermons_default_filename)
        }}.md"
    }

    /** Clear validation for an export destination, or null when it can be written. */
    fun exportError(target: File?): String? {
        if (target == null) {
            return DesktopStrings.text(DesktopStringKeys.desktop_sermons_export_choose_dest)
        }
        val path = target.path.trim()
        if (path.isEmpty()) {
            return DesktopStrings.text(DesktopStringKeys.desktop_sermons_export_choose_dest)
        }
        if (target.isDirectory) {
            return DesktopStrings.text(DesktopStringKeys.desktop_sermons_export_is_folder)
        }
        if (path.endsWith("/") || target.name.isBlank()) {
            return DesktopStrings.text(DesktopStringKeys.desktop_sermons_export_name_example)
        }
        val parent = target.absoluteFile.parentFile
        if (parent == null || !parent.exists()) {
            return DesktopStrings.text(
                DesktopStringKeys.desktop_sermons_export_no_folder,
                parent?.path ?: path
            )
        }
        if (!parent.isDirectory) {
            return DesktopStrings.text(
                DesktopStringKeys.desktop_sermons_export_not_folder,
                parent.path
            )
        }
        return null
    }

    /** Writes [markdown] to [target], returning null on success or a clear error message. */
    fun writeMarkdown(markdown: String, target: File): String? {
        exportError(target)?.let { return it }
        return try {
            target.writeText(markdown, Charsets.UTF_8)
            null
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
            DesktopStrings.text(
                DesktopStringKeys.desktop_sermons_export_failed,
                target.name,
                reason
            )
        }
    }

    fun exportToFile(sermon: Sermon, translationName: String, target: File): String? =
        writeMarkdown(markdown(sermon, translationName), target)
}
