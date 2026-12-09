package com.btaylor.emmaus.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
    val isDark: Boolean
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

val LocalDesktopColors = staticCompositionLocalOf { Parchment }
val ReadingFont = FontFamily.Serif
val UiFont = FontFamily.SansSerif

object Emmaus {
    val colors: DesktopColors
        @Composable get() = LocalDesktopColors.current
}

@Composable
fun DesktopTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) Night else Parchment
    MaterialTheme(
        colorScheme = lightColorScheme(
            background = colors.background,
            surface = colors.surface,
            onSurface = colors.ink,
            primary = colors.accent,
            onPrimary = colors.background,
            outline = colors.border,
            error = colors.red
        ),
        typography = Typography(
            bodyLarge = TextStyle(fontFamily = UiFont, fontSize = 14.sp),
            bodyMedium = TextStyle(fontFamily = UiFont, fontSize = 13.sp)
        )
    ) {
        CompositionLocalProvider(LocalDesktopColors provides colors) { content() }
    }
}

@Composable
fun SectionLabel(text: String) {
    val c = Emmaus.colors
    androidx.compose.material3.Text(
        text.uppercase(),
        color = c.accent,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.3.sp
    )
}
