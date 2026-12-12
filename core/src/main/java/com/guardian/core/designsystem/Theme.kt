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
import androidx.compose.ui.unit.dp

object GuardianColors {
    val Background = Color(0xFF0B1020)
    val SecondaryBackground = Color(0xFF111827)
    val Card = Color(0xFF172033)
    val Accent = Color(0xFF6C63FF)
    val SecondaryAccent = Color(0xFF00C9A7)
    val PrimaryText = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFFA5B0C2)
    val Warning = Color(0xFFFFB547)
    val Danger = Color(0xFFFF5B6E)
    val Success = Color(0xFF28C98B)

    val LightBackground = Color(0xFFF4F6FB)
    val LightCard = Color(0xFFFFFFFF)
    val LightText = Color(0xFF111827)
    val LightSecondaryText = Color(0xFF5B6B82)
}

private val DarkScheme = darkColorScheme(
    primary = GuardianColors.Accent,
    secondary = GuardianColors.SecondaryAccent,
    background = GuardianColors.Background,
    surface = GuardianColors.SecondaryBackground,
    surfaceVariant = GuardianColors.Card,
    onPrimary = Color.White,
    onSecondary = Color(0xFF06231D),
    onBackground = GuardianColors.PrimaryText,
    onSurface = GuardianColors.PrimaryText,
    onSurfaceVariant = GuardianColors.SecondaryText,
    error = GuardianColors.Danger,
    outline = Color(0xFF2A3550)
)

private val LightScheme = lightColorScheme(
    primary = GuardianColors.Accent,
    secondary = Color(0xFF008F78),
    background = GuardianColors.LightBackground,
    surface = GuardianColors.LightCard,
    surfaceVariant = Color(0xFFE8ECF5),
    onPrimary = Color.White,
    onBackground = GuardianColors.LightText,
    onSurface = GuardianColors.LightText,
    onSurfaceVariant = GuardianColors.LightSecondaryText,
    error = GuardianColors.Danger,
    outline = Color(0xFFC9D2E3)
)

private val GuardianShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun GuardianTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = Typography(),
        shapes = GuardianShapes,
        content = content
    )
}
