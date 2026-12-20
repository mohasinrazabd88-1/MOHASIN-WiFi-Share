package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AppLightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyContainer,
    onPrimaryContainer = OnNavyContainer,
    secondary = BrownAccent,
    onSecondary = Color.White,
    secondaryContainer = BrownContainer,
    onSecondaryContainer = OnBrownContainer,
    tertiary = BrownAccentSoft,
    onTertiary = Color.White,
    background = BlushBackground,
    onBackground = TextPrimary,
    surface = CardWhite,
    onSurface = TextPrimary,
    surfaceVariant = CardSoftGray,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = CardSoftGray,
    surfaceContainer = BlushSurfaceVariant,
    outline = CardBorder,
    outlineVariant = CardBorder,
    error = StatusErrorRed,
    onError = Color.White,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusErrorRed,
)

private val AppDarkColorScheme = darkColorScheme(
    primary = DarkNavyPrimary,
    onPrimary = NavyPrimaryDark,
    primaryContainer = NavyPrimary,
    onPrimaryContainer = Color.White,
    secondary = DarkBrownAccent,
    onSecondary = OnBrownContainer,
    secondaryContainer = DarkBlushTint,
    onSecondaryContainer = DarkBrownAccent,
    tertiary = BrownAccentSoft,
    onTertiary = Color.White,
    background = DarkNavySurface,
    onBackground = DarkTextPrimary,
    surface = DarkCardSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCardSurface,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkNavySurface,
    surfaceContainerLow = DarkCardSurface,
    surfaceContainer = DarkBlushTint,
    outline = DarkCardBorder,
    outlineVariant = DarkCardBorder,
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF4A1F1E),
    onErrorContainer = Color(0xFFF2B8B5),
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MohasinWiFiShareTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Keep intentional navy + blush + brown branding instead of overriding with wallpaper dynamic color
    val colorScheme = if (darkTheme) AppDarkColorScheme else AppLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
