package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = CineRed,
    onPrimary = Color.White,
    primaryContainer = CineSurfaceElevated,
    onPrimaryContainer = CineTextPrimary,
    secondary = CineRedBright,
    onSecondary = Color.White,
    background = CineBlack,
    onBackground = CineTextPrimary,
    surface = CineSurface,
    onSurface = CineTextPrimary,
    surfaceVariant = CineSurfaceElevated,
    onSurfaceVariant = CineTextSecondary,
    surfaceContainerLowest = CineBlack,
    surfaceContainerLow = CineSurface,
    surfaceContainer = CineSurfaceElevated,
    surfaceContainerHigh = CineSurfaceHigh,
    surfaceContainerHighest = Color(0xFF333333),
    outline = CineOutline,
    outlineVariant = Color(0xFF2A2A2A),
    error = Color(0xFFFF4E45),
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = CineRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5E5E5),
    onPrimaryContainer = LightTextPrimary,
    secondary = CineRedBright,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightBackground,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceElevated,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD9D9D9),
    outline = LightOutline,
    outlineVariant = Color(0xFFE0E0E0),
    error = Color(0xFFCC0000),
    onError = Color.White,
)

private val CineVaultShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun CineVaultTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CineVaultTypography,
        shapes = CineVaultShapes,
        content = content,
    )
}
