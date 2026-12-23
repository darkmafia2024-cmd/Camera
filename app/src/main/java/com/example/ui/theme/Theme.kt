package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PixelProColorScheme = darkColorScheme(
    primary = PixelAmber,
    onPrimary = CameraBlack,
    primaryContainer = PixelAmberDim,
    onPrimaryContainer = PixelAmber,
    secondary = PixelBlue,
    onSecondary = CameraBlack,
    secondaryContainer = PixelBlueContainer,
    onSecondaryContainer = PixelBlue,
    tertiary = SuccessGreen,
    onTertiary = CameraBlack,
    background = ObsidianBg,
    onBackground = CameraOnDark,
    surface = ObsidianSurface,
    onSurface = CameraOnDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = CameraOnDarkMuted,
    surfaceContainerLowest = CameraBlack,
    surfaceContainerLow = ObsidianBg,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceVariant,
    surfaceContainerHighest = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = RecordRed,
    onError = CameraOnDark
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PixelProCameraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PixelProColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
