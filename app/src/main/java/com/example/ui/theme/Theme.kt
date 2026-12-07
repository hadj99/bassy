package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioAmber,
    onPrimary = ObsidianBg,
    primaryContainer = StudioAmberDim,
    onPrimaryContainer = StudioAmber,
    secondary = AcousticCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = AcousticCyanDim,
    onSecondaryContainer = AcousticCyan,
    tertiary = SignalEmerald,
    error = LimiterCoral,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ConsoleSurface,
    onSurface = TextPrimary,
    surfaceVariant = ModuleSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = ElevatedModule,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun StudioRoomDspTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
