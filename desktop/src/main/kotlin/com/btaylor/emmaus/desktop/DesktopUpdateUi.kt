package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared Updates card shown in Settings and About. The check itself is
 * read-only and user-initiated (or the explicit opt-in daily check); download
 * links open the release page or Linux package in the desktop browser.
 */
@Composable
internal fun DesktopUpdateCard(
    store: DesktopUserStore,
    checking: Boolean,
    result: UpdateCheckResult?,
    onCheckForUpdates: () -> Unit
) {
    val c = Emmaus.colors
    var linkError by remember { mutableStateOf<String?>(null) }
    val autoCheck = DesktopSettings.loadAutoUpdateCheck(store)

    fun open(url: String) {
        if (DesktopLinks.openUrl(url)) {
            linkError = null
        } else {
            linkError = DesktopStrings.text(DesktopStringKeys.desktop_link_open_failed, url)
        }
    }

    SettingsCard(
        DesktopStrings.text(DesktopStringKeys.desktop_update_title),
        subtitle = DesktopStrings.text(DesktopStringKeys.desktop_update_subtitle, AppVersion.VERSION)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DesktopActionPill(
                if (checking) {
                    DesktopStrings.text(DesktopStringKeys.settings_checking_updates)
                } else {
                    DesktopStrings.text(DesktopStringKeys.settings_check_updates)
                },
                primary = true,
                enabled = !checking
            ) {
                linkError = null
                onCheckForUpdates()
            }
            Text(
                DesktopStrings.text(DesktopStringKeys.desktop_update_privacy),
                color = c.muted,
                fontSize = DesktopType.caption,
                lineHeight = 19.sp,
                modifier = Modifier.weight(1f)
            )
        }

        when {
            checking -> Text(
                DesktopStrings.text(DesktopStringKeys.settings_checking_updates),
                color = c.muted,
                fontSize = DesktopType.label,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            result is UpdateCheckResult.UpToDate -> Text(
                DesktopStrings.text(DesktopStringKeys.desktop_update_up_to_date, result.currentVersion),
                color = c.accent,
                fontSize = DesktopType.label,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            result is UpdateCheckResult.Available -> {
                val update = result.update
                // On Windows the check reports the Windows preview MSI (and never
                // offers the Linux package); with no MSI it links only the release page.
                val isWindows = DesktopPlatform.isWindows()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        DesktopStrings.text(
                            DesktopStringKeys.desktop_update_available,
                            update.version,
                            result.currentVersion
                        ),
                        color = c.accent,
                        fontSize = DesktopType.body,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    val notes = update.notes.trim()
                    if (notes.isNotEmpty()) {
                        Text(
                            notes.take(600) + if (notes.length > 600) "…" else "",
                            color = c.muted,
                            fontSize = DesktopType.caption,
                            lineHeight = 19.sp
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DesktopActionPill(
                            DesktopStrings.text(DesktopStringKeys.desktop_update_open_release),
                            primary = update.download == null
                        ) {
                            open(update.releasePageUrl)
                        }
                        update.download?.let { asset ->
                            DesktopActionPill(
                                DesktopUpdates.downloadLabel(asset, isWindows),
                                primary = true
                            ) {
                                open(asset.url)
                            }
                        }
                    }
                    Text(
                        DesktopUpdates.installHint(isWindows, windowsMsi = update.download != null),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
            }
            result is UpdateCheckResult.Failed -> Column(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    result.message,
                    color = c.red,
                    fontSize = DesktopType.label,
                    lineHeight = 20.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_update_offline_note),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(DesktopStrings.text(DesktopStringKeys.desktop_update_auto_title), color = c.ink, fontSize = DesktopType.label)
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_update_auto_body),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }
            Text(
                DesktopA11y.toggleState(autoCheck),
                color = if (autoCheck) c.background else c.muted,
                fontSize = DesktopType.label,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (autoCheck) c.accent else c.surfaceAlt)
                    .controlFocusRing()
                    .toggleable(
                        value = autoCheck,
                        role = Role.Switch,
                        onValueChange = { DesktopSettings.saveAutoUpdateCheck(store, it) }
                    )
                    .semantics {
                        role = Role.Switch
                        contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_update_auto_a11y)
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }

        linkError?.let { message ->
            Text(message, color = c.red, fontSize = DesktopType.caption, lineHeight = 18.sp)
        }
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_update_footer),
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 19.sp
        )
    }
}
