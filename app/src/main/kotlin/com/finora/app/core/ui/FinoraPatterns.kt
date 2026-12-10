package com.finora.app.core.ui

import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.composed
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.finora.app.ui.theme.FinoraRadius
import androidx.compose.foundation.layout.offset
import com.finora.app.ui.theme.heroInset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.LocalReducedMotion
import com.finora.app.ui.theme.finoraCollapse
import com.finora.app.ui.theme.finoraExpand
import com.finora.app.ui.theme.accent
import com.finora.app.ui.theme.card
import com.finora.app.ui.theme.lead
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.warningContainer
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.negativeContainer
import com.finora.app.ui.theme.positive
import com.finora.app.ui.theme.positiveContainer
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.surfacePressed
import com.finora.app.ui.theme.tabular

// =========================================================================================
// Finora patterns for Compose (HeroUI-inspired look, GOV.UK-proven flows). See core/ui/DESIGN.md for when to use each.
// =========================================================================================

/** Meaning of a coloured element. Colour is never the only signal: pair with text or a sign. */
enum class FinoraTone { Neutral, Positive, Negative }

// ---------------------------------------------------------------------------- Navigation

/** "Retour" link with a chevron, top-left of question pages. 48dp target. [enabled] false while busy. */
@Composable
fun FinoraBackLink(onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Retour", enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val ink = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .heightIn(min = FinoraSpacing.minTouch)
            .pressScale(interaction, enabled)
            .finoraFocus()
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(end = FinoraSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack, // same glyph as the top bar and the flow header
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/**
 * One question per screen (GOV.UK). The [title] IS the question and the label: do not repeat
 * it on the field (pass `label = null`). Layout: back link, scrollable body (error summary,
 * optional [caption], title as H1, [hint], [error], [content]), primary button pinned at the
 * bottom and lifted above the keyboard.
 *
 * Handles status bar, navigation bar and IME insets itself when [applyInsets]: place it full
 * screen, not inside a Scaffold that already pads the bottom.
 *
 * @param onErrorClick called from the error summary link: move focus to the field.
 */
@Composable
fun QuestionPage(
    title: String,
    onPrimary: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    hint: String? = null,
    error: String? = null,
    primaryLabel: String = "Continuer",
    primaryEnabled: Boolean = true,
    caption: String? = null,
    onErrorClick: () -> Unit = {},
    applyInsets: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val insets = if (applyInsets) {
        Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(insets),
    ) {
        ThumbZoneColumn(
            Modifier.weight(1f),
            header = {
                val style = LocalFlowStyle.current
                if (caption != null && style == null) {
                    Text(caption, style = MaterialTheme.typography.lead, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Retour travels with the question (One UI); a coloured panel when the flow has a style.
                // In the panel the caption joins the eyebrow ("Dette · Moussa") instead of floating above it.
                if (caption != null && style != null) {
                    CompositionLocalProvider(LocalFlowStyle provides style.copy(name = "${style.name} · $caption")) {
                        FlowHeader(title = title, onBack = onBack, hint = hint)
                    }
                } else {
                    FlowHeader(title = title, onBack = onBack, hint = hint)
                }
            },
        ) {
            if (error != null) ErrorSummary(errors = listOf(error to onErrorClick))
            FinoraFormGroup(label = null, error = error, content = content)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.m)) {
            FinoraButton(onClick = onPrimary, text = primaryLabel, enabled = primaryEnabled)
        }
    }
}

/**
 * Scrolling body of a flow page, split like One UI: a reading area at the top holds the
 * [header] (the question, large, sitting at the bottom of that area), and the [content] (answers,
 * fields) starts right under it, around the middle of the screen, within the thumb's reach.
 * The top is filled by the title rather than left empty. When space is short (keyboard up,
 * small phone, large font) the reading area shrinks to its content and nothing is pushed off.
 */
@Composable
fun ThumbZoneColumn(
    modifier: Modifier = Modifier,
    header: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        // A quarter of a tall body: Retour and the question land in the upper middle, answers just below.
        val reading = if (maxHeight >= 560.dp) maxHeight * 0.38f else 0.dp
        androidx.compose.runtime.CompositionLocalProvider(LocalReadingHeight provides reading) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = reading),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m, Alignment.Bottom),
                content = header,
            )
            content()
        }
        }
    }
}

