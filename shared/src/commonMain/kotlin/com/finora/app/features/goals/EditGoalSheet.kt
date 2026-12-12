@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.CharactersLeft
import com.finora.app.core.ui.ErrorSummary
import com.finora.app.core.ui.FinoraAmountField
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.FinoraChip
import com.finora.app.core.ui.FinoraFormGroup
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.core.ui.FinoraTextField
import com.finora.app.core.ui.GuardedBottomSheet
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.formatFcfaFr
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.core.util.toMoneyAmountOrNull
import com.finora.app.features.flow.ENTER_AMOUNT
import com.finora.app.features.flow.ENTER_NAME
import com.finora.app.features.flow.inMonthsLabel
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.card
import com.finora.app.core.time.LocalDate

/** Ready-made deadlines, in months from today (same as the new-goal flow). */
internal val GOAL_PRESET_MONTHS = listOf(3, 6, 12, 24)

internal const val CHOOSE_DATE = "Choisir une date"
private const val NAME_MAX = 60

/**
 * Changes a goal's name, target and deadline. [saved] is what is already set aside for it:
 * a target at or below it makes the goal reached, which the sheet says before saving.
 */
@Composable
fun EditGoalSheet(
    name: String,
    targetAmount: Long,
    deadline: Long?,
    saved: Long,
    onDismiss: () -> Unit,
    onSave: (name: String, targetAmount: Long, deadline: Long?) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val initialDay = remember(deadline) { deadline?.let { GoalDeadline.fromMillis(it).toEpochDay() } }
    var nameText by rememberSaveable { mutableStateOf(name) }
    var amountText by rememberSaveable { mutableStateOf(targetAmount.takeIf { it > 0L }?.toString() ?: "") }
    // Deadline as an epoch day (saveable); null = no date.
    var day by rememberSaveable { mutableStateOf(initialDay) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberFinoraHaptics()
    val focusManager = LocalFocusManager.current
    val nameFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }

    val amount = amountText.toMoneyAmountOrNull()?.takeIf { it > 0L }
    val date = day?.let(LocalDate::ofEpochDay)
    val nameError = ENTER_NAME.takeIf { submitted && nameText.isBlank() }
    val amountError = ENTER_AMOUNT.takeIf { submitted && amount == null }
    val errors = listOfNotNull<Pair<String, () -> Unit>>(
        nameError?.let { it to { nameFocus.requestFocus() } },
        amountError?.let { it to { amountFocus.requestFocus() } },
    )
    val isDirty = nameText.trim() != name.trim() ||
        (amountText.isNotBlank() && amount != targetAmount) ||
        day != initialDay

    GuardedBottomSheet(isDirty = isDirty, onDismiss = onDismiss, title = "Modifier l'objectif") {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FinoraSpacing.l),
        ) {
            ErrorSummary(errors)

            Column {
                FinoraTextField(
                    value = nameText,
                    onValueChange = { nameText = it.take(NAME_MAX) },
                    label = "Nom",
                    error = nameError,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { amountFocus.requestFocus() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                )
                CharactersLeft(nameText.length, NAME_MAX)
            }

            val hidden = LocalAmountsHidden.current
            FinoraAmountField(
                value = amountText,
                onValueChange = { amountText = it },
                label = "Montant à atteindre",
                error = amountError,
                hint = if (saved > 0L && !hidden) "Déjà mis de côté : ${saved.formatFcfaFr()}".frTypo() else null,
                imeAction = ImeAction.Done,
                onImeAction = { focusManager.clearFocus() },
                modifier = Modifier.focusRequester(amountFocus),
            )

            FinoraFormGroup(label = "Échéance") {
                DeadlineChips(
                    today = today,
                    selected = date,
                    onSelect = { day = it?.toEpochDay() },
                    onChooseDate = { showPicker = true },
                )
                // What the date means, in words: the day itself and the monthly pace it asks.
                val a = amount
                val summary = when {
                    date == null -> null
                    date.isBefore(today) -> "Le ${GoalDeadline.label(date)}, déjà passé"
                    a != null && a > saved && !hidden ->
                        "Le ${GoalDeadline.label(date)} · ${GoalDeadline.monthlyEffort(a - saved, today, date).formatFcfaFr()} par mois"
                    else -> "Le ${GoalDeadline.label(date)}"
                }
                summary?.let {
                    Text(it.frTypo(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Lowering the target to what is already there: say it before it happens.
            val a = amount
            if (a != null && saved > 0L && a <= saved) {
                com.finora.app.core.ui.InsetText("Avec ce montant, l'objectif est atteint : ce qui est déjà mis de côté suffit.".frTypo())
            }
        }
        FinoraButton(
            modifier = Modifier.padding(top = FinoraSpacing.m).imePadding(),
            onClick = {
                submitted = true
                val value = amount
                if (value == null || nameText.isBlank()) {
                    haptics.reject()
                    return@FinoraButton
                }
                onSave(nameText.trim(), value, date?.let { GoalDeadline.toMillis(it) })
            },
            text = "Enregistrer les modifications",
        )
    }

    if (showPicker) {
        GoalDatePicker(
            initial = date?.takeIf { !it.isBefore(today) },
            onPick = { day = it.toEpochDay() },
            onDismiss = { showPicker = false },
        )
    }
}

/**
 * "Pas de date", the ready-made "Dans N mois", then "Choisir une date", which shows the
 * picked day ("15 août 2027") once set.
 */
@Composable
private fun DeadlineChips(
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate?) -> Unit,
    onChooseDate: () -> Unit,
) {
    val presets = GOAL_PRESET_MONTHS.map { it to today.plusMonths(it.toLong()) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        modifier = Modifier.selectableGroup(),
    ) {
        FinoraChip(label = inMonthsLabel(0), selected = selected == null, onClick = { onSelect(null) }, singleSelect = true)
        presets.forEach { (months, d) ->
            FinoraChip(label = inMonthsLabel(months), selected = selected == d, onClick = { onSelect(d) }, singleSelect = true)
        }
        val custom = selected != null && presets.none { it.second == selected }
        FinoraChip(
            label = if (custom) GoalDeadline.label(selected!!) else CHOOSE_DATE,
            selected = custom,
            onClick = onChooseDate,
            leading = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
            singleSelect = true,
        )
    }
}

/**
 * Calendar for a goal's deadline, from tomorrow on (a deadline today or in the past leaves
 * no time to save). The picker works in UTC midnights; [GoalDeadline] converts both ways so
 * no time zone shifts the day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalDatePicker(initial: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = remember { LocalDate.now() }
    val first = today.plusDays(1)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.takeIf { !it.isBefore(first) }?.let(GoalDeadline::toPickerMillis),
        initialDisplayedMonthMillis = GoalDeadline.toPickerMillis(initial?.takeIf { !it.isBefore(first) } ?: first),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                !GoalDeadline.fromPickerMillis(utcTimeMillis).isBefore(first)
            override fun isSelectableYear(year: Int) = year >= first.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            FinoraTextButton(
                text = "Choisir",
                onClick = {
                    state.selectedDateMillis?.let { onPick(GoalDeadline.fromPickerMillis(it)) }
                    onDismiss()
                },
            )
        },
        dismissButton = { FinoraTextButton(text = "Annuler", onClick = onDismiss) },
        // Same calendar as the other forms: Finora card colour, dialog radius, no tint.
        shape = FinoraShapes.dialog,
        tonalElevation = 0.dp,
        colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card),
    ) {
        DatePicker(state = state, colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card))
    }
}
