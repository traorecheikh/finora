package com.finora.app.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.ActionRow
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.Transaction
import com.finora.app.core.ui.formatTimeFr
import com.finora.app.core.ui.FinoraRow
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraSnackbarHost
import com.finora.app.core.ui.FinoraTone
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.HIDDEN_AMOUNT
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.SectionHeading
import com.finora.app.core.ui.TaskListRow
import com.finora.app.core.ui.formatDateFr
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.model.ScoreTrend
import com.finora.app.features.transactions.AddTransactionFlow
import com.finora.app.features.transactions.TransactionsViewModel
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.caption
import com.finora.app.ui.theme.tabular
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Accueil answers three questions: how much do I have, how much can I spend today, what needs me.
 * Then two ways out (Bilan, Assistant) and one primary action. Adding opens the sheet in place.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    transactionsViewModel: TransactionsViewModel = hiltViewModel(),
    onNavigateToSettings: () -> Unit = {},
    onNavigateToWaveInbox: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateToDuplicates: () -> Unit = {},
    onNavigateToBilan: () -> Unit = {},
    onNavigateToCapacity: () -> Unit = {},
    onNavigateToAssistant: () -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val hidden = LocalAmountsHidden.current
    var showAdd by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // The root Scaffold already applies the system bar insets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { FinoraSnackbarHost(snackbarHostState) },
        topBar = {
            FinoraTopBar(title = "Bonjour") {
                FinoraIconButton(onClick = onNavigateToSettings, icon = Icons.Rounded.Settings, contentDescription = "Réglages")
            }
        },
        bottomBar = {
            FinoraButton(
                onClick = { showAdd = true },
                text = "Ajouter une opération",
                leadingIcon = Icons.Rounded.Add,
                modifier = Modifier.padding(FinoraSpacing.m),
            )
        },
    ) { padding ->
        if (!state.isLoaded) {
            FinoraLoading(Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = FinoraSpacing.l),
        ) {
            Column(Modifier.padding(horizontal = FinoraSpacing.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Solde",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    FinoraIconButton(
                        onClick = { viewModel.setBalanceVisibility(hidden) },
                        icon = if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (hidden) "Afficher les montants" else "Masquer les montants",
                    )
                }
                MoneyText(state.balance, style = MaterialTheme.typography.displayLarge)
                Text(
                    "Disponible aujourd'hui",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = FinoraSpacing.l),
                )
                MoneyText(
                    state.safeToSpendToday,
                    style = MaterialTheme.typography.displaySmall,
                    tone = if (state.safeToSpendToday < 0) FinoraTone.Negative else FinoraTone.Neutral,
                )
            }

            val tasks = todoItems(state, hidden, onNavigateToWaveInbox, onNavigateToBudgets, onNavigateToDebts, onNavigateToDuplicates)
            if (tasks.isNotEmpty()) {
                SectionHeading("À faire", Modifier.padding(horizontal = FinoraSpacing.m))
                tasks.forEach { TaskListRow(title = it.title, status = it.status, onClick = it.onClick, statusTone = it.tone, hint = it.hint) }
            }

            SectionHeading("Aujourd'hui", Modifier.padding(horizontal = FinoraSpacing.m))
            if (state.todayCount == 0) {
                Text(
                    "Rien pour l'instant",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = FinoraSpacing.m),
                )
            } else {
                Row(Modifier.padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.xs), horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                    Text("Dépensé", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(state.todayExpense, tone = FinoraTone.Negative)
                    if (state.todayIncome > 0) {
                        Text("Gagné", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MoneyText(state.todayIncome, tone = FinoraTone.Positive)
                    }
                }
                state.todayEntries.forEach { tx -> TodayRow(tx) { onOpenTransaction(tx.id) } }
                if (state.todayCount > state.todayEntries.size) {
                    Text(
                        "+ ${state.todayCount - state.todayEntries.size} dans Opérations",
                        style = MaterialTheme.typography.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.xs),
                    )
                }
            }

            Column(Modifier.padding(top = FinoraSpacing.l)) {
                ActionRow(title = "Bilan du mois", onClick = onNavigateToBilan, leadingIcon = Icons.Rounded.BarChart)
                ActionRow(title = "Ce que je peux financer", onClick = onNavigateToCapacity, leadingIcon = Icons.Rounded.Calculate)
                ActionRow(title = "Assistant", onClick = onNavigateToAssistant, leadingIcon = Icons.Rounded.Forum)
            }
        }
    }

    AddTransactionFlow(
        viewModel = transactionsViewModel,
        showAdd = showAdd,
        onCloseAdd = { showAdd = false },
        snackbarHostState = snackbarHostState,
    )
}

