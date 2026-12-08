package com.finora.app.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.FlowPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.ENTER_NAME
import com.finora.app.features.flow.KOALA_IMPORT
import com.finora.app.features.flow.PaydayQuestion
import com.finora.app.features.flow.errorLink
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.ui.theme.FinoraSpacing
import java.time.LocalDate
import java.time.ZoneId

// Pages: balance, payday, fixed expenses (+ add one), check answers.
private const val BALANCE = 1
private const val PAYDAY = 2
private const val FIXED = 3
private const val ADD_FIXED = 4
private const val CHECK = 5

private const val ADD_EXPENSE = "Ajouter une dépense"

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onCompleted: () -> Unit = {},
    onNavigateToMigration: () -> Unit = {}
) {
    val draft by viewModel.draft.collectAsState()
    val commitState by viewModel.commitState.collectAsState()
    val step = draft.step.coerceIn(BALANCE, CHECK)
    val saving = commitState is OnboardingCommitState.Saving
    // After "Modifier" on the check page, "Continuer" goes straight back to it.
    var fromCheck by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }

    LaunchedEffect(commitState) { if (commitState is OnboardingCommitState.Done) onCompleted() }

    fun go(to: Int) = viewModel.setStep(to)
    fun next(default: Int) = go(if (fromCheck) CHECK else default)
    fun back() = when (step) {
        ADD_FIXED -> go(FIXED)
        CHECK -> go(FIXED)
        else -> go(step - 1)
    }
    fun change(to: Int) { fromCheck = true; go(to) }
    BackHandler(enabled = step > BALANCE && !saving) { back() }

    val focus = remember { FocusRequester() }
    FlowSteps(step) { page ->
        when (page) {
            BALANCE -> {
                val error = ENTER_AMOUNT.takeIf { showError }
                val title = "Quel est votre solde actuel ?"
                QuestionPage(
                    title = title,
                    error = error,
                    onErrorClick = { focus.requestFocus() },
                    onBack = null,
                    onPrimary = { if (draft.balanceText.toMoneyAmountOrNull() == null) showError = true else next(PAYDAY) },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                        QuestionAmountField(
                            value = draft.balanceText,
                            onValueChange = viewModel::setBalanceText,
                            modifier = Modifier.focusRequester(focus),
                            accessibilityLabel = title,
                            errorMessage = error,
                        )
                        FinoraTextButton(text = KOALA_IMPORT, onClick = onNavigateToMigration)
                    }
                }
            }

            PAYDAY -> PaydayQuestion(
                initial = draft.paydayText,
                maxDay = 31,
                onBack = ::back,
                primaryLabel = "Continuer",
                onSave = { viewModel.setPaydayText(it.toString()); next(FIXED) },
            )

            FIXED -> QuestionPage(
                title = "Vos dépenses fixes",
                hint = "Facultatif",
                onBack = ::back,
                onPrimary = { go(CHECK) },
            ) {
                draft.rules.forEachIndexed { index, rule ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                        Text(rule.label, modifier = Modifier.weight(1f))
                        MoneyText(rule.amountPositive)
                        FinoraTextButton(
                            text = "Supprimer",
                            onClick = { viewModel.removeRuleAt(index) },
                            modifier = Modifier.semantics { contentDescription = "Supprimer ${rule.label}" },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                FinoraButton(onClick = { go(ADD_FIXED) }, text = ADD_EXPENSE, variant = FinoraButtonVariant.Secondary)
            }

            ADD_FIXED -> AddFixedExpensePage(
                payday = draft.payday,
                onBack = ::back,
                onAdd = { viewModel.addRule(it); go(FIXED) },
            )

            else -> CheckAnswersPage(
                rows = listOf(
                    SummaryRow("Solde actuel", (draft.balanceText.toMoneyAmountOrNull() ?: 0L).formatFcfaFr(), onChange = { change(BALANCE) }),
                    SummaryRow("Jour de paie", "Le ${draft.payday}", onChange = { change(PAYDAY) }),
                    SummaryRow(
                        "Dépenses fixes",
                        draft.rules.joinToString { it.label }.ifEmpty { "Aucune" },
                        onChange = { change(FIXED) },
                    ),
                ),
                onBack = ::back,
                primaryLabel = "Commencer",
                primaryEnabled = !saving,
                errors = listOfNotNull((commitState as? OnboardingCommitState.Failed)?.let { it.message to {} }),
                onPrimary = { if (!saving) viewModel.completeOnboarding() },
            )
        }
    }
}

/** Name and monthly amount of one fixed expense; due on payday (rolled forward on save). */
@Composable
private fun AddFixedExpensePage(payday: Int, onBack: () -> Unit, onAdd: (RecurringRule) -> Unit) {
    var label by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val amountValue = amount.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val nameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val nameError = ENTER_NAME.takeIf { submitted && label.isBlank() }
    val amountError = ENTER_AMOUNT.takeIf { submitted && amountValue == null }

    FlowPage(
        title = ADD_EXPENSE,
        onBack = onBack,
        primaryLabel = "Ajouter",
        errors = listOfNotNull(
            nameError?.let { errorLink(it, nameFocus) },
            amountError?.let { errorLink(it, amountFocus) },
        ),
        onPrimary = {
            submitted = true
            val a = amountValue ?: return@FlowPage
            if (label.isBlank()) return@FlowPage
            val zone = ZoneId.systemDefault()
            val due = OnboardingMath.cycleStart(LocalDate.now(zone), payday).atStartOfDay(zone).toInstant().toEpochMilli()
            onAdd(RecurringRule(label = label.trim(), type = TransactionType.EXPENSE, amountPositive = a, cadence = Cadence.MONTHLY, nextDate = due, isActive = true))
        },
    ) {
        FinoraTextField(
            value = label,
            onValueChange = { label = it.take(40) },
            label = "Nom",
            error = nameError,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.focusRequester(nameFocus),
        )
        FinoraAmountField(
            value = amount,
            onValueChange = { amount = it },
            label = "Montant mensuel",
            error = amountError,
            modifier = Modifier.focusRequester(amountFocus),
        )
    }
}
