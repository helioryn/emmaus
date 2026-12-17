package com.btaylor.emmaus.audio

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Read-aloud pace as a multiplier of the rates Emmaus used before this setting
 * existed (1.0×). The default is slower, because readers said the old pace was
 * too fast. Mirrors the macOS `ReadingSpeed` values.
 */
object ReadingSpeed {
    const val MIN = 0.6f
    const val MAX = 1.3f
    const val STEP = 0.05f
    const val DEFAULT = 0.75f

    /** The rates used before this setting: chapter, word, slow word. */
    const val CHAPTER_BASE_RATE = 0.95f
    const val WORD_BASE_RATE = 0.9f
    const val SLOW_WORD_BASE_RATE = 0.65f

    data class Preset(val multiplier: Float, val name: String)

    val presets = listOf(
        Preset(0.6f, "Slower"),
        Preset(DEFAULT, "Default"),
        Preset(1.0f, "Original speed"),
        Preset(1.25f, "Faster"),
    )

    /** Snaps to the slider's step and stays inside the supported range. */
    fun clamp(multiplier: Float): Float {
        if (multiplier.isNaN() || multiplier.isInfinite()) return DEFAULT
        val snapped = (multiplier / STEP).roundToInt() * STEP
        val bounded = snapped.coerceIn(MIN, MAX)
        return (bounded * 100f).roundToInt() / 100f
    }

    fun fromSetting(raw: String?): Float = raw?.toFloatOrNull()?.let { clamp(it) } ?: DEFAULT

    fun storageValue(multiplier: Float): String = String.format(Locale.US, "%.2f", clamp(multiplier))

    fun label(multiplier: Float): String = String.format(Locale.US, "%.2f×", clamp(multiplier))

    fun chapterRate(multiplier: Float): Float = CHAPTER_BASE_RATE * clamp(multiplier)

    fun wordRate(multiplier: Float, slow: Boolean = false): Float =
        (if (slow) SLOW_WORD_BASE_RATE else WORD_BASE_RATE) * clamp(multiplier)
}