// ---------------------------------------------------------------------------- Errors

/**
 * GOV.UK error summary: red-bordered box "Il y a un problème" listing each error as a link.
 * Each pair is (message, action); the action should move focus to the field
 * (`focusRequester.requestFocus()`). Takes focus and is announced when errors appear.
 * Show it at the top of the page on submit, together with inline errors on each field.
 * Renders nothing when [errors] is empty.
 */
@Composable
fun ErrorSummary(
    errors: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
    title: String = "Il y a un problème",
) {
    if (errors.isEmpty()) return
    val red = MaterialTheme.colorScheme.error
    val focus = remember { FocusRequester() }
    LaunchedEffect(errors.map { it.first }) { runCatching { focus.requestFocus() } }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .focusable()
            .background(MaterialTheme.colorScheme.negativeContainer, FinoraShapes.card)
            .padding(FinoraSpacing.card)
            .semantics { liveRegion = LiveRegionMode.Assertive },
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        errors.forEach { (message, onClick) ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = FinoraSpacing.minTouch)
                    .clickable(role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.titleSmall,
                    color = red,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------- Check answers

/** One row of a [SummaryList]. [onChange] null hides the change link. */
@Immutable
data class SummaryRow(
    val key: String,
    val value: String,
    val changeLabel: String = "Modifier",
    val onChange: (() -> Unit)? = null,
)

/**
 * "Vérifiez vos réponses" list: key in bold, value below, "Modifier" link on the right.
 * The link is announced as "Modifier <key>". Rows are separated by dividers.
 */
@Composable
fun SummaryList(
    rows: List<SummaryRow>,
    modifier: Modifier = Modifier,
    /** Drawn inside the card under the last row (e.g. a progress bar echoing that row). */
    footer: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.card, FinoraShapes.card)
            .padding(horizontal = FinoraSpacing.card, vertical = FinoraSpacing.xs),
    ) {
        rows.forEachIndexed { i, row ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            ) {
                // The answer is what you check: muted label above, value prominent.
                Column(Modifier.weight(1f).padding(vertical = FinoraSpacing.s), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(row.key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(row.value, style = MaterialTheme.typography.titleSmall.tabular, color = MaterialTheme.colorScheme.onSurface)
                }
                if (row.onChange != null) {
                    FinoraTextButton(
                        text = row.changeLabel,
                        onClick = row.onChange,
                        modifier = Modifier.semantics { contentDescription = "${row.changeLabel} ${row.key.lowercase()}" },
                    )
                }
            }
            if (i < rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (footer != null) {
            Box(Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.m)) { footer() }
        }
    }
}

// ---------------------------------------------------------------------------- Confirmation

/**
 * Confirmation panel after a completed action ("Dépense ajoutée"). Ink panel, centred.
 * Rare moment, so it gets a small entrance (fade + scale from 0.95, ease-out); fade only
 * under reduced motion. Announced politely.
 */
@Composable
fun ConfirmationPanel(title: String, modifier: Modifier = Modifier, body: String? = null) {
    val reduced = LocalReducedMotion.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(
            1f,
            tween(if (reduced) FinoraDuration.REDUCED_FADE else FinoraDuration.PAGE, easing = FinoraEasing.Out),
        )
    }
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value
                if (!reduced) {
                    val s = 0.95f + 0.05f * appear.value
                    scaleX = s
                    scaleY = s
                }
            }
            .background(cs.primary, FinoraShapes.hero)
            .padding(horizontal = FinoraSpacing.l, vertical = FinoraSpacing.xl)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        // A check in the hero's inset colour: "done" reads before the words do.
        Box(
            Modifier.size(56.dp).background(cs.heroInset, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(30.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineLarge,
            color = cs.onPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Text(body, style = MaterialTheme.typography.lead, color = cs.onPrimary, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------------------- Choices

/**
 * Radios: choose exactly one. Whole row is the 48dp+ target, 24dp control.
 * [legend] is the question (omit inside a [QuestionPage]: the page title is the legend).
 * Use for 2 to ~6 options; more than that, use a list screen.
 */
@Composable
fun <T> RadioGroup(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    optionLabel: (T) -> String,
    modifier: Modifier = Modifier,
    legend: String? = null,
    hint: String? = null,
    error: String? = null,
    optionHint: (T) -> String? = { null },
) {
    val haptics = rememberFinoraHaptics()
    FinoraFormGroup(label = legend, hint = hint, error = error, modifier = modifier, labelStyle = MaterialTheme.typography.titleMedium) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            options.forEach { option ->
                val isSelected = option == selected
                ChoiceRow(
                    label = optionLabel(option),
                    hint = optionHint(option),
                    selected = isSelected,
                    toggle = { interaction ->
                        selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { if (!isSelected) haptics.tick(); onSelect(option) },
                        )
                    },
                ) { RadioMark(isSelected) }
            }
        }
    }
}

/**
 * Checkboxes: choose any number. Whole row is the 48dp+ target, 24dp control.
 * [onCheckedChange] receives the option and its new state.
 */
@Composable
fun <T> CheckboxGroup(
    options: List<T>,
    checked: Set<T>,
    onCheckedChange: (T, Boolean) -> Unit,
    optionLabel: (T) -> String,
    modifier: Modifier = Modifier,
    legend: String? = null,
    hint: String? = null,
    error: String? = null,
    optionHint: (T) -> String? = { null },
) {
    FinoraFormGroup(label = legend, hint = hint, error = error, modifier = modifier, labelStyle = MaterialTheme.typography.titleMedium) {
        Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            options.forEach { option ->
                FinoraCheckbox(
                    checked = option in checked,
                    onCheckedChange = { onCheckedChange(option, it) },
                    label = optionLabel(option),
                    hint = optionHint(option),
                )
            }
        }
    }
}

