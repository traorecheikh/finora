package com.finora.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Leonardo tokens -> Material3 roles. Neutral everywhere: primary is ink (black buttons with
 * white text in light, white buttons with near-black text in dark); secondary and tertiary
 * are neutral too. Colour appears only through error (red) and the positive/negative extensions.
 */
private fun finoraScheme(p: FinoraPalette, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.ink,
        onPrimary = p.background,
        primaryContainer = p.surfaceAlt,
        onPrimaryContainer = p.text,
        inversePrimary = p.background,
        secondary = p.textMuted,
        onSecondary = p.background,
        secondaryContainer = p.surfacePressed,
        onSecondaryContainer = p.text,
        tertiary = p.textMuted,
        onTertiary = p.background,
        tertiaryContainer = p.surfaceAlt,
        onTertiaryContainer = p.text,
        background = p.background,
        onBackground = p.text,
        surface = p.background,
        onSurface = p.text,
        surfaceVariant = p.surfaceAlt,
        onSurfaceVariant = p.textMuted,
        surfaceTint = p.background,
        inverseSurface = p.ink,
        inverseOnSurface = p.background,
        error = p.red,
        onError = p.background,
        errorContainer = p.redTint,
        onErrorContainer = p.red,
        outline = p.border,
        outlineVariant = p.divider,
        scrim = Color.Black,
        surfaceBright = p.background,
        surfaceContainer = p.surfaceAlt,
        surfaceContainerHigh = p.surfaceAlt,
        surfaceContainerHighest = p.surfaceAlt,
        surfaceContainerLow = p.surfaceAlt,
        surfaceContainerLowest = p.surfaceAlt,
        surfaceDim = p.surfacePressed,
    )
}

private val LightColorScheme = finoraScheme(FinoraLightPalette, dark = false)
private val DarkColorScheme = finoraScheme(FinoraDarkPalette, dark = true)

/** App theme. Dynamic colour is deliberately off: the palette is the brand. */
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
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalReducedMotion provides rememberReducedMotion()) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FinoraMaterialShapes,
            content = content
        )
    }
}
