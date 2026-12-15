package com.voxlive.captions.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.ThemeStyle

object VoxColors {
    val Cyan = Color(0xFF00E5FF)
    val CyanDim = Color(0xFF0891B2)
    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Crimson = Color(0xFFF43F5E)
    val Violet = Color(0xFF8B5CF6)

    // Studio Dark
    val DarkBg = Color(0xFF090D16)
    val DarkSurface = Color(0xFF111827)
    val DarkSurfaceElevated = Color(0xFF192235)
    val DarkOutline = Color(0xFF25324A)
    val DarkTextPrimary = Color(0xFFF1F5F9)
    val DarkTextSecondary = Color(0xFF94A3B8)

    // OLED Black
    val OledBg = Color(0xFF000000)
    val OledSurface = Color(0xFF0A0D12)
    val OledSurfaceElevated = Color(0xFF141820)
    val OledOutline = Color(0xFF222938)

    // Daylight
    val LightBg = Color(0xFFF8FAFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFF1F5F9)
    val LightOutline = Color(0xFFCBD5E1)
    val LightTextPrimary = Color(0xFF0F172A)
    val LightTextSecondary = Color(0xFF475569)
}

private val StudioDarkScheme = darkColorScheme(
    primary = VoxColors.Cyan,
    onPrimary = Color(0xFF001F26),
    primaryContainer = Color(0xFF083344),
    onPrimaryContainer = Color(0xFF67E8F9),
    secondary = VoxColors.Emerald,
    onSecondary = Color(0xFF002116),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFF6EE7B7),
    tertiary = VoxColors.Amber,
    background = VoxColors.DarkBg,
    onBackground = VoxColors.DarkTextPrimary,
    surface = VoxColors.DarkSurface,
    onSurface = VoxColors.DarkTextPrimary,
    surfaceVariant = VoxColors.DarkSurfaceElevated,
    onSurfaceVariant = VoxColors.DarkTextSecondary,
    outline = VoxColors.DarkOutline,
    outlineVariant = Color(0xFF1B2538),
    error = VoxColors.Crimson,
    onError = Color.White
)

private val OledBlackScheme = StudioDarkScheme.copy(
    background = VoxColors.OledBg,
    surface = VoxColors.OledSurface,
    surfaceVariant = VoxColors.OledSurfaceElevated,
    outline = VoxColors.OledOutline,
    outlineVariant = Color(0xFF181E29)
)

private val DaylightScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    background = VoxColors.LightBg,
    onBackground = VoxColors.LightTextPrimary,
    surface = VoxColors.LightSurface,
    onSurface = VoxColors.LightTextPrimary,
    surfaceVariant = VoxColors.LightSurfaceElevated,
    onSurfaceVariant = VoxColors.LightTextSecondary,
    outline = VoxColors.LightOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val VoxTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun VoxLiveTheme(
    themeStyle: ThemeStyle = ThemeStyle.STUDIO_DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeStyle) {
        ThemeStyle.STUDIO_DARK -> StudioDarkScheme
        ThemeStyle.OLED_BLACK -> OledBlackScheme
        ThemeStyle.LIGHT -> DaylightScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VoxTypography,
        content = content
    )
}