/** A single GOV.UK checkbox row (e.g. "Se souvenir de ce choix"). */
@Composable
fun FinoraCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val haptics = rememberFinoraHaptics()
    ChoiceRow(
        label = label,
        hint = hint,
        selected = checked,
        modifier = modifier,
        toggle = { interaction ->
            toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = { haptics.tick(); onCheckedChange(it) },
            )
        },
    ) { CheckMark(checked) }
}

@Composable
private fun ChoiceRow(
    label: String,
    hint: String?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    toggle: Modifier.(MutableInteractionSource) -> Modifier,
    mark: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cs = MaterialTheme.colorScheme
    // The chosen row takes the sage tile (a Leonardo step, 1.16:1 light / 1.55:1 dark), so the answer
    // is visible from across the room, not only in a 12dp dot. Muted hints keep ≥ 5:1 on it.
    val fill by androidx.compose.animation.animateColorAsState(
        when {
            pressed -> cs.surfacePressed
            // Inside a styled flow the answer takes the flow's colour (lilac for goals and debts).
            selected -> cs.accent(LocalFlowStyle.current?.accent ?: 0).container
            else -> cs.card
        },
        animationSpec = if (LocalReducedMotion.current) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(160),
        label = "choiceFill",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSpacing.minTouch)
            .finoraFocus()
            .background(fill, FinoraShapes.small)
            .toggle(interaction)
            .padding(vertical = FinoraSpacing.sm, horizontal = FinoraSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        mark()
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RadioMark(selected: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(24.dp).border(FinoraBorder.input, if (selected) cs.primary else cs.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(12.dp).background(cs.primary, CircleShape))
    }
}

@Composable
private fun CheckMark(checked: Boolean) {
    val cs = MaterialTheme.colorScheme
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(FinoraRadius.xs)
    Box(
        Modifier
            .size(24.dp)
            .then(if (checked) Modifier.background(cs.primary, shape) else Modifier.border(FinoraBorder.input, cs.outline, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(18.dp))
    }
}

// ---------------------------------------------------------------------------- Text blocks

/** Inset text: an aside on a soft accent card. Not for warnings. */
@Composable
fun InsetText(text: String, modifier: Modifier = Modifier) {
    // Inside a coloured flow the note takes the flow's colour (lilac in goals and debts), not sage.
    val tone = LocalFlowStyle.current?.let { MaterialTheme.colorScheme.accent(it.accent) }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = tone?.content ?: MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .background(tone?.container ?: MaterialTheme.colorScheme.primaryContainer, FinoraShapes.card)
            .padding(FinoraSpacing.card),
    )
}

/**
 * Small status label ("Dépassé", "En cours", "Payé"). Short, sentence case, no full stop.
 * [tone] sets tint background + coloured text; Neutral is grey.
 */
@Composable
fun FinoraTag(text: String, modifier: Modifier = Modifier, tone: FinoraTone = FinoraTone.Neutral) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        FinoraTone.Neutral -> cs.surfaceVariant to cs.onSurface
        FinoraTone.Positive -> cs.positiveContainer to cs.positive
        FinoraTone.Negative -> cs.negativeContainer to cs.negative
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier = modifier
            .background(bg, FinoraShapes.tag)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * Warning text: amber card, "!" in an amber circle, bold text. For consequences the user must not
 * miss ("Vous ne pourrez pas annuler"). Announced as "Attention : <text>".
 */
@Composable
fun WarningText(text: String, modifier: Modifier = Modifier, assistiveLabel: String = "Attention") {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(cs.warningContainer, FinoraShapes.card)
            .padding(FinoraSpacing.card)
            .semantics(mergeDescendants = true) { contentDescription = "$assistiveLabel : $text" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        Box(Modifier.size(32.dp).background(cs.warning, CircleShape), contentAlignment = Alignment.Center) {
            Text("!", style = MaterialTheme.typography.titleLarge, color = cs.warningContainer)
        }
        Text(text, style = MaterialTheme.typography.titleSmall, color = cs.onSurface, modifier = Modifier.weight(1f))
    }
}

/**
 * Expandable help ("Aide", "Pourquoi nous demandons ceci"). Collapsed by default. Opens with
 * expand + fade, 180 ms ease-out (fade only under reduced motion); closes faster.
 */
@Composable
fun Details(
    modifier: Modifier = Modifier,
    summary: String = "Aide",
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val reduced = LocalReducedMotion.current
    val bar = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = FinoraSpacing.minTouch)
                .finoraFocus()
                .clickable(role = Role.Button, onClickLabel = if (expanded) "Masquer" else "Afficher") { expanded = !expanded }
                .semantics { stateDescription = if (expanded) "Développé" else "Réduit" }
                .padding(end = FinoraSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (expanded) Icons.Rounded.ArrowDropDown else Icons.AutoMirrored.Rounded.ArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(summary, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        AnimatedVisibility(visible = expanded, enter = finoraExpand(reduced), exit = finoraCollapse(reduced)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(bar, FinoraShapes.card)
                    .padding(FinoraSpacing.card),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                content = content,
            )
        }
    }
}

