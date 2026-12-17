package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KinectScanColorScheme = darkColorScheme(
    primary = LaserCyan,
    onPrimary = ObsidianBg,
    primaryContainer = LaserCyanContainer,
    onPrimaryContainer = OnLaserCyanContainer,
    secondary = MintManifold,
    onSecondary = ObsidianBg,
    secondaryContainer = MintManifoldContainer,
    onSecondaryContainer = OnMintManifoldContainer,
    tertiary = AmberOverhang,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberOverhangContainer,
    onTertiaryContainer = OnAmberOverhangContainer,
    error = CoralError,
    onError = ObsidianBg,
    errorContainer = CoralErrorContainer,
    onErrorContainer = OnCoralErrorContainer,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle
)

val KinectScanShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun KinectScanTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = KinectScanColorScheme,
        typography = KinectScanTypography,
        shapes = KinectScanShapes,
        content = content
    )
}
