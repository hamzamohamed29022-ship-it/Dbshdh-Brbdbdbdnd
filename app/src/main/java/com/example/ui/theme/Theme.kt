package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderBlend = androidx.compose.ui.graphics.Color(0xFF28352E)

private val HypertrophyDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = OnEmeraldDark,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = VoltMint,
    secondary = VoltMint,
    onSecondary = OnEmeraldDark,
    secondaryContainer = GraphiteElevated,
    onSecondaryContainer = InkPrimary,
    tertiary = StatusCyan,
    onTertiary = ObsidianBg,
    tertiaryContainer = StatusCyanDim,
    onTertiaryContainer = StatusCyan,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = GraphiteSurface,
    onSurface = InkPrimary,
    surfaceVariant = GraphiteElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = GraphiteElevated,
    surfaceContainerHigh = GraphiteHighest,
    surfaceContainerHighest = ColorBorderBlend,
    outline = HairlineBorder,
    outlineVariant = HairlineSubtle,
    error = StatusCoral,
    onError = InkPrimary,
    errorContainer = StatusCoralDim,
    onErrorContainer = StatusCoral
)

private val CoachShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HypertrophyCoachTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HypertrophyDarkColorScheme,
        typography = CoachTypography,
        shapes = CoachShapes,
        content = content
    )
}
