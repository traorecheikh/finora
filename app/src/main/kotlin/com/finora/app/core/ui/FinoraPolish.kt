package com.finora.app.core.ui

import androidx.compose.ui.semantics.heading
import com.finora.app.ui.theme.FinoraRadius
import com.finora.app.ui.theme.segmentThumb
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.material.icons.rounded.Add
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finora.app.ui.theme.raised
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.LocalReducedMotion
import com.finora.app.ui.theme.card
import com.finora.app.ui.theme.lilac
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.sage
import com.finora.app.ui.theme.sand
import com.finora.app.ui.theme.surfacePressed
import com.finora.app.ui.theme.tabular
import com.finora.app.ui.theme.warning

// =========================================================================================
// Small, shared polish: haptics, segmented control, chips, switch, progress, cards, groups,
// search, French typography and rolling amounts. See core/ui/DESIGN.md and /docs/design-details.md.
// =========================================================================================

// ---------------------------------------------------------------------------- Haptics

/**
 * Meaningful haptics only (DESIGN.md section 9): never on every tap. Uses View haptics, which
 * respect the user's system "touch feedback" setting and do nothing on devices without a motor.
 * - [tick]: a selection changed (segment, chip, tab, switch).
 * - [confirm]: something was committed (saved, paid, validated).
 * - [reject]: a submit failed validation.
 */
@Stable
class FinoraHaptics internal constructor(private val view: android.view.View) {
    fun tick() { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    fun confirm() {
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK,
        )
    }
    fun reject() {
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS,
        )
    }
}

@Composable
fun rememberFinoraHaptics(): FinoraHaptics {
    val view = LocalView.current
    return remember(view) { FinoraHaptics(view) }
}

// ---------------------------------------------------------------------------- French typography

/**
 * French typography: a narrow no-break space (U+202F) before ? ! ; : and inside « », so the
 * punctuation never wraps to its own line. Apply to titles and sentences shown to the user.
 * Leaves times ("14:30") and URLs alone: only touches a colon preceded by a space or a letter.
 */
fun String.frTypo(): String {
    // Called on most texts at every composition: skip the regexes when nothing can match.
    if (none { it == '?' || it == '!' || it == ';' || it == ':' || it == '«' || it == '»' || it == '%' }) return this
    return this
        .replace(TYPO_HIGH_PUNCT, " $1")
        .replace(TYPO_COLON, " :")
        .replace(TYPO_GUILLEMET_OPEN, "« ")
        .replace(TYPO_GUILLEMET_CLOSE, " »")
        // "30 %": narrow no-break space, so the sign never wraps away from its number.
        .replace(TYPO_PERCENT, "$1\u202F%")
}

// Compiled once: compiling a Regex costs far more than running it.
private val TYPO_HIGH_PUNCT = Regex("""\s*([?!;])""")
private val TYPO_COLON = Regex("""(?<=[\p{L}\p{N}»)]) ?:(?=\s|$)""")
private val TYPO_GUILLEMET_OPEN = Regex("""«\s*""")
private val TYPO_GUILLEMET_CLOSE = Regex("""\s*»""")
private val TYPO_PERCENT = Regex("""(\d)[ \u00A0]?%""")

// ---------------------------------------------------------------------------- Segmented control

/**
 * Segmented control (2 to 4 options): rounded subdued track, the selected capsule slides with a
 * spring, labels stay put. 48dp tall, every segment is a 48dp+ target, haptic tick on change.
 */