/** Section heading inside a screen (H2), with an optional link action on the right ("Tout voir"). */
@Composable
fun SectionHeading(
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = FinoraSpacing.section, bottom = FinoraSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (actionLabel != null && onAction != null) FinoraTextButton(text = actionLabel, onClick = onAction)
    }
}

// ---------------------------------------------------------------------------- Rows

/**
 * Full-width tappable row with a chevron: menus (Plans, Réglages), lists that open a detail.
 * Square, divider below, pressed = surfacePressed + scale 0.98. [value] is shown muted on the
 * right (current setting, amount); [supporting] is a muted line under the title.
 */
@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    supporting: String? = null,
    leadingIcon: ImageVector? = null,
    showDivider: Boolean = true,
    /** Tile colour: 0 sage, 1 lilac, 2 sand. Pass the row's position so neighbours differ; null hashes the title. */
    accent: Int? = null,
) {
    FinoraRow(onClick = onClick, modifier = modifier, showDivider = showDivider) {
        if (leadingIcon != null) IconBubble(leadingIcon, accentKey = accent ?: title)
        TitleValueLayout(Modifier.weight(1f)) {
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                if (supporting != null) {
                    Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (value != null) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        RowChevron()
    }
}

/**
 * Title on the left, optional value on the right. The value keeps its full width when both fit
 * ("Non connecté", "Le 25"); when they do not, the title keeps at least 60 % of the row and the
 * value ends in "…". Measuring the value first with a fixed width, as before, left a long name's
 * title a few dp, so "Prénom" broke into one letter per line.
 */
@Composable
private fun TitleValueLayout(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        val total = constraints.maxWidth
        val title = measurables[0]
        val value = measurables.getOrNull(1)
        val gap = 12.dp.roundToPx()
        val valueW = if (value == null) 0 else {
            val natural = value.maxIntrinsicWidth(constraints.maxHeight)
            val titleNatural = title.maxIntrinsicWidth(constraints.maxHeight)
            val room = total - titleNatural - gap
            if (natural <= room) natural else minOf(natural, maxOf(room, (total * 0.4f).toInt())).coerceAtLeast(0)
        }
        val titleW = (total - (if (value != null) valueW + gap else 0)).coerceAtLeast(0)
        val t = title.measure(constraints.copy(minWidth = 0, maxWidth = titleW))
        val v = value?.measure(constraints.copy(minWidth = valueW, maxWidth = valueW))
        val h = maxOf(t.height, v?.height ?: 0).coerceAtLeast(constraints.minHeight)
        layout(total, h) {
            t.placeRelative(0, (h - t.height) / 2)
            v?.placeRelative(total - valueW, (h - v.height) / 2)
        }
    }
}

/**
 * Task list row: a step with a status tag ("Terminé", "À faire"). For setup checklists and
 * multi-part plans. Tapping opens the step.
 */
@Composable
fun TaskListRow(
    title: String,
    status: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    statusTone: FinoraTone = FinoraTone.Neutral,
    hint: String? = null,
    showDivider: Boolean = true,
) {
    FinoraRow(onClick = onClick, modifier = modifier, showDivider = showDivider) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FinoraTag(text = status, tone = statusTone)
    }
}

