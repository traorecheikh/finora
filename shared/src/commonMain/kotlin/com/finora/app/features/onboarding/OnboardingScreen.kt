package com.finora.app.features.onboarding

import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.material.icons.rounded.Spa
import com.finora.app.core.ui.CharactersLeft
import com.finora.app.core.ui.focusOnAppear
import com.finora.app.core.platform.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraButtonVariant
import com.finora.app.core.ui.FinoraCard
import com.finora.app.core.ui.FinoraIconButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.MoneyText
import com.finora.app.core.ui.QuestionPage
import com.finora.app.core.ui.SummaryRow
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.flow.CheckAnswersPage
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.ENTER_NAME
import com.finora.app.features.flow.FlowPage
import com.finora.app.features.flow.FlowSteps
import com.finora.app.features.flow.PaydayQuestion
import com.finora.app.features.flow.QuestionAmountField
import com.finora.app.features.flow.errorLink
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.FinoraTheme
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

// Pages: balance, salary, payday, fixed expenses (+ add one), check answers.
private const val BALANCE = 1
private const val SALARY = 2
private const val PAYDAY = 3
private const val FIXED = 4
private const val ADD_FIXED = 5
private const val CHECK = 6

private const val ADD_EXPENSE = "Ajouter une dépense fixe"

