package com.finora.app.features.debts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraDualRing
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.DebtDirection
import com.finora.app.ui.theme.*
import com.finora.app.ui.theme.warning
import com.finora.app.ui.theme.negative
import com.finora.app.ui.theme.positive

private const val DELETE_LABEL = "Supprimer"

@Composable
fun DebtDetailScreen(
    viewModel: DebtDetailViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val deleted by viewModel.deleted.collectAsState()
    val debt = uiState.debt
    val metrics = uiState.metrics
    val rule = uiState.recurringRule
    val snackbarHostState = remember { SnackbarHostState() }

    var showMenu by remember { mutableStateOf(false) }
    var showPaymentSheet by rememberSaveable { mutableStateOf(false) }
    var showCompleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(deleted) { if (deleted) onNavigateBack() }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val text = when (event) {
                is DebtPaymentEvent.Recorded -> DebtPaymentSupport.messageFor(event)
                is DebtPaymentEvent.Message -> event.text
            }
            snackbarHostState.showSnackbar(text)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            FinoraTopBar(title = debt?.counterparty.orEmpty(), onBack = onNavigateBack, modifier = Modifier.statusBarsPadding()) {
                if (debt != null) {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Plus d'options")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (!debt.isCompleted) {
                                DropdownMenuItem(
                                    text = { Text("Marquer soldée") },
                                    onClick = { showMenu = false; showCompleteConfirm = true }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(DELETE_LABEL, color = MaterialTheme.colorScheme.error) },
                                onClick = { showMenu = false; showDeleteConfirm = true }
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (debt != null && !debt.isCompleted) {
                FinoraButton(
                    onClick = { showPaymentSheet = true },
                    text = if (debt.direction == DebtDirection.I_OWE) "Payer" else "Encaisser",
                    enabled = !uiState.isRecordingPayment,
                    modifier = Modifier.navigationBarsPadding().padding(16.dp)
                )
            }
        }
    ) { paddingValues ->
        when {
            uiState.isLoading -> FinoraLoading(Modifier.padding(paddingValues))
            debt == null -> FinoraEmptyState(
                icon = Icons.Rounded.SearchOff,
                title = "Dette introuvable",
                modifier = Modifier.padding(paddingValues)
            )
            else -> {
                val accentColor = if (debt.direction == DebtDirection.I_OWE) MaterialTheme.colorScheme.negative else MaterialTheme.colorScheme.positive
                val progress = metrics?.progressFraction ?: 0f
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(debt.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            Box(contentAlignment = Alignment.Center) {
                                FinoraDualRing(
                                    progress = progress,
                                    timeProgress = debt.timeProgress(),
                                    progressColor = accentColor,
                                    size = 160.dp,
                                    strokeWidth = 12.dp
                                )
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.semantics(mergeDescendants = true) {}
                                ) {
                                    Text("Reste", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        uiState.remainingAmount.formatFcfa(),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                                        color = accentColor
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "${(progress * 100).toInt()} % remboursé",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            if (metrics?.neverPaidOff == true) {
                                Text(NEVER_PAID_OFF_LABEL, color = MaterialTheme.colorScheme.negative, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    if (rule != null) {
                        item {
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(
                                        "${rule.amountPositive.formatFcfa()} · ${rule.cadence.display.lowercase()}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                                    )
                                    metrics?.estimatedPayoffDate?.let {
                                        Text(
                                            "Fin prévue : ${it.format(DebtDateFormat)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            "Paiements",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(top = 8.dp).semantics { heading() }
                        )
                    }
                    if (uiState.payments.isEmpty()) {
                        item {
                            Text("Aucun paiement", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        items(uiState.payments, key = { it.id }) { tx ->
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tx.occurredAt.toLocalDate().format(DebtDateFormat), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    tx.amountPositive.formatFcfa(),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Black),
                                    color = MaterialTheme.colorScheme.positive
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (debt == null) return

    if (showPaymentSheet) {
        PaymentSheet(
            isBusy = uiState.isRecordingPayment,
            check = viewModel::checkPayment,
            onDismiss = { showPaymentSheet = false },
            onConfirm = { amount ->
                viewModel.recordManualPayment(debt, amount)
                showPaymentSheet = false
            }
        )
    }

    if (showCompleteConfirm) {
        FinoraConfirmDialog(
            title = "Solder la dette ?",
            body = "${uiState.remainingAmount.formatFcfa()} seront enregistrés.",
            confirmLabel = "Solder",
            destructive = false,
            onConfirm = {
                showCompleteConfirm = false
                viewModel.recordManualPayment(debt, uiState.remainingAmount)
            },
            onDismiss = { showCompleteConfirm = false }
        )
    }

    if (showDeleteConfirm) {
        FinoraConfirmDialog(
            title = "Supprimer la dette ?",
            body = "Les paiements restent.",
            confirmLabel = DELETE_LABEL,
            destructive = true,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteDebtWithRule(debt)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun PaymentSheet(
    isBusy: Boolean,
    check: (Long) -> DebtPaymentCheck,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var amountStr by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val amount = amountStr.toMoneyAmountOrNull()
    val result = check(amount ?: 0L)
    val error = when {
        result is DebtPaymentCheck.AboveRemaining -> "Plafonné à ${result.remaining.formatFcfa()}"
        submitted && result is DebtPaymentCheck.Invalid -> AMOUNT_REQUIRED
        else -> null
    }

    GuardedBottomSheet(isDirty = amountStr.isNotEmpty(), onDismiss = onDismiss, title = "Paiement") {
        Column(Modifier.fillMaxWidth().imePadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FinoraAmountField(
                value = amountStr,
                onValueChange = { amountStr = it },
                label = AMOUNT_LABEL,
                error = error
            )
            FinoraButton(
                onClick = {
                    submitted = true
                    if (amount != null && result !is DebtPaymentCheck.Invalid) onConfirm(amount)
                },
                text = "Enregistrer",
                enabled = !isBusy
            )
        }
    }
}
