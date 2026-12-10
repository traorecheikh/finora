package com.finora.app.core.ui

import com.finora.app.ui.theme.FinoraRadius
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.card
import com.finora.app.ui.theme.divider
import com.finora.app.ui.theme.negativeContainer
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.surfacePressed
import com.finora.app.ui.theme.warning

/**
 * Two concentric rings for goals and debts.
 * Outer ring = money progress (0..1), inner ring = time elapsed (0..1, optional).
 * Track is the divider token; fills are the accent and amber, with round caps.
 */
@Composable
fun FinoraDualRing(
    progress: Float,
    timeProgress: Float?,
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
    strokeWidth: Dp = 8.dp,
    progressColor: Color = MaterialTheme.colorScheme.primary,
    timeColor: Color = MaterialTheme.colorScheme.warning
) {
    val track = MaterialTheme.colorScheme.divider
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val innerStrokePx = (strokeWidth / 2f).toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(width = strokePx))
            drawArc(
                progressColor, -90f, progress.coerceIn(0f, 1f) * 360f, false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (timeProgress != null) {
                val padding = strokePx + 4.dp.toPx()
                val inner = Size(this.size.width - padding * 2, this.size.width - padding * 2)
                drawArc(track, 0f, 360f, false, Offset(padding, padding), inner, style = Stroke(width = innerStrokePx))
                drawArc(
                    timeColor, -90f, timeProgress.coerceIn(0f, 1f) * 360f, false, Offset(padding, padding), inner,
                    style = Stroke(width = innerStrokePx, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * Form group (HeroUI layout): optional [label], optional muted [hint], the control, then the
 * red [error] with an icon UNDER the control. Wrap any custom control in it so labels and
 * errors look the same everywhere. [labelIsHeading] marks the label as a heading.
 */
@Composable
fun FinoraFormGroup(
    label: String?,
    modifier: Modifier = Modifier,
    hint: String? = null,
    error: String? = null,
    labelStyle: TextStyle = MaterialTheme.typography.titleSmall,
    labelIsHeading: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val red = MaterialTheme.colorScheme.error
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            Text(
                label.frTypo(),
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = if (labelIsHeading) Modifier.semantics { heading() } else Modifier,
            )
        }
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Label and hint hug each other (6dp); the control gets air above it (6 + 8 = 14dp).
        Column(Modifier.padding(top = if (label != null || hint != null) 8.dp else 0.dp)) { content() }
        if (error != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Erreur : $error" },
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = red, modifier = Modifier.size(20.dp)) // inline status icons: 20dp everywhere
                Text(error, style = MaterialTheme.typography.bodySmall, color = red)
            }
        }
    }
}

/**
 * Text input: 56dp, 18dp radius, subdued fill, persistent label above. No outline at rest,
 * 2dp primary ring while editing, error ring + tint on error. One ring only.
 * Avoid [placeholder]: put guidance in [hint]. Pass `label = null` inside a [QuestionPage]
 * (the page title is the label) and give [placeholder] or rely on the page heading.
 */
@Composable
fun FinoraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    leadingIconComposable: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    shape: Shape = FinoraShapes.small,
    error: String? = null,
    hint: String? = null,
    accessibilityLabel: String? = null,
    errorMessage: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val a11yError = error ?: errorMessage
    // Cursor at the end of a pre-filled value (editing "Loyer" types after it, not before).
    // Selection is kept while the text matches; a change from outside lands the cursor at the end.
    var editing by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (editing.text == value) editing else TextFieldValue(value, TextRange(value.length))
    FinoraFormGroup(label = label, hint = hint, error = error, modifier = modifier) {
        BasicTextField(
            value = shown,
            onValueChange = { next ->
                editing = next
                if (next.text != value) onValueChange(next.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    (label ?: accessibilityLabel ?: placeholder)?.let { contentDescription = it }
                    if (a11yError != null) error(a11yError)
                },
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else maxLines,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            cursorBrush = SolidColor(cs.primary),
            decorationBox = { innerTextField ->
                val ringColor = when {
                    error != null -> cs.error
                    isFocused -> cs.primary
                    else -> Color.Transparent
                }
                val fill = when {
                    !enabled -> cs.surfaceVariant.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.disabled)
                    error != null && !isFocused -> cs.negativeContainer
                    else -> containerColor
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .background(fill, shape)
                        .border(FinoraBorder.input, ringColor, shape)
                        .padding(horizontal = FinoraSpacing.m, vertical = if (singleLine) FinoraSpacing.sm else FinoraSpacing.m),
                    // Multi-line fields write from the top, like paper; single-line ones centre.
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
                ) {
                    if (leadingIconComposable != null) {
                        leadingIconComposable()
                    } else if (leadingIcon != null) {
                        Icon(leadingIcon, contentDescription = null, tint = cs.onSurfaceVariant)
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = textStyle.copy(color = cs.onSurfaceVariant))
                        }
                        innerTextField()
                    }
                    if (trailingIcon != null) trailingIcon()
                }
            }
        )
    }
}

