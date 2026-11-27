package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NeutralDarkColorScheme = darkColorScheme(
    primary = HeroCyan,
    onPrimary = HeroObsidian,
    primaryContainer = HeroCyanDim,
    onPrimaryContainer = HeroTextPrimary,
    secondary = HeroTextSecondary,
    onSecondary = HeroObsidian,
    secondaryContainer = HeroSurfaceHighest,
    onSecondaryContainer = HeroTextPrimary,
    tertiary = HeroTextMuted,
    onTertiary = HeroObsidian,
    tertiaryContainer = HeroSurfaceElevated,
    onTertiaryContainer = HeroTextPrimary,
    background = HeroObsidian,
    onBackground = HeroTextPrimary,
    surface = HeroSurface,
    onSurface = HeroTextPrimary,
    surfaceVariant = HeroSurfaceElevated,
    onSurfaceVariant = HeroTextSecondary,
    surfaceContainerLowest = HeroObsidian,
    surfaceContainerLow = HeroSurface,
    surfaceContainer = HeroSurfaceElevated,
    surfaceContainerHigh = HeroSurfaceHighest,
    outline = HeroBorder,
    outlineVariant = HeroBorderBright,
    error = HeroRose,
    onError = HeroObsidian,
    errorContainer = HeroRoseDim,
    onErrorContainer = HeroTextPrimary
)

private val NeutralLightColorScheme = lightColorScheme(
    primary = HeroLightCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5EAF0),
    onPrimaryContainer = Color(0xFF1F2D3D),
    secondary = HeroLightTextMuted,
    onSecondary = Color.White,
    secondaryContainer = HeroLightSurfaceAlt,
    onSecondaryContainer = HeroLightText,
    tertiary = HeroLightTextMuted,
    onTertiary = Color.White,
    background = HeroLightBg,
    onBackground = HeroLightText,
    surface = HeroLightSurface,
    onSurface = HeroLightText,
    surfaceVariant = HeroLightSurfaceAlt,
    onSurfaceVariant = HeroLightTextMuted,
    outline = HeroLightBorder,
    outlineVariant = Color(0xFFC5CBD6),
    error = Color(0xFFB44C4C),
    onError = Color.White
)

val MinimalShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

@Composable
fun AsmStudioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NeutralDarkColorScheme else NeutralLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = MinimalShapes,
        content = content
    )
}
