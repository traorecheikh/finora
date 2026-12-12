package com.finora.app.ui.theme

import com.finora.app.core.compat.Math

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Finora colour tokens: "organic, expressive" contract (DESIGN.md at the repo root, section 3).
 * Warm ivory canvas, deep forest-green hero and primary, muted sage / lilac / sand cards.
 * Dark mode is authored, not inverted.
 *
 * Leonardo method: every colour is placed by its WCAG contrast ratio against what it sits on,
 * keeping the hue and solving lightness in OKLCH, so each step is equal across hues.
 *  - tiles (sage, lilac, sand, tints) vs canvas ... 1.16:1 light, 1.55:1 dark (chroma ≈ 0.04, sand 0.028 in dark)
 *  - ink on its tile ............................... 7.5:1 light, 8.5:1 dark
 *  - status ink (green, red, sun) vs canvas ......... 6.0:1 light, 10:1 dark; ≥ 5:1 on its own tint
 *  - ink tiers vs canvas: text 13 / muted 6.0 / tertiary 4.9 light; 15 / 8.0 / 6.6 dark
 *    (same muted-to-tertiary step, 1.22, in both; dark sits higher only to clear the raised nav)
 *  - border 3.7 light / 4.45 dark (≥ 3 on every surface); divider 1.19 light / 1.62 dark
 *  - hero inset vs hero ............................ 1.3:1; segment thumb vs track 1.23 light / 1.9 dark
 * PaletteContrastTest pins every one of these numbers.
 *
 * Screens never use these values directly: read them through MaterialTheme.colorScheme
 * (roles mapped in Theme.kt) or the ColorScheme extensions at the bottom of this file.
 */
@Immutable
data class FinoraPalette(
    /** Canvas. */
    val background: Color,
    /** Surface: cards, sheets, fields on canvas. */
    val card: Color,
    /** Surface subdued: filled inputs, tracks, chips. */
    val surfaceAlt: Color,
    /** Pressed tone of rows and subdued controls. */
    val surfacePressed: Color,
    /** Surface raised: floating navigation, menus. */
    val raised: Color,
    /** Outline subtle: separators. */
    val divider: Color,
    /** Interactive outline: radio, checkbox, field outlines (3:1). */
    val border: Color,
    /** Text secondary. */
    val textMuted: Color,
    /** Text tertiary. */
    val textTertiary: Color,
    /** Text primary. */
    val text: Color,
    /** Primary / hero. */
    val brand: Color,
    /** On primary. */
    val onBrand: Color,
    /** Secondary content on the hero. */
    val heroMuted: Color,
    val sage: Color,
    val onSage: Color,
    val lilac: Color,
    val onLilac: Color,
    val sand: Color,
    val onSand: Color,
    /** Success (money in). */
    val green: Color,
    val greenTint: Color,
    /** Error (overspending, destructive). */
    val red: Color,
    val redTint: Color,
    /** Warning. */
    val sun: Color,
    val sunTint: Color,
    /** Keyboard focus ring. */
    val focus: Color,
    /** Selected segment of a segmented control: 1.23:1 on its light track, 1.9:1 on the dark canvas. */
    val segmentThumb: Color,
    /** Panel inside the hero ("Disponible aujourd'hui"): the hero's own hue, 1.3:1 from it in both themes. */
    val heroInset: Color,
)

val FinoraLightPalette = FinoraPalette(
    background = Color(0xFFF3F1EB),
    card = Color(0xFFFFFEFA),
    surfaceAlt = Color(0xFFEAE8E0),
    surfacePressed = Color(0xFFE0DED4),
    raised = Color(0xFFFFFFFF),
    divider = Color(0xFFDEDFD5),
    border = Color(0xFF777F72),
    textMuted = Color(0xFF535E53),
    textTertiary = Color(0xFF626B60),
    text = Color(0xFF232A23),
    brand = Color(0xFF253B30),
    onBrand = Color(0xFFFFFFFF),
    heroMuted = Color(0xFFD0DDCE),
    sage = Color(0xFFDDE4C5),
    onSage = Color(0xFF38472D),
    lilac = Color(0xFFEDDAF6),
    onLilac = Color(0xFF503B5D),
    sand = Color(0xFFF1DEC3),
    onSand = Color(0xFF573E1B),
    green = Color(0xFF326546),
    greenTint = Color(0xFFDDE4C5),
    red = Color(0xFFA43238),
    redTint = Color(0xFFFDD8D3),
    sun = Color(0xFF7D5210),
    sunTint = Color(0xFFF1DEC3),
    focus = Color(0xFF426C46),
    segmentThumb = Color(0xFFFFFFFF),
    heroInset = Color(0xFF364D41),
)

