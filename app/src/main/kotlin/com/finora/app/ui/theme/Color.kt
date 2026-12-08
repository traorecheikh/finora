package com.finora.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Brand. FinoraBlue is the light-theme primary; for text and icons use
// MaterialTheme.colorScheme.primary, which stays readable in dark mode.
val FinoraBlue = Color(0xFF0F172A) // Slate 900
val FinoraPurple = Color(0xFF8B5CF6) // Violet 500

// Semantic constants, light-theme shades that pass 4.5:1 on white (700).
// Prefer the theme-aware ColorScheme.positive / negative / warning below.
val FinoraGreen = Color(0xFF047857)  // Emerald 700
val FinoraRed = Color(0xFFBE123C)    // Rose 700
val FinoraOrange = Color(0xFFC2410C) // Orange 700

// Dark-theme shades (400), 5:1 or more on Slate 800/950.
val FinoraGreenDark = Color(0xFF34D399)
val FinoraRedDark = Color(0xFFFB7185)
val FinoraOrangeDark = Color(0xFFFB923C)

// Light Theme
val LightBackground = Color(0xFFF8FAFC) // Slate 50
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569) // Slate 600 (7:1 on white)

// Dark Theme
val DarkBackground = Color(0xFF020617) // Slate 950
val DarkSurface = Color(0xFF1E293B)    // Slate 800
val DarkOnSurface = Color(0xFFF8FAFC)
val DarkOnSurfaceVariant = Color(0xFFCBD5E1) // Slate 300 (9:1 on Slate 800)
val DarkPrimary = Color(0xFFE2E8F0)          // Slate 200

// Semantic Colors (light constants, kept for existing callers)
val Positive = FinoraGreen
val Negative = FinoraRed
val Warning = FinoraOrange

private val ColorScheme.isDark: Boolean get() = background.luminance() < 0.5f

/** Income / success text and icons, readable in both themes. */
val ColorScheme.positive: Color get() = if (isDark) FinoraGreenDark else FinoraGreen
/** Expense / danger text and icons, readable in both themes. */
val ColorScheme.negative: Color get() = if (isDark) FinoraRedDark else FinoraRed
/** Warning text and icons, readable in both themes. */
val ColorScheme.warning: Color get() = if (isDark) FinoraOrangeDark else FinoraOrange
