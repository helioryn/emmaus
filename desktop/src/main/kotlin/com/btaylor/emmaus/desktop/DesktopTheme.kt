package com.btaylor.emmaus.desktop

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class DesktopColors(
    val background: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val red: Color,
    val border: Color,
    val selection: Color,
    val isDark: Boolean,
    val glassSurface: Color = surface,
    val glassBorder: Color = border
)

private val Parchment = DesktopColors(
    background = Color(0xFFF4EFE5),
    surface = Color(0xFFFCF9F3),
    surfaceAlt = Color(0xFFEDE6D8),
    ink = Color(0xFF2B241B),
    muted = Color(0xFF6E6252),
    accent = Color(0xFF8A5A2B),
    red = Color(0xFFA22B2B),
    border = Color(0xFFDCD1BF),
    selection = Color(0xFFEFE2CB),
    isDark = false
)

private val Daylight = DesktopColors(
    background = Color(0xFFFBFBFD),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF3F3F7),
    ink = Color(0xFF1C1C1E),
    muted = Color(0xFF6E6E73),
    accent = Color(0xFF3E5F8A),
    red = Color(0xFFB3261E),
    border = Color(0xFFE3E3E9),
    selection = Color(0xFFEAF0F9),
    isDark = false
)

private val Sepia = DesktopColors(
    background = Color(0xFFF0E5CC),
    surface = Color(0xFFFAF2E1),
    surfaceAlt = Color(0xFFE8DABB),
    ink = Color(0xFF3B2E1B),
    muted = Color(0xFF7B6848),
    accent = Color(0xFF8A5A24),
    red = Color(0xFF9C2B20),
    border = Color(0xFFD9C6A3),
    selection = Color(0xFFEBD9B8),
    isDark = false
)

private val Night = DesktopColors(
    background = Color(0xFF14161A),
    surface = Color(0xFF22262E),
    surfaceAlt = Color(0xFF1B1E24),
    ink = Color(0xFFE9E3D7),
    muted = Color(0xFF9B958A),
    accent = Color(0xFFD4A85C),
    red = Color(0xFFE07163),
    border = Color(0xFF30353F),
    selection = Color(0xFF2B313B),
    isDark = true
)

private val GlassNight = DesktopColors(
    background = Color(0xFF10141F), surface = Color(0xB3283350), surfaceAlt = Color(0xFF0C1018),
    ink = Color(0xFFF0EBDD), muted = Color(0xFFA8AFC2), accent = Color(0xFFE3B96B),
    red = Color(0xFFE88A7A), border = Color(0x59FFFFFF), selection = Color(0xFF2A3550),
    isDark = true, glassSurface = Color(0xB3283350), glassBorder = Color(0x59FFFFFF)
)

private val DawnGlass = DesktopColors(
    background = Color(0xFFF6F1E7), surface = Color(0xB3FFFCF5), surfaceAlt = Color(0xFFEFE3D2),
    ink = Color(0xFF2E2620), muted = Color(0xFF74665A), accent = Color(0xFF9A6428),
    red = Color(0xFFA22B2B), border = Color(0x80FFFFFF), selection = Color(0xFFF3E4C4),
    isDark = false, glassSurface = Color(0xB3FFFCF5), glassBorder = Color(0x80FFFFFF)
)

/** Theme choices shared with Android and macOS (`settings.theme`). */
data class DesktopThemeOption(val id: String, val labelKey: String) {
    val label: String get() = DesktopStrings.text(labelKey)
}

object DesktopThemes {
    const val KEY = "theme"
    const val DEFAULT = "parchment"

    val all: List<DesktopThemeOption> = listOf(
        DesktopThemeOption("parchment", DesktopStringKeys.settings_theme_parchment),
        DesktopThemeOption("light", DesktopStringKeys.settings_theme_daylight),
        DesktopThemeOption("sepia", DesktopStringKeys.settings_theme_sepia),
        DesktopThemeOption("night", DesktopStringKeys.settings_theme_night),
        DesktopThemeOption("glass", DesktopStringKeys.settings_theme_glass),
        DesktopThemeOption("dawn", DesktopStringKeys.settings_theme_dawn)
    )

