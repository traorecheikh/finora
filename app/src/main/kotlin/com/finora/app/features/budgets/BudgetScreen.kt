package com.finora.app.features.budgets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PieChart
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.FinoraCheckbox
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.rememberUndoSnackbar
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.progressLabel
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.features.flow.ThinProgressBar
import com.finora.app.ui.theme.FinoraSpacing

private const val NEW_BUDGET = "Nouveau budget"
private const val ALL_SPENDING = "Toutes les dépenses"
private const val ONE_CATEGORY = "Une catégorie"
private const val CHOOSE_CATEGORY = "Choisissez une catégorie"
private const val LIMIT_QUESTION = "Combien au maximum ?"

@Composable
fun BudgetScreen(
    viewModel: BudgetViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {}
) {
    val statuses by viewModel.budgetStatuses.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editing = statuses.firstOrNull { it.budget.id == editingId }?.budget
    val snackbar = remember { SnackbarHostState() }
    val undo = rememberUndoSnackbar(snackbar)

    LaunchedEffect(viewModel) {
        viewModel.deletedEvents.collect { budget ->
            undo.showAndAwait("Budget supprimé", onUndo = { viewModel.undoDelete(budget) })
        }
    }

    if (adding || editing != null) {
        BudgetFlow(
            initial = editing,
            categories = categories,
            onDismiss = { adding = false; editingId = null },
            onDelete = editing?.let { b -> { viewModel.deleteBudget(b); editingId = null } },
            onConfirm = { period, scope, categoryId, limit, rollover ->
                if (editing == null) {
                    viewModel.addBudget(period, scope, categoryId, limit, rollover)
                } else {
                    viewModel.updateBudget(
                        editing.copy(period = period, scope = scope, categoryId = categoryId, limitAmount = limit, rolloverPolicy = rollover)
                    )
                }
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { FinoraSnackbarHost(snackbar) },
        topBar = {
            FinoraTopBar(title = "Budgets", onBack = onNavigateBack) {
                FinoraTextButton("Historique", onClick = onNavigateToHistory)
                FinoraIconButton(onClick = { adding = true }, icon = Icons.Rounded.Add, contentDescription = NEW_BUDGET)
            }
        }
    ) { padding ->
        if (statuses.isEmpty()) {
            FinoraEmptyState(
                icon = Icons.Rounded.PieChart,
                title = "Aucun budget",
                actionLabel = NEW_BUDGET,
                onAction = { adding = true },
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = FinoraSpacing.xl)) {
            item {
                Row(Modifier.padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.s)) {
                    Text("Dépensé", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    MoneyText(statuses.sumOf { it.spent })
                }
            }
            items(statuses, key = { it.budget.id }) { status ->
                BudgetRow(status, categories.find { it.id == status.budget.categoryId }?.name) { editingId = status.budget.id }
            }
        }
    }
}

@Composable
private fun BudgetRow(status: BudgetStatus, categoryName: String?, onClick: () -> Unit) {
    val fraction = if (status.effectiveLimit > 0L) (status.spent.toDouble() / status.effectiveLimit).toFloat() else 0f
    FinoraRow(onClick = onClick) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Row {
                Text(categoryName ?: ALL_SPENDING, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (status.isOverBudget) FinoraTag("Dépassé", tone = FinoraTone.Negative)
            }
            ThinProgressBar(fraction, over = status.isOverBudget)
            Text(
                "${progressLabel(status.spent, status.effectiveLimit)} · ${status.budget.period.display.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Pages of the budget flow. CATEGORY only for a category budget.
private const val SCOPE = 1
private const val CATEGORY = 2
private const val PERIOD = 3
private const val LIMIT = 4
private const val CHECK = 5
private const val DONE = 6

/**
 * New budget: scope, category, period, limit, check, confirmation. Editing opens on the
 * check page, where each answer can be changed and the budget deleted.
 */
@Composable
private fun BudgetFlow(
    initial: Budget?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onConfirm: (BudgetPeriod, BudgetScope, Long?, Long, RolloverPolicy) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(if (initial != null) CHECK else SCOPE) }
    var fromCheck by rememberSaveable { mutableStateOf(initial != null) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    var scope by rememberSaveable { mutableStateOf(initial?.scope) }
    var categoryId by rememberSaveable { mutableStateOf(initial?.categoryId) }
    var period by rememberSaveable { mutableStateOf(initial?.period) }
    var limitStr by rememberSaveable { mutableStateOf(initial?.limitAmount?.toString().orEmpty()) }
    var carryOver by rememberSaveable { mutableStateOf(initial?.rolloverPolicy == RolloverPolicy.CARRYOVER) }
    val limit = limitStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val isCategory = scope == BudgetScope.CATEGORY
    val focus = remember { FocusRequester() }
    var saved by rememberSaveable { mutableStateOf(false) }
    val missingCategory = isCategory && categoryId == null

    // A category budget never reaches the check page without its category.
    fun toCheck() = if (missingCategory) CATEGORY else CHECK
    fun next(default: Int) { step = if (fromCheck) toCheck() else default }
    fun back() = when {
        step == DONE || (initial != null && step == CHECK) -> onDismiss()
        fromCheck && step == CATEGORY -> step = CHECK
        fromCheck && step != CHECK -> step = toCheck()
        step == SCOPE -> onDismiss()
        step == PERIOD && !isCategory -> step = SCOPE
        else -> step--
    }
    fun change(to: Int) { fromCheck = true; step = to }
    BackHandler(onBack = ::back)

    FlowSteps(step) { page ->
        when (page) {
            SCOPE -> QuestionPage(
                title = "Que voulez-vous limiter ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = {
                    when {
                        scope == null -> showError = true
                        scope == BudgetScope.CATEGORY && categoryId == null -> step = CATEGORY
                        else -> next(PERIOD)
                    }
                },
            ) {
                RadioGroup(
                    options = BudgetScope.entries,
                    selected = scope,
                    onSelect = { scope = it },
                    optionLabel = { if (it == BudgetScope.GLOBAL) ALL_SPENDING else ONE_CATEGORY },
                )
            }

            CATEGORY -> QuestionPage(
                title = "Quelle catégorie ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (categoryId == null) showError = true else next(PERIOD) },
            ) {
                RadioGroup(options = categories.map { it.id }, selected = categoryId, onSelect = { categoryId = it },
                    optionLabel = { id -> categories.first { it.id == id }.name })
            }

            PERIOD -> QuestionPage(
                title = "Sur quelle période ?",
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (period == null) showError = true else next(LIMIT) },
            ) {
                RadioGroup(options = BudgetPeriod.entries, selected = period, onSelect = { period = it }, optionLabel = { it.display })
            }

            LIMIT -> QuestionPage(
                title = LIMIT_QUESTION,
                error = ENTER_AMOUNT.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = { if (limit == null) showError = true else step = toCheck() },
            ) {
                QuestionAmountField(
                    limitStr, { limitStr = it }, Modifier.focusRequester(focus),
                    accessibilityLabel = LIMIT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
                )
                FinoraCheckbox(checked = carryOver, onCheckedChange = { carryOver = it }, label = "Reporter ce qui reste")
            }

            CHECK -> CheckAnswersPage(
                rows = listOfNotNull(
                    SummaryRow("Dépenses", if (isCategory) ONE_CATEGORY else ALL_SPENDING, onChange = { change(SCOPE) }),
                    if (isCategory) {
                        SummaryRow("Catégorie", categories.find { it.id == categoryId }?.name.orEmpty(), onChange = { change(CATEGORY) })
                    } else null,
                    SummaryRow("Période", period?.display.orEmpty(), onChange = { change(PERIOD) }),
                    SummaryRow(
                        "Montant",
                        (limit ?: 0L).formatFcfaFr() + if (carryOver) " · reste reporté" else "",
                        onChange = { change(LIMIT) }
                    ),
                ),
                onBack = ::back,
                primaryLabel = "Enregistrer le budget",
                primaryEnabled = !saved,
                errors = if (missingCategory) listOf(CHOOSE_CATEGORY to { change(CATEGORY) }) else emptyList(),
                onPrimary = {
                    if (saved || missingCategory) return@CheckAnswersPage
                    val p = period ?: return@CheckAnswersPage
                    val s = scope ?: return@CheckAnswersPage
                    val l = limit ?: return@CheckAnswersPage
                    saved = true
                    onConfirm(p, s, categoryId.takeIf { isCategory }, l, if (carryOver) RolloverPolicy.CARRYOVER else RolloverPolicy.NONE)
                    step = DONE
                },
            ) {
                if (onDelete != null) FinoraTextButton("Supprimer le budget", onClick = onDelete, color = MaterialTheme.colorScheme.error)
            }

            else -> ConfirmationPage(title = "Budget enregistré", body = null, onDone = onDismiss)
        }
    }
}

