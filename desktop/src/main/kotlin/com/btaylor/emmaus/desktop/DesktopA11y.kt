package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pure accessibility wording shared by controls and dialogs. Kept apart so the
 * labels/states can be checked by unit tests without a Compose UI harness.
 */
object DesktopA11y {
    internal fun selectedState(selected: Boolean, strings: DesktopStringsState = DesktopStrings.state): String =
        if (selected) {
            strings.text(DesktopStringKeys.desktop_a11y_selected)
        } else {
            strings.text(DesktopStringKeys.desktop_a11y_not_selected)
        }

    internal fun toggleState(on: Boolean, strings: DesktopStringsState = DesktopStrings.state): String =
        if (on) {
            strings.text(DesktopStringKeys.desktop_a11y_on)
        } else {
            strings.text(DesktopStringKeys.desktop_a11y_off)
        }

    internal fun sidebarItemLabel(
        title: String,
        savedCount: Int? = null,
        strings: DesktopStringsState = DesktopStrings.state
    ): String =
        if (savedCount != null && savedCount > 0) {
            strings.text(DesktopStringKeys.desktop_a11y_sidebar_saved, title, savedCount)
        } else {
            title
        }

    /** Selected state is exposed by `selected` semantics, so the name does not repeat it. */
    internal fun searchScopeLabel(label: String, strings: DesktopStringsState = DesktopStrings.state): String =
        strings.text(DesktopStringKeys.desktop_a11y_search_scope, label)

    /** Completion is exposed by the toggleable checkbox state, so the name stays stable. */
    internal fun planDayLabel(day: Int, strings: DesktopStringsState = DesktopStrings.state): String =
        strings.text(DesktopStringKeys.plans_day, day)

    internal fun readerToolbarLabel(
        kind: String,
        value: String,
        strings: DesktopStringsState = DesktopStrings.state
    ): String = strings.text(DesktopStringKeys.desktop_a11y_reader_toolbar, kind, value)

    fun dialogTitle(title: String): String = title
}

/**
 * Visible keyboard focus ring for the custom pill/chip controls, so Tab and
 * Shift+Tab navigation shows where focus is on every theme. Material3 fields
 * and buttons keep their own focus indicators.
 */
@Composable
fun Modifier.controlFocusRing(shape: Shape = RoundedCornerShape(99.dp)): Modifier {
    val c = Emmaus.colors
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(1.5.dp, c.ink, shape) else Modifier)
}

/**
 * Keyboard-shortcut and accessibility reference shown in About and Settings.
 * Every row comes from the same pure table the menu bar and key handler use.
 */
@Composable
fun DesktopShortcutsList() {
    val c = Emmaus.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DesktopShortcuts.helpEntries().forEach { shortcut ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    DesktopMenuModel.shortcutListLabelFor(shortcut.action),
                    color = c.ink,
                    fontSize = DesktopType.label,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    shortcut.chord.label(),
                    color = c.accent,
                    fontSize = DesktopType.caption,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_settings_shortcuts_note),
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 19.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}