@Composable
fun <T> FinoraSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.segmentThumb, // a Leonardo step above the track, larger in dark
    selectedContentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberFinoraHaptics()
    val reduced = LocalReducedMotion.current
    val index = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSpacing.minTouch)
            .background(if (cs.background.luminance() < 0.5f) cs.background else cs.surfaceVariant, FinoraShapes.pill) // dark: canvas track so the raised thumb stands out
            .padding(4.dp),
    ) {
        val segment = maxWidth / options.size
        val offset by animateDpAsState(
            segment * index,
            animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.85f, stiffness = 500f),
            label = "segment",
        )
        Box(
            Modifier
                .offset(x = offset)
                .width(segment)
                .height(40.dp)
                .background(selectedColor, FinoraShapes.pill),
        )
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEach { option ->
                val isSelected = option == selected
                val interaction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .pressScale(interaction)
                        .finoraFocus(cornerRadius = 20.dp)
                        .selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (!isSelected) {
                                haptics.tick()
                                onSelect(option)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(option),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) selectedContentColor else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Chip

/**
 * Filter / choice chip: 36dp visual, 48dp target, 12dp radius. Selected = solid primary with a
 * check icon (state never by colour alone). Haptic tick on toggle.
 */
@Composable
fun FinoraChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    /** True for one-of-many picks (category, date): announced as a radio button, not a checkbox. */
    singleSelect: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberFinoraHaptics()
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) cs.primary else cs.surfaceVariant, tween(160), label = "chipBg")
    val fg by animateColorAsState(if (selected) cs.onPrimary else cs.onSurface, tween(160), label = "chipFg")
    Box(
        modifier
            .heightIn(min = FinoraSpacing.minTouch)
            .then(
                if (singleSelect) {
                    Modifier.selectable(selected = selected, interactionSource = interaction, indication = null, role = Role.RadioButton) {
                        if (!selected) haptics.tick()
                        onClick()
                    }
                } else {
                    Modifier.toggleable(value = selected, interactionSource = interaction, indication = null, role = Role.Checkbox) {
                        haptics.tick()
                        onClick()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .pressScale(interaction)
                // Capsules, like the segmented control and buttons they sit beside.
                .finoraFocus(cornerRadius = 18.dp)
                .heightIn(min = 36.dp)
                .background(bg, FinoraShapes.pill)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            else if (leading != null) leading()
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------- Switch

/**
 * Switch: 52x32 rounded track, 24dp thumb that springs across. On = primary track + check in
 * the thumb; off = subdued track + outline thumb. Whole [label] row is the target.
 */
@Composable
fun FinoraSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
    /** Optional tile, so a switch sits in a list of [ActionRow]s without breaking the column of icons. */
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    /** Tile colour: 0 sage, 1 lilac, 2 sand. */
    accent: Int = 0,
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberFinoraHaptics()
    val reduced = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbX by animateDpAsState(
        if (checked) 24.dp else 4.dp,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = 0.8f, stiffness = 600f),
        label = "thumb",
    )
    val track by animateColorAsState(if (checked) cs.primary else cs.surfacePressed, tween(180), label = "track")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .finoraFocus()
            .background(if (pressed) cs.surfacePressed else Color.Transparent, FinoraShapes.small) // same as rows
            .toggleable(value = checked, enabled = enabled, interactionSource = interaction, indication = null, role = Role.Switch) {
                haptics.tick()
                onCheckedChange(it)
            }
            .padding(horizontal = FinoraSpacing.s, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        // A disabled switch dims its tile with its label: the whole row reads as unavailable.
        if (leadingIcon != null) IconBubble(leadingIcon, accentKey = accent, modifier = if (enabled) Modifier else Modifier.alpha(com.finora.app.ui.theme.FinoraAlpha.disabled))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (enabled) cs.onSurface else cs.onSurfaceVariant)
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Box(Modifier.size(width = 52.dp, height = 32.dp).background(if (enabled) track else track.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.disabled), FinoraShapes.pill)) {
            Box(
                Modifier
                    .offset(x = thumbX, y = 4.dp)
                    .size(24.dp)
                    .background(if (checked) cs.onPrimary else cs.card, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------- Progress

/**
 * Rounded progress bar, 8dp, animated fill (ease-out 600ms on first show, then follows changes).
 * [tone] Negative turns the fill red when over budget; pair with a word ("Dépassé"). Values above
 * 1 are clamped visually. [contentDescription] should state the value in words.
 */
@Composable
fun FinoraProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    tone: FinoraTone = FinoraTone.Neutral,
    height: androidx.compose.ui.unit.Dp = 8.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentDescription: String? = null,
    /** Override the fill, e.g. onPrimary when the bar sits on the hero. */
    fillColor: Color = Color.Unspecified,
) {
    val cs = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val target = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        target,
        animationSpec = if (reduced) tween(0) else tween(600, easing = FinoraEasing.Out),
        label = "progress",
    )
    val fill = if (fillColor != Color.Unspecified) fillColor else when (tone) {
        FinoraTone.Negative -> cs.negative
        FinoraTone.Positive -> cs.positive
        FinoraTone.Neutral -> cs.primary
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(trackColor, FinoraShapes.pill)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
    ) {
        if (animated > 0.001f) {
            Box(
                Modifier
                    .fillMaxWidth(animated.coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .background(fill, FinoraShapes.pill),
            )
        }
    }
}

// ---------------------------------------------------------------------------- Cards and groups

/** Card surfaces: [Surface] white-ivory, [Sage]/[Lilac]/[Sand] tinted (hierarchy, never status). */
enum class FinoraCardTone { Surface, Sage, Lilac, Sand, Hero }

/**
 * Card: 24dp radius (32 for Hero), 20dp padding, no border, no shadow. Pass [onClick] to make
 * the whole card one target (0.98 press scale, tonal press). Never nest tap targets inside.
 */
@Composable
fun FinoraCard(
    modifier: Modifier = Modifier,
    tone: FinoraCardTone = FinoraCardTone.Surface,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        FinoraCardTone.Surface -> cs.card to cs.onSurface
        FinoraCardTone.Sage -> cs.sage.container to cs.sage.content
        FinoraCardTone.Lilac -> cs.lilac.container to cs.lilac.content
        FinoraCardTone.Sand -> cs.sand.container to cs.sand.content
        FinoraCardTone.Hero -> cs.primary to cs.onPrimary
    }
    val shape = if (tone == FinoraCardTone.Hero) FinoraShapes.hero else FinoraShapes.card
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressedBg = fg.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.pressed).compositeOver(bg)
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .pressScale(interaction, pressedScale = 0.98f)
                        .finoraFocus(cornerRadius = if (tone == FinoraCardTone.Hero) FinoraRadius.hero else FinoraRadius.card)
                } else {
                    Modifier
                },
            )
            .background(if (pressed) pressedBg else bg, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(if (tone == FinoraCardTone.Hero) FinoraSpacing.l else FinoraSpacing.card),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg) { content() }
    }
}

