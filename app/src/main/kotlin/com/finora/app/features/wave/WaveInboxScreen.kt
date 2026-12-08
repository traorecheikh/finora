package com.finora.app.features.wave

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Wallet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.BuildConfig
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.formatDateTimeFr
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private enum class BulkAction { Accept, Ignore }

private const val ACCEPT = "Valider"
private const val IGNORE = "Ignorer"

@Composable
fun WaveInboxScreen(
    viewModel: WaveInboxViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (Long) -> Unit
) {
    val suggestions by viewModel.pendingSuggestions.collectAsState()
    val inFlight by viewModel.inFlightIds.collectAsState()
    var bulk by rememberSaveable { mutableStateOf<BulkAction?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbarHostState)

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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            FinoraTopBar(title = "Wave", onBack = onNavigateBack) {
                if (suggestions.size > 1 || BuildConfig.DEBUG) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (suggestions.size > 1) {
                                DropdownMenuItem(text = { Text("Tout valider") }, onClick = { menuOpen = false; bulk = BulkAction.Accept })
                                DropdownMenuItem(text = { Text("Tout ignorer") }, onClick = { menuOpen = false; bulk = BulkAction.Ignore })
                            }
                            if (BuildConfig.DEBUG) {
                                DropdownMenuItem(text = { Text("Simuler") }, onClick = { menuOpen = false; viewModel.simulateWaveSuggestion() })
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (suggestions.isEmpty()) {
            FinoraEmptyState(icon = Icons.Rounded.Wallet, title = "Aucune opération", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(suggestions, key = { it.id }) { suggestion ->
                    WaveSuggestionItem(
                        suggestion = suggestion,
                        bookedAmount = viewModel.bookedAmountFor(suggestion),
                        busy = suggestion.id in inFlight,
                        onAccept = { viewModel.accept(suggestion.id) },
                        onIgnore = { viewModel.ignore(suggestion.id) },
                        onEdit = { onNavigateToEdit(suggestion.id) }
                    )
                }
            }
        }
    }

    bulk?.let { action ->
        val count = suggestions.size
        val total = suggestions.sumOf { viewModel.bookedAmountFor(it) }
        val accept = action == BulkAction.Accept
        FinoraConfirmDialog(
            title = if (accept) "Valider $count opérations ?" else "Ignorer $count opérations ?",
            body = total.formatFcfa(),
            confirmLabel = if (accept) ACCEPT else IGNORE,
            destructive = !accept,
            onConfirm = {
                bulk = null
                if (accept) viewModel.acceptAll() else viewModel.ignoreAll()
            },
            onDismiss = { bulk = null }
        )
    }
}

/** Swipe right to accept, left to ignore; both can be undone from the snackbar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaveSuggestionItem(
    suggestion: WaveSuggestion,
    bookedAmount: Long = suggestion.amount,
    busy: Boolean = false,
    onAccept: () -> Unit,
    onIgnore: () -> Unit,
    onEdit: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (!busy) when (value) {
            SwipeToDismissBoxValue.StartToEnd -> onAccept()
            SwipeToDismissBoxValue.EndToStart -> onIgnore()
            SwipeToDismissBoxValue.Settled -> Unit
        }
        false // the row leaves the list when the suggestion is handled
    })
    SwipeToDismissBox(
        state = dismissState,
        gesturesEnabled = !busy,
        backgroundContent = {
            val (color, alignment, icon) = when (dismissState.targetValue) {
                SwipeToDismissBoxValue.StartToEnd -> Triple(MaterialTheme.colorScheme.positive, Alignment.CenterStart, Icons.Rounded.Check)
                SwipeToDismissBoxValue.EndToStart -> Triple(MaterialTheme.colorScheme.negative, Alignment.CenterEnd, Icons.Rounded.Close)
                SwipeToDismissBoxValue.Settled -> Triple(MaterialTheme.colorScheme.surface, Alignment.Center, null)
            }
            Box(
                Modifier.fillMaxSize().background(color.copy(alpha = 0.2f), RoundedCornerShape(20.dp)).padding(horizontal = 24.dp),
                contentAlignment = alignment
            ) {
                icon?.let { Icon(it, contentDescription = null, tint = color) }
            }
        }
    ) {
        WaveSuggestionCard(suggestion, bookedAmount, busy, onAccept, onIgnore, onEdit)
    }
}

@Composable
fun WaveSuggestionCard(
    suggestion: WaveSuggestion,
    bookedAmount: Long,
    busy: Boolean,
    onAccept: () -> Unit,
    onIgnore: () -> Unit,
    onEdit: () -> Unit
) {
    val income = suggestion.type == TransactionType.INCOME
    Card(
        modifier = Modifier.fillMaxWidth().semantics {
            customActions = listOf(
                CustomAccessibilityAction(ACCEPT) { onAccept(); true },
                CustomAccessibilityAction(IGNORE) { onIgnore(); true },
            )
        },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(suggestion.counterparty, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        suggestion.detectedAt.formatDateTimeFr(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    (if (income) "+ " else "- ") + bookedAmount.formatFcfa(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (income) MaterialTheme.colorScheme.positive else MaterialTheme.colorScheme.negative
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onIgnore, enabled = !busy) {
                    Icon(Icons.Rounded.Close, contentDescription = IGNORE)
                }
                IconButton(onClick = onEdit, enabled = !busy) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Modifier")
                }
                Button(
                    onClick = onAccept,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(ACCEPT)
                    }
                }
            }
        }
    }
}
