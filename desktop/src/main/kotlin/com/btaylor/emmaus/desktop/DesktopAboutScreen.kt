package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.Support
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * About, licence, attribution and Support. Reached from Settings; opens links
 * with [DesktopLinks] and shows the current translation's stored notice
 * through [DesktopBible.credit].
 */
@Composable
fun DesktopAboutScreen(
    bible: DesktopBible,
    translationCode: String,
    store: DesktopUserStore,
    updateChecking: Boolean,
    updateResult: UpdateCheckResult?,
    onCheckForUpdates: () -> Unit,
    onShowTour: () -> Unit,
    onBack: () -> Unit
) {
    val c = Emmaus.colors
    var linkError by remember { mutableStateOf<String?>(null) }
    var translationCredit by remember(translationCode) { mutableStateOf("") }
    val translationShort = bible.translation(translationCode)?.short ?: translationCode

    LaunchedEffect(translationCode) {
        translationCredit = withContext(Dispatchers.IO) {
            runCatching { bible.credit(translationCode) }.getOrDefault("")
        }
    }

    fun failed(url: String) {
        linkError = "Could not open $url. Copy the address into your browser."
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 32.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    "← Settings",
                    color = c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .controlFocusRing(RoundedCornerShape(8.dp))
                        .semantics { role = Role.Button; contentDescription = "Back to Settings" }
                        .clickable(role = Role.Button, onClick = onBack)
                        .padding(vertical = 6.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "About Emmaus",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "${DesktopAbout.versionLine} · a personal study Bible for ${DesktopPlatform.platformName()}. Free, offline, no account.",
                    color = c.muted,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }

            AboutCard("Licence") {
                Text(
                    DesktopAbout.LICENSE_SUMMARY,
                    color = c.ink,
                    fontSize = DesktopType.body,
                    lineHeight = 23.sp
                )
                Text(
                    "Emmaus is not open source under an OSI licence. The name and icon are not covered by the licence; forks must use their own name.",
                    color = c.muted,
                    fontSize = DesktopType.label,
                    lineHeight = 21.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    DesktopLinkText("Commercial licensing", Support.LICENSING_URL) {
                        failed(Support.LICENSING_URL)
                    }
                    DesktopLinkText("Source repository", Support.PROJECT_URL) {
                        failed(Support.PROJECT_URL)
                    }
                }
            }

            AboutCard("Data & attribution") {
                Text(
                    DesktopAbout.DATA_ATTRIBUTION,
                    color = c.ink.copy(alpha = 0.9f),
                    fontSize = DesktopType.body,
                    lineHeight = 23.sp
                )
                if (translationCredit.isNotBlank()) {
                    Text(
                        "Current translation notice ($translationShort): $translationCredit",
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    DesktopLinkText("YTC on eBible.org", DesktopAbout.YTC_SOURCE_URL) {
                        failed(DesktopAbout.YTC_SOURCE_URL)
                    }
                    DesktopLinkText("CC BY-ND 4.0", DesktopAbout.CC_BY_ND_URL) {
                        failed(DesktopAbout.CC_BY_ND_URL)
                    }
                }
            }

            AboutCard("Support Emmaus") {
                Text(
                    DesktopAbout.SUPPORT_SUMMARY,
                    color = c.ink,
                    fontSize = DesktopType.body,
                    lineHeight = 23.sp
                )
                if (Support.hasDonationPage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text(
                            "Donate",
                            color = c.background,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(c.accent)
                                .controlFocusRing()
                                .semantics { role = Role.Button; contentDescription = "Donate to Emmaus" }
                                .clickable(role = Role.Button) {
                                    if (!DesktopLinks.openUrl(Support.DONATION_URL)) {
                                        failed(Support.DONATION_URL)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                        DesktopLinkText("Open the project", Support.PROJECT_URL) {
                            failed(Support.PROJECT_URL)
                        }
                    }
                } else {
                    Text(
                        DesktopAbout.NO_DONATION_PAGE,
                        color = c.muted,
                        fontSize = DesktopType.label,
                        lineHeight = 21.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        DesktopLinkText(DesktopAbout.supportPrimaryLabel(), DesktopAbout.supportPrimaryUrl()) {
                            failed(DesktopAbout.supportPrimaryUrl())
                        }
                        DesktopLinkText("Open the project", Support.PROJECT_URL) {
                            failed(Support.PROJECT_URL)
                        }
                    }
                }
                Text(
                    "Supporting never unlocks features: every study tool is available to everyone. Contributions help cover notarization, hosting, the Play Console and translation pack storage.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 19.sp
                )
            }

            AboutCard("Welcome tour") {
                Text(
                    "See a short tour of what Emmaus does, or replay it any time.",
                    color = c.ink.copy(alpha = 0.9f),
                    fontSize = DesktopType.body,
                    lineHeight = 23.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DesktopActionPill("Show welcome tour", onClick = onShowTour)
                }
            }

            AboutCard("Keyboard shortcuts") {
                Text(
                    "The menu bar shows the same shortcuts. ${DesktopPlatform.platformName()} keys use Ctrl, Alt or F1.",
                    color = c.ink.copy(alpha = 0.9f),
                    fontSize = DesktopType.body,
                    lineHeight = 23.sp
                )
                DesktopShortcutsList()
            }

            DesktopUpdateCard(
                store = store,
                checking = updateChecking,
                result = updateResult,
                onCheckForUpdates = onCheckForUpdates
            )

            linkError?.let { message ->
                Text(message, color = c.red, fontSize = DesktopType.label, lineHeight = 20.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AboutCard(title: String, content: @Composable () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.cardRadius))
            .background(c.surface)
            .border(0.7.dp, c.border, RoundedCornerShape(DesktopMetrics.cardRadius))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        SectionLabel(title)
        content()
    }
}
