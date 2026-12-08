package com.finora.app.core.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import com.finora.app.ui.theme.divider
import com.finora.app.ui.theme.pressScale
import com.finora.app.ui.theme.surfacePressed
import com.finora.app.ui.theme.warning

/**
 * Two concentric rings for goals and debts.
 * Outer ring = money progress (0..1), inner ring = time elapsed (0..1, optional).
 * Track is the divider token; fills are ink and muted text (neutral, no accent colours).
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
                style = Stroke(width = strokePx, cap = StrokeCap.Butt),
            )
            if (timeProgress != null) {
                val padding = strokePx + 4.dp.toPx()
                val inner = Size(this.size.width - padding * 2, this.size.width - padding * 2)
                drawArc(track, 0f, 360f, false, Offset(padding, padding), inner, style = Stroke(width = innerStrokePx))
                drawArc(
                    timeColor, -90f, timeProgress.coerceIn(0f, 1f) * 360f, false, Offset(padding, padding), inner,
                    style = Stroke(width = innerStrokePx, cap = StrokeCap.Butt),
                )
            }
        }
    }
}

/**
 * GOV.UK form group: optional bold [label], optional muted [hint], then the red [error]
 * message ABOVE the control, then [content]. With an error, a 4dp red bar runs down the
 * left of the whole group. Use it to wrap any custom control so errors look the same
 * everywhere. Text fields, radios and checkboxes in this package already use it.
 * [labelIsHeading] marks the label as a heading (QuestionPage: the question is the H1).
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (error != null) drawRect(red, size = Size(FinoraBorder.bar.toPx(), size.height))
            }
            .padding(start = if (error != null) FinoraSpacing.m else 0.dp),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
    ) {
        if (label != null) {
            Text(
                label,
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = if (labelIsHeading) Modifier.semantics { heading() } else Modifier,
            )
        }
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.titleSmall,
                color = red,
                modifier = Modifier.semantics { contentDescription = "Erreur : $error" },
            )
        }
        Column(Modifier.padding(top = if (label != null || hint != null || error != null) FinoraSpacing.xs else 0.dp)) {
            content()
        }
    }
}

/**
 * Text input. Label above (bold), optional [hint] and [error] (GOV.UK placement), 2dp border
 * in the border token, ink border plus yellow focus ring while editing, red border on error.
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
    containerColor: Color = MaterialTheme.colorScheme.surface,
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
    FinoraFormGroup(label = label, hint = hint, error = error, modifier = modifier) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .finoraFocus(underline = false)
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
                val borderColor = when {
                    error != null -> cs.error
                    isFocused -> cs.primary
                    else -> cs.outline
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = FinoraSpacing.minTouch)
                        .background(if (enabled) containerColor else cs.surfaceVariant, shape)
                        .border(FinoraBorder.input, borderColor, shape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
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
    /** Ink fill, background-coloured text. The main action ("Continuer", "Enregistrer"). */
    Primary,
    /** Light grey fill, text colour, 2dp bottom edge. Secondary actions. */
    Secondary,
    /** Red fill. Destructive actions only ("Supprimer le budget"). */
    Warning,
}

/**
 * GOV.UK-style button. Full width by default (forms); min height 48dp; scales to 0.97 on
 * press; yellow focus ring for keyboard users. Label says what happens ("Ajouter la dépense").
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
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val (variantBg, variantFg) = when (variant) {
        FinoraButtonVariant.Primary -> cs.primary to cs.onPrimary
        FinoraButtonVariant.Secondary -> (if (pressed) cs.surfacePressed else cs.surfaceVariant) to cs.onSurface
        FinoraButtonVariant.Warning -> cs.error to cs.onError
    }
    val bg = if (containerColor.isSpecified) containerColor else variantBg
    val fg = if (contentColor.isSpecified) contentColor else variantFg
    val edge = cs.outline
    Surface(
        onClick = onClick,
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .pressScale(interaction, enabled)
            .finoraFocus(),
        enabled = enabled,
        shape = FinoraShapes.small,
        color = if (enabled) bg else bg.copy(alpha = 0.5f),
        contentColor = if (enabled) fg else fg.copy(alpha = 0.6f),
        interactionSource = interaction,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = FinoraSpacing.minTouch)
                .drawBehind {
                    if (variant == FinoraButtonVariant.Secondary && !containerColor.isSpecified) {
                        val h = 2.dp.toPx()
                        drawRect(edge, topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
                    }
                }
                .padding(horizontal = FinoraSpacing.m, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Link-style button: underlined text, no fill. For tertiary actions ("Annuler",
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
            )
            .padding(horizontal = FinoraSpacing.xs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = TextDecoration.Underline),
            color = if (enabled) tint else tint.copy(alpha = 0.5f),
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
            .finoraFocus(cornerRadius = 0.dp)
            .background(if (pressed) MaterialTheme.colorScheme.surfacePressed else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = FinoraSpacing.m, vertical = 12.dp),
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
    iconSize: Dp = 24.dp
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(size.coerceAtLeast(FinoraSpacing.minTouch))
            .pressScale(interaction)
            .finoraFocus(cornerRadius = size / 2),
        shape = CircleShape,
        color = containerColor,
        interactionSource = interaction,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize), tint = iconColor)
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
