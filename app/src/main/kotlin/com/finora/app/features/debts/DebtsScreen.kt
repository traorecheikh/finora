package com.finora.app.features.debts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.WarningText
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.usecase.debt.DebtMetrics
import com.finora.app.domain.usecase.debt.ReimbursementPlan
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.AMOUNT_QUESTION
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.ENTER_NAME
import com.finora.app.features.flow.WHEN_QUESTION
import com.finora.app.features.flow.inMonthsLabel
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.ui.theme.FinoraSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal const val I_OWE_LABEL = "Je dois"
internal const val THEY_OWE_LABEL = "On me doit"
private const val ADD_DEBT_LABEL = "Ajouter une dette"
private const val NO_PLAN = "Pas de plan"
private const val WHO_QUESTION = "Avec qui ?"

internal fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun DebtDirection.label() = if (this == DebtDirection.I_OWE) I_OWE_LABEL else THEY_OWE_LABEL

@Composable
fun DebtsScreen(
    viewModel: DebtsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToDetail: (Long) -> Unit = {}
) {
    val debts by viewModel.debts.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val monthlySurplus by viewModel.monthlySurplus.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    var showAdd by rememberSaveable { mutableStateOf(false) }

    if (showAdd) {
        AddDebtFlow(
            isSaving = isSaving,
            onDismiss = { showAdd = false },
            onGetPlans = { amount, deadline ->
                viewModel.getSuggestedPlans(amount, deadline, (monthlySurplus / 30).coerceAtLeast(1L), null)
            },
            onConfirm = { counterparty, direction, amount, deadline, plan ->
                viewModel.addDebt(counterparty, counterparty, direction, amount, deadline, null, plan, null, null)
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FinoraTopBar(title = "Dettes", onBack = onNavigateBack, modifier = Modifier.statusBarsPadding()) {
                FinoraIconButton(onClick = { showAdd = true }, icon = Icons.Rounded.Add, contentDescription = ADD_DEBT_LABEL)
            }
        }
    ) { padding ->
        if (debts.isEmpty()) {
            FinoraEmptyState(
                icon = Icons.Rounded.AttachMoney,
                title = "Aucune dette",
                actionLabel = ADD_DEBT_LABEL,
                onAction = { showAdd = true },
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }
        val groups = listOf(
            I_OWE_LABEL to debts.filter { it.direction == DebtDirection.I_OWE && !it.isCompleted },
            THEY_OWE_LABEL to debts.filter { it.direction == DebtDirection.THEY_OWE && !it.isCompleted },
            "Soldées" to debts.filter { it.isCompleted },
        )
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = FinoraSpacing.xl)) {
            groups.forEach { (title, group) ->
                if (group.isEmpty()) return@forEach
                item(key = title) { SectionHeading(title, Modifier.padding(horizontal = FinoraSpacing.m)) }
                items(group, key = { it.id }) { debt -> DebtRow(debt, metrics[debt.id]) { onNavigateToDetail(debt.id) } }
            }
        }
    }
}

@Composable
private fun DebtRow(debt: Debt, metrics: DebtMetrics?, onClick: () -> Unit) {
    val late = metrics?.nextPaymentDate?.isBefore(LocalDate.now()) == true && !debt.isCompleted
    FinoraRow(onClick = onClick) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Text(debt.counterparty, style = MaterialTheme.typography.titleSmall)
            if (late) FinoraTag("En retard", tone = FinoraTone.Negative)
        }
        MoneyText(debt.remainingAmount)
    }
}

// Pages of the add-debt flow. PLAN only when I owe.
private const val WHO = 1
private const val DIRECTION = 2
private const val AMOUNT = 3
private const val DEADLINE = 4
private const val PLAN = 5
private const val CHECK = 6
private const val DONE = 7

/** Months offered for the deadline; 0 = no date. */
private val DEADLINE_MONTHS = listOf(1, 3, 6, 12, 0)
private fun planLabel(plan: ReimbursementPlan) = "${plan.amountPerPeriod.formatFcfaFr()} · ${plan.cadence.display.lowercase()}"

/**
 * One question per page: who, direction, amount, deadline, plan (when I owe), check answers,
 * confirmation. System Back steps back.
 */
