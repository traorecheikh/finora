package com.finora.app.features.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class DayActivity(
    val date: LocalDate,
    val hasIncome: Boolean,
    val hasExpense: Boolean,
    val hasRecurring: Boolean,
    val transactions: List<Transaction>
)

data class CalendarUiState(
    val month: YearMonth = YearMonth.now(),
    val days: Map<LocalDate, DayActivity> = emptyMap(),
    val selectedDate: LocalDate? = null
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    private val _month = MutableStateFlow(YearMonth.now())
    private val _selectedDate = MutableStateFlow<LocalDate?>(null)
    val selectedDate = _selectedDate.asStateFlow()

    val uiState = combine(
        _month,
        _selectedDate,
        transactionRepository.getAllTransactions()
    ) { month, selectedDate, transactions ->
        val zoneId = ZoneId.systemDefault()
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        val startMs = monthStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMs = monthEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val grouped = transactions
            .filter { it.occurredAt in startMs until endMs }
            .groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }

        val days = grouped.mapValues { (date, txs) ->
            DayActivity(
                date = date,
                hasIncome = txs.any { it.type == TransactionType.INCOME },
                hasExpense = txs.any { it.type == TransactionType.EXPENSE },
                hasRecurring = txs.any { it.source == "recurring" },
                transactions = txs.sortedByDescending { it.occurredAt }
            )
        }
        CalendarUiState(month = month, days = days, selectedDate = selectedDate)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CalendarUiState())

    fun previousMonth() { _month.value = _month.value.minusMonths(1) }
    fun nextMonth() { _month.value = _month.value.plusMonths(1) }
    fun selectDate(date: LocalDate) {
        _selectedDate.value = if (_selectedDate.value == date) null else date
    }
}
