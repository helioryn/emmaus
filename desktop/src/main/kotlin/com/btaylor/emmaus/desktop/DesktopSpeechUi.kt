package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.audio.ReadingSpeed

/**
 * Reader toolbar speed pill with the same preset names and labels as macOS
 * (`Slower · 0.60×`, `Default · 0.75×`, `Original speed · 1.00×`,
 * `Faster · 1.25×`) and the shared Android/macOS `ReadingSpeed` values.
 */
@Composable
fun ReadingSpeedMenuPill(
    readingSpeed: Float,
    onReadingSpeed: (Float) -> Unit
) {
    val c = Emmaus.colors
    var menu by remember { mutableStateOf(false) }
    Box {
        Text(
            ReadingSpeed.label(readingSpeed),
            color = c.ink.copy(alpha = 0.88f),
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(c.surfaceAlt)
                .controlFocusRing()
                .semantics {
                    role = Role.Button
                    contentDescription = DesktopStrings.text(
                        DesktopStringKeys.desktop_speech_speed_a11y,
                        ReadingSpeed.label(readingSpeed)
                    )
                }
                .clickable(role = Role.Button) { menu = true }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        )
        DropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            containerColor = c.surface
        ) {
            ReadingSpeed.presets.forEach { preset ->
                DropdownMenuItem(
                    text = {
                        Text(
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_speech_preset_item,
                                readingSpeedPresetName(preset),
                                ReadingSpeed.label(preset.multiplier)
                            ),
                            color = c.ink,
                            fontSize = DesktopType.body
                        )
                    },
                    onClick = {
                        menu = false
                        onReadingSpeed(preset.multiplier)
                    },
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }
    }
}

/** Settings control: slider 0.6×–1.3× in 0.05× steps plus the four shared presets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingSpeedControl(
    readingSpeed: Float,
    onReadingSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Emmaus.colors
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(DesktopStrings.text(DesktopStringKeys.settings_reading_speed), color = c.ink, fontSize = DesktopType.body)
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_speech_speed_subtitle),
                    color = c.muted,
                    fontSize = DesktopType.caption
                )
            }
            Text(
                ReadingSpeed.label(readingSpeed),
                color = c.ink,
                fontSize = DesktopType.label,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = readingSpeed,
            onValueChange = { onReadingSpeed(ReadingSpeed.clamp(it)) },
            valueRange = ReadingSpeed.MIN..ReadingSpeed.MAX,
            steps = 13,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = DesktopStrings.text(DesktopStringKeys.settings_reading_speed)
                    stateDescription = ReadingSpeed.label(readingSpeed)
                }
        )
        Row(Modifier.fillMaxWidth()) {
            Text(DesktopStrings.text(DesktopStringKeys.settings_slower), color = c.muted, fontSize = DesktopType.caption)
            Spacer(Modifier.weight(1f))
            Text(DesktopStrings.text(DesktopStringKeys.settings_faster), color = c.muted, fontSize = DesktopType.caption)
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReadingSpeed.presets.forEach { preset ->
                val active = kotlin.math.abs(readingSpeed - preset.multiplier) < 0.001f
                val presetName = readingSpeedPresetName(preset)
                VerseActionChip(
                    label = DesktopStrings.text(
                        DesktopStringKeys.desktop_speech_preset_item,
                        presetName,
                        ReadingSpeed.label(preset.multiplier)
                    ),
                    description = DesktopStrings.text(
                        DesktopStringKeys.desktop_speech_preset_a11y,
                        presetName,
                        ReadingSpeed.label(preset.multiplier)
                    ),
                    active = active
                ) {
                    onReadingSpeed(preset.multiplier)
                }
            }
        }
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_speech_speed_note),
            color = c.muted,
            fontSize = DesktopType.caption,
            lineHeight = 19.sp
        )
    }
}

/**
 * Inline read-aloud status under the reader toolbar: speaking label + Stop,
 * or a clear no-engine/error message with Retry. Never a dead button.
 */
@Composable
fun SpeechStatusNotice(
    state: DesktopSpeechState,
    readingSpeed: Float,
    onRetry: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Emmaus.colors
    when (state) {
        DesktopSpeechState.Idle -> Unit
        is DesktopSpeechState.Speaking -> SpeechNoticeRow(modifier, c.surface) {
            Text(
                DesktopStrings.text(
                    DesktopStringKeys.desktop_speech_speaking,
                    state.label,
                    ReadingSpeed.label(readingSpeed)
                ),
                color = c.accent,
                fontSize = DesktopType.label,
                fontWeight = FontWeight.Medium,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )
            SpeechNoticeAction(
                DesktopStrings.text(DesktopStringKeys.desktop_speech_stop),
                DesktopStrings.text(DesktopStringKeys.desktop_speech_stop_a11y),
                c.accent,
                onStop
            )
        }
        is DesktopSpeechState.NoEngine -> SpeechNoticeRow(modifier, c.surface) {
            Text(
                state.message,
                color = c.ink.copy(alpha = 0.88f),
                fontSize = DesktopType.label,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )
            SpeechNoticeAction(
                DesktopStrings.text(DesktopStringKeys.common_action_retry),
                DesktopStrings.text(DesktopStringKeys.desktop_speech_retry_a11y),
                c.accent,
                onRetry
            )
        }
        is DesktopSpeechState.Error -> SpeechNoticeRow(modifier, c.surface) {
            Text(
                state.message,
                color = c.red,
                fontSize = DesktopType.label,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )
            SpeechNoticeAction(
                DesktopStrings.text(DesktopStringKeys.common_action_retry),
                DesktopStrings.text(DesktopStringKeys.desktop_speech_retry_a11y),
                c.accent,
                onRetry
            )
        }
    }
}

@Composable
private fun SpeechNoticeRow(
    modifier: Modifier,
    background: androidx.compose.ui.graphics.Color,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(background)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun SpeechNoticeAction(
    label: String,
    description: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Text(
        label,
        color = color,
        fontSize = DesktopType.label,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .controlFocusRing(RoundedCornerShape(8.dp))
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}
