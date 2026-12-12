package com.finora.app.features.wave

import com.finora.app.core.compat.currentTimeMillis
import com.finora.app.core.platform.BuildInfo

import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.finora.app.core.platform.rememberWaveListenerControl
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraMenuOption
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.LocalReducedMotion
import com.finora.app.ui.theme.raised
import kotlinx.coroutines.delay

private const val ACCEPT = "Ajouter"
private const val IGNORE = "Ignorer"

@Composable
fun WaveInboxScreen(
    viewModel: WaveInboxViewModel = koinViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (Long) -> Unit
) {
    val waveListener = rememberWaveListenerControl()
    val suggestions by viewModel.pendingSuggestions.collectAsState()
    val inFlight by viewModel.inFlightIds.collectAsState()
    // Saved as Boolean? (true = accept all, false = ignore all) so it survives rotation.
    var bulkAccept by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(true) }
    val snackbarHostState = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbarHostState)
    val reduced = LocalReducedMotion.current
    val haptics = rememberFinoraHaptics()
    // No loading flag in the view model: wait for the page transition before saying "nothing
    // to validate", so the empty state never flashes while Room answers.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(FinoraDuration.PAGE.toLong()); settled = true }

    // Re-check on every resume: the user comes back from the system settings page.
    LifecycleResumeEffect(Unit) {
        connected = waveListener.isEnabled()
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is WaveInboxEvent.Handled -> {
                    // The haptic confirms what was written, so it comes with the receipt.
                    if (event.token.kind == WaveUndoToken.Kind.ACCEPTED) haptics.confirm()
                    undo.show(
                    this, event.message,
                    onUndo = { viewModel.undo(event.token) },
                    onExpire = { viewModel.clearUndo() }
                )
                }
                is WaveInboxEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = {
            FinoraTopBar(title = "Wave", onBack = onNavigateBack) {
                if (suggestions.size > 1 || BuildInfo.isDebug) {
                    Box {
                        FinoraIconButton(onClick = { menuOpen = true }, icon = Icons.Rounded.MoreVert, contentDescription = "Plus d'actions")
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            shape = FinoraShapes.small,
                            containerColor = MaterialTheme.colorScheme.raised,
                            tonalElevation = 0.dp,
                        ) {
                            if (suggestions.size > 1) {
                                FinoraMenuOption("Tout ajouter", Icons.Rounded.Check) { menuOpen = false; bulkAccept = true }
                                FinoraMenuOption("Tout ignorer", Icons.Rounded.Close) { menuOpen = false; bulkAccept = false }
                            }
                            if (BuildInfo.isDebug) {
                                FinoraMenuOption("Simuler", Icons.Rounded.Add) { menuOpen = false; viewModel.simulateWaveSuggestion() }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = FinoraSpacing.l),
        ) {
            if (!connected) {
                item(key = "permission") {
                    FinoraCard(
                        Modifier.padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.s),
                        tone = FinoraCardTone.Sand,
                    ) {
                        Icon(Icons.Rounded.NotificationsOff, contentDescription = null, modifier = Modifier.size(24.dp))
                        Text("Wave n'est pas connecté", style = MaterialTheme.typography.titleMedium, color = LocalContentColor.current)
                        Text(
                            "Autorisez Finora à lire vos notifications Wave. Tout reste sur votre téléphone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.height(FinoraSpacing.xs))
                        FinoraButton(onClick = { waveListener.openSettings() }, text = "Autoriser l'accès")
                    }
                }
            }
            if (suggestions.isNotEmpty()) {
                item(key = "count") {
                    Text(
                        if (suggestions.size == 1) "1 opération à valider" else "${suggestions.size} opérations à valider",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, top = FinoraSpacing.s, bottom = FinoraSpacing.xs),
                    )
                }
            } else if (settled) {
                item(key = "empty") {
                    FinoraEmptyState(
                        accent = 1,
                        icon = Icons.Rounded.Wallet,
                        title = if (connected) "Tout est à jour" else "Aucune opération Wave à valider",
                        body = if (connected) "Les nouvelles opérations Wave apparaîtront ici." else null,
                        modifier = Modifier.fillParentMaxHeight(0.7f),
                    )
                }
            }
            items(suggestions, key = { it.id }) { suggestion ->
                WaveSuggestionRow(
                    showDivider = suggestion.id != suggestions.lastOrNull()?.id,
                    suggestion = suggestion,
                    bookedAmount = viewModel.bookedAmountFor(suggestion),
                    busy = suggestion.id in inFlight,
                    onAccept = { viewModel.accept(suggestion.id) },
                    onIgnore = { viewModel.ignore(suggestion.id) },
                    onEdit = { onNavigateToEdit(suggestion.id) },
                    // Accept/ignore happen several times a day: no entrance, only a short
                    // collapse of the handled row (fade + others slide up), fade only when reduced.
                    modifier = Modifier.animateItem(
                        fadeInSpec = null,
                        placementSpec = if (reduced) snap() else tween(FinoraDuration.SMALL, easing = FinoraEasing.Out),
                        fadeOutSpec = tween(
                            if (reduced) FinoraDuration.REDUCED_FADE else FinoraDuration.SMALL,
                            easing = FinoraEasing.Out,
                        ),
                    ),
                )
            }
        }
    }

    val amountsHidden = com.finora.app.core.ui.LocalAmountsHidden.current
    bulkAccept?.let { accept ->
        val total = suggestions.sumOf { viewModel.bookedAmountFor(it) }
        val verb = if (accept) ACCEPT else IGNORE
        FinoraConfirmDialog(
            title = "$verb ${suggestions.size} opérations ?".frTypo(),
            body = "Total : ${if (amountsHidden) com.finora.app.core.ui.HIDDEN_AMOUNT else total.formatFcfaFr()}".frTypo(),
            confirmLabel = verb,
            destructive = !accept,
            onConfirm = {
                bulkAccept = null
                if (accept) viewModel.acceptAll() else viewModel.ignoreAll()
            },
            onDismiss = { bulkAccept = null }
        )
    }
}

/** One Wave suggestion: tap the row to edit it, or use the two buttons. */
@Composable
fun WaveSuggestionRow(
    suggestion: WaveSuggestion,
    bookedAmount: Long,
    busy: Boolean,
    onAccept: () -> Unit,
    onIgnore: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    val income = suggestion.type == TransactionType.INCOME
    Column(
        modifier.fillMaxWidth().semantics {
            customActions = listOf(
                CustomAccessibilityAction(ACCEPT) { onAccept(); true },
                CustomAccessibilityAction(IGNORE) { onIgnore(); true },
            )
        }
    ) {
        FinoraRow(onClick = onEdit, onClickLabel = "Modifier", showDivider = false) {
            Column(Modifier.weight(1f)) {
                Text(
                    suggestion.counterparty,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    suggestion.detectedAt.formatDateTimeFr(),
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MoneyText(
                amount = bookedAmount,
                tone = if (income) FinoraTone.Positive else FinoraTone.Negative,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        // Secondary, not Primary: a list of solid forest buttons would shout. Aligned with the text.
        Row(
            Modifier.fillMaxWidth().padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, bottom = FinoraSpacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
        ) {
            FinoraButton(
                onClick = onAccept,
                text = ACCEPT,
                loading = busy,
                variant = FinoraButtonVariant.Secondary,
                leadingIcon = Icons.Rounded.Check,
                fullWidth = false,
            )
            FinoraTextButton(text = IGNORE, onClick = onIgnore, enabled = !busy)
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = FinoraSpacing.gutter),
            )
        }
    }
}

@Preview
@Composable
private fun WaveSuggestionRowPreview() = FinoraTheme {
    WaveSuggestionRow(
        suggestion = WaveSuggestion(
            amount = 12_500, type = TransactionType.EXPENSE, counterparty = "Boutique Ndeye Fatou, Sacré-Cœur 3",
            rawText = "", detectedAt = currentTimeMillis(),
        ),
        bookedAmount = 12_500,
        busy = false,
        onAccept = {},
        onIgnore = {},
        onEdit = {},
    )
}
