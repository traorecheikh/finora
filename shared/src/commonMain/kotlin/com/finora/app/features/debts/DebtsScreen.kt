@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.debts

import com.finora.app.core.compat.currentTimeMillis

import org.koin.compose.viewmodel.koinViewModel
import com.finora.app.ui.theme.accent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import com.finora.app.core.ui.groupedItem
import com.finora.app.core.ui.CharactersLeft
import androidx.compose.runtime.LaunchedEffect
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.focusOnAppear
import androidx.compose.ui.Alignment
import com.finora.app.core.ui.ConfirmOnSave
import com.finora.app.core.ui.FinoraBottomAction
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.platform.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraCardTone
import com.finora.app.core.ui.FinoraDualRing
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
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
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
import com.finora.app.features.goals.formatFr
import com.finora.app.features.goals.percentLabel
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.ui.theme.positive
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

internal const val I_OWE_LABEL = "Je dois"
internal const val THEY_OWE_LABEL = "On me doit"
private const val ADD_DEBT_LABEL = "Ajouter une dette"
private const val NO_PLAN = "Pas de plan"
private const val WHO_QUESTION = "Avec qui ?"

internal fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun DebtDirection.label() = if (this == DebtDirection.I_OWE) I_OWE_LABEL else THEY_OWE_LABEL

