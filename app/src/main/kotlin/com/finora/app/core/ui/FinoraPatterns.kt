package com.finora.app.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import com.finora.app.ui.theme.lead
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.negativeContainer
import com.finora.app.ui.theme.positive
import com.finora.app.ui.theme.positiveContainer
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.surfacePressed

// =========================================================================================
// GOV.UK Design System patterns for Compose. See core/ui/DESIGN.md for when to use each.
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
            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
            color = ink,
        )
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
        if (onBack != null) {
            FinoraBackLink(onClick = onBack, modifier = Modifier.padding(horizontal = FinoraSpacing.s))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.m),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
        ) {
            if (error != null) ErrorSummary(errors = listOf(error to onErrorClick))
            if (caption != null) {
                Text(caption, style = MaterialTheme.typography.lead, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FinoraFormGroup(
                label = title,
                hint = hint,
                error = error,
                labelStyle = MaterialTheme.typography.headlineLarge,
                labelIsHeading = true,
                content = content,
            )
        }
        Box(Modifier.fillMaxWidth().padding(FinoraSpacing.m)) {
            FinoraButton(onClick = onPrimary, text = primaryLabel, enabled = primaryEnabled)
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
            .finoraFocus()
            .focusRequester(focus)
            .focusable()
            .border(FinoraBorder.bar, red, FinoraShapes.small)
            .padding(FinoraSpacing.m)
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
                    style = MaterialTheme.typography.titleSmall.copy(textDecoration = TextDecoration.Underline),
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
fun SummaryList(rows: List<SummaryRow>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.s),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            ) {
                Column(Modifier.weight(1f).padding(vertical = FinoraSpacing.s)) {
                    Text(row.key, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(row.value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                if (row.onChange != null) {
                    FinoraTextButton(
                        text = row.changeLabel,
                        onClick = row.onChange,
                        modifier = Modifier.semantics { contentDescription = "${row.changeLabel} ${row.key.lowercase()}" },
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
            .background(cs.primary, FinoraShapes.small)
            .padding(horizontal = FinoraSpacing.l, vertical = FinoraSpacing.xl)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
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
    FinoraFormGroup(label = legend, hint = hint, error = error, modifier = modifier, labelStyle = MaterialTheme.typography.titleMedium) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            options.forEach { option ->
                val isSelected = option == selected
                ChoiceRow(
                    label = optionLabel(option),
                    hint = optionHint(option),
                    toggle = { interaction ->
                        selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(option) },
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
    ChoiceRow(
        label = label,
        hint = hint,
        modifier = modifier,
        toggle = { interaction ->
            toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
        },
    ) { CheckMark(checked) }
}

@Composable
private fun ChoiceRow(
    label: String,
    hint: String?,
    modifier: Modifier = Modifier,
    toggle: Modifier.(MutableInteractionSource) -> Modifier,
    mark: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSpacing.minTouch)
            .finoraFocus()
            .background(if (pressed) MaterialTheme.colorScheme.surfacePressed else Color.Transparent, FinoraShapes.small)
            .toggle(interaction)
            .padding(vertical = FinoraSpacing.s, horizontal = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(24.dp).border(FinoraBorder.input, ink, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(12.dp).background(ink, CircleShape))
    }
}

@Composable
private fun CheckMark(checked: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(24.dp).border(FinoraBorder.input, ink, FinoraShapes.none),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
    }
}

// ---------------------------------------------------------------------------- Text blocks

/** Inset text: a quote or important aside, with a grey left bar. Not for warnings. */
@Composable
fun InsetText(text: String, modifier: Modifier = Modifier) {
    val bar = MaterialTheme.colorScheme.outlineVariant
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .drawBehind { drawRect(bar, size = Size(FinoraBorder.bar.toPx() * 2, size.height)) }
            .padding(start = FinoraSpacing.m + FinoraBorder.bar, top = FinoraSpacing.s, bottom = FinoraSpacing.s),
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
        FinoraTone.Neutral -> cs.surfacePressed to cs.onSurface
        FinoraTone.Positive -> cs.positiveContainer to cs.positive
        FinoraTone.Negative -> cs.negativeContainer to cs.negative
    }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier = modifier
            .background(bg, FinoraShapes.small)
            .padding(horizontal = FinoraSpacing.s, vertical = 2.dp),
    )
}

/**
 * Warning text: bold "!" in an ink circle plus bold text. For consequences the user must not
 * miss ("Vous ne pourrez pas annuler"). Announced as "Attention : <text>".
 */
@Composable
fun WarningText(text: String, modifier: Modifier = Modifier, assistiveLabel: String = "Attention") {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "$assistiveLabel : $text" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        Box(Modifier.size(32.dp).background(cs.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text("!", style = MaterialTheme.typography.titleLarge, color = cs.onPrimary)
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
    val bar = MaterialTheme.colorScheme.outlineVariant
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
                tint = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                summary,
                style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        AnimatedVisibility(visible = expanded, enter = finoraExpand(reduced), exit = finoraCollapse(reduced)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind { drawRect(bar, size = Size(FinoraBorder.bar.toPx(), size.height)) }
                    .padding(start = FinoraSpacing.m + FinoraBorder.bar, top = FinoraSpacing.s, bottom = FinoraSpacing.s),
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
        modifier = modifier.fillMaxWidth().padding(top = FinoraSpacing.l, bottom = FinoraSpacing.xs),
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
) {
    FinoraRow(onClick = onClick, modifier = modifier, showDivider = showDivider) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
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
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        RowChevron()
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
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FinoraTag(text = status, tone = statusTone)
    }
}

/**
 * Base for full-width rows: 48dp+ min height, 16dp side padding, pressed background and
 * 0.98 press scale, optional divider. Content is a Row (centre-aligned). Use it to build
 * list items that are not covered by [ActionRow].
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
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .pressScale(interaction, pressedScale = 0.98f)
                .finoraFocus(cornerRadius = 0.dp)
                .background(if (pressed) MaterialTheme.colorScheme.surfacePressed else Color.Transparent)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = onClickLabel,
                    onClick = onClick,
                )
                .padding(horizontal = FinoraSpacing.m, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            content = content,
        )
        if (showDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
