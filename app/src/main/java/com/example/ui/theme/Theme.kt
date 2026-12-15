package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CricPlayDarkColorScheme = darkColorScheme(
    primary = FreshLime,
    onPrimary = OnLimeDark,
    primaryContainer = LimeContainer,
    onPrimaryContainer = FreshLime,
    secondary = MintGlow,
    onSecondary = OnLimeDark,
    secondaryContainer = MintContainer,
    onSecondaryContainer = MintGlow,
    tertiary = WarmGold,
    onTertiary = OnLimeDark,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepPitchSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedPitchSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepPitchSurface,
    surfaceContainer = ElevatedPitchSurface,
    surfaceContainerHigh = HighPitchSurface,
    outline = OutlinePitch,
    outlineVariant = OutlinePitch,
    error = LiveCrimson,
    onError = TextPrimary,
    errorContainer = LiveCrimsonContainer,
    onErrorContainer = LiveCrimson
)

val CricPlayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CricPlayTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CricPlayDarkColorScheme,
        typography = Typography,
        shapes = CricPlayShapes,
        content = content
    )
}
