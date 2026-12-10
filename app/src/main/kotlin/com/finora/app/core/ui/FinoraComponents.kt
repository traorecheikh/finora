// READY: signatures below are stable; other screens may depend on them.
package com.finora.app.core.ui

import com.finora.app.ui.theme.accent
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.surfacePressed
import com.finora.app.ui.theme.tabular
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Narrow no-break space used for FCFA thousands grouping ("12 500"). */
const val FCFA_GROUP_SEPARATOR = '\u202F'

/** Max digits accepted by [FinoraAmountField] (999 milliards FCFA). */
const val FCFA_MAX_DIGITS = 12

/** Groups a digit string by thousands with U+202F: "12500" -> "12 500". Keeps a leading "-". */
fun groupFcfaDigits(raw: String): String {
    val negative = raw.startsWith("-")
    val digits = raw.removePrefix("-")
    val grouped = digits.reversed().chunked(3).joinToString(FCFA_GROUP_SEPARATOR.toString()).reversed()
    return if (negative) "-$grouped" else grouped
}

/** Keeps only digits (and one leading "-" when [allowNegative]), max [FCFA_MAX_DIGITS] digits. */
fun sanitizeAmountInput(input: String, allowNegative: Boolean = false): String {
    val negative = allowNegative && input.trimStart().startsWith("-")
    val digits = input.filter { it in '0'..'9' }.trimStart('0').take(FCFA_MAX_DIGITS)
    val normalized = if (digits.isEmpty() && input.any { it in '0'..'9' }) "0" else digits
    return if (negative) "-$normalized" else normalized
}

/** Displays raw digits grouped by thousands; the stored value stays digits only. */
private object FcfaGroupingTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = groupFcfaDigits(raw)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                // Count characters in [out] until [offset] raw characters have been passed.
                var seen = 0
                var i = 0
                while (seen < offset && i < out.length) {
                    if (out[i] != FCFA_GROUP_SEPARATOR) seen++
                    i++
                }
                return i
            }

            override fun transformedToOriginal(offset: Int): Int =
                out.take(offset.coerceAtMost(out.length)).count { it != FCFA_GROUP_SEPARATOR }
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}

/**
 * FCFA amount input. [value] holds digits only ("12500"); the field shows "12 500" with a
 * "FCFA" suffix, tabular figures. Number keyboard, paste is cleaned (spaces, dots, letters
 * dropped), max 12 digits. Validate in the caller on submit or via [onBlur]; [error] is shown
 * above the input with the red bar (GOV.UK). Pass [hint] for guidance ("Montant total, sans les frais").
 */
