@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.debts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.CharactersLeft
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraChip
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraSegmented
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.usecase.debt.DebtAmounts
import com.finora.app.features.goals.formatFr
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.core.time.LocalDate

/** What the edit sheet saves. [alreadyPaid] is null when that field was left as it was. */
data class DebtEdit(
    val counterparty: String,
    val direction: DebtDirection,
    val originalAmount: Long,
    val alreadyPaid: Long?,
    val deadline: LocalDate?,
    val interestRatePercent: Double?,
)

internal const val RATE_LABEL = "Taux d'intérêt annuel (%)"
internal const val ALREADY_PAID_LABEL = "Déjà remboursé"

/**
 * Corrects a debt after the fact: name, who owes, starting amount, what is already repaid,
 * interest and deadline. Changing the starting amount keeps what was already repaid.
 * Changing [canChangeDirection]'s side also flips the payments already recorded and the plan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DebtEditSheet(
    debt: Debt,
    canChangeDirection: Boolean,
    onDismiss: () -> Unit,
    onSave: (DebtEdit) -> Unit,
) {
    val startPaid = remember(debt.id) { DebtAmounts.paid(debt.originalAmount, debt.remainingAmount).toString() }
    val startDeadline = remember(debt.id) { debt.deadlineDate?.toLocalDate() }
    val startRate = remember(debt.id) { debt.interestRatePercent?.rateText().orEmpty() }
    var name by rememberSaveable(debt.id) { mutableStateOf(debt.counterparty) }
    var direction by rememberSaveable(debt.id) { mutableStateOf(debt.direction) }
    var amountStr by rememberSaveable(debt.id) { mutableStateOf(debt.originalAmount.toString()) }
    var paidStr by rememberSaveable(debt.id) { mutableStateOf(startPaid) }
    var rateStr by rememberSaveable(debt.id) { mutableStateOf(startRate) }
    var deadline by rememberSaveable(debt.id) { mutableStateOf(startDeadline) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val haptics = rememberFinoraHaptics()
    val nameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val paidFocus = remember { FocusRequester() }
    val rateFocus = remember { FocusRequester() }

    val amount = amountStr.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val paid = if (paidStr.isBlank()) 0L else paidStr.toMoneyAmountOrNull()
    val rate = parseRatePercent(rateStr)
    val nameError = "Entrez un nom".takeIf { submitted && name.isBlank() }
    val amountError = "Entrez un montant".takeIf { submitted && amount == null }
    val paidError = when {
        !submitted -> null
        paid == null || paid < 0L -> "Entrez un montant"
        amount != null && paid > amount -> "Pas plus que le montant de départ"
        else -> null
    }
    val rateError = "Entrez un taux entre 0 et 100".takeIf { submitted && rate?.isNaN() == true }
    val errors = listOfNotNull<Pair<String, () -> Unit>>(
        nameError?.let { it to { nameFocus.requestFocus() } },
        amountError?.let { it to { amountFocus.requestFocus() } },
        paidError?.let { it to { paidFocus.requestFocus() } },
        rateError?.let { it to { rateFocus.requestFocus() } },
    )
    val isDirty = name != debt.counterparty || direction != debt.direction ||
        amountStr != debt.originalAmount.toString() || paidStr != startPaid ||
        rateStr != startRate || deadline != startDeadline
    val today = remember { LocalDate.now() }

    GuardedBottomSheet(isDirty = isDirty, onDismiss = onDismiss, title = "Modifier la dette") {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
        ) {
            ErrorSummary(errors)

            Column {
                FinoraTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = "Nom",
                    error = nameError,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { amountFocus.requestFocus() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                )
                CharactersLeft(name.length, 40)
            }

            if (canChangeDirection) {
                FinoraFormGroup(
                    label = "Qui doit l'argent ?",
                    hint = if (direction != debt.direction) "Les paiements déjà notés et le plan changent de sens avec elle." else null,
                ) {
                    FinoraSegmented(
                        options = DebtDirection.entries,
                        selected = direction,
                        onSelect = { direction = it },
                        label = { it.label() },
                    )
                }
            }

            FinoraAmountField(
                value = amountStr,
                onValueChange = { amountStr = it },
                label = "Montant de départ",
                error = amountError,
                imeAction = ImeAction.Next,
                onImeAction = { paidFocus.requestFocus() },
                modifier = Modifier.focusRequester(amountFocus),
            )

            FinoraAmountField(
                value = paidStr,
                onValueChange = { paidStr = it },
                label = ALREADY_PAID_LABEL,
                error = paidError,
                hint = "Paiements notés compris. Le reste dû est recalculé.",
                imeAction = ImeAction.Next,
                onImeAction = { rateFocus.requestFocus() },
                modifier = Modifier.focusRequester(paidFocus),
            )
            if (amount != null && paid != null && paid in 0L..amount) {
                Text(
                    "Reste dû : ${(amount - paid).formatFcfaFr()}".frTypo(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FinoraTextField(
                value = rateStr,
                onValueChange = { rateStr = sanitizeRateInput(it) },
                label = RATE_LABEL,
                hint = "Facultatif. Laissez vide s'il n'y en a pas.",
                error = rateError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(rateFocus),
            )

            FinoraFormGroup(label = "Échéance") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                    modifier = Modifier.selectableGroup(),
                ) {
                    FinoraChip("Sans date", selected = deadline == null, onClick = { deadline = null }, singleSelect = true)
                    FinoraChip(
                        label = deadline?.formatFr() ?: "Choisir une date",
                        selected = deadline != null,
                        onClick = { showDatePicker = true },
                        leading = { Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        singleSelect = true,
                    )
                }
            }
        }
        FinoraButton(
            modifier = Modifier.padding(top = FinoraSpacing.m).imePadding(),
            text = "Enregistrer les modifications",
            onClick = {
                submitted = true
                val a = amount
                val p = paid
                if (name.isBlank() || a == null || p == null || p < 0L || p > a || rate?.isNaN() == true) {
                    haptics.reject()
                    return@FinoraButton
                }
                onSave(
                    DebtEdit(
                        counterparty = name.trim(),
                        direction = direction,
                        originalAmount = a,
                        // Untouched: the repository keeps what was paid, even if a payment lands meanwhile.
                        alreadyPaid = p.takeIf { paidStr != startPaid },
                        deadline = deadline,
                        interestRatePercent = rate?.takeIf { it > 0.0 },
                    )
                )
            },
        )
    }

    if (showDatePicker) {
        DebtDatePickerDialog(
            initial = deadline ?: today.plusMonths(1),
            notBefore = null,
            notAfter = null,
            onPick = { deadline = it },
            onDismiss = { showDatePicker = false },
        )
    }
}
