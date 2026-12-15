package com.voxlive.captions.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.ThemeStyle

/**
 * Clean monochrome Lucide / zinc neutral design system.
 * Flat surfaces, razor 1dp hairline borders, tight crisp radii, single coral-rose accent.
 */
object VoxColors {
    // Lucide-inspired semantic accents (used sparingly — never loud neon cards)
    val Accent = Color(0xFFF56565)       // Lucide coral-rose brand mark
    val Cyan = Color(0xFFE4E4E7)         // Kept name for call-site compatibility -> crisp zinc-200
    val CyanDim = Color(0xFFA1A1AA)      // zinc-400
    val Emerald = Color(0xFF22C55E)      // restrained status green (online/active dot)
    val Amber = Color(0xFFEAB308)        // subtle warning amber
    val Crimson = Color(0xFFEF4444)      // destructive / live recording dot
    val Violet = Color(0xFFA1A1AA)       // neutralized to zinc-400

    // Studio Dark (Lucide / zinc-950)
    val DarkBg = Color(0xFF09090B)
    val DarkSurface = Color(0xFF111113)
    val DarkSurfaceElevated = Color(0xFF18181B)
    val DarkOutline = Color(0xFF27272A)
    val DarkOutlineSubtle = Color(0xFF1F1F23)
    val DarkTextPrimary = Color(0xFFFAFAFA)
    val DarkTextSecondary = Color(0xFFA1A1AA)
    val DarkTextMuted = Color(0xFF71717A)

    // OLED Black
    val OledBg = Color(0xFF000000)
    val OledSurface = Color(0xFF09090B)
    val OledSurfaceElevated = Color(0xFF141417)
    val OledOutline = Color(0xFF222225)

    // Daylight (clean white / zinc-100)
    val LightBg = Color(0xFFFFFFFF)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceElevated = Color(0xFFF4F4F5)
    val LightOutline = Color(0xFFE4E4E7)
    val LightTextPrimary = Color(0xFF09090B)
    val LightTextSecondary = Color(0xFF52525B)
}

private val StudioDarkScheme = darkColorScheme(
    primary = Color(0xFFFAFAFA),
    onPrimary = Color(0xFF09090B),
    primaryContainer = Color(0xFF27272A),
    onPrimaryContainer = Color(0xFFFAFAFA),
    secondary = Color(0xFF27272A),
    onSecondary = Color(0xFFFAFAFA),
    secondaryContainer = Color(0xFF18181B),
    onSecondaryContainer = Color(0xFFD4D4D8),
    tertiary = VoxColors.Accent,
    onTertiary = Color(0xFFFFFFFF),
    background = VoxColors.DarkBg,
    onBackground = VoxColors.DarkTextPrimary,
    surface = VoxColors.DarkSurface,
    onSurface = VoxColors.DarkTextPrimary,
    surfaceVariant = VoxColors.DarkSurfaceElevated,
    onSurfaceVariant = VoxColors.DarkTextSecondary,
    outline = VoxColors.DarkOutline,
    outlineVariant = VoxColors.DarkOutlineSubtle,
    error = VoxColors.Crimson,
    onError = Color.White
)

private val OledBlackScheme = StudioDarkScheme.copy(
    background = VoxColors.OledBg,
    surface = VoxColors.OledSurface,
    surfaceVariant = VoxColors.OledSurfaceElevated,
    outline = VoxColors.OledOutline,
    outlineVariant = Color(0xFF1A1A1D)
)

private val DaylightScheme = lightColorScheme(
    primary = Color(0xFF09090B),
    onPrimary = Color(0xFFFAFAFA),
    primaryContainer = Color(0xFFF4F4F5),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFFF4F4F5),
    onSecondary = Color(0xFF18181B),
    secondaryContainer = Color(0xFFE4E4E7),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFFE11D48),
    onTertiary = Color.White,
    background = VoxColors.LightBg,
    onBackground = VoxColors.LightTextPrimary,
    surface = VoxColors.LightSurface,
    onSurface = VoxColors.LightTextPrimary,
    surfaceVariant = VoxColors.LightSurfaceElevated,
    onSurfaceVariant = VoxColors.LightTextSecondary,
    outline = VoxColors.LightOutline,
    outlineVariant = Color(0xFFECECEE),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val VoxShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

private val VoxTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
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
        letterSpacing = 0.sp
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
        shapes = VoxShapes,
        content = content
    )
}