@Composable
fun DebtsScreen(
    viewModel: DebtsViewModel = koinViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToDetail: (Long) -> Unit = {},
    flashMessage: String? = null,
    onFlashShown: () -> Unit = {},
) {
    ConfirmOnSave(viewModel.saveSignal)
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    // Receipt from the detail screen (e.g. after a delete), shown once here where the list is.
    LaunchedEffect(flashMessage) { flashMessage?.let { onFlashShown(); snackbar.showSnackbar(it.frTypo()) } }
    val debts by viewModel.debts.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val monthlySurplus by viewModel.monthlySurplus.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    var showAdd by rememberSaveable { mutableStateOf(false) }

    if (showAdd) {
        AddDebtFlow(
            isSaving = isSaving,
            onDismiss = { showAdd = false },
            onGetPlans = { amount, deadline ->
                viewModel.getSuggestedPlans(amount, deadline, (monthlySurplus / 30).coerceAtLeast(1L), null)
            },
            onConfirm = { d ->
                viewModel.addDebt(
                    label = d.counterparty, counterparty = d.counterparty, direction = d.direction,
                    amount = d.amount, deadlineDate = d.deadline, notes = null, selectedPlan = d.plan,
                    startDate = d.firstPayment, categoryId = null,
                    alreadyPaid = d.alreadyPaid, interestRatePercent = d.interestRatePercent, anchorDay = d.anchorDay,
                )
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        // Main action in the thumb zone, not in the top corner.
        bottomBar = { FinoraBottomAction(text = ADD_DEBT_LABEL, onClick = { showAdd = true }) },
        snackbarHost = { com.finora.app.core.ui.FinoraSnackbarHost(snackbar) },
        topBar = {
            FinoraTopBar(title = "Dettes", onBack = onNavigateBack) {
            }
        }
    ) { padding ->
        if (isLoading) {
            FinoraLoading(Modifier.padding(padding))
        } else if (debts.isEmpty()) {
            FinoraEmptyState(
                accent = 1,
                icon = Icons.Rounded.Handshake,
                title = "Aucune dette pour l'instant",
                body = "Notez ce que vous devez ou ce qu'on vous doit, pour ne rien oublier.",
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }
        DebtsContent(debts, metrics, onOpen = onNavigateToDetail, modifier = Modifier.padding(padding))
    }
}

@Composable
private fun DebtsContent(
    debts: List<Debt>,
    metrics: Map<Long, DebtMetrics>,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = debts.filter { !it.isCompleted }
    val iOwe = active.filter { it.direction == DebtDirection.I_OWE }
    val theyOwe = active.filter { it.direction == DebtDirection.THEY_OWE }
    val groups = listOf(
        I_OWE_LABEL to iOwe,
        THEY_OWE_LABEL to theyOwe,
        "Soldées" to debts.filter { it.isCompleted },
    )
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(top = FinoraSpacing.s, bottom = FinoraSpacing.xl)) {
        if (active.isNotEmpty()) item(key = "totals") {
            // Two supporting cards (sage = what I owe, lilac = what I am owed): category, not status.
            Row(
                Modifier.padding(horizontal = FinoraSpacing.gutter).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m),
            ) {
                if (iOwe.isNotEmpty()) TotalCard(I_OWE_LABEL, iOwe.sumOf { it.remainingAmount }, FinoraCardTone.Sage, Modifier.weight(1f).fillMaxHeight())
                if (theyOwe.isNotEmpty()) TotalCard(THEY_OWE_LABEL, theyOwe.sumOf { it.remainingAmount }, FinoraCardTone.Lilac, Modifier.weight(1f).fillMaxHeight())
            }
        }
        groups.forEach { (title, group) ->
            if (group.isEmpty()) return@forEach
            item(key = "h-$title") { SectionHeading(title, Modifier.padding(horizontal = FinoraSpacing.gutter)) }
            itemsIndexed(group, key = { _, d -> d.id }) { i, debt ->
                Box(Modifier.groupedItem(i, group.lastIndex)) {
                    DebtRow(debt, metrics[debt.id], showDivider = i < group.lastIndex) { onOpen(debt.id) }
                }
            }
        }
    }
}

@Composable
private fun TotalCard(label: String, amount: Long, tone: FinoraCardTone, modifier: Modifier = Modifier) {
    FinoraCard(tone = tone, modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        MoneyText(amount, style = MaterialTheme.typography.titleMedium, color = LocalContentColor.current)
    }
}

@Composable
private fun DebtRow(debt: Debt, metrics: DebtMetrics?, showDivider: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val late = metrics?.nextPaymentDate?.isBefore(LocalDate.now()) == true && !debt.isCompleted
    val paid = if (debt.originalAmount > 0L) {
        ((debt.originalAmount - debt.remainingAmount).toFloat() / debt.originalAmount).coerceIn(0f, 1f)
    } else {
        0f
    }
    FinoraRow(onClick = onClick, showDivider = showDivider, onClickLabel = "Ouvrir la dette") {
        // Decorative: the "x % remboursé" line carries the value. The person's initial sits inside
        // the ring on lilac (the Debts colour), so a debt with nothing repaid yet is still a face,
        // not an empty grey circle.
        com.finora.app.core.ui.ProgressAvatar(
            progress = paid,
            accent = 1,
            done = debt.isCompleted,
            letter = debt.counterparty.trim().take(1).uppercase(),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Text(
                debt.counterparty,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when {
                debt.isCompleted -> Text("Soldée", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
                    // Late keeps its progress and date: the tag adds to the line, it doesn't replace it.
                    if (late) FinoraTag("En retard", tone = FinoraTone.Negative)
                    val next = metrics?.nextPaymentDate
                    // No plan: the deadline is the date that matters, so show it instead.
                    val due = debt.deadlineDate?.let {
                        com.finora.app.core.time.Instant.ofEpochMilli(it).atZone(com.finora.app.core.time.ZoneId.systemDefault()).toLocalDate()
                    }
                    Text(
                        when {
                            next != null -> "${percentLabel(paid)} remboursé · prochain le ${next.formatFr()}"
                            // Nothing repaid yet: "0 %" says nothing, the date says what to do.
                            due != null && paid <= 0f -> "À rendre avant le ${due.formatFr()}"
                            due != null -> "${percentLabel(paid)} remboursé · avant le ${due.formatFr()}"
                            else -> "${percentLabel(paid)} remboursé"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        MoneyText(
            debt.remainingAmount,
            style = MaterialTheme.typography.titleSmall,
            color = if (debt.isCompleted) cs.onSurfaceVariant else cs.onSurface,
        )
    }
}

// Pages of the add-debt flow. PLAN only when I owe.
private const val WHO = 1
private const val DIRECTION = 2
private const val AMOUNT = 3
private const val PROGRESS = 4
private const val DEADLINE = 5
private const val PLAN = 6
private const val CHECK = 7
private const val DONE = 8

/** Answers of the add-debt flow. */
data class DebtDraft(
    val counterparty: String,
    val direction: DebtDirection,
    /** Starting amount. */
    val amount: Long,
    /** Already repaid before it is noted here (0 when nothing). */
    val alreadyPaid: Long,
    val interestRatePercent: Double?,
    val deadline: Long?,
    val plan: ReimbursementPlan?,
    /** First repayment of [plan]; null without a plan. */
    val firstPayment: LocalDate?,
    /** Day of the month of a month-based [plan] (31 = last day). */
    val anchorDay: Int?,
)

private val com.finora.app.domain.model.Cadence.isByDay
    get() = this == com.finora.app.domain.model.Cadence.MONTHLY || this == com.finora.app.domain.model.Cadence.BIMONTHLY

/** Months offered for the deadline; 0 = no date. */
private val DEADLINE_MONTHS = listOf(1, 3, 6, 12, 0)
/** "6 250 FCFA par semaine": the amount and its rhythm read as one phrase. */
private fun planLabel(plan: ReimbursementPlan): String {
    val per = when (plan.cadence) {
        com.finora.app.domain.model.Cadence.DAILY -> "par jour"
        com.finora.app.domain.model.Cadence.WEEKLY -> "par semaine"
        com.finora.app.domain.model.Cadence.BIWEEKLY -> "toutes les 2 semaines"
        com.finora.app.domain.model.Cadence.MONTHLY -> "par mois"
        com.finora.app.domain.model.Cadence.BIMONTHLY -> "tous les 2 mois"
        com.finora.app.domain.model.Cadence.YEARLY -> "par an"
    }
    return "${plan.amountPerPeriod.formatFcfaFr()} $per"
}

/** What tells the plans apart: how many payments, and how much each month costs. */
private fun planHint(plan: ReimbursementPlan): String {
    val n = plan.totalPeriods
    val count = if (n == 1) "1 versement" else "$n versements"
    return "$count · ${plan.monthlyImpact.formatFcfaFr()} par mois"
}

/**
 * One question per page: who, direction, amount, deadline, plan (when I owe), check answers,
 * confirmation. System Back steps back.
 */
@Composable
fun AddDebtFlow(
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onGetPlans: (Long, Long?) -> List<ReimbursementPlan>,
    onConfirm: (DebtDraft) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(WHO) }
    var fromCheck by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    var counterparty by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf<DebtDirection?>(null) }
    var amountStr by rememberSaveable { mutableStateOf("") }
    var deadlineMonths by rememberSaveable { mutableStateOf<Int?>(null) }
    var planIndex by rememberSaveable { mutableIntStateOf(-1) }
    var paidStr by rememberSaveable { mutableStateOf("") }
    var rateStr by rememberSaveable { mutableStateOf("") }
    var dayText by rememberSaveable { mutableStateOf("") }
    var firstPayment by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var planError by rememberSaveable(step) { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now() }

    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val alreadyPaid = if (paidStr.isBlank()) 0L else paidStr.toMoneyAmountOrNull()
    val rate = parseRatePercent(rateStr)
    val paidError = when {
        alreadyPaid == null || alreadyPaid < 0L -> ENTER_AMOUNT
        amount != null && alreadyPaid >= amount -> "Doit être inférieur au montant de la dette"
        else -> null
    }
    val rateError = "Entrez un taux entre 0 et 100".takeIf { rate?.isNaN() == true }
    // What the plan has to cover: the debt minus what is already repaid.
    val remaining = amount?.let { a -> (a - (alreadyPaid ?: 0L)).takeIf { it > 0L } }
    val iOwe = direction == DebtDirection.I_OWE
    val deadlineMillis = deadlineMonths?.takeIf { it > 0 }?.let {
        LocalDate.now().plusMonths(it.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val plans = remember(remaining, deadlineMillis) { remaining?.let { onGetPlans(it, deadlineMillis) }.orEmpty() }
    val plan = plans.getOrNull(planIndex).takeIf { iOwe }
    val byDay = plan?.cadence?.isByDay == true
    val payDay = dayText.toIntOrNull()?.takeIf { it in 1..31 }
    val anchorDay = if (byDay) payDay else firstPayment?.dayOfMonth
    val focus = remember { FocusRequester() }
    var saved by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberFinoraHaptics()

    fun next(default: Int) { step = if (fromCheck) CHECK else default }
    fun fail() { showError = true; haptics.reject() }
    fun submitName() { if (counterparty.isBlank()) fail() else next(DIRECTION) }
    fun submitAmount() { if (amount == null) fail() else next(PROGRESS) }
    fun submitProgress() { if (paidError != null || rateError != null) fail() else next(DEADLINE) }
    fun submitPlan() {
        planError = when {
            plan == null -> null
            byDay && payDay == null -> "Entrez un jour entre 1 et 31"
            firstPayment == null -> "Choisissez la date du premier paiement"
            else -> null
        }
        if (planError != null) haptics.reject() else step = CHECK
    }
    // Leaving with something typed asks first, like every sheet does.
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    fun back() = when {
        step == DONE -> onDismiss()
        step == CHECK -> step = if (iOwe) PLAN else DEADLINE
        step > WHO -> step--
        counterparty.isNotBlank() -> confirmLeave = true
        else -> onDismiss()
    }
    fun change(to: Int) { fromCheck = true; step = to }
    BackHandler(onBack = ::back)
    if (confirmLeave) {
        FinoraConfirmDialog(
            title = "Abandonner les modifications ?",
            body = "Ce que vous avez saisi sera perdu.",
            confirmLabel = "Abandonner",
            dismissLabel = "Continuer",
            destructive = true,
            onConfirm = { confirmLeave = false; onDismiss() },
            onDismiss = { confirmLeave = false },
        )
    }

    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Nouvelle dette", androidx.compose.material.icons.Icons.Rounded.Handshake, accent = 1), total = CHECK) { page ->
        when (page) {
            WHO -> QuestionPage(
                title = WHO_QUESTION,
                hint = "Le nom de la personne ou de l'organisme",
                error = ENTER_NAME.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = ::submitName,
            ) {
                FinoraTextField(
                    value = counterparty,
                    onValueChange = { counterparty = it.take(40) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { submitName() }),
                    modifier = Modifier.focusRequester(focus).focusOnAppear(),
                    accessibilityLabel = WHO_QUESTION,
                    errorMessage = ENTER_NAME.takeIf { showError },
                )
                CharactersLeft(counterparty.length, 40)
            }

            DIRECTION -> QuestionPage(
                title = "Qui doit l'argent ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (direction == null) fail() else next(AMOUNT) },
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
                onPrimary = ::submitAmount,
            ) {
                QuestionAmountField(
                    amountStr, { amountStr = it; planIndex = -1 }, Modifier.focusRequester(focus),
                    onDone = ::submitAmount,
                    accessibilityLabel = AMOUNT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
                )
            }

            PROGRESS -> QuestionPage(
                title = "Où en est cette dette ?",
                hint = "Facultatif. Laissez vide si rien n'est encore remboursé.",
                error = (paidError ?: rateError).takeIf { showError },
                onBack = ::back,
                onPrimary = ::submitProgress,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)) {
                    com.finora.app.core.ui.FinoraAmountField(
                        value = paidStr,
                        onValueChange = { paidStr = it; planIndex = -1 },
                        label = ALREADY_PAID_LABEL,
                        error = paidError.takeIf { showError },
                        imeAction = ImeAction.Next,
                    )
                    if (remaining != null && (alreadyPaid ?: 0L) > 0L) {
                        Text(
                            "Reste dû : ${remaining.formatFcfaFr()}".frTypo(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FinoraTextField(
                        value = rateStr,
                        onValueChange = { rateStr = sanitizeRateInput(it) },
                        label = RATE_LABEL,
                        hint = "Seulement s'il y a des intérêts, par exemple un prêt bancaire.",
                        error = rateError.takeIf { showError },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitProgress() }),
                    )
                }
            }

            DEADLINE -> QuestionPage(
                title = WHEN_QUESTION,
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (deadlineMonths == null) fail() else next(if (iOwe) PLAN else CHECK) },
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
                error = planError,
                onBack = ::back,
                onPrimary = ::submitPlan,
            ) {
                if (plans.isNotEmpty() && plans.none { it.isAffordable }) {
                    WarningText("Budget trop serré : chaque plan prend plus de la moitié de ce qui vous reste par mois".frTypo())
                }
                RadioGroup(
                    options = plans.indices.toList() + -1,
                    selected = planIndex,
                    optionLabel = { i -> plans.getOrNull(i)?.let(::planLabel) ?: NO_PLAN },
                    optionHint = { i -> plans.getOrNull(i)?.let(::planHint) ?: "Vous noterez les paiements au fil de l'eau" },
                    onSelect = { i ->
                        // Another rhythm: the first date chosen for the previous one no longer fits.
                        if (plans.getOrNull(i)?.cadence != plan?.cadence) firstPayment = null
                        // Month-based: start from today's day, the user changes it if needed.
                        if (plans.getOrNull(i)?.cadence?.isByDay == true && dayText.isEmpty()) {
                            dayText = com.finora.app.domain.model.Cadence.defaultAnchorDay(today).toString()
                        }
                        planIndex = i
                        planError = null
                    },
                )
                plan?.let { p ->
                    FirstPaymentFields(
                        cadence = p.cadence,
                        byDay = byDay,
                        dayText = dayText,
                        onDayText = { v ->
                            dayText = v.filter(Char::isDigit).take(2)
                            // A new day: the chosen start must fall on it, or be chosen again.
                            val d = dayText.toIntOrNull()?.takeIf { it in 1..31 }
                            val f = firstPayment
                            if (f != null && (d == null || f != com.finora.app.features.recurring.RuleSchedule.dayIn(com.finora.app.core.time.YearMonth.from(f), d))) firstPayment = null
                            planError = null
                        },
                        payDay = payDay,
                        first = firstPayment,
                        today = today,
                        onPick = { firstPayment = it; planError = null },
                        onOther = { showStartPicker = true },
                    )
                }
            }

            CHECK -> CheckAnswersPage(
                rows = listOfNotNull(
                    SummaryRow("Nom", counterparty.trim(), onChange = { change(WHO) }),
                    SummaryRow("Qui doit", direction?.label().orEmpty(), onChange = { change(DIRECTION) }),
                    SummaryRow("Montant", (amount ?: 0L).formatFcfaFr(), onChange = { change(AMOUNT) }),
                    (alreadyPaid ?: 0L).takeIf { it > 0L }?.let { SummaryRow(ALREADY_PAID_LABEL, it.formatFcfaFr(), onChange = { change(PROGRESS) }) },
                    rate?.takeIf { it > 0.0 }?.let { SummaryRow("Taux d'intérêt", "${it.rateText()} % par an", onChange = { change(PROGRESS) }) },
                    SummaryRow("Échéance", com.finora.app.features.flow.inMonthsWithDateLabel(deadlineMonths ?: 0), onChange = { change(DEADLINE) }),
                    if (iOwe) SummaryRow("Plan", plan?.let(::planLabel) ?: NO_PLAN, onChange = { change(PLAN) }) else null,
                    if (plan != null && firstPayment != null) SummaryRow(
                        "Premier paiement",
                        com.finora.app.features.recurring.RuleSchedule.dateWords(firstPayment!!, today),
                        onChange = { change(PLAN) },
                    ) else null,
                ),
                onBack = ::back,
                primaryLabel = "Enregistrer la dette",
                primaryEnabled = !saved && !isSaving,
                onPrimary = {
                    if (saved || isSaving) return@CheckAnswersPage
                    val a = amount ?: return@CheckAnswersPage
                    val d = direction ?: return@CheckAnswersPage
                    saved = true
                    onConfirm(
                        DebtDraft(
                            counterparty = counterparty.trim(),
                            direction = d,
                            amount = a,
                            alreadyPaid = (alreadyPaid ?: 0L).coerceIn(0L, a),
                            interestRatePercent = rate?.takeIf { it > 0.0 },
                            deadline = deadlineMillis,
                            plan = plan,
                            firstPayment = firstPayment.takeIf { plan != null },
                            anchorDay = anchorDay.takeIf { plan != null },
                        )
                    )
                    step = DONE
                },
            )

            else -> ConfirmationPage(
                title = "Dette enregistrée",
                body = "${counterparty.trim()} : ${(remaining ?: amount ?: 0L).formatFcfaFr()}${if ((alreadyPaid ?: 0L) > 0L) " restant" else ""}".frTypo(),
                onDone = onDismiss,
                next = "Notez chaque remboursement dans Dettes : le reste à payer se met à jour tout seul.",
            )
        }
    }

    if (showStartPicker) {
        // Today or later: a past start would book payments at once.
        DebtDatePickerDialog(
            initial = firstPayment ?: today,
            notBefore = today,
            notAfter = null,
            onPick = { d ->
                firstPayment = d
                if (plan?.cadence?.isByDay == true) dayText = com.finora.app.domain.model.Cadence.defaultAnchorDay(d).toString()
                planError = null
            },
            onDismiss = { showStartPicker = false },
        )
    }
}

/**
 * When a plan starts. Month-based: the day of the month, then this month's date or next month's
 * as chips; otherwise today, tomorrow or another day. Never in the past: a past start would book
 * payments right away.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FirstPaymentFields(
    cadence: com.finora.app.domain.model.Cadence,
    byDay: Boolean,
    dayText: String,
    onDayText: (String) -> Unit,
    payDay: Int?,
    first: LocalDate?,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onOther: () -> Unit,
) {
    val schedule = com.finora.app.features.recurring.RuleSchedule
    Column(Modifier.padding(top = FinoraSpacing.l), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l)) {
        if (byDay) {
            FinoraTextField(
                value = dayText,
                onValueChange = onDayText,
                label = "Jour du paiement",
                hint = "De 1 à 31. En fin de mois ? Indiquez 31.",
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Done),
            )
        }
        com.finora.app.core.ui.FinoraFormGroup(label = "Premier paiement") {
            val options = when {
                byDay && payDay != null -> schedule.startOptions(today, payDay, first)
                byDay -> emptyList()
                else -> listOf(today, today.plusDays(1))
            }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                modifier = Modifier.selectableGroup(),
            ) {
                options.forEach { d ->
                    com.finora.app.core.ui.FinoraChip(
                        label = schedule.chipWords(d, today),
                        selected = d == first,
                        onClick = { onPick(d) },
                        singleSelect = true,
                    )
                }
                val custom = first != null && first !in options
                com.finora.app.core.ui.FinoraChip(
                    label = if (custom) schedule.chipWords(first!!, today) else "Autre date",
                    selected = custom,
                    onClick = onOther,
                    leading = {
                        androidx.compose.material3.Icon(
                            Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    singleSelect = true,
                )
            }
            val anchor = if (byDay) payDay else first?.let { com.finora.app.domain.model.Cadence.defaultAnchorDay(it) }
            if (anchor != null) schedule.summary(cadence, anchor, first, today)?.let {
                Text(it.frTypo(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Preview
@Composable
private fun DebtsContentPreview() = FinoraTheme {
    val now = currentTimeMillis()
    DebtsContent(
        debts = listOf(
            Debt(id = 1, label = "Awa", counterparty = "Awa", direction = DebtDirection.I_OWE, originalAmount = 100_000, remainingAmount = 40_000, createdAt = now),
            Debt(id = 2, label = "Moussa", counterparty = "Moussa Diop", direction = DebtDirection.THEY_OWE, originalAmount = 25_000, remainingAmount = 25_000, createdAt = now),
            Debt(id = 3, label = "Banque", counterparty = "Banque", direction = DebtDirection.I_OWE, originalAmount = 60_000, remainingAmount = 0, createdAt = now, isCompleted = true),
        ),
        metrics = emptyMap(),
        onOpen = {},
    )
}
