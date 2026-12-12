@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.finora.app.features.debts

import com.finora.app.core.compat.currentTimeMillis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.finora.app.core.ui.FinoraChip
import com.finora.app.core.ui.FinoraTextButton
import com.finora.app.features.goals.formatFr
import com.finora.app.ui.theme.FinoraShapes
import com.finora.app.ui.theme.FinoraSpacing
import com.finora.app.ui.theme.card
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ZoneOffset

/** Epoch millis for a payment made on [date]: today keeps the current time, other days their start. */
internal fun paymentMillis(date: LocalDate, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Long =
    if (date == today) currentTimeMillis() else date.atStartOfDay(zone).toInstant().toEpochMilli()

internal fun LocalDate.startMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    atStartOfDay(zone).toInstant().toEpochMilli()

/** "12,5" or "12.5" → 12.5; blank → null; out of 0..100 or unreadable → NaN (invalid). */
internal fun parseRatePercent(text: String): Double? {
    val t = text.trim().replace(',', '.')
    if (t.isEmpty()) return null
    val v = t.toDoubleOrNull() ?: return Double.NaN
    return if (v < 0.0 || v > 100.0) Double.NaN else v
}

/** 12.5 → "12,5"; 3.0 → "3". */
internal fun Double.rateText(): String =
    (if (this % 1.0 == 0.0) this.toLong().toString() else this.toString()).replace('.', ',')

/** Keeps digits and one decimal separator, at most 6 characters. */
internal fun sanitizeRateInput(text: String): String {
    var seenSep = false
    return text.filter { c ->
        when {
            c.isDigit() -> true
            (c == ',' || c == '.') && !seenSep -> { seenSep = true; true }
            else -> false
        }
    }.take(6)
}

/**
 * When a payment happened: most are today or yesterday, two quick chips, then a third that opens
 * the calendar and, once another day is chosen, shows that date (selected).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaymentDateChips(
    date: LocalDate,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onOther: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yesterday = today.minusDays(1)
    val isOther = date != today && date != yesterday
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        verticalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
        modifier = modifier.selectableGroup(),
    ) {
        FinoraChip("Aujourd'hui", selected = date == today, onClick = { onPick(today) }, singleSelect = true)
        FinoraChip("Hier", selected = date == yesterday, onClick = { onPick(yesterday) }, singleSelect = true)
        FinoraChip(
            label = if (isOther) date.formatFr() else "Autre date",
            selected = isOther,
            onClick = onOther,
            leading = { Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
            singleSelect = true,
        )
    }
}

/**
 * Material calendar limited to [notBefore]..[notAfter] (either may be null). The picker works in
 * UTC days: its millis are read back with [ZoneOffset.UTC] so the chosen day never shifts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtDatePickerDialog(
    initial: LocalDate,
    notBefore: LocalDate?,
    notAfter: LocalDate?,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    fun utc(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val min = notBefore?.let(::utc)
    val maxExclusive = notAfter?.plusDays(1)?.let(::utc)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utc(initial),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                (min == null || utcTimeMillis >= min) && (maxExclusive == null || utcTimeMillis < maxExclusive)
            override fun isSelectableYear(year: Int) =
                (notBefore == null || year >= notBefore.year) && (notAfter == null || year <= notAfter.year)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            FinoraTextButton("Choisir", onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            })
        },
        dismissButton = { FinoraTextButton("Annuler", onClick = onDismiss) },
        shape = FinoraShapes.dialog,
        tonalElevation = 0.dp,
        colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card),
    ) { DatePicker(state = state, colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.card)) }
}
