package com.finora.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing on a 4dp base. Use these instead of raw dp for padding and gaps.
 * Screen side padding = [m]; gap between form groups = [l]; heading to content = [s].
 */
object FinoraSpacing {
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 16.dp
    val l: Dp = 24.dp
    val xl: Dp = 32.dp
    val xxl: Dp = 48.dp

    /** Minimum touch target (WCAG 2.5.5 / Material). Use with heightIn/sizeIn, never fixed height. */
    val minTouch: Dp = 48.dp
}

/** Border widths. Inputs 2dp in the border colour; focus outline 3dp yellow. */
object FinoraBorder {
    val input: Dp = 2.dp
    val focus: Dp = 3.dp
    /** Ink underline drawn under a focused control (GOV.UK focus style). */
    val focusUnderline: Dp = 4.dp
    /** Left bar of an error form group and of InsetText. */
    val bar: Dp = 4.dp
}

/** GOV.UK is square-ish: small radius for controls, none for full-width rows. */
object FinoraShapes {
    /** Inputs, buttons, cards, tags. */
    val small: Shape = RoundedCornerShape(4.dp)
    /** Full-width rows and list items. */
    val none: Shape = RectangleShape
    /** Bottom sheets: 12dp top corners. */
    val sheet: Shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    /** Dialogs. */
    val dialog: Shape = RoundedCornerShape(12.dp)
}

/** Material shape roles mapped to the above so stock components follow the system. */
internal val FinoraMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(12.dp),
)
