package com.btaylor.emmaus.desktop

/**
 * Reading appearance for the desktop reader. Mirrors the macOS and Android
 * settings — same user-setting keys (`fontSize`, `lineSpacing`, `serif`), same
 * defaults (19sp serif with 8sp extra leading) and same ranges (15–28sp text,
 * 3–16sp line spacing) — so the Linux preview reads like the other platforms.
 *
 * The parsing/clamping is pure and unit-tested in `DesktopReadingTest`.
 */
data class ReadingAppearance(
    val fontSize: Int = DEFAULT_FONT_SIZE,
    val lineSpacing: Int = DEFAULT_LINE_SPACING,
    val serif: Boolean = DEFAULT_SERIF
) {
    /** Total line height in sp, matching Android's `fontSize + lineSpacing`. */
    val lineHeight: Int get() = fontSize + lineSpacing

    /** Verse numbers are drawn as an accent superscript at 60% of the text size. */
    val verseNumberSize: Float get() = fontSize * VERSE_NUMBER_SCALE

    fun withFontSize(value: Int): ReadingAppearance =
        copy(fontSize = value.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE))

    fun withLineSpacing(value: Int): ReadingAppearance =
        copy(lineSpacing = value.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING))

    fun withSerif(value: Boolean): ReadingAppearance = copy(serif = value)

    fun save(store: DesktopUserStore) {
        store.setSettings(
            mapOf(
                KEY_FONT_SIZE to fontSize.toString(),
                KEY_LINE_SPACING to lineSpacing.toString(),
                KEY_SERIF to if (serif) "1" else "0"
            )
        )
    }

    companion object {
        const val KEY_FONT_SIZE = "fontSize"
        const val KEY_LINE_SPACING = "lineSpacing"
        const val KEY_SERIF = "serif"
        const val DEFAULT_FONT_SIZE = 19
        const val DEFAULT_LINE_SPACING = 8
        const val DEFAULT_SERIF = true
        const val MIN_FONT_SIZE = 15
        const val MAX_FONT_SIZE = 28
        const val MIN_LINE_SPACING = 3
        const val MAX_LINE_SPACING = 16
        const val VERSE_NUMBER_SCALE = 0.60f

        /** Reads stored strings, falling back to defaults and clamping to the allowed ranges. */
        fun parse(fontSize: String?, lineSpacing: String?, serif: String?): ReadingAppearance {
            val size = fontSize?.trim()?.toIntOrNull() ?: DEFAULT_FONT_SIZE
            val spacing = lineSpacing?.trim()?.toIntOrNull() ?: DEFAULT_LINE_SPACING
            val serifFlag = when (serif?.trim()?.lowercase()) {
                "true", "1", "yes" -> true
                "false", "0", "no" -> false
                else -> DEFAULT_SERIF
            }
            return ReadingAppearance(
                fontSize = size.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE),
                lineSpacing = spacing.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING),
                serif = serifFlag
            )
        }

        fun load(store: DesktopUserStore): ReadingAppearance = parse(
            store.setting(KEY_FONT_SIZE),
            store.setting(KEY_LINE_SPACING),
            store.setting(KEY_SERIF)
        )
    }
}
