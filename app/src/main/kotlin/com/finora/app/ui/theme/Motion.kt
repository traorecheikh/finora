package com.finora.app.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry

/*
 * Motion rules (Emil Kowalski's design-engineering principles, translated to Compose)
 *
 * 1. Should it animate at all? Frequency decides.
 *    - Done dozens of times a day -> NO animation: bottom-tab switches, list items inserted
 *      while typing or filtering, amount digits as they are typed, search results.
 *      Pass EnterTransition.None / ExitTransition.None for tab routes in the NavGraph.
 *    - Occasional (sheets, dialogs, pushing a detail page, Details disclosure) -> standard.
 *    - Rare (confirmation panel, onboarding) -> may add a little delight.
 * 2. Every animation has a purpose: feedback (press), spatial continuity (page push),
 *    or avoiding a jarring change (disclosure). "Looks cool" is not a purpose.
 * 3. Easing: entering/exiting -> FinoraEasing.Out. Moving on screen -> InOut.
 *    Sheets/drawers -> Drawer. Never ease-in (feels sluggish).
 * 4. Duration: UI < 300 ms. Press 120, small 180, page 250 (exit 200), sheet 320 / 220.
 *    Exit is always faster than enter.
 * 5. Never animate from scale 0: start at 0.95 + alpha 0.
 * 6. Only animate transform (graphicsLayer) and alpha. Do not animate padding/size,
 *    except the Details disclosure (expandVertically, short, ease-out).
 * 7. Reduced motion: when the system animator scale is 0, [LocalReducedMotion] is true.
 *    Remove movement (slide/scale); keep short fades (150 ms). Every helper here obeys it.
 */

/** Custom curves. The built-in ones are too weak. */
object FinoraEasing {
    /** Strong ease-out: anything entering, exiting, or responding to a press. */
    val Out: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    /** Strong ease-in-out: elements moving or morphing while on screen. */
    val InOut: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
    /** iOS-like drawer curve: bottom sheets and drawers. */
    val Drawer: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
}

/** Durations in milliseconds. */
object FinoraDuration {
    const val PRESS = 100
    const val SMALL = 180
    const val SHEET_ENTER = 320
    const val SHEET_EXIT = 220
    const val PAGE = 250
    const val PAGE_EXIT = 200
    /** Fade kept when reduced motion is on. */
    const val REDUCED_FADE = 150
}

/** True when the user turned animations off (Settings > Accessibility > Remove animations). */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Reads Settings.Global.ANIMATOR_DURATION_SCALE and follows changes. 0 -> reduced motion.
 * Called once in FinoraTheme; screens read [LocalReducedMotion].
 */
@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val resolver = LocalContext.current.applicationContext.contentResolver
    fun read(): Boolean = runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    var reduced by remember { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = read()
            }
        }
        runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
            )
        }
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

/** Tween with the Finora ease-out. Returns snap() when [reduced] and [moves] is true. */
fun <T> finoraTween(
    durationMillis: Int = FinoraDuration.SMALL,
    easing: Easing = FinoraEasing.Out,
    reduced: Boolean = false,
    moves: Boolean = true,
): FiniteAnimationSpec<T> = if (reduced && moves) snap() else tween(durationMillis, easing = easing)

/**
 * Press feedback: scales to [pressedScale] while pressed (120 ms ease-out), back on release.
 * Put it on the same element whose clickable uses [interactionSource]. Disabled under
 * reduced motion (pair it with a pressed colour so feedback never disappears).
 * Pass 0.98f for full-width rows, 0.97f (default) for buttons and cards.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f, // 0.98 for large surfaces
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val target = if (enabled && pressed && !reduced) pressedScale else 1f
    // Press down: quick ease-out. Release: spring (damping ~0.8, stiffness ~450), no bounce.
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = if (target < 1f) {
            tween(FinoraDuration.PRESS, easing = FinoraEasing.Out)
        } else {
            androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 450f)
        },
        label = "pressScale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Popover / panel entrance: fade + scale from 0.95 (never 0). Fade only when reduced. */
fun finoraEnter(reduced: Boolean = false): EnterTransition {
    val fade = fadeIn(tween(if (reduced) FinoraDuration.REDUCED_FADE else FinoraDuration.SMALL, easing = FinoraEasing.Out))
    return if (reduced) fade else fade + scaleIn(tween(FinoraDuration.SMALL, easing = FinoraEasing.Out), initialScale = 0.95f)
}

