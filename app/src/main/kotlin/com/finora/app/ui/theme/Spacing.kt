package com.finora.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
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
    /** Between [s] and [m]: row vertical padding, icon-to-text gaps, compact panels. */
    val sm: Dp = 12.dp
    val m: Dp = 16.dp
    val l: Dp = 24.dp
    val xl: Dp = 32.dp
    val xxl: Dp = 48.dp
    /** Default horizontal screen gutter (DESIGN.md: 20, 16 on very narrow screens). */
    val gutter: Dp = 20.dp
    /** Card internal padding. */
    val card: Dp = 20.dp
    /** Gap between sections. */
    val section: Dp = 32.dp

    /** Minimum touch target (WCAG 2.5.5 / Material). Use with heightIn/sizeIn, never fixed height. */
    val minTouch: Dp = 48.dp
}

/** Border widths. Fields have no outline at rest; 2dp ring while editing. */
object FinoraBorder {
    /** Field ring while editing, and radio/checkbox outlines. */
    val input: Dp = 2.dp
    /** Keyboard focus ring (focus-visible only). */
    val focus: Dp = 2.dp
    /** Gap between an element and its keyboard focus ring. */
    val focusOffset: Dp = 2.dp
    /** Accent bars (InsetText, nav indicator). */
    val bar: Dp = 4.dp
}

/** Corner radii (DESIGN.md section 5). */
object FinoraRadius {
    /** Checkbox box. */
    val xs: Dp = 7.dp
    /** Small tag, thumbnail, icon tile. */
    val s: Dp = 12.dp
    /** Inputs and compact controls. */
    val field: Dp = 18.dp
    /** Standard card. */
    val card: Dp = 24.dp
    /** Hero / large card. */
    val hero: Dp = 32.dp
    /** Sheet top corners and the floating bar. */
    val sheet: Dp = 32.dp
    /** Dialogs and 56dp pill controls (half their height). */
    val dialog: Dp = 28.dp
}

object FinoraShapes {
    /** Inputs, compact controls, pressed row highlight. */
    val small: Shape = RoundedCornerShape(FinoraRadius.field)
    /** Tags, thumbnails, icon tiles. */
    val tag: Shape = RoundedCornerShape(FinoraRadius.s)
    /** Standard cards, grouped sections, error summary. */
    val card: Shape = RoundedCornerShape(FinoraRadius.card)
    /** Hero card, confirmation panel. */
    val hero: Shape = RoundedCornerShape(FinoraRadius.hero)
    /** Buttons, search fields, floating bar, nav active capsule. */
    val pill: Shape = RoundedCornerShape(percent = 50)
    /** Kept for compatibility: rounded like a field. */
    val none: Shape = RoundedCornerShape(FinoraRadius.field)
    /** Bottom sheets: 32dp top corners. */
    val sheet: Shape = RoundedCornerShape(topStart = FinoraRadius.sheet, topEnd = FinoraRadius.sheet)
    /** Dialogs. */
    val dialog: Shape = RoundedCornerShape(FinoraRadius.dialog)
}

/** Material shape roles mapped to the above so stock components follow the system. */
internal val FinoraMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(FinoraRadius.s),
    small = RoundedCornerShape(FinoraRadius.field),
    medium = RoundedCornerShape(FinoraRadius.card),
    large = RoundedCornerShape(FinoraRadius.card),
    extraLarge = RoundedCornerShape(FinoraRadius.hero),
)