@Composable
fun AddDebtFlow(
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onGetPlans: (Long, Long?) -> List<ReimbursementPlan>,
    onConfirm: (String, DebtDirection, Long, Long?, ReimbursementPlan?) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(WHO) }
    var fromCheck by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    var counterparty by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf<DebtDirection?>(null) }
    var amountStr by rememberSaveable { mutableStateOf("") }
    var deadlineMonths by rememberSaveable { mutableStateOf<Int?>(null) }
    var planIndex by rememberSaveable { mutableIntStateOf(-1) }

    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val iOwe = direction == DebtDirection.I_OWE
    val deadlineMillis = deadlineMonths?.takeIf { it > 0 }?.let {
        LocalDate.now().plusMonths(it.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val plans = remember(amount, deadlineMillis) { amount?.let { onGetPlans(it, deadlineMillis) }.orEmpty() }
    val plan = plans.getOrNull(planIndex).takeIf { iOwe }
    val focus = remember { FocusRequester() }
    var saved by rememberSaveable { mutableStateOf(false) }

    fun next(default: Int) { step = if (fromCheck) CHECK else default }
    fun back() = when {
        step == DONE -> onDismiss()
        step == CHECK -> step = if (iOwe) PLAN else DEADLINE
        step > WHO -> step--
        else -> onDismiss()
    }
    fun change(to: Int) { fromCheck = true; step = to }
    BackHandler(onBack = ::back)

    FlowSteps(step) { page ->
        when (page) {
            WHO -> QuestionPage(
                title = WHO_QUESTION,
                error = ENTER_NAME.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = { if (counterparty.isBlank()) showError = true else next(DIRECTION) },
            ) {
                FinoraTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it.take(40) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.focusRequester(focus),
                    accessibilityLabel = WHO_QUESTION,
                    errorMessage = ENTER_NAME.takeIf { showError },
                )
            }

            DIRECTION -> QuestionPage(
                title = "Qui doit l'argent ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (direction == null) showError = true else next(AMOUNT) },
            ) {
                RadioGroup(
                    options = DebtDirection.entries,
                    selected = direction,
                    onSelect = { direction = it },
                    optionLabel = { it.label() },
                )
            }

            AMOUNT -> QuestionPage(
                title = AMOUNT_QUESTION,
                error = ENTER_AMOUNT.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = { if (amount == null) showError = true else next(DEADLINE) },
            ) {
                QuestionAmountField(
                    amountStr, { amountStr = it; planIndex = -1 }, Modifier.focusRequester(focus),
                    accessibilityLabel = AMOUNT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
                )
            }

            DEADLINE -> QuestionPage(
                title = WHEN_QUESTION,
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (deadlineMonths == null) showError = true else next(if (iOwe) PLAN else CHECK) },
            ) {
                RadioGroup(
                    options = DEADLINE_MONTHS,
                    selected = deadlineMonths,
                    onSelect = { deadlineMonths = it; planIndex = -1 },
                    optionLabel = ::inMonthsLabel,
                )
            }

            PLAN -> QuestionPage(
                title = "Comment rembourser ?",
                onBack = ::back,
                onPrimary = { step = CHECK },
            ) {
                if (plans.isNotEmpty() && plans.none { it.isAffordable }) WarningText("Budget trop serré")
                RadioGroup(
                    options = plans.indices.toList() + -1,
                    selected = planIndex,
                    onSelect = { planIndex = it },
                    optionLabel = { i -> plans.getOrNull(i)?.let(::planLabel) ?: NO_PLAN },
                    optionHint = { i -> plans.getOrNull(i)?.let { "≈ ${"%.0f".format(it.estimatedMonths)} mois" } },
                )
            }

            CHECK -> CheckAnswersPage(
                rows = listOfNotNull(
                    SummaryRow("Nom", counterparty.trim(), onChange = { change(WHO) }),
                    SummaryRow("Sens", direction?.label().orEmpty(), onChange = { change(DIRECTION) }),
                    SummaryRow("Montant", (amount ?: 0L).formatFcfaFr(), onChange = { change(AMOUNT) }),
                    SummaryRow("Échéance", inMonthsLabel(deadlineMonths ?: 0), onChange = { change(DEADLINE) }),
                    if (iOwe) SummaryRow("Plan", plan?.let(::planLabel) ?: NO_PLAN, onChange = { change(PLAN) }) else null,
                ),
                onBack = ::back,
                primaryLabel = "Enregistrer la dette",
                primaryEnabled = !saved && !isSaving,
                onPrimary = {
                    if (saved || isSaving) return@CheckAnswersPage
                    val a = amount ?: return@CheckAnswersPage
                    val d = direction ?: return@CheckAnswersPage
                    saved = true
                    onConfirm(counterparty.trim(), d, a, deadlineMillis, plan)
                    step = DONE
                },
            )

            else -> ConfirmationPage(
                title = "Dette enregistrée",
                body = "${counterparty.trim()} : ${(amount ?: 0L).formatFcfaFr()}",
                onDone = onDismiss,
            )
        }
    }
}
