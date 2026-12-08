package com.finora.app.features.debts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.AMOUNT_QUESTION
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.progressLabel
import java.time.ZoneId
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.ui.theme.FinoraSpacing

private const val DETAIL = 0
private const val PAY = 1
private const val RECORD_PAYMENT = "Enregistrer un paiement"
private const val DELETE_DEBT = "Supprimer la dette"

@Composable
fun DebtDetailScreen(
    viewModel: DebtDetailViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val deleted by viewModel.deleted.collectAsState()
    val debt = uiState.debt
    val snackbarHostState = remember { SnackbarHostState() }
    var step by rememberSaveable { mutableIntStateOf(DETAIL) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showSettleConfirm by rememberSaveable { mutableStateOf(false) }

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
    BackHandler(enabled = step == PAY) { step = DETAIL }

    FlowSteps(step) { page ->
        if (page == PAY && debt != null) {
            PaymentPage(
                debt = debt,
                remaining = uiState.remainingAmount,
                busy = uiState.isRecordingPayment,
                onBack = { step = DETAIL },
                onConfirm = { amount ->
                    viewModel.recordManualPayment(debt, amount)
                    step = DETAIL
                },
            )
            return@FlowSteps
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
            topBar = { FinoraTopBar(title = debt?.counterparty.orEmpty(), onBack = onNavigateBack, modifier = Modifier.statusBarsPadding()) },
            bottomBar = {
                if (debt != null && !debt.isCompleted) {
                    FinoraButton(
                        onClick = { step = PAY },
                        text = RECORD_PAYMENT,
                        enabled = !uiState.isRecordingPayment,
                        modifier = Modifier.navigationBarsPadding().padding(FinoraSpacing.m)
                    )
                }
            }
        ) { padding ->
            when {
                uiState.isLoading -> FinoraLoading(Modifier.padding(padding))
                debt == null -> FinoraEmptyState(icon = Icons.Rounded.SearchOff, title = "Dette introuvable", modifier = Modifier.padding(padding))
                else -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = FinoraSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)
                ) {
                    Column {
                        Text(
                            "Reste",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        MoneyText(uiState.remainingAmount, style = MaterialTheme.typography.displayMedium)
                        Text(
                            progressLabel((debt.originalAmount - uiState.remainingAmount).coerceAtLeast(0L), debt.originalAmount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.metrics?.neverPaidOff == true) WarningText("Ce paiement ne suffit pas à rembourser la dette")
                    uiState.recurringRule?.let { rule ->
                        val end = uiState.metrics?.estimatedPayoffDate?.let { " jusqu'au ${it.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()}" }.orEmpty()
                        InsetText("${rule.amountPositive.formatFcfaFr()} · ${rule.cadence.display.lowercase()}$end")
                    }

                    SectionHeading("Paiements")
                    if (uiState.payments.isEmpty()) {
                        Text("Aucun paiement", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column {
                            uiState.payments.forEach { tx ->
                                Row(Modifier.fillMaxWidth().heightIn(min = FinoraSpacing.minTouch), verticalAlignment = Alignment.CenterVertically) {
                                    Text(tx.occurredAt.formatDateFr(), modifier = Modifier.weight(1f))
                                    MoneyText(tx.amountPositive)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }

                    Column(Modifier.padding(vertical = FinoraSpacing.l)) {
                        if (!debt.isCompleted) FinoraTextButton("Marquer comme soldée", onClick = { showSettleConfirm = true })
                        FinoraTextButton(DELETE_DEBT, onClick = { showDeleteConfirm = true }, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (debt == null) return

    if (showSettleConfirm) {
        FinoraConfirmDialog(
            title = "Marquer comme soldée ?",
            body = "Aucune opération ne sera ajoutée.",
            confirmLabel = "Marquer soldée",
            destructive = false,
            onConfirm = {
                showSettleConfirm = false
                viewModel.markCompleted(debt)
            },
            onDismiss = { showSettleConfirm = false }
        )
    }

    if (showDeleteConfirm) {
        FinoraConfirmDialog(
            title = "$DELETE_DEBT ?",
            body = "Les paiements restent.",
            confirmLabel = "Supprimer",
            destructive = true,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteDebtWithRule(debt)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

/**
 * Amount of one payment. Above what is left: a warning first (the amount is capped), and a
 * second press saves.
 */
@Composable
private fun PaymentPage(debt: Debt, remaining: Long, busy: Boolean, onBack: () -> Unit, onConfirm: (Long) -> Unit) {
    var amountStr by rememberSaveable { mutableStateOf("") }
    var showError by rememberSaveable { mutableStateOf(false) }
    var warned by rememberSaveable { mutableStateOf(false) }
    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val focus = remember { FocusRequester() }
    QuestionPage(
        title = AMOUNT_QUESTION,
        error = ENTER_AMOUNT.takeIf { showError },
        onErrorClick = { focus.requestFocus() },
        onBack = onBack,
        primaryLabel = RECORD_PAYMENT,
        primaryEnabled = !busy,
        onPrimary = {
            when {
                amount == null -> showError = true
                amount > remaining && !warned -> { showError = false; warned = true }
                else -> onConfirm(amount)
            }
        },
    ) {
        QuestionAmountField(
            amountStr, { amountStr = it; warned = false }, Modifier.focusRequester(focus),
            accessibilityLabel = AMOUNT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
        )
        if (warned) WarningText("Seuls ${remaining.formatFcfaFr()} seront enregistrés")
    }
}
