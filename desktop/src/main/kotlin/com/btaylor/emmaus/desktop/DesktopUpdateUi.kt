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
            linkError = "Could not open $url. Copy the address into your browser."
        }
    }

    SettingsCard(
        "Updates",
        subtitle = "Emmaus ${AppVersion.VERSION} · checks GitHub Releases; never installs updates automatically."
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DesktopActionPill(
                if (checking) "Checking for updates…" else "Check for updates",
                primary = true,
                enabled = !checking
            ) {
                linkError = null
                onCheckForUpdates()
            }
            Text(
                "One read-only request to GitHub Releases. No account, no telemetry.",
                color = c.muted,
                fontSize = DesktopType.caption,
                lineHeight = 19.sp,
                modifier = Modifier.weight(1f)
            )
        }

        when {
            checking -> Text(
                "Checking for updates…",
                color = c.muted,
                fontSize = DesktopType.label,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            result is UpdateCheckResult.UpToDate -> Text(
                "Emmaus ${result.currentVersion} is up to date.",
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
                        "Update available: ${update.version} (you have ${result.currentVersion}).",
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
                            "Open release page",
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
                    "Emmaus stays fully usable offline. Try again when you have a connection.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Check once a day automatically", color = c.ink, fontSize = DesktopType.label)
                Text(
                    "Off by default. When on, checks GitHub at most once every 24 hours at launch; " +
                        "nothing else is sent.",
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
                        contentDescription = "Check for updates automatically once a day"
                    }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }

        linkError?.let { message ->
            Text(message, color = c.red, fontSize = DesktopType.caption, lineHeight = 18.sp)
        }
        Text(
            "When there is no connection the check shows a plain message instead of failing " +
                "silently. Nothing is downloaded or installed from here.",
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 19.sp
        )
    }
}
