package com.cinedrop.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CineDropDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = ElectricVioletContainer,
    onPrimaryContainer = SoftViolet,
    secondary = SoftViolet,
    onSecondary = AmoledBlack,
    secondaryContainer = Color(0xFF1B1530),
    onSecondaryContainer = NeonViolet,
    tertiary = AmberCoral,
    onTertiary = Color.White,
    background = AmoledBlack,
    onBackground = TextPrimary,
    surface = AmoledSurface,
    onSurface = TextPrimary,
    surfaceVariant = AmoledElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledElevated,
    surfaceContainerHigh = Color(0xFF1C1C2B),
    outline = AmoledCardBorder,
    outlineVariant = Color(0xFF1A1828),
    error = LiveCrimson,
    onError = Color.White
)

private val CineDropShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CineDropTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CineDropDarkColorScheme,
        typography = Typography,
        shapes = CineDropShapes,
        content = content
    )
}
