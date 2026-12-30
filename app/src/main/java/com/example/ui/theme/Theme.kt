package com.example.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private fun nexColorScheme() = (if (NexPalette.current.isLight) lightColorScheme() else darkColorScheme()).copy(
    primary = NexCobalt,
    onPrimary = NexObsidian,
    primaryContainer = NexCobaltDim,
    onPrimaryContainer = NexCobaltBright,
    secondary = NexViolet,
    onSecondary = NexObsidian,
    secondaryContainer = NexVioletDim,
    onSecondaryContainer = NexVioletBright,
    tertiary = NexCyan,
    onTertiary = NexObsidian,
    background = NexObsidian,
    onBackground = NexTextPrimary,
    surface = NexSurfaceBase,
    onSurface = NexTextPrimary,
    surfaceVariant = NexSurfaceCard,
    onSurfaceVariant = NexTextSecondary,
    surfaceContainerLowest = NexObsidian,
    surfaceContainerLow = NexSurfaceBase,
    surfaceContainer = NexSurfaceCard,
    surfaceContainerHigh = NexSurfaceElevated,
    surfaceContainerHighest = NexSurfaceHighest,
    outline = NexBorder,
    outlineVariant = NexBorderBright,
    error = NexRose,
    onError = NexObsidian,
    errorContainer = NexRoseDim,
    onErrorContainer = NexRose
)

val NexShapes = Shapes(
    extraSmall = RoundedCornerShape(22.dp),
    small = RoundedCornerShape(22.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NexBuildTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = nexColorScheme(),
        typography = NexTypography,
        shapes = NexShapes,
        content = content
    )
}