    /** Accepts the stored Android/macOS ids and falls back to Parchment for blanks/unknown values. */
    fun parse(name: String?): String = when (name?.trim()?.lowercase()) {
        "light", "daylight" -> "light"
        "sepia" -> "sepia"
        "night", "dark" -> "night"
        "glass" -> "glass"
        "dawn" -> "dawn"
        "parchment", "" -> DEFAULT
        else -> DEFAULT
    }

    fun label(id: String): String =
        all.firstOrNull { it.id == parse(id) }?.label
            ?: DesktopStrings.text(DesktopStringKeys.settings_theme_parchment)

    fun colors(name: String?): DesktopColors = when (parse(name)) {
        "light" -> Daylight
        "sepia" -> Sepia
        "night" -> Night
        "glass" -> GlassNight
        "dawn" -> DawnGlass
        else -> Parchment
    }
}

val LocalDesktopColors = staticCompositionLocalOf { Parchment }
val ReadingFont = FontFamily.Serif
val UiFont = FontFamily.SansSerif

/**
 * Shared typography for the Linux desktop UI. The old preview used an
 * 8.5–11sp scale that read tiny on a 1920×1080 display at 1x density, so the
 * floor is now 12sp (eyebrows/badges), labels and buttons sit at 14sp, body
 * copy at 15–16sp and headings scale up from there.
 */
object DesktopType {
    val eyebrow = 12.sp
    val caption = 13.sp
    val label = 14.sp
    val body = 15.sp
    val bodyLarge = 16.sp
    val heading = 22.sp
    val title = 30.sp
    val readerBook = 40.sp
    val readerChapter = 46.sp
}

/**
 * Shared layout metrics: a wider sidebar, 44dp chapter-step buttons and
 * path-stop touch targets (pills, chips and menu controls are 36–38dp), and a
 * centred reading column capped at [readingMaxWidth] so lines stay readable
 * when the window is maximised.
 */
object DesktopMetrics {
    val sidebarWidth = 224.dp
    val chapterStepSize = 44.dp
    val readingMaxWidth = 740.dp
    val readingColumnPadding = 40.dp
    val studyPanelWidth = 420.dp
    val cardRadius = 16.dp
    val rowRadius = 10.dp
}

object Emmaus {
    val colors: DesktopColors
        @Composable get() = LocalDesktopColors.current
}

@Composable
fun DesktopTheme(themeName: String = DesktopThemes.DEFAULT, content: @Composable () -> Unit) {
    val colors = DesktopThemes.colors(themeName)
    MaterialTheme(
        colorScheme = if (colors.isDark) {
            darkColorScheme(
                background = colors.background,
                surface = colors.surface,
                onSurface = colors.ink,
                primary = colors.accent,
                onPrimary = colors.background,
                outline = colors.border,
                error = colors.red
            )
        } else {
            lightColorScheme(
                background = colors.background,
                surface = colors.surface,
                onSurface = colors.ink,
                primary = colors.accent,
                onPrimary = colors.background,
                outline = colors.border,
                error = colors.red
            )
        },
        typography = Typography(
            bodyLarge = TextStyle(fontFamily = UiFont, fontSize = 15.sp, lineHeight = 21.sp),
            bodyMedium = TextStyle(fontFamily = UiFont, fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = TextStyle(fontFamily = UiFont, fontSize = 13.sp, lineHeight = 18.sp),
            labelLarge = TextStyle(fontFamily = UiFont, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            titleMedium = TextStyle(fontFamily = UiFont, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        )
    ) {
        CompositionLocalProvider(
            LocalDesktopColors provides colors,
            LocalLayoutDirection provides DesktopStrings.layoutDirection
        ) { content() }
    }
}

@Composable
fun SectionLabel(text: String) {
    val c = Emmaus.colors
    androidx.compose.material3.Text(
        text.uppercase(),
        color = c.accent,
        fontSize = DesktopType.eyebrow,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp
    )
}
