package com.finora.app.features.debts

import com.finora.app.core.compat.currentTimeMillis

import org.koin.compose.viewmodel.koinViewModel
import com.finora.app.features.recurring.everyLabel
import com.finora.app.core.ui.formatRelativeDateFr
import com.finora.app.ui.theme.negative
import androidx.compose.material.icons.rounded.Handshake
import com.finora.app.core.platform.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraGroup
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraProgressBar
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.features.flow.AMOUNT_QUESTION
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.features.goals.AmountOfTarget
import com.finora.app.features.goals.FactRow
import com.finora.app.features.goals.FactText
import com.finora.app.features.goals.formatFr
import com.finora.app.features.goals.percentLabel
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.heroMuted
import com.finora.app.ui.theme.tabular

private const val DETAIL = 0
private const val PAY = 1
private const val RECORD_PAYMENT = "Enregistrer un paiement"
private const val DELETE_DEBT = "Supprimer la dette"

@Composable
fun DebtDetailScreen(
    viewModel: DebtDetailViewModel = koinViewModel(),
    onNavigateBack: () -> Unit = {},
    /** Called after a delete with the receipt for the list below. */
    onDeleted: (String) -> Unit = { onNavigateBack() },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val debt = uiState.debt
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberFinoraHaptics()
    var step by rememberSaveable { mutableIntStateOf(DETAIL) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showSettleConfirm by rememberSaveable { mutableStateOf(false) }
    var showEdit by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(deleted) { if (deleted) onDeleted("Dette « ${debt?.counterparty?.takeIf { it.isNotBlank() } ?: "sans nom"} » supprimée") }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val text = when (event) {
                is DebtPaymentEvent.Recorded -> {
                    // The payment is committed: confirm it physically, once.
                    haptics.confirm()
                    DebtPaymentSupport.messageFor(event)
                }
                is DebtPaymentEvent.Message -> event.text
            }
            snackbarHostState.showSnackbar(text.frTypo())
        }
    }
    BackHandler(enabled = step == PAY) { step = DETAIL }

    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Dette", androidx.compose.material.icons.Icons.Rounded.Handshake, accent = 1)) { page ->
        if (page == PAY && debt != null) {
            PaymentPage(
                debt = debt,
                remaining = uiState.remainingAmount,
                busy = uiState.isRecordingPayment,
                onBack = { step = DETAIL },
                onConfirm = { amount, at ->
                    viewModel.recordManualPayment(debt, amount, at)
                    step = DETAIL
                },
            )
            return@FlowSteps
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            // The root Scaffold already applies the system bar insets.
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
            topBar = {
                FinoraTopBar(title = debt?.counterparty?.takeIf { it.isNotBlank() } ?: "Dette", onBack = onNavigateBack) {
                    if (debt != null) {
                        com.finora.app.core.ui.FinoraIconButton(
                            onClick = { showEdit = true },
                            icon = Icons.Rounded.Edit,
                            contentDescription = "Modifier la dette",
                        )
                    }
                }
            },
            bottomBar = {
                if (debt != null && !debt.isCompleted) {
                    FinoraButton(
                        onClick = { step = PAY },
                        text = RECORD_PAYMENT,
                        loading = uiState.isRecordingPayment,
                        modifier = Modifier.padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.s)
                    )
                }
            }
        ) { padding ->
            when {
                uiState.isLoading -> FinoraLoading(Modifier.padding(padding))
                debt == null -> FinoraEmptyState(
                    accent = 1,
                    icon = Icons.Rounded.SearchOff,
                    title = "Dette introuvable",
                    body = "Elle a peut-être été supprimée.",
                    actionLabel = "Retour aux dettes",
                    onAction = onNavigateBack,
                    modifier = Modifier.padding(padding),
                )
                else -> DebtDetailContent(
                    debt = debt,
                    ui = uiState,
                    onSettle = { showSettleConfirm = true },
                    onDelete = { showDeleteConfirm = true },
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }

    if (debt == null) return

    if (showEdit) {
        DebtEditSheet(
            debt = debt,
            // Payments and a plan carry the direction (income vs expense): it stays fixed then.
            canChangeDirection = true,
            onDismiss = { showEdit = false },
            onSave = { edit ->
                showEdit = false
                viewModel.editDebt(edit)
            },
        )
    }

    if (showSettleConfirm) {
        FinoraConfirmDialog(
            title = "Marquer comme soldée ?".frTypo(),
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
            title = "$DELETE_DEBT ?".frTypo(),
            body = "Les paiements déjà enregistrés restent dans vos opérations.",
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

@Composable
private fun DebtDetailContent(
    debt: Debt,
    ui: DebtDetailUiState,
    onSettle: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val paidAmount = (debt.originalAmount - ui.remainingAmount).coerceAtLeast(0L)
    val paid = if (debt.isCompleted) 1f else if (debt.originalAmount > 0L) (paidAmount.toFloat() / debt.originalAmount).coerceIn(0f, 1f) else 0f
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = FinoraSpacing.s, bottom = FinoraSpacing.xl),
    ) {
        // The key figure, the only hero: what is still due.
        FinoraCard(tone = FinoraCardTone.Hero, modifier = Modifier.padding(horizontal = FinoraSpacing.gutter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (debt.direction == DebtDirection.I_OWE) "Reste à rembourser" else "Reste à recevoir",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.heroMuted,
                    modifier = Modifier.weight(1f),
                )
                if (debt.isCompleted) FinoraTag("Soldée", tone = FinoraTone.Positive)
            }
            MoneyText(ui.remainingAmount, style = MaterialTheme.typography.displayMedium, color = cs.onPrimary)
            // "Reste à rembourser" already says who owes: the line below gives the date instead.
            val due = debt.deadlineDate?.let {
                com.finora.app.core.time.Instant.ofEpochMilli(it).atZone(com.finora.app.core.time.ZoneId.systemDefault()).toLocalDate()
            }
            val dueLine = when {
                debt.isCompleted -> debt.direction.label()
                due == null -> "Sans date limite"
                due.isBefore(com.finora.app.core.time.LocalDate.now()) -> "Échéance passée le ${due.formatFr()}"
                else -> "Avant le ${due.formatFr()}"
            }
            Text(dueLine, style = MaterialTheme.typography.bodyLarge, color = cs.heroMuted)
        }

        // Progress on the canvas, where the bar keeps its contrast.
        Column(
            Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.l),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        ) {
            val percent = percentLabel(paid)
            FinoraProgressBar(
                progress = paid,
                tone = if (debt.isCompleted) FinoraTone.Positive else FinoraTone.Neutral,
                contentDescription = "$percent remboursé",
            )
            Text("$percent remboursé", style = MaterialTheme.typography.titleSmall.tabular)
            AmountOfTarget(paidAmount, debt.originalAmount)
        }

        if (ui.metrics?.neverPaidOff == true) {
            WarningText(
                "Ce paiement ne suffit pas à rembourser la dette",
                Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.l),
            )
        }

        Spacer(Modifier.height(FinoraSpacing.section))
        val rule = ui.recurringRule
        val next = ui.metrics?.nextPaymentDate?.takeIf { !debt.isCompleted }
        val payoff = ui.metrics?.estimatedPayoffDate?.takeIf { rule != null && !debt.isCompleted }
        val deadline = debt.deadlineDate?.formatDateFr()
        // No "Montant initial": the line under the bar already says "… sur 75 000 FCFA".
        val keys = listOfNotNull(
                rule?.let { "Paiement" },
                next?.let { "Prochain paiement" },
                payoff?.let { "Fin estimée" },
                debt.interestRatePercent?.takeIf { it > 0.0 }?.let { "Taux d'intérêt" },
                // The hero already says "Avant le …" while the debt is open.
                deadline?.takeIf { debt.isCompleted }?.let { "Échéance" },
            )
        // Nothing left to list (no plan, open debt): no empty "Détails" heading.
        if (keys.isNotEmpty()) FinoraGroup(title = "Détails", modifier = Modifier.padding(bottom = FinoraSpacing.l)) {
            keys.forEachIndexed { i, key ->
                FactRow(key, showDivider = i < keys.lastIndex) {
                    when (key) {
                        "Paiement" -> rule?.let {
                            Column(horizontalAlignment = Alignment.End) {
                                MoneyText(it.amountPositive, style = MaterialTheme.typography.titleSmall)
                                Text(it.cadence.everyLabel().lowercase(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                        "Prochain paiement" -> next?.let { FactText(it.formatFr()) }
                        "Fin estimée" -> payoff?.let { FactText(it.formatFr()) }
                        "Taux d'intérêt" -> debt.interestRatePercent?.let { FactText("${it.rateText()} % par an".frTypo()) }
                        else -> deadline?.let { FactText(it) }
                    }
                }
            }
        }

        // A grouped card like "Détails" above it: one heading style and one surface on this screen.
        FinoraGroup(title = "Paiements") {
            if (ui.payments.isEmpty()) {
                Text(
                    "Aucun paiement pour l'instant. Chaque remboursement noté apparaîtra ici.".frTypo(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = FinoraSpacing.card, vertical = FinoraSpacing.m),
                )
            } else {
                ui.payments.forEachIndexed { i, tx ->
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = FinoraSpacing.minTouch).padding(horizontal = FinoraSpacing.card, vertical = FinoraSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
                        ) {
                            Text(tx.occurredAt.formatRelativeDateFr(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            MoneyText(tx.amountPositive, style = MaterialTheme.typography.titleSmall)
                        }
                        // Inset to the text start, like every divider inside a card.
                        if (i < ui.payments.lastIndex) HorizontalDivider(Modifier.padding(horizontal = FinoraSpacing.card), color = cs.outlineVariant)
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = FinoraSpacing.gutter).padding(top = FinoraSpacing.section)) {
            if (!debt.isCompleted) FinoraTextButton("Marquer comme soldée", onClick = onSettle)
            FinoraTextButton(DELETE_DEBT, onClick = onDelete, color = cs.negative)
        }
    }
}

/**
 * Amount of one payment. Above what is left: a warning first (the amount is capped), and a
 * second press saves.
 */
@Composable
private fun PaymentPage(debt: Debt, remaining: Long, busy: Boolean, onBack: () -> Unit, onConfirm: (Long, Long) -> Unit) {
    var amountStr by rememberSaveable { mutableStateOf("") }
    val today = remember { com.finora.app.core.time.LocalDate.now() }
    var date by rememberSaveable { mutableStateOf(today) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable { mutableStateOf(false) }
    var warned by rememberSaveable { mutableStateOf(false) }
    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val focus = remember { FocusRequester() }
    val haptics = rememberFinoraHaptics()
    fun submit() {
        if (busy) return
        when {
            amount == null -> { showError = true; haptics.reject() }
            amount > remaining && !warned -> { showError = false; warned = true; haptics.reject() }
            else -> onConfirm(amount, paymentMillis(date, today))
        }
    }
    QuestionPage(
        title = AMOUNT_QUESTION,
        hint = "Reste dû : ${remaining.formatFcfaFr()}".frTypo(),
        caption = debt.counterparty,
        error = ENTER_AMOUNT.takeIf { showError },
        onErrorClick = { focus.requestFocus() },
        onBack = onBack,
        primaryLabel = RECORD_PAYMENT,
        primaryEnabled = !busy,
        onPrimary = ::submit,
    ) {
        QuestionAmountField(
            amountStr, { amountStr = it; warned = false }, Modifier.focusRequester(focus),
            onDone = ::submit,
            accessibilityLabel = AMOUNT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
        )
        if (warned) WarningText("Seuls ${remaining.formatFcfaFr()} seront enregistrés")
        // Paying off what's left is the most common answer: one tap instead of typing it.
        if (remaining > 0L) {
            com.finora.app.core.ui.FinoraChip(
                label = "Tout le reste : ${remaining.formatFcfaFr()}".frTypo(),
                selected = amount == remaining,
                onClick = { amountStr = remaining.toString(); warned = false; showError = false },
                modifier = Modifier.padding(top = FinoraSpacing.s),
            )
        }
        // A payment made a few days ago is noted on its real day, not today.
        com.finora.app.core.ui.FinoraFormGroup(label = "Date du paiement", modifier = Modifier.padding(top = FinoraSpacing.l)) {
            PaymentDateChips(date = date, today = today, onPick = { date = it }, onOther = { showDatePicker = true })
        }
    }
    if (showDatePicker) {
        // A payment has happened: days after today cannot be picked.
        DebtDatePickerDialog(
            initial = date,
            notBefore = null,
            notAfter = today,
            onPick = { date = it },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Preview
@Composable
private fun DebtDetailContentPreview() = FinoraTheme {
    val debt = Debt(
        id = 1, label = "Awa", counterparty = "Awa", direction = DebtDirection.I_OWE,
        originalAmount = 100_000, remainingAmount = 40_000, createdAt = currentTimeMillis(),
    )
    DebtDetailContent(
        debt = debt,
        ui = DebtDetailUiState(debt = debt, remainingAmount = 40_000, isLoading = false),
        onSettle = {},
        onDelete = {},
    )
}
