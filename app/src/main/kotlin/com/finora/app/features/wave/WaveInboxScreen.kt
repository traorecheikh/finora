package com.finora.app.features.wave

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.finora.app.BuildConfig
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraMenuOption
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.ui.theme.FinoraDuration
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.LocalReducedMotion

private const val ACCEPT = "Ajouter"
private const val IGNORE = "Ignorer"

@Composable
fun WaveInboxScreen(
    viewModel: WaveInboxViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (Long) -> Unit
) {
    val context = LocalContext.current
    val suggestions by viewModel.pendingSuggestions.collectAsState()
    val inFlight by viewModel.inFlightIds.collectAsState()
    // Saved as Boolean? (true = accept all, false = ignore all) so it survives rotation.
    var bulkAccept by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(true) }
    val snackbarHostState = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbarHostState)
    val reduced = LocalReducedMotion.current

    // Re-check on every resume: the user comes back from the system settings page.
    LifecycleResumeEffect(Unit) {
        connected = isWaveListenerEnabled(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is WaveInboxEvent.Handled -> undo.show(
                    this, event.message,
                    onUndo = { viewModel.undo(event.token) },
                    onExpire = { viewModel.clearUndo() }
                )
                is WaveInboxEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = {
            FinoraTopBar(title = "Wave", onBack = onNavigateBack) {
                if (suggestions.size > 1 || BuildConfig.DEBUG) {
                    Box {
                        FinoraIconButton(onClick = { menuOpen = true }, icon = Icons.Rounded.MoreVert, contentDescription = "Options")
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            if (suggestions.size > 1) {
                                FinoraMenuOption("Tout ajouter", Icons.Rounded.Check) { menuOpen = false; bulkAccept = true }
                                FinoraMenuOption("Tout ignorer", Icons.Rounded.Close) { menuOpen = false; bulkAccept = false }
                            }
                            if (BuildConfig.DEBUG) {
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
                    Column(
                        Modifier.padding(FinoraSpacing.m),
                        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
                    ) {
                        InsetText("Autorisez Finora à lire vos notifications Wave")
                        FinoraButton(onClick = { openNotificationListenerSettings(context) }, text = "Autoriser l'accès")
                    }
                }
            }
            if (suggestions.isEmpty()) {
                item(key = "empty") {
                    FinoraEmptyState(icon = Icons.Rounded.Wallet, title = "Aucune opération Wave à valider")
                }
            }
            items(suggestions, key = { it.id }) { suggestion ->
                WaveSuggestionRow(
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

    bulkAccept?.let { accept ->
        val total = suggestions.sumOf { viewModel.bookedAmountFor(it) }
        val verb = if (accept) ACCEPT else IGNORE
        FinoraConfirmDialog(
            title = "$verb ${suggestions.size} opérations ?",
            body = "Total : ${total.formatFcfaFr()}",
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
        Row(
            Modifier.fillMaxWidth().padding(start = FinoraSpacing.m, end = FinoraSpacing.m, bottom = FinoraSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
        ) {
            FinoraButton(
                onClick = onAccept,
                text = ACCEPT,
                enabled = !busy,
                variant = FinoraButtonVariant.Primary,
                fullWidth = false,
            )
            FinoraTextButton(text = IGNORE, onClick = onIgnore, enabled = !busy)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
