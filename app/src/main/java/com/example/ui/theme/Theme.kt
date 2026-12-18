package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val UltronDarkColorScheme = darkColorScheme(
    primary = UltronCrimson,
    onPrimary = UltronObsidian,
    primaryContainer = UltronCrimsonDim,
    onPrimaryContainer = UltronRoseGlow,
    secondary = UltronCyan,
    onSecondary = UltronObsidian,
    secondaryContainer = UltronCyanDim,
    onSecondaryContainer = UltronCyan,
    tertiary = UltronEmerald,
    onTertiary = UltronObsidian,
    background = UltronObsidian,
    onBackground = UltronTextPrimary,
    surface = UltronSurface,
    onSurface = UltronTextPrimary,
    surfaceVariant = UltronSurfaceVariant,
    onSurfaceVariant = UltronTextSecondary,
    surfaceContainerHigh = UltronSurfaceHigh,
    outline = UltronOutline,
    outlineVariant = UltronOutlineSubtle,
    error = UltronCrimson,
    onError = UltronObsidian
)

private val UltronShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun UltronTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UltronDarkColorScheme,
        typography = UltronTypography,
        shapes = UltronShapes,
        content = content
    )
}