/**
 * Grouped section (settings, detail facts): one rounded surface holding rows, with an optional
 * small title above. Rows inside should use `showDivider = true` except the last.
 */
@Composable
fun FinoraGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Flush with the gutter, like every other heading; announced as a heading by TalkBack.
                modifier = Modifier.padding(bottom = FinoraSpacing.s).semantics { heading() },
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.card, FinoraShapes.card)
                .padding(vertical = FinoraSpacing.xs),
            content = content,
        )
    }
}

// ---------------------------------------------------------------------------- Search

/**
 * Search field: 52dp capsule, leading search icon, clear button once there is text, IME
 * action Search. Placeholder is fine here (the icon labels it); TalkBack hears [label].
 */
@Composable
fun FinoraSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Rechercher",
    label: String = "Rechercher",
    onSearch: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
        cursorBrush = SolidColor(cs.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(
                Modifier
                    .heightIn(min = 52.dp)
                    .background(cs.surfaceVariant, FinoraShapes.pill)
                    .padding(start = FinoraSpacing.m, end = FinoraSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(22.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
                    inner()
                }
                if (value.isNotEmpty()) {
                    FinoraIconButton(onClick = { onValueChange("") }, icon = Icons.Rounded.Close, contentDescription = "Effacer la recherche", iconSize = 20.dp)
                }
            }
        },
    )
}