@Composable
fun FinoraAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    allowNegative: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: () -> Unit = {},
    onBlur: () -> Unit = {},
    hint: String? = null,
) {
    var hadFocus by remember { mutableStateOf(false) }
    FinoraTextField(
        value = value,
        onValueChange = { onValueChange(sanitizeAmountInput(it, allowNegative)) },
        label = label,
        hint = hint,
        error = error,
        trailingIcon = {
            Text("FCFA", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        singleLine = true,
        visualTransformation = FcfaGroupingTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        // Amounts are typed larger and semibold than ordinary text: the number is the point of the field.
        textStyle = MaterialTheme.typography.titleMedium.tabular.copy(color = MaterialTheme.colorScheme.onSurface),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (hadFocus && !it.hasFocus) onBlur()
                hadFocus = it.hasFocus
            },
    )
}

/**
 * Confirmation dialog. [title] is a question naming the object ("Supprimer 3 dépenses ?"),
 * [body] states the consequence, [confirmLabel] is a verb ("Supprimer"). Dismiss = "Annuler".
 * [destructive] makes the confirm button red (Warning variant).
 * Shown as a short bottom sheet so both answers are under the thumb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinoraConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean,
    body: String? = null,
    dismissLabel: String = "Annuler",
    /** False for a plain acknowledgement: one button, never two that do the same thing. */
    showDismiss: Boolean = true,
) {
    // A question at the bottom of the screen, not a box in the middle: both answers are full-width
    // capsules in the thumb zone. The decision comes first; "Annuler" sits just below it.
    val haptics = rememberFinoraHaptics()
    LaunchedEffect(Unit) { if (destructive) haptics.tick() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { SheetHandle() },
        shape = FinoraShapes.sheet,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = FinoraSpacing.gutter)
                .padding(top = FinoraSpacing.s, bottom = FinoraSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        ) {
            Text(
                title.frTypo(),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            if (body != null) {
                Text(body.frTypo(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(FinoraSpacing.m))
            FinoraButton(
                onClick = onConfirm,
                text = confirmLabel,
                variant = if (destructive) FinoraButtonVariant.Warning else FinoraButtonVariant.Primary,
            )
            if (showDismiss) FinoraButton(onClick = onDismiss, text = dismissLabel, variant = FinoraButtonVariant.Secondary)
        }
    }
}

/**
 * Undo snackbar helper. Usage:
 * ```
 * val undo = rememberUndoSnackbar(snackbarHostState)
 * undo.show(scope, "Dépense supprimée", onUndo = { vm.undoDelete() })
 * ```
 * Shows the message with an "Annuler" action for ~10 s; [onExpire] runs when not undone.
 * Render the host with [FinoraSnackbarHost].
 */
class FinoraUndoSnackbar(private val host: SnackbarHostState) {
    suspend fun showAndAwait(message: String, onUndo: () -> Unit, onExpire: () -> Unit = {}) {
        host.currentSnackbarData?.dismiss()
        val result = host.showSnackbar(
            message = message,
            actionLabel = "Annuler",
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) onUndo() else onExpire()
    }

    fun show(scope: CoroutineScope, message: String, onUndo: () -> Unit, onExpire: () -> Unit = {}) {
        scope.launch { showAndAwait(message, onUndo, onExpire) }
    }
}

@Composable
fun rememberUndoSnackbar(snackbarHostState: SnackbarHostState): FinoraUndoSnackbar =
    remember(snackbarHostState) { FinoraUndoSnackbar(snackbarHostState) }

/** Snackbar host: floating 18dp-rounded dark surface, gutter margins, action in sage. Use in every Scaffold. */
@Composable
fun FinoraSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState, modifier) { data ->
        Snackbar(
            snackbarData = data,
            modifier = Modifier.padding(horizontal = FinoraSpacing.gutter - FinoraSpacing.sm, vertical = FinoraSpacing.s),
            shape = FinoraShapes.small,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionColor = MaterialTheme.colorScheme.inversePrimary,
            actionContentColor = MaterialTheme.colorScheme.inversePrimary,
            dismissActionContentColor = MaterialTheme.colorScheme.inverseOnSurface,
        )
    }
}

/**
 * Empty list placeholder: icon, one short line, optional single action (Secondary button).
 * Given the room, it sits a little below the middle of the screen (in reach of the thumb, near
 * the bottom action it points to) rather than stuck under the title.
 */
@Composable
fun FinoraEmptyState(
    icon: ImageVector,
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** One short line of guidance under the title: what to do next. */
    body: String? = null,
    /** The section's colour (0 sage, 1 lilac, 2 sand), so an empty Objectifs is lilac like Objectifs. */
    accent: Int = 0,
) {
    val tone = MaterialTheme.colorScheme.accent(accent)
    Box(modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.BiasAlignment(0f, 0.2f)) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = FinoraSpacing.xl, horizontal = FinoraSpacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
    ) {
        Box(
            Modifier.size(64.dp).background(tone.container, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tone.content, modifier = Modifier.size(32.dp))
        }
        // Title in full ink, guidance in muted ink: two levels, not two greys.
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, // solid token: its 6:1 ratio is measured
                textAlign = TextAlign.Center,
                modifier = Modifier.offset(y = -FinoraSpacing.s),
            )
        }
        if (actionLabel != null && onAction != null) {
            FinoraButton(onClick = onAction, text = actionLabel, variant = FinoraButtonVariant.Secondary, fullWidth = false)
        }
    }
    }
}

/**
 * Skeleton placeholder shown while data loads. Announced once as "Chargement". No shimmer.
 * It waits 250ms before appearing, then fades in: a fast load shows nothing at all instead
 * of a skeleton blinking for one frame.
 */
@Composable
fun FinoraLoading(modifier: Modifier = Modifier, rows: Int = 3) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(250); visible = true }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
        modifier = modifier,
    ) { FinoraLoadingBlocks(rows) }
}

@Composable
private fun FinoraLoadingBlocks(rows: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(FinoraSpacing.gutter)
            .semantics { contentDescription = "Chargement" },
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.sm),
    ) {
        SkeletonBlock(Modifier.fillMaxWidth().height(120.dp))
        repeat(rows) { SkeletonBlock(Modifier.fillMaxWidth(if (it % 2 == 0) 0.9f else 0.6f).height(20.dp)) }
    }
}

