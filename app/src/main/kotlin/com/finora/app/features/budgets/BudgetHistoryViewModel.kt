package com.finora.app.features.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class BudgetPeriodHistory(
    val label: String,
    val spent: Long,
    val limit: Long,
    val isOver: Boolean = spent > limit,
    /** Bar height 0f..1f relative to the entry's max; exactly 0f when nothing was spent. */
    val barFraction: Float = 0f
)

data class BudgetHistoryEntry(
    val budget: Budget,
    val categoryName: String,
    val periods: List<BudgetPeriodHistory>
)

data class BudgetHistoryUiState(
    val entries: List<BudgetHistoryEntry> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class BudgetHistoryViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferenceManager: PreferenceManager
) : ViewModel() {

    private val zoneId: ZoneId get() = ZoneId.systemDefault()

    /** Only the expenses of the displayed periods are read. */
    private val historyExpenses = preferenceManager.paydayDay.flatMapLatest { payday ->
        val today = LocalDate.now(zoneId)
        val weekly = BudgetPeriods.window(BudgetPeriod.WEEKLY, payday, today, HISTORY_PERIODS - 1).start
        val monthly = BudgetPeriods.window(BudgetPeriod.MONTHLY, payday, today, HISTORY_PERIODS - 1).start
        transactionRepository.observeExpensesSince(minOf(weekly, monthly).atStartOfDay(zoneId).toInstant().toEpochMilli())
    }

    val uiState: StateFlow<BudgetHistoryUiState> = combine(
        budgetRepository.getAllBudgets(),
        historyExpenses,
        categoryRepository.getAllCategories(),
        preferenceManager.paydayDay
    ) { budgets, expenses, categories, payday ->
        val catMap = categories.associateBy { it.id }
        val today = LocalDate.now(zoneId)

        val entries = budgets.map { budget ->
            // Newest first: the period people look for is the one that just ended.
            val raw = (0 until HISTORY_PERIODS).map { back ->
                // Same period definition as the budget screen (payday cycle / ISO week).
                val window = BudgetPeriods.window(budget.period, payday, today, back)
                val label = periodLabel(budget.period, window, today, current = back == 0)
                Triple(label, BudgetPeriods.spentIn(budget, expenses, window, zoneId), budget.limitAmount)
            }
            val maxValue = raw.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(1L) ?: 1L
            BudgetHistoryEntry(
                budget = budget,
                // Same words as the budget list.
                categoryName = if (budget.scope == BudgetScope.GLOBAL) "Toutes les dépenses"
                else catMap[budget.categoryId]?.name ?: "Sans catégorie",
                periods = raw.map { (label, spent, limit) ->
                    BudgetPeriodHistory(
                        label = label,
                        spent = spent,
                        limit = limit,
                        barFraction = if (spent <= 0L) 0f else (spent.toFloat() / maxValue).coerceIn(0f, 1f)
                    )
                }
            )
        }
        BudgetHistoryUiState(entries = entries, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BudgetHistoryUiState())

    companion object {
        private const val HISTORY_PERIODS = 3
        private val FR = java.util.Locale.FRENCH

        /**
         * A list label, in words: "Décembre (en cours)", "Novembre", "Octobre 2025",
         * "Semaine du 2 décembre". A payday cycle (25 Oct → 24 Nov) is named after the month it
         * mostly covers.
         */
        internal fun periodLabel(period: BudgetPeriod, window: BudgetPeriods.Window, today: LocalDate, current: Boolean): String {
            val base = when (period) {
                BudgetPeriod.WEEKLY -> "Semaine du " + window.start.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", FR))
                BudgetPeriod.MONTHLY -> {
                    val mid = window.start.plusDays(java.time.temporal.ChronoUnit.DAYS.between(window.start, window.endExclusive) / 2)
                    val pattern = if (mid.year == today.year) "MMMM" else "MMMM yyyy"
                    mid.format(java.time.format.DateTimeFormatter.ofPattern(pattern, FR)).replaceFirstChar { it.uppercase() }
                }
            }
            return if (current) "$base (en cours)" else base
        }
    }
}
