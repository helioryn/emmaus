package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.Translation

/**
 * First-run welcome tour, also re-openable from Settings and About. Short,
 * honest steps about the desktop preview with Skip / Back / Next / Finish.
 */
@Composable
fun DesktopOnboardingScreen(
    suggestedTranslation: Translation? = null,
    onOpenPacks: () -> Unit = {},
    onSkip: () -> Unit,
    onFinish: () -> Unit
) {
    val c = Emmaus.colors
    val steps = DesktopOnboarding.steps()
    var step by remember { mutableStateOf(0) }
    val last = steps.lastIndex
    val current = steps[step.coerceIn(0, last)]

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .padding(horizontal = 36.dp, vertical = 30.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .border(0.7.dp, c.border, RoundedCornerShape(20.dp))
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.app_name),
                    color = c.accent,
                    fontFamily = ReadingFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${step + 1} / ${steps.size}",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    modifier = Modifier.semantics {
                        contentDescription = DesktopStrings.text(
                            DesktopStringKeys.desktop_tour_step_a11y,
                            step + 1,
                            steps.size
                        )
                    }
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    DesktopStrings.text(DesktopStringKeys.onboarding_skip),
                    color = c.muted,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .controlFocusRing(RoundedCornerShape(8.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_tour_skip_a11y)
                        }
                        .clickable(role = Role.Button, onClick = onSkip)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    current.title,
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    current.body,
                    color = c.muted,
                    fontSize = DesktopType.bodyLarge,
                    lineHeight = 24.sp
                )
                if (current.points.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceAlt)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        current.points.forEach { point ->
                            Text(
                                "✓  $point",
                                color = c.ink.copy(alpha = 0.9f),
                                fontSize = DesktopType.label,
                                lineHeight = 21.sp
                            )
                        }
                    }
                }
                if (step == last && suggestedTranslation != null) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(c.surfaceAlt).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.onboarding_language_title, suggestedTranslation.name),
                            color = c.ink,
                            fontSize = DesktopType.label,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            DesktopStrings.text(DesktopStringKeys.onboarding_language_body),
                            color = c.muted,
                            fontSize = DesktopType.body,
                            lineHeight = 21.sp
                        )
                        DesktopActionPill(
                            DesktopStrings.text(DesktopStringKeys.library_packs_title),
                            primary = true,
                            onClick = onOpenPacks
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_back)) { step -= 1 }
                }
                Spacer(Modifier.weight(1f))
                if (step == last) {
                    DesktopActionPill(
                        DesktopStrings.text(DesktopStringKeys.desktop_tour_finish),
                        primary = true,
                        onClick = onFinish
                    )
                } else {
                    DesktopActionPill(DesktopStrings.text(DesktopStringKeys.plans_next), primary = true) { step += 1 }
                }
            }
        }
    }
}
