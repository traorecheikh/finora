package com.finora.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = FinoraBlue,
    primaryContainer = Color(0xFF334155),
    onPrimaryContainer = DarkOnSurface,
    secondary = FinoraGreenDark,
    onSecondary = FinoraBlue,
    tertiary = FinoraOrangeDark,
    background = DarkBackground,
    surface = DarkSurface,
    onBackground = DarkOnSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = Color(0xFF334155), // Slate 700
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = Color(0xFF64748B),
    error = FinoraRedDark,
    onError = FinoraBlue,
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFFE4E6)
)

private val LightColorScheme = lightColorScheme(
    primary = FinoraBlue,
    onPrimary = Color.White,
    primaryContainer = FinoraPurple.copy(alpha = 0.1f),
    onPrimaryContainer = FinoraPurple,
    secondary = FinoraGreen,
    onSecondary = Color.White,
    tertiary = FinoraOrange,
    background = LightBackground,
    surface = LightSurface,
    onBackground = LightOnSurface,
    onSurface = LightOnSurface,
    surfaceVariant = Color(0xFFF1F5F9), // Slate 100
    onSurfaceVariant = LightOnSurfaceVariant,
    error = FinoraRed,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337)
)

@Composable
fun FinoraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
