package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color(0xFF1A0A02),
    primaryContainer = AccentOrangeContainerDark,
    onPrimaryContainer = Color(0xFFFFD9C2),
    secondary = SuccessGreen,
    onSecondary = Color(0xFF042119),
    secondaryContainer = SuccessContainerDark,
    onSecondaryContainer = Color(0xFFB5F5E3),
    tertiary = BrandOrange,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = TerminalBackground,
    surfaceContainerLow = DarkBackground,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceElevated,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorRedDark,
    onError = Color(0xFF2B070A),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFC9C9)
)

private val LightColorScheme = lightColorScheme(
    primary = BrandOrange,
    onPrimary = Color.White,
    primaryContainer = AccentOrangeContainerLight,
    onPrimaryContainer = Color(0xFF5A1F00),
    secondary = SuccessGreenDark,
    onSecondary = Color.White,
    secondaryContainer = SuccessContainerLight,
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = AccentOrange,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = Color(0xFFDDE3F0),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ErrorRedLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

val MohasinShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

data class ExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val terminalBg: Color,
    val terminalBorder: Color,
    val terminalText: Color,
    val isDark: Boolean
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        success = SuccessGreen,
        successContainer = SuccessContainerDark,
        warning = WarningAmber,
        terminalBg = TerminalBackground,
        terminalBorder = TerminalBorder,
        terminalText = TerminalText,
        isDark = true
    )
}

object MohasinTheme {
    val extended: ExtendedColors
        @Composable get() = LocalExtendedColors.current
}

@Composable
fun MohasinBuilderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        ExtendedColors(
            success = SuccessGreen,
            successContainer = SuccessContainerDark,
            warning = WarningAmber,
            terminalBg = TerminalBackground,
            terminalBorder = TerminalBorder,
            terminalText = TerminalText,
            isDark = true
        )
    } else {
        ExtendedColors(
            success = SuccessGreenDark,
            successContainer = SuccessContainerLight,
            warning = WarningAmberLight,
            terminalBg = TerminalBackground,
            terminalBorder = TerminalBorder,
            terminalText = TerminalText,
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = MohasinShapes,
            content = content
        )
    }
}