/** Exit counterpart of [finoraEnter], faster than the entrance. */
fun finoraExit(reduced: Boolean = false): ExitTransition {
    val fade = fadeOut(tween(if (reduced) FinoraDuration.REDUCED_FADE else 140, easing = FinoraEasing.Out))
    return if (reduced) fade else fade + scaleOut(tween(140, easing = FinoraEasing.Out), targetScale = 0.95f)
}

/** Disclosure open (Details): expand + fade, 180 ms ease-out. Fade only when reduced. */
fun finoraExpand(reduced: Boolean = false): EnterTransition =
    if (reduced) fadeIn(tween(FinoraDuration.REDUCED_FADE))
    else expandVertically(tween(FinoraDuration.SMALL, easing = FinoraEasing.Out)) +
        fadeIn(tween(FinoraDuration.SMALL, easing = FinoraEasing.Out))

/** Disclosure close, faster than open. */
fun finoraCollapse(reduced: Boolean = false): ExitTransition =
    if (reduced) fadeOut(tween(FinoraDuration.REDUCED_FADE))
    else shrinkVertically(tween(140, easing = FinoraEasing.Out)) + fadeOut(tween(100, easing = FinoraEasing.Out))

// ---------------------------------------------------------------------------------------
// Navigation transitions (pushing a page). Fade + 24dp horizontal slide, ease-out,
// 250 ms enter / 200 ms exit. Do NOT use them for bottom-tab routes (see rule 1).
// ---------------------------------------------------------------------------------------

typealias FinoraNavEnter = AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition
typealias FinoraNavExit = AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition

/** New page comes in from the right (24dp), fading in. [slidePx] = 24.dp in px. */
fun finoraEnterTransition(slidePx: Int, reduced: Boolean = false): FinoraNavEnter = {
    if (reduced) fadeIn(tween(FinoraDuration.REDUCED_FADE))
    else fadeIn(tween(FinoraDuration.PAGE, easing = FinoraEasing.Out)) +
        slideInHorizontally(tween(FinoraDuration.PAGE, easing = FinoraEasing.Out)) { slidePx }
}

/** Current page leaves to the left (24dp), fading out. */
fun finoraExitTransition(slidePx: Int, reduced: Boolean = false): FinoraNavExit = {
    if (reduced) fadeOut(tween(FinoraDuration.REDUCED_FADE))
    else fadeOut(tween(FinoraDuration.PAGE_EXIT, easing = FinoraEasing.Out)) +
        slideOutHorizontally(tween(FinoraDuration.PAGE_EXIT, easing = FinoraEasing.Out)) { -slidePx }
}

/** Back: previous page returns from the left. */
fun finoraPopEnterTransition(slidePx: Int, reduced: Boolean = false): FinoraNavEnter = {
    if (reduced) fadeIn(tween(FinoraDuration.REDUCED_FADE))
    else fadeIn(tween(FinoraDuration.PAGE, easing = FinoraEasing.Out)) +
        slideInHorizontally(tween(FinoraDuration.PAGE, easing = FinoraEasing.Out)) { -slidePx }
}

/** Back: popped page leaves to the right. */
fun finoraPopExitTransition(slidePx: Int, reduced: Boolean = false): FinoraNavExit = {
    if (reduced) fadeOut(tween(FinoraDuration.REDUCED_FADE))
    else fadeOut(tween(FinoraDuration.PAGE_EXIT, easing = FinoraEasing.Out)) +
        slideOutHorizontally(tween(FinoraDuration.PAGE_EXIT, easing = FinoraEasing.Out)) { slidePx }
}

/** The four NavHost transitions, ready to pass to NavHost(...) or composable(...). */
@Immutable
data class FinoraNavTransitions(
    val enter: FinoraNavEnter,
    val exit: FinoraNavExit,
    val popEnter: FinoraNavEnter,
    val popExit: FinoraNavExit,
)

/**
 * Usage in NavGraph:
 * ```
 * val t = rememberFinoraNavTransitions()
 * NavHost(..., enterTransition = t.enter, exitTransition = t.exit,
 *         popEnterTransition = t.popEnter, popExitTransition = t.popExit)
 * ```
 * Tab routes: override with `enterTransition = { EnterTransition.None }` etc.
 */
@Composable
fun rememberFinoraNavTransitions(): FinoraNavTransitions {
    val reduced = LocalReducedMotion.current
    val slidePx = with(LocalDensity.current) { 24.dp.roundToPx() }
    return remember(reduced, slidePx) {
        FinoraNavTransitions(
            enter = finoraEnterTransition(slidePx, reduced),
            exit = finoraExitTransition(slidePx, reduced),
            popEnter = finoraPopEnterTransition(slidePx, reduced),
            popExit = finoraPopExitTransition(slidePx, reduced),
        )
    }
}
