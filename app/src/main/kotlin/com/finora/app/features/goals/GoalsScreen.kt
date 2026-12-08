package com.finora.app.features.goals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Flag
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.core.ui.ActionRow
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTag
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.InsetText
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.RadioGroup
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.GoalKind
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ConfirmationPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.progressLabel
import com.finora.app.features.flow.inMonthsLabel
import com.finora.app.features.flow.CHOOSE_ANSWER
import com.finora.app.features.flow.WHEN_QUESTION
import com.finora.app.features.flow.AMOUNT_QUESTION
import com.finora.app.features.flow.ENTER_NAME
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.features.flow.ThinProgressBar
import com.finora.app.ui.theme.FinoraSpacing
import java.time.LocalDate
import java.time.ZoneId

private const val NEW_GOAL = "Nouvel objectif"

internal fun LocalDate.formatFr(): String =
    atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()


@Composable
fun GoalsScreen(
    viewModel: GoalsViewModel = hiltViewModel(),
    onNavigateToDetail: (Long) -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateBack: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event -> if (event is GoalEvent.Message) snackbar.showSnackbar(event.text) }
    }

    if (showAdd) {
        AddGoalFlow(
            onDismiss = { showAdd = false },
            onConfirm = { name, amount, deadline -> viewModel.addGoal(name, amount, deadline, GoalKind.WEALTH_PATHWAY) }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { FinoraSnackbarHost(snackbar) },
        topBar = {
            FinoraTopBar(title = "Objectifs", onBack = onNavigateBack) {
                FinoraIconButton(onClick = { showAdd = true }, icon = Icons.Rounded.Add, contentDescription = NEW_GOAL)
            }
        }
    ) { padding ->
        if (state.isLoading) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = FinoraSpacing.xl)) {
            if (state.unallocatedBalance > 0L) item {
                Row(Modifier.padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.s)) {
                    Text("Disponible", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    MoneyText(state.unallocatedBalance)
                }
            }
            if (state.goals.isEmpty()) item {
                FinoraEmptyState(icon = Icons.Rounded.Flag, title = "Aucun objectif", actionLabel = NEW_GOAL, onAction = { showAdd = true })
            }
            val (debtGoals, savings) = state.goals.partition { it.goal.kind == GoalKind.DEBT }
            listOf("Épargne" to savings, "Dettes" to debtGoals).forEach { (title, list) ->
                if (list.isEmpty()) return@forEach
                item(key = "h-$title") { SectionHeading(title, Modifier.padding(horizontal = FinoraSpacing.m)) }
                items(list, key = { it.goal.id }) { g -> GoalRow(g) { onNavigateToDetail(g.goal.id) } }
            }
            item(key = "debts") { ActionRow(title = "Mes dettes", onClick = onNavigateToDebts) }
        }
    }
}

@Composable
private fun GoalRow(item: GoalWithEta, onClick: () -> Unit) {
    val goal = item.goal
    FinoraRow(onClick = onClick) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinoraSpacing.xs)) {
            Row {
                Text(goal.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                when {
                    goal.isCompleted -> FinoraTag("Atteint", tone = FinoraTone.Positive)
                    item.isDelayed -> FinoraTag("En retard", tone = FinoraTone.Negative)
                }
            }
            ThinProgressBar(item.progressFraction)
            Text(
                progressLabel(goal.currentAmount, goal.targetAmount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private const val NAME_QUESTION = "Quel est votre objectif ?"

// Pages of the new-goal flow.
private const val NAME = 1
private const val AMOUNT = 2
private const val DEADLINE = 3
private const val CHECK = 4
private const val DONE = 5

/** Months offered for the deadline; 0 = no date. */
private val GOAL_MONTHS = listOf(3, 6, 12, 24, 0)

@Composable
private fun AddGoalFlow(onDismiss: () -> Unit, onConfirm: (String, Long, Long?) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(NAME) }
    var fromCheck by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var amountStr by rememberSaveable { mutableStateOf("") }
    var months by rememberSaveable { mutableStateOf<Int?>(null) }
    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val focus = remember { FocusRequester() }
    var saved by rememberSaveable { mutableStateOf(false) }

    fun next(default: Int) { step = if (fromCheck) CHECK else default }
    fun back() = if (step == NAME || step == DONE) onDismiss() else step--
    fun change(to: Int) { fromCheck = true; step = to }
    BackHandler(onBack = ::back)

    FlowSteps(step) { page ->
        when (page) {
            NAME -> QuestionPage(
                title = NAME_QUESTION,
                error = ENTER_NAME.takeIf { showError },
                onErrorClick = { focus.requestFocus() },
                onBack = ::back,
                onPrimary = { if (name.isBlank()) showError = true else next(AMOUNT) },
            ) {
                FinoraTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.focusRequester(focus),
                    accessibilityLabel = NAME_QUESTION,
                    errorMessage = ENTER_NAME.takeIf { showError },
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
                    amountStr, { amountStr = it }, Modifier.focusRequester(focus),
                    accessibilityLabel = AMOUNT_QUESTION, errorMessage = ENTER_AMOUNT.takeIf { showError },
                )
            }

            DEADLINE -> QuestionPage(
                title = WHEN_QUESTION,
                error = CHOOSE_ANSWER.takeIf { showError },
                onBack = ::back,
                onPrimary = { if (months == null) showError = true else step = CHECK },
            ) {
                RadioGroup(options = GOAL_MONTHS, selected = months, onSelect = { months = it }, optionLabel = ::inMonthsLabel)
            }

            CHECK -> CheckAnswersPage(
                rows = listOf(
                    SummaryRow("Objectif", name.trim(), onChange = { change(NAME) }),
                    SummaryRow("Montant", (amount ?: 0L).formatFcfaFr(), onChange = { change(AMOUNT) }),
                    SummaryRow("Échéance", inMonthsLabel(months ?: 0), onChange = { change(DEADLINE) }),
                ),
                onBack = ::back,
                primaryLabel = "Créer l'objectif",
                primaryEnabled = !saved,
                onPrimary = {
                    if (saved) return@CheckAnswersPage
                    val a = amount ?: return@CheckAnswersPage
                    val deadline = months?.takeIf { it > 0 }?.let {
                        LocalDate.now().plusMonths(it.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }
                    saved = true
                    onConfirm(name.trim(), a, deadline)
                    step = DONE
                },
            ) {
                val m = months?.takeIf { it > 0 }
                if (amount != null && m != null) InsetText("${(amount / m).formatFcfaFr()} par mois")
            }

            else -> ConfirmationPage(title = "Objectif créé", body = name.trim(), onDone = onDismiss)
        }
    }
}