/** One-line value proposition, shown once above the first question only. */
private const val WELCOME = "Bienvenue sur Finora. Quatre questions, et vous saurez ce qu'il vous reste chaque mois. Vos données restent sur votre téléphone."

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = koinViewModel(),
    onCompleted: () -> Unit = {},
) {
    val draft by viewModel.draft.collectAsState()
    val commitState by viewModel.commitState.collectAsState()
    val step = draft.step.coerceIn(BALANCE, CHECK)
    val saving = commitState is OnboardingCommitState.Saving
    // After "Modifier" on the check page, "Continuer" goes straight back to it.
    var fromCheck by rememberSaveable { mutableStateOf(false) }
    var showError by rememberSaveable(step) { mutableStateOf(false) }
    val haptics = rememberFinoraHaptics()

    LaunchedEffect(commitState) {
        when (commitState) {
            is OnboardingCommitState.Done -> { haptics.confirm(); onCompleted() }
            is OnboardingCommitState.Failed -> haptics.reject()
            else -> Unit
        }
    }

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
    FlowSteps(step, style = com.finora.app.core.ui.FlowStyle("Bienvenue", androidx.compose.material.icons.Icons.Rounded.Spa, accent = 0), total = CHECK) { page ->
        when (page) {
            BALANCE -> {
                val error = ENTER_AMOUNT.takeIf { showError }
                val title = "Quel est votre solde actuel ?"
                val submit = {
                    if (draft.balanceText.toMoneyAmountOrNull() == null) {
                        showError = true
                        haptics.reject()
                    } else {
                        next(SALARY)
                    }
                }
                QuestionPage(
                    title = title,
                    caption = WELCOME.frTypo(),
                    hint = "Tous vos comptes réunis, en FCFA. Une estimation suffit : vous pourrez la corriger.".frTypo(),
                    error = error,
                    onErrorClick = { focus.requestFocus() },
                    onBack = null,
                    onPrimary = submit,
                ) {
                    QuestionAmountField(
                        value = draft.balanceText,
                        onValueChange = viewModel::setBalanceText,
                        modifier = Modifier.focusRequester(focus),
                        onDone = submit,
                        accessibilityLabel = title,
                        errorMessage = error,
                    )
                }
            }

            SALARY -> {
                val title = "Combien gagnez-vous par mois ?"
                val empty = draft.salaryText.toMoneyAmountOrNull() == null
                QuestionPage(
                    title = title,
                    hint = "Facultatif. Votre salaire net, en FCFA. Finora l'ajoutera tout seul en revenu « Salaire » chaque jour de paie : plus besoin de le saisir.".frTypo(),
                    onBack = ::back,
                    primaryLabel = if (empty) "Passer cette étape" else "Continuer",
                    onPrimary = { if (empty) viewModel.setSalaryText(""); next(PAYDAY) },
                ) {
                    QuestionAmountField(
                        value = draft.salaryText,
                        onValueChange = viewModel::setSalaryText,
                        onDone = { next(PAYDAY) },
                        accessibilityLabel = title,
                        errorMessage = null,
                    )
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
                hint = "Facultatif. Loyer, électricité, abonnements : ce qui revient chaque mois.".frTypo(),
                onBack = ::back,
                // Nothing added yet: say plainly that this step can be skipped.
                primaryLabel = if (draft.rules.isEmpty()) "Passer cette étape" else "Continuer",
                onPrimary = { go(CHECK) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(FinoraSpacing.m)) {
                    if (draft.rules.isNotEmpty()) {
                        FixedExpenseList(
                            rules = draft.rules,
                            onRemove = viewModel::removeRuleAt,
                        )
                    }
                    FinoraButton(
                        onClick = { go(ADD_FIXED) },
                        text = ADD_EXPENSE,
                        variant = FinoraButtonVariant.Secondary,
                        leadingIcon = Icons.Rounded.Add,
                    )
                }
            }

            ADD_FIXED -> AddFixedExpensePage(
                payday = draft.payday,
                onBack = ::back,
                onAdd = { viewModel.addRule(it); go(FIXED) },
            )

            else -> CheckAnswersPage(
                rows = listOf(
                    SummaryRow("Solde actuel", (draft.balanceText.toMoneyAmountOrNull() ?: 0L).formatFcfaFr(), onChange = { change(BALANCE) }),
                    SummaryRow(
                        "Salaire",
                        draft.salaryText.toMoneyAmountOrNull()?.let { "${it.formatFcfaFr()} par mois" } ?: "Non renseigné",
                        onChange = { change(SALARY) },
                    ),
                    SummaryRow("Jour de paie", "Le ${draft.payday} du mois", onChange = { change(PAYDAY) }),
                    SummaryRow(
                        "Dépenses fixes",
                        if (draft.rules.isEmpty()) {
                            "Aucune"
                        } else {
                            draft.rules.joinToString { it.label } +
                                "\n" + draft.rules.sumOf { it.amountPositive }.formatFcfaFr() + " par mois"
                        },
                        onChange = { change(FIXED) },
                    ),
                ),
                onBack = ::back,
                primaryLabel = "Commencer",
                primaryEnabled = !saving,
                backEnabled = !saving,
                errors = listOfNotNull((commitState as? OnboardingCommitState.Failed)?.let { it.message to { if (!saving) viewModel.completeOnboarding() } }),
                onPrimary = { if (!saving) viewModel.completeOnboarding() },
            )
        }
    }
}

/**
 * Fixed expenses added so far: one calm surface, name on the left (wraps), amount tabular on
 * the right, a 48dp delete icon announced "Supprimer <nom>". Total underneath.
 */
@Composable
private fun FixedExpenseList(rules: List<OnboardingRuleDraft>, onRemove: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    FinoraCard {
        rules.forEachIndexed { index, rule ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = FinoraSpacing.minTouch),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(rule.label, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                    rule.anchorDay?.let { d ->
                        Text(
                            if (d >= 31) "Le dernier jour du mois" else "Le ${if (d == 1) "1er" else d} du mois",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                MoneyText(rule.amountPositive, style = MaterialTheme.typography.bodyLarge)
                FinoraIconButton(
                    onClick = { onRemove(index) },
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Supprimer ${rule.label}",
                    iconColor = cs.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = cs.outlineVariant)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = FinoraSpacing.xs)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Total par mois", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            MoneyText(
                rules.sumOf { it.amountPositive },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(end = FinoraSpacing.minTouch + FinoraSpacing.s),
            )
        }
    }
}

/** Name, monthly amount and day of one fixed expense (rent on the 5th, not on payday). */
@Composable
private fun AddFixedExpensePage(payday: Int, onBack: () -> Unit, onAdd: (RecurringRule) -> Unit) {
    var label by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var dayText by rememberSaveable { mutableStateOf(payday.toString()) }
    val day = dayText.toIntOrNull()?.takeIf { it in 1..31 }
    val dayFocus = remember { FocusRequester() }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val amountValue = amount.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val nameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val nameError = ENTER_NAME.takeIf { submitted && label.isBlank() }
    val amountError = ENTER_AMOUNT.takeIf { submitted && amountValue == null }
    val dayError = "Entrez un jour entre 1 et 31".takeIf { submitted && day == null }
    val haptics = rememberFinoraHaptics()

    val submit: () -> Unit = submit@{
        submitted = true
        val a = amountValue
        val d = day
        if (a == null || label.isBlank() || d == null) {
            haptics.reject()
            return@submit
        }
        val zone = ZoneId.systemDefault()
        // This month's date on that day; saving moves it past today (this month's is in the
        // balance already if it has passed).
        val month = com.finora.app.core.time.YearMonth.now(zone)
        val due = month.atDay(minOf(d, month.lengthOfMonth())).atStartOfDay(zone).toInstant().toEpochMilli()
        onAdd(RecurringRule(label = label.trim(), type = TransactionType.EXPENSE, amountPositive = a, cadence = Cadence.MONTHLY, nextDate = due, isActive = true, anchorDay = d))
    }

    FlowPage(
        title = ADD_EXPENSE,
        onBack = onBack,
        primaryLabel = "Ajouter la dépense",
        errors = listOfNotNull(
            nameError?.let { errorLink(it, nameFocus) },
            amountError?.let { errorLink(it, amountFocus) },
            dayError?.let { errorLink(it, dayFocus) },
        ),
        onPrimary = submit,
    ) {
        FinoraTextField(
            value = label,
            onValueChange = { label = it.take(40) },
            label = "Nom",
            hint = "Par exemple, Loyer",
            error = nameError,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { amountFocus.requestFocus() }),
            modifier = Modifier.focusRequester(nameFocus).focusOnAppear(),
        )
        CharactersLeft(label.length, 40)
        FinoraAmountField(
            value = amount,
            onValueChange = { amount = it },
            label = "Montant mensuel",
            error = amountError,
            onImeAction = { dayFocus.requestFocus() },
            modifier = Modifier.focusRequester(amountFocus),
        )
        FinoraTextField(
            value = dayText,
            onValueChange = { v -> dayText = v.filter(Char::isDigit).take(2) },
            label = "Jour du paiement",
            hint = "Le jour du mois où elle est payée, de 1 à 31. En fin de mois ? Indiquez 31.",
            error = dayError,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.focusRequester(dayFocus),
        )
    }
}

@Preview
@Composable
private fun FixedExpenseListPreview() = FinoraTheme {
    Column(Modifier.padding(FinoraSpacing.gutter)) {
        FixedExpenseList(
            rules = listOf(
                OnboardingRuleDraft(label = "Loyer", type = "EXPENSE", amountPositive = 150_000, cadence = "MONTHLY", nextDate = 0L),
                OnboardingRuleDraft(label = "Abonnement internet fibre", type = "EXPENSE", amountPositive = 25_000, cadence = "MONTHLY", nextDate = 0L),
            ),
            onRemove = {},
        )
    }
}
