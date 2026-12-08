package com.finora.app.features.goals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraConfirmDialog
import com.finora.app.core.ui.FinoraEmptyState
import com.finora.app.core.ui.FinoraLoading
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTopBar
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.SummaryList
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.progressLabel
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.features.flow.ThinProgressBar
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.ui.theme.FinoraSpacing
import java.time.Instant
import java.time.ZoneId

private const val DETAIL = 0
private const val ADD = 1
private const val WITHDRAW = 2
private const val ADD_LABEL = "Ajouter"
private const val WITHDRAW_LABEL = "Retirer"

@Composable
fun GoalDetailScreen(
    onNavigateBack: () -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel()
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(DETAIL) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(deleted) { if (deleted) onNavigateBack() }
    BackHandler(enabled = step != DETAIL) { step = DETAIL }

    FlowSteps(step) { page ->
        if (page != DETAIL) {
            MoveMoneyPage(
                adding = page == ADD,
                maxWithdraw = ui.contributedAmount,
                onBack = { step = DETAIL },
                onConfirm = { amount ->
                    if (page == ADD) viewModel.contribute(amount) else viewModel.withdraw(amount)
                    step = DETAIL
                },
            )
            return@FlowSteps
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { FinoraTopBar(title = ui.goalName, onBack = onNavigateBack) }
        ) { padding ->
            when {
                ui.isLoading -> FinoraLoading(Modifier.padding(padding))
                ui.goalId == 0L -> FinoraEmptyState(icon = Icons.Rounded.SearchOff, title = "Objectif introuvable", modifier = Modifier.padding(padding))
                else -> Column(
                    Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(FinoraSpacing.m),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s)) {
                        MoneyText(ui.currentAmount, style = MaterialTheme.typography.displayMedium)
                        ThinProgressBar(ui.progressFraction)
                        Text(
                            progressLabel(ui.currentAmount, ui.targetAmount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SummaryList(
                        listOfNotNull(
                            SummaryRow("Fin estimée", ui.projectedCompletionLabel),
                            ui.requiredMonthlyEffort.takeIf { it > 0L }?.let { SummaryRow("Par mois", it.formatFcfaFr()) },
                            ui.deadline?.let {
                                SummaryRow("Échéance", Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().formatFr())
                            },
                        )
                    )
                    if (ui.nextAction.isNotBlank()) Text(ui.nextAction)
                    if (!ui.isCompleted) FinoraButton(onClick = { step = ADD }, text = ADD_LABEL, enabled = !ui.isBusy)
                    if (ui.contributedAmount > 0L) {
                        FinoraButton(onClick = { step = WITHDRAW }, text = WITHDRAW_LABEL, variant = FinoraButtonVariant.Secondary, enabled = !ui.isBusy)
                    }
                    FinoraTextButton("Supprimer l'objectif", onClick = { confirmDelete = true }, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (confirmDelete) {
        FinoraConfirmDialog(
            title = "Supprimer « ${ui.goalName} » ?",
            confirmLabel = "Supprimer",
            destructive = true,
            onConfirm = { confirmDelete = false; viewModel.deleteGoal() },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** One amount: add to the goal, or take back (at most what was put in). */
@Composable
private fun MoveMoneyPage(adding: Boolean, maxWithdraw: Long, onBack: () -> Unit, onConfirm: (Long) -> Unit) {
    var amountStr by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val title = if (adding) "Combien ajouter ?" else "Combien retirer ?"
    QuestionPage(
        title = title,
        error = error,
        onErrorClick = { focus.requestFocus() },
        onBack = onBack,
        primaryLabel = if (adding) ADD_LABEL else WITHDRAW_LABEL,
        onPrimary = {
            val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
            error = when {
                amount == null -> ENTER_AMOUNT
                !adding && amount > maxWithdraw -> "Entrez au plus ${maxWithdraw.formatFcfaFr()}"
                else -> null
            }
            if (error == null && amount != null) onConfirm(amount)
        },
    ) {
        QuestionAmountField(
            amountStr, { amountStr = it }, Modifier.focusRequester(focus),
            accessibilityLabel = title, errorMessage = error,
        )
    }
}
