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
 * Safenest palette, matched to the uploaded design artboards
 * (Main.dc_29 / HomeDark.dc_19 / Login.dc_24): teal primary #0F766E,
 * deep teal #0B4F4A, mint #DDF1EE, orange #F59E0B, on #F4F8F7 (light) /
 * #0C1614 (dark). Type is Inter in the designs; no Inter font file is
 * bundled, so the platform sans is used at the design sizes/weights.
 *
 * Legacy field names are kept (existing screens reference them):
 * [Background] / [SecondaryBackground] / [Card] / [PrimaryText] /
 * [SecondaryText] are the DARK-theme values, the `Light*` fields are the
 * light-theme values. Prefer `MaterialTheme.colorScheme` in new code so
 * both themes work.
 */
object GuardianColors {
    // Brand / semantic (Safenest)
    val Primary = Color(0xFF0F766E)          // teal (design)
    val DeepTeal = Color(0xFF0B4F4A)         // deep teal (design)
    val Mint = Color(0xFFDDF1EE)             // mint container (design)
    val PrimaryBright = Color(0xFF14B8A6)    // teal, dark-theme primary
    val Indigo = Color(0xFFF59E0B)           // orange heart (legacy name)
    val IndigoBright = Color(0xFFFBBF24)
    val Amber = Color(0xFFF59E0B)            // accent
    val SecondaryBlue = IndigoBright         // legacy name
    val DarkNavy = Color(0xFF0C1614)         // deep teal-ink (dark ground)
    val BgLight = Color(0xFFF4F8F7)          // design background
    val Ink = Color(0xFF10211E)
    val Slate = Color(0xFF5B6B67)
    val Border = Color(0xFFDDE7E4)           // card border (design)
    val InputBorder = Color(0xFFC9D8D4)      // unfocused input border (design)
    val Divider = Color(0xFFD5E1DE)          // divider / meter track (design)
    val SuccessBg = Color(0xFFDDF3E6)        // success banner / pill (design)
    val SuccessInk = Color(0xFF166534)       // success banner / pill text (design)
    val DarkSuccessBg = Color(0xFF123B26)    // HomeDark success pill
    val DarkSuccessInk = Color(0xFF6EE7A0)   // HomeDark success pill text
    val DarkBorder = Color(0xFF25352F)
    val DarkCard = Color(0xFF14201E)
    val DarkCardElevated = Color(0xFF1B2A27)

    // Legacy names, remapped to the new palette (dark-theme semantics).
    val Background = DarkNavy
    val SecondaryBackground = DarkCard
    val Card = DarkCardElevated
    val Accent = Indigo
    val SecondaryAccent = PrimaryBright
    val PrimaryText = Color(0xFFFFFFFF)
    /** Secondary text on dark surfaces (light equivalent: [LightSecondaryText]). */
    val SecondaryText = Color(0xFF9DB1AC)  // HomeDark muted
    val Warning = Amber
    val Danger = Color(0xFFDC2626)         // design badge red
    val Success = Color(0xFF16A34A)

    // Light-theme values.
    val LightBackground = BgLight
    val LightCard = Color(0xFFFFFFFF)
    val LightText = Ink
    val LightSecondaryText = Slate
}

/** One spacing scale for every screen (dp). */
object GuardianSpacing {
    val screen = 20.dp
    val cardPadding = 16.dp
    val sectionGap = 16.dp
    val itemGap = 12.dp
    val tightGap = 8.dp
    val buttonHeight = 56.dp
    val rowMinHeight = 56.dp
}

/** One radius scale: buttons/inputs, cards, sheets, pills. */
object GuardianRadius {
    val button = 18.dp
    val input = 16.dp
    val card = 24.dp
    val sheet = 24.dp
    val badge = 20.dp
    val pill = 50.dp
}

private val LightScheme = lightColorScheme(
    primary = GuardianColors.Primary,
    onPrimary = Color.White,
    primaryContainer = GuardianColors.Mint,
    onPrimaryContainer = GuardianColors.DeepTeal,
    secondary = GuardianColors.Indigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEFD1),
    onSecondaryContainer = Color(0xFF7A4A00),
    tertiary = Color(0xFF3730A3),          // design indigo tile
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE4E9FF),
    onTertiaryContainer = Color(0xFF3730A3),
    background = GuardianColors.LightBackground,
    onBackground = GuardianColors.LightText,
    surface = GuardianColors.LightCard,
    onSurface = GuardianColors.LightText,
    surfaceVariant = Color(0xFFE3EEEB),
    onSurfaceVariant = GuardianColors.LightSecondaryText,
    surfaceTint = GuardianColors.Primary,
    inverseSurface = GuardianColors.DarkNavy,
    inverseOnSurface = Color.White,
    inversePrimary = Color(0xFF5EEAD4),
    error = GuardianColors.Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFDE4E7),
    onErrorContainer = Color(0xFFB4233A),
    outline = GuardianColors.InputBorder,
    outlineVariant = GuardianColors.Border,
    scrim = Color(0xFF0C1614)
)

private val DarkScheme = darkColorScheme(
    primary = GuardianColors.PrimaryBright,
    onPrimary = Color(0xFF04201C),
    primaryContainer = Color(0xFF0F3B36),  // HomeDark mint button
    onPrimaryContainer = Color(0xFF7EE8D8),
    secondary = GuardianColors.IndigoBright,
    onSecondary = Color(0xFF451A03),
    secondaryContainer = Color(0xFF7A4A00),
    onSecondaryContainer = Color(0xFFFFEFD1),
    tertiary = Color(0xFFA5B4FC),
    onTertiary = Color(0xFF23275A),
    tertiaryContainer = Color(0xFF23275A),
    onTertiaryContainer = Color(0xFFA5B4FC),
    background = GuardianColors.DarkNavy,
    onBackground = Color(0xFFE8F1EF),
    surface = GuardianColors.DarkCard,
    onSurface = Color(0xFFE8F1EF),
    surfaceVariant = GuardianColors.DarkCardElevated,
    onSurfaceVariant = GuardianColors.SecondaryText,
    surfaceTint = GuardianColors.PrimaryBright,
    inverseSurface = Color(0xFFF4F8F7),
    inverseOnSurface = GuardianColors.Ink,
    inversePrimary = GuardianColors.Primary,
    error = Color(0xFFEF4444),
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF3F1620),
    onErrorContainer = Color(0xFFFCA5B3),
    outline = Color(0xFF33565E),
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
        headlineMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
        headlineSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.25).sp),
        titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 23.sp),
        titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        labelMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
        labelSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp)
    )
}

/** Buttons/inputs 18dp (small), cards 24dp (medium), sheets 24dp (large). */
private val GuardianShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(GuardianRadius.button),
    medium = RoundedCornerShape(GuardianRadius.card),
    large = RoundedCornerShape(GuardianRadius.sheet),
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
