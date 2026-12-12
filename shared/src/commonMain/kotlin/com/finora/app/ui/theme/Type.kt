package com.finora.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.runtime.Composable
import com.finora.app.resources.Res
import com.finora.app.resources.manrope_400
import com.finora.app.resources.manrope_500
import com.finora.app.resources.manrope_600
import com.finora.app.resources.manrope_650
import com.finora.app.resources.manrope_700
import com.finora.app.resources.manrope_800
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Manrope (SIL OFL 1.1, licence in assets/licenses/manrope-OFL.txt). Static instances of the
 * variable font, one per weight used (fontTools varLib.instancer): multiplatform font resources
 * cannot select a variable-font axis, and the variable file's default instance is 200.
 */
@Composable
private fun manrope(weight: Int) = org.jetbrains.compose.resources.Font(
    when (weight) {
        400 -> Res.font.manrope_400
        500 -> Res.font.manrope_500
        600 -> Res.font.manrope_600
        650 -> Res.font.manrope_650
        700 -> Res.font.manrope_700
        else -> Res.font.manrope_800
    },
    weight = FontWeight(weight),
)

/** Manrope family; a composable because multiplatform font resources load asynchronously on the web. */
@Composable
fun finoraFontFamily(): FontFamily = FontFamily(
    manrope(400), manrope(500), manrope(600), manrope(650), manrope(700), manrope(800),
)

/** The type scale below with its font family set (done once in FinoraTheme). */
fun Typography.withFontFamily(family: FontFamily): Typography = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

private fun style(
    size: Int,
    line: Int,
    weight: Int,
    tracking: Float = 0f,
    tnum: Boolean = false,
): TextStyle = TextStyle(
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = if (tnum) "tnum" else null,
)

private val Lead = style(17, 25, 500)
private val Caption = style(13, 18, 400)

/**
 * Editorial type scale (DESIGN.md section 4) in Manrope. Sizes and line heights in sp so they scale with the
 * user's font size; let titles wrap, never fix heights.
 *
 * | Role                      | Size/line | Weight | Tracking | Use                                   |
 * |---------------------------|-----------|--------|----------|---------------------------------------|
 * | displayLarge              | 48/54     | 700    | -1.5     | Hero number (balance). One per screen.|
 * | displayMedium             | 36/42     | 700    | -1.0     | Other big amounts (tabular).          |
 * | displaySmall              | 26/32     | 700    | -0.5     | Amounts in cards (tabular).           |
 * | headlineLarge/Medium      | 36/42     | 700    | -1.0     | Screen title, question, confirmation. |
 * | headlineSmall / titleLarge| 26/32     | 700    | -0.5     | Large section, sheet and dialog title.|
 * | titleMedium               | 20/26     | 650    | -0.2     | Section heading, card title.          |
 * | titleSmall                | 17/25     | 600    | 0        | Row title, emphasised body.           |
 * | bodyLarge                 | 17/25     | 400    | 0        | Body large (default Text style).      |
 * | bodyMedium                | 15/22     | 400    | 0        | Body.                                 |
 * | [lead]                    | 17/25     | 500    | 0        | Intro paragraph under a title.        |
 * | bodySmall ([caption])     | 13/18     | 400    | 0        | Metadata; colour onSurfaceVariant.    |
 * | labelLarge                | 16/22     | 600    | 0        | Buttons.                              |
 * | labelMedium               | 13/18     | 500    | 0        | Labels, tags, nav labels.             |
 * | labelSmall                | 12/17     | 500    | 0.1      | Captions.                             |
 *
 * Amounts that update or align use [tabular].
 */
val Typography = Typography(
    displayLarge = style(48, 54, 700, -1.5f, tnum = true),
    displayMedium = style(36, 42, 700, -1.0f, tnum = true),
    displaySmall = style(26, 32, 700, -0.5f, tnum = true),
    headlineLarge = style(36, 42, 700, -1.0f),
    headlineMedium = style(36, 42, 700, -1.0f),
    headlineSmall = style(26, 32, 700, -0.5f),
    titleLarge = style(26, 32, 700, -0.5f),
    titleMedium = style(20, 26, 650, -0.2f),
    titleSmall = style(17, 25, 600),
    bodyLarge = style(17, 25, 400),
    bodyMedium = style(15, 22, 400),
    bodySmall = Caption,
    labelLarge = style(16, 22, 600),
    labelMedium = style(13, 18, 500),
    labelSmall = style(12, 17, 500, 0.1f),
)

/** Lead paragraph: 17/25 medium. */
val Typography.lead: TextStyle get() = Lead.copy(fontFamily = bodyLarge.fontFamily)

/** Caption: 13/18 regular. Use with colorScheme.onSurfaceVariant. */
val Typography.caption: TextStyle get() = Caption.copy(fontFamily = bodySmall.fontFamily)

/** Same style with tabular (fixed-width) figures, for amounts that update or align. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")
