package com.finora.app.features.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class BudgetPeriodHistory(
    val label: String,
    val spent: Long,
    val limit: Long,
    val isOver: Boolean = spent > limit
)

data class BudgetHistoryEntry(
    val budget: Budget,
    val categoryName: String,
    val periods: List<BudgetPeriodHistory>
)

data class BudgetHistoryUiState(
    val entries: List<BudgetHistoryEntry> = emptyList()
)

@HiltViewModel
class BudgetHistoryViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    val uiState: StateFlow<BudgetHistoryUiState> = combine(
        budgetRepository.getAllBudgets(),
        transactionRepository.getAllTransactions(),
        categoryRepository.getAllCategories(),
        preferenceManager.paydayDay
    ) { budgets, transactions, categories, payday ->
        val catMap = categories.associateBy { it.id }
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)

        val entries = budgets.map { budget ->
            val periods = mutableListOf<BudgetPeriodHistory>()
            repeat(3) { i ->
                val (start, end, label) = when (budget.period) {
                    BudgetPeriod.WEEKLY -> {
                        val weekStart = today.minusDays(today.dayOfWeek.value.toLong() - 1).minusWeeks(i.toLong())
                        val weekEnd = weekStart.plusDays(6)
                        Triple(weekStart, weekEnd, "S-$i")
                    }
                    BudgetPeriod.MONTHLY -> {
                        val month = YearMonth.from(today).minusMonths(i.toLong())
                        val periodStart = month.atDay(payday.coerceIn(1, month.lengthOfMonth()))
                        val nextMonth = month.plusMonths(1)
                        val periodEnd = nextMonth.atDay(payday.coerceIn(1, nextMonth.lengthOfMonth())).minusDays(1)
                        val lbl = periodStart.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
                        Triple(periodStart, periodEnd, lbl)
                    }
                }
                val startMs = start.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val endMs = end.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val spent = transactions
                    .filter { it.type == TransactionType.EXPENSE }
                    .filter { it.occurredAt in startMs until endMs }
                    .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                    .sumOf { it.amountPositive }
                periods.add(BudgetPeriodHistory(label = label, spent = spent, limit = budget.limitAmount))
            }
            BudgetHistoryEntry(
                budget = budget,
                categoryName = if (budget.scope == BudgetScope.GLOBAL) "Global"
                else catMap[budget.categoryId]?.name ?: "Budget",
                periods = periods.reversed()
            )
        }
        BudgetHistoryUiState(entries = entries)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BudgetHistoryUiState())
}
