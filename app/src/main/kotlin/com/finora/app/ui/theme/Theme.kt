package com.finora.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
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
 * Palette -> Material3 roles. primary = forest hero; primary/secondary/tertiaryContainer =
 * sage / lilac / sand; surface = canvas; surfaceContainer = surface (cards, sheets);
 * surfaceContainerHigh* = raised (floating nav); surfaceVariant = subdued (fields, tracks).
 */
private fun finoraScheme(p: FinoraPalette, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.brand,
        onPrimary = p.onBrand,
        primaryContainer = p.sage,
        onPrimaryContainer = p.onSage,
        inversePrimary = p.sage,
        secondary = p.textMuted,
        onSecondary = p.background,
        secondaryContainer = p.lilac,
        onSecondaryContainer = p.onLilac,
        tertiary = p.textMuted,
        onTertiary = p.background,
        tertiaryContainer = p.sand,
        onTertiaryContainer = p.onSand,
        background = p.background,
        onBackground = p.text,
        surface = p.background,
        onSurface = p.text,
        surfaceVariant = p.surfaceAlt,
        onSurfaceVariant = p.textMuted,
        surfaceTint = p.background,
        inverseSurface = p.text,
        inverseOnSurface = p.background,
        error = p.red,
        onError = p.card,
        errorContainer = p.redTint,
        onErrorContainer = p.red,
        outline = p.border,
        outlineVariant = p.divider,
        scrim = Color.Black,
        surfaceBright = p.background,
        surfaceContainer = p.card,
        surfaceContainerHigh = p.raised,
        surfaceContainerHighest = p.raised,
        surfaceContainerLow = p.card,
        surfaceContainerLowest = p.card,
        surfaceDim = p.surfacePressed,
    )
}

private val LightColorScheme = finoraScheme(FinoraLightPalette, dark = false)
private val DarkColorScheme = finoraScheme(FinoraDarkPalette, dark = true)

/** Keyboard focus ring colour for the current scheme; provided by [FinoraTheme]. */
val LocalFocusRingColor = androidx.compose.runtime.staticCompositionLocalOf { FinoraLightPalette.focus }

/** App theme. Dynamic colour is deliberately off: the palette is the brand. */
@OptIn(ExperimentalMaterial3Api::class)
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
            window.navigationBarColor = Color.Transparent.toArgb()
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FinoraMaterialShapes,
    ) {
        CompositionLocalProvider(
            LocalReducedMotion provides rememberReducedMotion(),
            // Read by the finoraFocus modifier node, which cannot reach MaterialTheme.
            LocalFocusRingColor provides colorScheme.focus,
            // No stock Material ripples anywhere: feedback is press scale + tonal change.
            LocalRippleConfiguration provides null,
            // Text selection handles and highlight in the brand green, not Material purple.
            LocalTextSelectionColors provides TextSelectionColors(
                handleColor = colorScheme.primary,
                backgroundColor = colorScheme.primary.copy(alpha = 0.22f),
            ),
            content = content,
        )
    }
}