// ---------------------------------------------------------------------------- Rolling amount

/**
 * Hero amount: digits roll when the value changes (up when it grows, down when it shrinks,
 * 220ms ease-out, no overshoot; instant under reduced motion). The currency "FCFA" is set
 * smaller and baseline-aligned after the digits, so the number leads. If the amount is too wide
 * for the space, the whole figure shrinks to fit (down to 60 %) instead of being cut.
 */
@Composable
fun RollingMoneyText(
    amount: Long,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.displayLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    tone: FinoraTone = FinoraTone.Neutral,
    signed: Boolean = tone != FinoraTone.Neutral,
    hidden: Boolean = LocalAmountsHidden.current,
    /**
     * Colour of the "FCFA" unit: a solid quieter token (heroMuted on the hero, onSurfaceVariant on
     * the canvas), never the figure's colour at partial alpha, whose contrast is unmeasurable.
     * Unspecified: the figure's own colour (status amounts keep the unit in green or red).
     */
    unitColor: Color = Color.Unspecified,
) {
    val reduced = LocalReducedMotion.current
    val direction = when (tone) { FinoraTone.Positive -> 1; FinoraTone.Negative -> -1; FinoraTone.Neutral -> 0 }
    // A zero is never good or bad news: neutral colour, no sign (the formatter drops it).
    val color = if (amount == 0L && tone != FinoraTone.Neutral) MaterialTheme.colorScheme.onSurfaceVariant else color
    val full = if (hidden) HIDDEN_AMOUNT else formatSignedFcfaFr(amount, signed, direction)
    val digits = full.removeSuffix(" FCFA")
    val hasUnit = digits != full
    val spoken = if (hidden) "Montant masqué" else spokenFcfaFr(amount, signed, direction)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    BoxWithConstraints(modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        val base = style.tabular
        // Big figures: unit at 42 %. Body-size figures: unit at 80 % so it never drops under ~13sp.
        val ratio = if (base.fontSize.value >= 26f) 0.42f else 0.8f
        val unitBase = base.copy(fontSize = base.fontSize * ratio, letterSpacing = 0.sp, lineHeight = base.lineHeight * ratio)
        val needed = with(density) {
            measurer.measure(digits, base).size.width.toDp() +
                (if (hasUnit) measurer.measure(" FCFA", unitBase).size.width.toDp() else 0.dp)
        }
        val scale = if (needed > maxWidth && needed.value > 0f) (maxWidth / needed).coerceIn(0.6f, 1f) else 1f
        val numStyle = base.copy(fontSize = base.fontSize * scale, lineHeight = base.lineHeight * scale)
        val unitStyle = unitBase.copy(fontSize = unitBase.fontSize * scale, lineHeight = unitBase.lineHeight * scale)
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedContent(
                targetState = amount to digits,
                transitionSpec = {
                    val up = targetState.first >= initialState.first
                    if (reduced) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (slideInVertically(tween(220, easing = FinoraEasing.Out)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(180, easing = FinoraEasing.Out)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(120)))
                    }
                },
                label = "rollingAmount",
                modifier = Modifier.alignByBaseline(),
            ) { (_, shown) ->
                Text(shown, style = numStyle, color = color, maxLines = 1, softWrap = false)
            }
            if (hasUnit) {
                Text(
                    " FCFA",
                    style = unitStyle,
                    color = if (unitColor != Color.Unspecified) unitColor else color,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------- Entrance

/**
 * First-appearance entrance for a screen section: fades in while rising 12dp, 320ms ease-out,
 * delayed by [order] × 50ms so sections arrive top to bottom. Plays once per screen visit
 * (saved across recompositions and tab switches), never on scroll, and not at all under
 * reduced motion. Transform only: layout never moves.
 */
fun Modifier.finoraEnter(order: Int): Modifier = composed {
    val reduced = LocalReducedMotion.current
    var played by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(reduced) }
    val progress = remember { androidx.compose.animation.core.Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played) {
            kotlinx.coroutines.delay(order * 50L)
            progress.animateTo(1f, tween(320, easing = FinoraEasing.Out))
            played = true
        }
    }
    val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise
    }
}

