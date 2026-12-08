package com.finora.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Sans = FontFamily.Default

private fun style(size: Int, line: Int, bold: Boolean, tnum: Boolean = false): TextStyle = TextStyle(
    fontFamily = Sans,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = if (tnum) "tnum" else null,
)

private val Display = style(40, 44, bold = true, tnum = true)
private val Headline = style(32, 38, bold = true)
private val Title = style(24, 30, bold = true)
private val Heading = style(19, 28, bold = true)
private val BodyBold = style(16, 24, bold = true)
private val Body = style(16, 24, bold = false)
private val Lead = style(19, 28, bold = false)
private val Caption = style(14, 20, bold = false)

/**
 * GOV.UK-like type scale on the system sans. Two weights only: 400 (Normal) and 700 (Bold).
 * Line heights are in sp so they scale with the user's font size (tested to 200%).
 *
 * Which role for what:
 * | Role                           | Size/line | Weight | Use                                                        |
 * |--------------------------------|-----------|--------|------------------------------------------------------------|
 * | displayLarge                   | 40/44     | 700    | The balance figure (tabular figures). One per screen.      |
 * | displayMedium                  | 32/38     | 700    | Other hero amounts (tabular).                              |
 * | displaySmall                   | 24/30     | 700    | Amounts inside cards (tabular).                            |
 * | headlineLarge / headlineMedium | 32/38     | 700    | Page H1, the question on a QuestionPage, confirmation.     |
 * | headlineSmall / titleLarge     | 24/30     | 700    | Screen title (top bar), sheet and dialog titles.           |
 * | titleMedium                    | 19/28     | 700    | SectionHeading, card titles.                               |
 * | titleSmall                     | 16/24     | 700    | Row titles, emphasised body, SummaryList keys.             |
 * | bodyLarge / bodyMedium         | 16/24     | 400    | Body text. bodyLarge is the default for unstyled Text.     |
 * | [lead]                         | 19/28     | 400    | Intro paragraph under a heading (GOV.UK "lead").           |
 * | bodySmall ([caption])          | 14/20     | 400    | Captions, metadata; colour onSurfaceVariant.               |
 * | labelLarge                     | 16/24     | 700    | Button text.                                               |
 * | labelMedium                    | 14/20     | 700    | Tags, small bold labels.                                   |
 * | labelSmall                     | 14/20     | 400    | Small labels (nav bar).                                    |
 *
 * Never go below 14sp. For any figure that changes or lines up in columns, use [tabular].
 */
val Typography = Typography(
    displayLarge = Display,
    displayMedium = style(32, 38, bold = true, tnum = true),
    displaySmall = style(24, 30, bold = true, tnum = true),
    headlineLarge = Headline,
    headlineMedium = Headline,
    headlineSmall = Title,
    titleLarge = Title,
    titleMedium = Heading,
    titleSmall = BodyBold,
    bodyLarge = Body,
    bodyMedium = Body,
    bodySmall = Caption,
    labelLarge = BodyBold,
    labelMedium = style(14, 20, bold = true),
    labelSmall = Caption,
)

/** GOV.UK "lead" paragraph: 19/28 regular. */
val Typography.lead: TextStyle get() = Lead

/** Caption: 14/20 regular. Use with colorScheme.onSurfaceVariant. */
val Typography.caption: TextStyle get() = Caption

/** Same style with tabular (fixed-width) figures, for amounts that update or align. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")