private data class Todo(
    val title: String,
    val status: String,
    val onClick: () -> Unit,
    val tone: FinoraTone = FinoraTone.Neutral,
    val hint: String? = null,
)

private fun todoItems(
    state: HomeUiState,
    hidden: Boolean,
    onWave: () -> Unit,
    onBudgets: () -> Unit,
    onDebts: () -> Unit,
    onDuplicates: () -> Unit,
): List<Todo> = buildList {
    if (state.pendingWaveCount > 0) add(Todo("Opérations Wave", "${state.pendingWaveCount} à valider", onWave))
    val over = state.budgetStatuses.count { it.isOverBudget }
    if (over > 0) add(Todo("Budgets", if (over == 1) "1 dépassé" else "$over dépassés", onBudgets, FinoraTone.Negative))
    val due = state.nextDebtPaymentDate
    if (due != null && state.totalIOwe > 0) {
        val days = ChronoUnit.DAYS.between(LocalDate.now(), due)
        val label = when {
            days < 0 -> "En retard"
            days == 0L -> "Aujourd'hui"
            days == 1L -> "Demain"
            else -> due.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli().formatDateFr()
        }
        val amount = if (hidden) HIDDEN_AMOUNT else state.nextDebtPaymentAmount.formatFcfaFr()
        add(Todo("Prochaine dette", label, onDebts, if (days <= 0) FinoraTone.Negative else FinoraTone.Neutral, amount))
    }
    if (state.duplicateCount > 0) add(Todo("Doublons possibles", "${state.duplicateCount} à vérifier", onDuplicates))
}

/** Score summary, shown by the assistant. */
@Composable
fun HealthScoreSection(score: HealthScore) {
    val cs = MaterialTheme.colorScheme
    val trend = when (score.trend) {
        ScoreTrend.IMPROVING -> "En hausse"
        ScoreTrend.DECLINING -> "En baisse"
        ScoreTrend.STABLE -> "Stable"
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(cs.surfaceVariant, FinoraShapes.small)
            .padding(FinoraSpacing.m),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
    ) {
        Text("Santé financière", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
            Text("${score.value} / 100", style = MaterialTheme.typography.displaySmall.tabular)
            Text(trend, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
        }
        score.components.forEach { comp ->
            Row(Modifier.fillMaxWidth()) {
                Text(comp.description, style = MaterialTheme.typography.caption, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("${(comp.score * 100).toInt()} %", style = MaterialTheme.typography.bodyLarge.tabular)
            }
        }
    }
}

/** One of today's operations: label, time, signed amount. */
@Composable
private fun TodayRow(tx: Transaction, onClick: () -> Unit) {
    val income = tx.type == TransactionType.INCOME
    FinoraRow(onClick = onClick, onClickLabel = "Ouvrir") {
        Column(Modifier.weight(1f)) {
            Text(tx.merchant?.takeIf { it.isNotBlank() } ?: tx.note?.takeIf { it.isNotBlank() } ?: "Opération", style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(tx.occurredAt.formatTimeFr(), style = MaterialTheme.typography.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MoneyText(tx.amountPositive, tone = if (income) FinoraTone.Positive else FinoraTone.Negative)
    }
}