/**
 * Leading icon tile in a sage, lilac or sand surface. The colour comes from [accentKey]
 * (usually the row title), so a row keeps its colour and neighbours differ. Category and
 * hierarchy only, never status.
 */
@Composable
fun IconBubble(icon: ImageVector, accentKey: Any, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.accent(accentKey.hashCode())
    Box(
        modifier.size(44.dp).background(accent.container, FinoraShapes.tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = accent.content, modifier = Modifier.size(24.dp)) // same as category tiles
    }
}

/**
 * Base for list rows: whitespace, not a card per row. 64dp+ tall, 20dp gutter, a rounded
 * pressed tone, 0.98 press scale with spring release, subtle separator inset to the text.
 * Content is a Row (centre-aligned). Use it for list items not covered by [ActionRow].
 */
@Composable
fun FinoraRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    onClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Column(modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.s)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .pressScale(interaction, pressedScale = 0.98f)
                .finoraFocus()
                .background(if (pressed) MaterialTheme.colorScheme.surfacePressed else Color.Transparent, FinoraShapes.small)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = onClickLabel,
                    onClick = onClick,
                )
                .padding(horizontal = FinoraSpacing.gutter - FinoraSpacing.s, vertical = FinoraSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            content = content,
        )
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = FinoraSpacing.gutter - FinoraSpacing.s),
            )
        }
    }
}