// ---------------------------------------------------------------------------- Thumb-zone action

/**
 * The screen's main action, pinned at the bottom where the thumb already is (not as a "+" in the
 * top corner). Content scrolls under a 24dp fade, so the button never sits on a hard line.
 * Use as a Scaffold `bottomBar`. One per screen.
 */
@Composable
fun FinoraBottomAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = androidx.compose.material.icons.Icons.Rounded.Add,
) {
    val bg = MaterialTheme.colorScheme.background
    Column(
        modifier.fillMaxWidth()
            // The fade is drawn above the bar, over the content (it takes no layout space), so
            // rows scrolling under the button dissolve instead of being cut by a hard edge.
            .drawBehind {
                val fade = 32.dp.toPx()
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(bg.copy(alpha = 0f), bg), startY = -fade, endY = 0f,
                    ),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, -fade),
                    size = androidx.compose.ui.geometry.Size(size.width, fade),
                )
            }
            .padding(top = FinoraSpacing.s)
    ) {
        Box(Modifier.fillMaxWidth().background(bg).padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, bottom = FinoraSpacing.s)) {
            FinoraButton(onClick = onClick, text = text, leadingIcon = icon)
        }
    }
}

// ---------------------------------------------------------------------------- Edge bleed

/**
 * Let a horizontally scrolling row run to the screen edges while its first and last items still
 * line up with the gutter: widen the row by [gutter] on both sides, then give the row content
 * padding of [gutter]. Items then slide off the real screen edge instead of being cut at the
 * margin, which also hints that the row scrolls.
 * Usage: `LazyRow(Modifier.bleedHorizontally(), contentPadding = PaddingValues(horizontal = FinoraSpacing.gutter))`.
 */
fun Modifier.bleedHorizontally(gutter: androidx.compose.ui.unit.Dp = FinoraSpacing.gutter): Modifier =
    this.layout { measurable, constraints ->
        val px = gutter.roundToPx()
        val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * px else constraints.maxWidth
        val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
        layout(placeable.width - 2 * px, placeable.height) { placeable.place(-px, 0) }
    }

// ---------------------------------------------------------------------------- Sheet handle

/** 4x32dp drag handle at the top of draggable sheets (DESIGN.md section 7). Decorative. */
@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 32.dp, height = 4.dp).background(MaterialTheme.colorScheme.outlineVariant, FinoraShapes.pill))
    }
}

// ---------------------------------------------------------------------------- Status dot

/** Small 8dp dot + word, for statuses in dense rows ("● Payé"). The word carries the meaning. */
@Composable
fun StatusDot(text: String, tone: FinoraTone, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val c = when (tone) { FinoraTone.Positive -> cs.positive; FinoraTone.Negative -> cs.negative; FinoraTone.Neutral -> cs.warning }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).background(c, CircleShape))
        Text(text, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360)
@Composable
private fun PolishPreview() = FinoraTheme {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FinoraSegmented(listOf("Dépense", "Revenu"), "Dépense", {}, { it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FinoraChip("Courses", selected = true, onClick = {})
            FinoraChip("Transport", selected = false, onClick = {})
        }
        FinoraSwitch(checked = true, onCheckedChange = {}, label = "Verrouillage", supporting = "Empreinte ou code")
        FinoraProgressBar(0.64f)
        FinoraCard(tone = FinoraCardTone.Sage) { Text("Objectif") }
        FinoraSearchField(value = "", onValueChange = {})
    }
}
