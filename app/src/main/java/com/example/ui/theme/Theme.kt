package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val InfinityDarkColorScheme = darkColorScheme(
    primary = InfinityPrimary,
    onPrimary = InfinityTextPrimary,
    primaryContainer = InfinityPrimaryMuted,
    onPrimaryContainer = InfinityTextPrimary,
    secondary = InfinitySecondary,
    onSecondary = InfinityTextPrimary,
    secondaryContainer = InfinitySurfaceElevated,
    onSecondaryContainer = InfinityTextPrimary,
    tertiary = KaliBlue,
    onTertiary = InfinityTextPrimary,
    background = InfinityBackground,
    onBackground = InfinityTextPrimary,
    surface = InfinitySurface,
    onSurface = InfinityTextPrimary,
    surfaceVariant = InfinitySurfaceElevated,
    onSurfaceVariant = InfinityTextSecondary,
    outline = InfinitySurfaceBorder,
    outlineVariant = InfinitySurfaceBorder,
    error = InfinityError,
    onError = Color.White,
)

private val InfinityLightColorScheme = lightColorScheme(
    primary = InfinityPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE2FF),
    onPrimaryContainer = Color(0xFF280066),
    secondary = InfinitySecondary,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    tertiary = KaliBlue,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = InfinityError,
    onError = Color.White,
)

val InfinityShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

object InfinityDimens {
    val ScreenPadding = 16.dp
    val ComponentGap = 12.dp
    val CardPadding = 12.dp
    val SectionGap = 20.dp
    val CornerSmall = 8.dp
    val CornerMedium = 12.dp
    val CornerLarge = 16.dp
}

@Composable
fun InfinityTerminalTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) InfinityDarkColorScheme else InfinityLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = InfinityShapes,
        content = content,
    )
}