@Composable
private fun SkeletonBlock(modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfacePressed, FinoraShapes.card))
}

/**
 * Bottom sheet for forms. When [isDirty], drag-down, scrim tap, close button and Back
 * ask "Abandonner les modifications ?" before calling [onDismiss].
 * 28dp top corners, card colour, no tonal elevation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardedBottomSheet(
    isDirty: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dirty by rememberUpdatedState(isDirty)
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && dirty) {
                askDiscard = true
                false
            } else {
                true
            }
        },
    )
    val requestClose = { if (dirty) askDiscard = true else onDismiss() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // A tall sheet stops under the status bar instead of sliding beneath the clock.
        modifier = Modifier.statusBarsPadding(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { SheetHandle() },
        shape = FinoraShapes.sheet,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !isDirty),
    ) {
        BackHandler(enabled = isDirty) { askDiscard = true }
        Column(Modifier.fillMaxWidth().padding(horizontal = FinoraSpacing.gutter).padding(bottom = FinoraSpacing.xl)) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = FinoraSpacing.m),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title.frTypo(),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    FinoraIconButton(
                        onClick = requestClose,
                        icon = Icons.Rounded.Close,
                        contentDescription = "Fermer",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            }
            content()
        }
    }

    if (askDiscard) {
        FinoraConfirmDialog(
            title = "Abandonner les modifications ?",
            body = "Ce que vous avez saisi sera perdu.",
            confirmLabel = "Abandonner",
            dismissLabel = "Continuer",
            destructive = true,
            onConfirm = { askDiscard = false; onDismiss() },
            onDismiss = { askDiscard = false },
        )
    }
}

/** Screen header: optional back arrow ("Retour"), title as heading, optional actions. */
@Composable
fun FinoraTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = FinoraSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            FinoraIconButton(onClick = onBack, icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
        } else {
            Spacer(Modifier.size(12.dp))
        }
        Text(
            title.frTypo(),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            modifier = Modifier.weight(1f).padding(vertical = FinoraSpacing.s).semantics { heading() },
        )
        actions()
        // Text actions ("Historique") end on the gutter instead of touching the screen edge.
        Spacer(Modifier.size(FinoraSpacing.gutter - FinoraSpacing.xs))
    }
}

/** Time picker dialog (24 h). Returns hour and minute on "Choisir". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinoraTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = initialHour, initialMinute = initialMinute, is24Hour = true)
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = FinoraShapes.dialog,
        containerColor = cs.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text("Heure", style = MaterialTheme.typography.titleLarge) },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = cs.surfacePressed,
                    selectorColor = cs.primary,
                    timeSelectorSelectedContainerColor = cs.primary,
                    timeSelectorSelectedContentColor = cs.onPrimary,
                    timeSelectorUnselectedContainerColor = cs.surfacePressed,
                    timeSelectorUnselectedContentColor = cs.onSurface,
                ),
            )
        },
        dismissButton = { FinoraTextButton(text = "Annuler", onClick = onDismiss) },
        confirmButton = {
            FinoraButton(onClick = { onConfirm(state.hour, state.minute) }, text = "Choisir", fullWidth = false)
        },
    )
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun AmountFieldPreview() = FinoraTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        FinoraAmountField(value = "12500", onValueChange = {}, label = "Montant", error = null, hint = "En FCFA")
        FinoraAmountField(value = "", onValueChange = {}, label = "Montant", error = "Entrez un montant")
        FinoraEmptyState(icon = Icons.Rounded.Close, title = "Aucune dépense ce mois-ci", actionLabel = "Ajouter une dépense", onAction = {})
    }
}

/**
 * Quiet note under a capped text field, shown only in the last quarter of the limit, so a name
 * is never cut off without warning: "Encore 5 caractères" … "Longueur maximale atteinte".
 */
@Composable
fun ColumnScope.CharactersLeft(length: Int, max: Int) {
    if (length < max * 3 / 4) return
    val left = (max - length).coerceAtLeast(0)
    Text(
        when (left) {
            0 -> "Longueur maximale atteinte"
            1 -> "Encore 1 caractère"
            else -> "Encore $left caractères"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.align(Alignment.End),
    )
}
