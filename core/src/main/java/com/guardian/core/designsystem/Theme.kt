package com.guardian.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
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

/**
 * Guardian v1.3.0 premium palette.
 *
 * Legacy field names are kept (existing screens reference them):
 * [Background] / [SecondaryBackground] / [Card] / [PrimaryText] /
 * [SecondaryText] are the DARK-theme values, the `Light*` fields are the
 * light-theme values, and [Accent] / [SecondaryAccent] are the brand blues.
 * Prefer `MaterialTheme.colorScheme` in new code so both themes work.
 */
object GuardianColors {
    // Brand / semantic (v1.3.0)
    val Primary = Color(0xFF2563EB)
    val SecondaryBlue = Color(0xFF3B82F6)
    val DarkNavy = Color(0xFF0B1220)
    val BgLight = Color(0xFFF4F7FC)
    val Ink = Color(0xFF111827)
    val Slate = Color(0xFF64748B)
    val Border = Color(0xFFE5EAF2)
    val DarkBorder = Color(0xFF24344F)
    val DarkCard = Color(0xFF131E33)
    val DarkCardElevated = Color(0xFF16233C)

    // Legacy names, remapped to the new palette (dark-theme semantics).
    val Background = DarkNavy
    val SecondaryBackground = DarkCard
    val Card = DarkCardElevated
    val Accent = Primary
    val SecondaryAccent = SecondaryBlue
    val PrimaryText = Color(0xFFFFFFFF)
    /** Secondary text on dark surfaces (light equivalent: [LightSecondaryText]). */
    val SecondaryText = Color(0xFF94A3B8)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
    val Success = Color(0xFF16A34A)

    // Light-theme values.
    val LightBackground = BgLight
    val LightCard = Color(0xFFFFFFFF)
    val LightText = Ink
    val LightSecondaryText = Slate
}

private val LightScheme = lightColorScheme(
    primary = GuardianColors.Primary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = GuardianColors.SecondaryBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EDFD),
    onSecondaryContainer = Color(0xFF1E40AF),
    tertiary = GuardianColors.Success,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF14532D),
    background = GuardianColors.LightBackground,
    onBackground = GuardianColors.LightText,
    surface = GuardianColors.LightCard,
    onSurface = GuardianColors.LightText,
    surfaceVariant = Color(0xFFE8EEF7),
    onSurfaceVariant = GuardianColors.LightSecondaryText,
    surfaceTint = GuardianColors.Primary,
    inverseSurface = GuardianColors.DarkNavy,
    inverseOnSurface = Color.White,
    inversePrimary = Color(0xFF93C5FD),
    error = GuardianColors.Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
    outline = Color(0xFFC7D2E0),
    outlineVariant = GuardianColors.Border,
    scrim = Color(0xFF0B1220)
)

private val DarkScheme = darkColorScheme(
    primary = GuardianColors.SecondaryBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF0B1220),
    secondaryContainer = Color(0xFF1E3A5F),
    onSecondaryContainer = Color(0xFFBFDBFE),
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFDCFCE7),
    background = GuardianColors.DarkNavy,
    onBackground = Color.White,
    surface = GuardianColors.DarkCard,
    onSurface = Color.White,
    surfaceVariant = GuardianColors.DarkCardElevated,
    onSurfaceVariant = GuardianColors.SecondaryText,
    surfaceTint = GuardianColors.SecondaryBlue,
    inverseSurface = Color(0xFFF4F7FC),
    inverseOnSurface = GuardianColors.Ink,
    inversePrimary = GuardianColors.Primary,
    error = GuardianColors.Danger,
    onError = Color.White,
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
    outline = Color(0xFF2E425F),
    outlineVariant = GuardianColors.DarkBorder,
    scrim = Color.Black
)

private fun guardianTypography(): Typography {
    val sans = FontFamily.Default
    return Typography(
        displayLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 57.sp, lineHeight = 64.sp),
        displayMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 45.sp, lineHeight = 52.sp),
        displaySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp),
        headlineLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp),
        headlineMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
        headlineSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
        titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
        titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp)
    )
}

/** Cards 20dp (medium), buttons 14dp (small). */
private val GuardianShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GuardianTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = guardianTypography(),
        shapes = GuardianShapes,
        content = content
    )
}