/**
 * Bottom sheet with title and close button. Pass [isDirty] for forms: closing then asks
 * before discarding input (see [GuardedBottomSheet]).
 */
@Composable
fun FinoraBottomSheet(
    onDismissRequest: () -> Unit,
    title: String? = null,
    isDirty: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    GuardedBottomSheet(isDirty = isDirty, onDismiss = onDismissRequest, title = title, content = content)
}

/** Button styles. One Primary per screen; Warning only for destructive actions. */
enum class FinoraButtonVariant {
    /** Solid forest primary. The main action ("Continuer", "Enregistrer"). One per screen. */
    Primary,
    /** Sage tinted surface. Secondary actions; never competes with Primary. */
    Secondary,
    /** Red fill. Destructive actions only ("Supprimer le budget"). */
    Warning,
}

/**
 * Capsule button. Full width by default (forms); 56dp min height, 24dp side padding; scales
 * to 0.97 on press and springs back; focus ring for keyboard users only. Label says what happens ("Ajouter la dépense").
 * [containerColor]/[contentColor] are legacy overrides; prefer [variant].
 */
@Composable
fun FinoraButton(
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    variant: FinoraButtonVariant = FinoraButtonVariant.Primary,
    fullWidth: Boolean = true,
    leadingIcon: ImageVector? = null,
    loading: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val (variantBg, variantFg) = when (variant) {
        FinoraButtonVariant.Primary -> cs.primary to cs.onPrimary
        FinoraButtonVariant.Secondary -> cs.primaryContainer to cs.onPrimaryContainer
        FinoraButtonVariant.Warning -> cs.error to cs.onError
    }
    val baseBg = if (containerColor.isSpecified) containerColor else variantBg
    val fg = if (contentColor.isSpecified) contentColor else variantFg
    // Subtle tonal response on press, on top of the scale (DESIGN.md section 9).
    // Same for every variant: the secondary button no longer turns see-through when pressed.
    val bg = if (pressed) fg.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.pressed).compositeOver(baseBg) else baseBg
    Surface(
        onClick = { if (!loading) onClick() },
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .semantics { if (loading) stateDescription = "En cours" }
            .pressScale(interaction, enabled)
            .finoraFocus(cornerRadius = FinoraRadius.dialog),
        enabled = enabled,
        shape = FinoraShapes.pill,
        color = if (enabled) bg else bg.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.disabled),
        contentColor = if (enabled) fg else fg.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.disabled),
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(horizontal = FinoraSpacing.l, vertical = FinoraSpacing.m),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Loading keeps the label (and so the width); a small spinner replaces the icon.
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            } else if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Link-style button: accent bold text, no fill. For tertiary actions ("Annuler",
 * "Je ne connais pas le montant"). 48dp tall touch target.
 */
@Composable
fun FinoraTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
) {
    val interaction = remember { MutableInteractionSource() }
    val tint = if (color.isSpecified) color else MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .sizeIn(minHeight = FinoraSpacing.minTouch, minWidth = FinoraSpacing.minTouch)
            .pressScale(interaction, enabled)
            .finoraFocus()
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        // No inner side padding: the label lines up exactly with the text above it.
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) tint else tint.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.disabled),
        )
    }
}

/**
 * Menu row used inside sheets (icon + label). Full-width, square, pressed = surfacePressed.
 * For navigation menus with a value and chevron prefer [ActionRow].
 */
@Composable
fun FinoraMenuOption(
    text: String,
    icon: ImageVector,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FinoraSpacing.minTouch)
            .finoraFocus()
            .background(if (pressed) MaterialTheme.colorScheme.surfacePressed else Color.Transparent, FinoraShapes.small)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
    }
}

/**
 * 48dp icon-only button. Always pass [contentDescription] (French verb: "Fermer", "Modifier").
 * Transparent by default; scales on press.
 */
@Composable
fun FinoraIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    iconColor: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(size.coerceAtLeast(FinoraSpacing.minTouch))
            .pressScale(interaction)
            .finoraFocus(cornerRadius = size / 2),
        shape = CircleShape,
        color = containerColor,
        interactionSource = interaction,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize), tint = if (enabled) iconColor else iconColor.copy(alpha = com.finora.app.ui.theme.FinoraAlpha.disabled))
        }
    }
}

/** Trailing chevron used by rows. Decorative (no content description). */
@Composable
internal fun RowChevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
    )
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun ButtonsPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FinoraButton(onClick = {}, text = "Continuer")
        FinoraButton(onClick = {}, text = "Ajouter une autre dépense", variant = FinoraButtonVariant.Secondary)
        FinoraButton(onClick = {}, text = "Supprimer le budget", variant = FinoraButtonVariant.Warning)
        FinoraTextButton(text = "Annuler", onClick = {})
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TextFieldPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp).widthIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        FinoraTextField(value = "", onValueChange = {}, label = "Nom du budget", hint = "Par exemple, Courses")
        FinoraTextField(value = "", onValueChange = {}, label = "Nom du budget", error = "Entrez le nom du budget")
    }
}
