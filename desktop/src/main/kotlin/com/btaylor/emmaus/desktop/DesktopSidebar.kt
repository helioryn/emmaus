package com.btaylor.emmaus.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure sidebar model for the Linux/Windows Compose desktop app, kept apart so
 * ordering, the pinned Settings entry and accessibility labels can be checked
 * by unit tests without a Compose UI harness.
 *
 * The macOS sidebar keeps Settings in its pinned footer as a gear button; the
 * Compose sidebar mirrors that: the destinations scroll above and Settings
 * stays pinned below as the last focusable item, so the tab order and the
 * "Settings" accessible name do not change.
 */
internal object DesktopSidebar {
    /** Minimum height (dp) of a sidebar row, including the pinned Settings gear. */
    const val itemMinHeightDp = 44

    /** Vertical gap (dp) between sidebar rows. */
    const val itemSpacingDp = 4

    /**
     * Scroll offset (same unit as the inputs, e.g. px) that brings the row at
     * [index] fully into a viewport of [viewport] with the given [currentScroll],
     * or null when it is already fully visible. Rows are laid out with a fixed
     * [rowHeight] plus [spacing] pitch so the target does not depend on the
     * Compose animation clock and can be unit-tested.
     */
    fun scrollTarget(
        index: Int,
        currentScroll: Int,
        viewport: Int,
        rowHeight: Int,
        spacing: Int,
        maxScroll: Int = Int.MAX_VALUE
    ): Int? {
        if (index < 0 || viewport <= 0) return null
        val top = index * (rowHeight + spacing)
        val bottom = top + rowHeight
        return when {
            top < currentScroll -> top.coerceIn(0, maxScroll)
            bottom > currentScroll + viewport -> (bottom - viewport).coerceIn(0, maxScroll)
            else -> null
        }
    }

    /** Scrollable destinations in sidebar order; Settings is pinned out of the list. */
    fun scrollableItems(all: List<DesktopScreen>): List<DesktopScreen> =
        all.filter { it.inSidebar && it != DesktopScreen.SETTINGS }

    /** Footer destinations that stay pinned and never scroll away. */
    fun pinnedItems(all: List<DesktopScreen>): List<DesktopScreen> =
        all.filter { it.inSidebar && it == DesktopScreen.SETTINGS }

    /**
     * Full visual and focus order: scrolling destinations first, then the
     * pinned footer. Settings stays last, matching the old single-column order.
     */
    fun focusOrder(all: List<DesktopScreen>): List<DesktopScreen> =
        scrollableItems(all) + pinnedItems(all)

    /** Accessible name for a row; the Settings label stays the localized "Settings". */
    fun itemLabel(
        item: DesktopScreen,
        notebookCount: Int? = null,
        strings: DesktopStringsState = DesktopStrings.state
    ): String = DesktopA11y.sidebarItemLabel(
        item.label(strings),
        if (item == DesktopScreen.NOTES) notebookCount else null,
        strings
    )

    /** Selected treatment; About highlights Settings, as before. */
    fun isSelected(item: DesktopScreen, current: DesktopScreen): Boolean =
        item == current || (current == DesktopScreen.ABOUT && item == DesktopScreen.SETTINGS)
}

/**
 * One sidebar destination: label, optional leading gear, optional Notebook
 * count, a 44dp-minimum target, selected state, focus ring and accessible name
 * (the visible label is the name).
 */
@Composable
internal fun DesktopSidebarRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    notebookCount: Int? = null,
    contentDescription: String = DesktopA11y.sidebarItemLabel(label, notebookCount),
    leading: (@Composable () -> Unit)? = null
) {
    val c = Emmaus.colors
    val fg = if (selected) c.background else c.ink.copy(alpha = 0.88f)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = DesktopSidebar.itemMinHeightDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.accent else Color.Transparent)
            .controlFocusRing(RoundedCornerShape(10.dp))
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
                this.contentDescription = contentDescription
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leading?.invoke()
        Text(
            label,
            color = fg,
            fontSize = DesktopType.body,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (notebookCount != null && notebookCount > 0) {
            Text(
                notebookCount.toString(),
                color = if (selected) c.background else c.muted,
                fontSize = DesktopType.caption,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * macOS-style outline gear drawn with Compose primitives so the desktop app
 * needs no icon dependency: a toothed ring with a centre hole.
 */
@Composable
internal fun DesktopSettingsGear(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(18.dp)) {
        val r = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        val ringRadius = r * 0.52f
        val stroke = r * 0.16f
        val teeth = 8
        for (i in 0 until teeth) {
            val angle = (i * (360.0 / teeth) - 90.0) * PI / 180.0
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()
            drawLine(
                color = color,
                start = Offset(center.x + dx * ringRadius * 0.9f, center.y + dy * ringRadius * 0.9f),
                end = Offset(center.x + dx * r * 0.82f, center.y + dy * r * 0.82f),
                strokeWidth = stroke * 1.2f,
                cap = StrokeCap.Round
            )
        }
        drawCircle(color, radius = ringRadius, center = center, style = Stroke(width = stroke))
        drawCircle(color, radius = r * 0.2f, center = center, style = Stroke(width = stroke * 0.9f))
    }
}