val FinoraDarkPalette = FinoraPalette(
    background = Color(0xFF171C19),
    card = Color(0xFF232A25),
    surfaceAlt = Color(0xFF2C342E),
    surfacePressed = Color(0xFF353E37),
    raised = Color(0xFF303A32),
    divider = Color(0xFF364137),
    border = Color(0xFF798575),
    textMuted = Color(0xFFA9B4A7),
    textTertiary = Color(0xFF98A496),
    text = Color(0xFFF2F2E9),
    brand = Color(0xFFC9DCA7),
    onBrand = Color(0xFF203326),
    heroMuted = Color(0xFF384E35),
    sage = Color(0xFF304028),
    onSage = Color(0xFFD8E7C5),
    lilac = Color(0xFF44364F),
    onLilac = Color(0xFFECDCF5),
    sand = Color(0xFF443A2B),
    onSand = Color(0xFFF2DFC0),
    green = Color(0xFF99D3A6),
    greenTint = Color(0xFF304028),
    red = Color(0xFFFDB3AA),
    redTint = Color(0xFF523431),
    sun = Color(0xFFEABF72),
    sunTint = Color(0xFF443A2B),
    focus = Color(0xFFC9DCA7),
    // Dark needs a larger step than light to look the same: 1.9:1 rather than the 1.46 of "raised".
    segmentThumb = Color(0xFF414B43),
    heroInset = Color(0xFFB0C28F),
)

/** A tinted surface and the content colour that sits on it. */
@Immutable
data class FinoraAccent(val container: Color, val content: Color)

private val ColorScheme.isDark: Boolean get() = background.luminance() < 0.5f

/**
 * Interaction states, one rule each. Pressed: 10 % of the content colour composited over the
 * fill (solid, measurable). Disabled: the whole control at [disabled] opacity; WCAG exempts
 * disabled controls from contrast, and the same factor everywhere keeps them reading as one state.
 */
object FinoraAlpha {
    const val pressed = 0.10f
    const val disabled = 0.5f
}

/** The Leonardo palette matching this scheme (light or dark). */
val ColorScheme.palette: FinoraPalette get() = if (isDark) FinoraDarkPalette else FinoraLightPalette

/** Money in / success text and icons. Green: 6.0:1 on the canvas in light, 10:1 in dark. */
val ColorScheme.positive: Color get() = palette.green
/** Money out over budget / danger text and icons. Red: 6.0:1 in light, 10:1 in dark. */
val ColorScheme.negative: Color get() = palette.red
/** Caution text (amber). Use on [warningContainer] or with a word, never alone. */
val ColorScheme.warning: Color get() = palette.sun
/** Background behind caution banners. */
val ColorScheme.warningContainer: Color get() = palette.sunTint
/** Background behind positive tags and banners. */
val ColorScheme.positiveContainer: Color get() = palette.greenTint
/** Background behind negative tags, banners and error summaries. */
val ColorScheme.negativeContainer: Color get() = palette.redTint
/** Keyboard focus ring. */
val ColorScheme.focus: Color get() = palette.focus
/** Content on [focus]. */
val ColorScheme.onFocus: Color get() = palette.onBrand
/** Surface: cards, sheets and fields sitting on the canvas. */
val ColorScheme.card: Color get() = palette.card
/** Sage, lilac and sand surfaces with their content colours: category and hierarchy, never status. */
val ColorScheme.accents: List<FinoraAccent>
    get() = palette.let { listOf(FinoraAccent(it.sage, it.onSage), FinoraAccent(it.lilac, it.onLilac), FinoraAccent(it.sand, it.onSand)) }
/** The [index]-th accent (sage, lilac, sand), rotating. */
fun ColorScheme.accent(index: Int): FinoraAccent = accents[Math.floorMod(index, 3)]
/** Sage surface pair. */
val ColorScheme.sage: FinoraAccent get() = accents[0]
/** Lilac surface pair. */
val ColorScheme.lilac: FinoraAccent get() = accents[1]
/** Sand surface pair. */
val ColorScheme.sand: FinoraAccent get() = accents[2]
/** Secondary text and icons on the hero (primary) surface. */
val ColorScheme.heroMuted: Color get() = palette.heroMuted
/** Shadow colour of floating surfaces: the ink at low opacity (shadows are not text). */
val ColorScheme.shadowTint: Color get() = if (isDark) Color.Black.copy(alpha = 0.4f) else palette.text.copy(alpha = 0.14f)
/** Panel inside the hero. */
val ColorScheme.heroInset: Color get() = palette.heroInset
/** Selected segment of [com.finora.app.core.ui.FinoraSegmented]. */
val ColorScheme.segmentThumb: Color get() = palette.segmentThumb
/** Floating navigation and menus. */
val ColorScheme.raised: Color get() = palette.raised
/** Tertiary text. */
val ColorScheme.textTertiary: Color get() = palette.textTertiary
/** Decorative separators (same as outlineVariant). */
val ColorScheme.divider: Color get() = palette.divider
/** Pressed state for rows and secondary buttons. */
val ColorScheme.surfacePressed: Color get() = palette.surfacePressed