// ---------------------------------------------------------------------------- Previews

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun QuestionPagePreview() = FinoraTheme {
    QuestionPage(
        title = "Combien avez-vous dépensé ?",
        hint = "Montant total, frais compris",
        error = "Entrez un montant",
        caption = "Nouvelle dépense",
        onPrimary = {},
        onBack = {},
        applyInsets = false,
    ) {
        FinoraAmountField(value = "", onValueChange = {}, label = "Montant", error = null)
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun ErrorSummaryPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp)) {
        ErrorSummary(listOf("Entrez un montant" to {}, "Choisissez une catégorie" to {}))
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SummaryListPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp)) {
        SummaryList(
            listOf(
                SummaryRow("Montant", "12 500 FCFA", onChange = {}),
                SummaryRow("Catégorie", "Courses", onChange = {}),
                SummaryRow("Date", "5 déc. 2026"),
            ),
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun ConfirmationPanelPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp)) { ConfirmationPanel(title = "Dépense ajoutée", body = "12 500 FCFA en Courses") }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun ChoicesPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        RadioGroup(
            options = listOf("Chaque semaine", "Chaque mois"),
            selected = "Chaque mois",
            onSelect = {},
            optionLabel = { it },
            legend = "À quelle fréquence ?",
        )
        CheckboxGroup(
            options = listOf("Wave", "Orange Money"),
            checked = setOf("Wave"),
            onCheckedChange = { _, _ -> },
            optionLabel = { it },
            legend = "Quels comptes ?",
            error = "Choisissez au moins un compte",
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TextBlocksPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        InsetText("Le budget repart à zéro le jour de votre paie.")
        WarningText("Vous ne pourrez pas annuler cette suppression.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FinoraTag("En cours")
            FinoraTag("Payé", tone = FinoraTone.Positive)
            FinoraTag("Dépassé", tone = FinoraTone.Negative)
        }
        Details(summary = "Aide", initiallyExpanded = true) { Text("Le reste à vivre est votre revenu moins vos charges fixes.") }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun RowsPreview() = FinoraTheme {
    Column {
        SectionHeading("Plans", actionLabel = "Tout voir", onAction = {})
        ActionRow(title = "Budgets", value = "4 actifs", onClick = {})
        ActionRow(title = "Objectifs", supporting = "2 en cours", onClick = {})
        TaskListRow(title = "Ajouter votre salaire", status = "Terminé", statusTone = FinoraTone.Positive, onClick = {})
        TaskListRow(title = "Créer un budget", status = "À faire", onClick = {})
    }
}

// ---------------------------------------------------------------------------- Grouped list rows

/**
 * Lazy-list rows drawn as one card: item [index] of [lastIndex]+1 gets the card colour, gutter
 * margins, and rounded corners only at the ends of the group (like FinoraGroup, but per item so
 * the list stays lazy).
 */
fun Modifier.groupedItem(index: Int, lastIndex: Int): Modifier = groupedItem(first = index == 0, last = index == lastIndex)

/** Same, when the group's bounds are known as flags (e.g. one day of a paged list). */
fun Modifier.groupedItem(first: Boolean, last: Boolean): Modifier = composed {
    val r = com.finora.app.ui.theme.FinoraRadius.card
    val top = if (first) r else 0.dp
    val bottom = if (last) r else 0.dp
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(top, top, bottom, bottom)
    this
        .padding(horizontal = FinoraSpacing.gutter)
        // Clipped, so a swipe-to-delete background stays inside the card's corners.
        .clip(shape)
        .background(MaterialTheme.colorScheme.card)
        // A lone row gets a little breathing room top and bottom.
        .padding(vertical = if (first && last) FinoraSpacing.xs else 0.dp)
}

/**
 * A progress ring around a tinted disc holding a letter or an icon: the list "face" of a goal or a
 * debt. Decorative (the row's text carries the value). [done] turns the ring and disc green.
 */
@Composable
fun ProgressAvatar(
    progress: Float,
    accent: Int,
    modifier: Modifier = Modifier,
    done: Boolean = false,
    letter: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val cs = MaterialTheme.colorScheme
    val tone = cs.accent(accent)
    val disc = if (done) cs.positiveContainer else tone.container
    val ink = if (done) cs.positive else tone.content // green ink stays ≥ 3:1 on the green tint (icon)
    Box(modifier.size(FinoraSpacing.minTouch).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Box(Modifier.size(FinoraSpacing.minTouch - com.finora.app.ui.theme.FinoraBorder.bar * 2).background(disc, CircleShape))
        when {
            done -> Icon(androidx.compose.material.icons.Icons.Rounded.Check, null, tint = ink, modifier = Modifier.size(20.dp))
            icon != null -> Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
            letter != null -> Text(letter, style = MaterialTheme.typography.titleSmall, color = ink)
        }
        FinoraDualRing(
            progress = if (done) 1f else progress,
            timeProgress = null,
            size = FinoraSpacing.minTouch,
            strokeWidth = com.finora.app.ui.theme.FinoraBorder.bar,
            progressColor = if (done) cs.positive else cs.primary,
        )
    }
}
