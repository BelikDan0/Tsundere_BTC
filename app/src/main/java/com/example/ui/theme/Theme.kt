package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TerminalDarkColorScheme = darkColorScheme(
    primary = BybitAmber,
    onPrimary = TerminalBg,
    primaryContainer = BybitAmberContainer,
    onPrimaryContainer = BybitAmberLight,
    secondary = BullEmerald,
    onSecondary = TerminalBg,
    secondaryContainer = BullEmeraldContainer,
    onSecondaryContainer = BullEmerald,
    tertiary = BearCoral,
    onTertiary = TextPrimary,
    tertiaryContainer = BearCoralContainer,
    onTertiaryContainer = BearCoral,
    background = TerminalBg,
    onBackground = TextPrimary,
    surface = TerminalSurface,
    onSurface = TextPrimary,
    surfaceVariant = TerminalSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = TerminalBg,
    surfaceContainerLow = TerminalSurface,
    surfaceContainer = TerminalSurfaceElevated,
    surfaceContainerHigh = TerminalSurfaceHighest,
    outline = TerminalBorder,
    outlineVariant = TerminalGridLine,
    error = BearCoral,
    onError = TextPrimary,
    errorContainer = BearCoralContainer,
    onErrorContainer = BearCoral
)

// Tight, crisp terminal corner geometry (no fluffy oversized radii)
val TerminalShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

@Composable
fun BtcPulseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TerminalDarkColorScheme,
        typography = Typography,
        shapes = TerminalShapes,
        content = content
    )
}
