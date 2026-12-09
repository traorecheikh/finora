package com.finora.app.features.bilan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.usecase.capacity.PurchasingPower
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class CategorySpend(val name: String, val amount: Long)

/** Balance forecast for the next [FORECAST_DAYS] days. */
data class BilanForecast(
    val points: List<Long>,
    val min: Long,
    val max: Long,
    val minDate: LocalDate,
)

data class BilanUiState(
    val monthSpent: Long = 0L,
    val monthEarned: Long = 0L,
    /** Top 5 expense categories of the month, largest first. */
    val topCategories: List<CategorySpend> = emptyList(),
    /** Null when there is no history to project from. */
    val forecast: BilanForecast? = null,
    val year: Int = LocalDate.now().year,
    val yearEarned: Long = 0L,
    val yearSpent: Long = 0L,
    /** Net worth on January 1st (everything before the year). */
    val yearStartBalance: Long = 0L,
    val balance: Long = 0L,
    val bestMonthName: String? = null,
    val bestMonthSaved: Long = 0L,
    val iOwe: Long = 0L,
    val owedToMe: Long = 0L,
    val capacity: PurchasingPower.Budget? = null,
    val isLoaded: Boolean = false,
) {
    val monthLeft: Long get() = monthEarned - monthSpent
    val yearSaved: Long get() = yearEarned - yearSpent
}

/**
 * One screen for "how is it going": this month (was Insights), the next 30 days (was Forecast),
 * the year (was the annual report). Same rules as before: forecast via [ComputeForecastUseCase]
 * with the salary prediction and conservatism setting; year window [Jan 1, next Jan 1).
 */
@HiltViewModel
class BilanViewModel @Inject constructor(
    transactionRepository: TransactionRepository,
    recurringRuleRepository: RecurringRuleRepository,
    categoryRepository: CategoryRepository,
    debtRepository: DebtRepository,
    preferenceManager: PreferenceManager,
    private val computeForecastUseCase: ComputeForecastUseCase,
    private val predictSalaryUseCase: PredictSalaryUseCase,
) : ViewModel() {

    private val zoneId: ZoneId = ZoneId.systemDefault()

    /** 400 days: covers the year to date and what the forecast looks back at. */
    private val historyStartMs: Long = LocalDate.now(zoneId).minusDays(400).atStartOfDay(zoneId).toInstant().toEpochMilli()

    val uiState: StateFlow<BilanUiState> = combine(
        transactionRepository.observeTransactionsSince(historyStartMs),
        combine(recurringRuleRepository.getAllRecurringRules(), debtRepository.getAllDebts()) { r, d -> r to d },
        categoryRepository.getAllCategories(),
        preferenceManager.forecastConservatism,
        transactionRepository.observeBalance(),
    ) { history, (rules, debts), categories, conservatism, balance ->
        val today = LocalDate.now(zoneId)
        val salary = predictSalaryUseCase(history)
        val monthStartMs = today.withDayOfMonth(1).startMs()
        val yearStartMs = LocalDate.of(today.year, 1, 1).startMs()
        val nextYearStartMs = LocalDate.of(today.year + 1, 1, 1).startMs()

        val nextMonthStartMs = today.withDayOfMonth(1).plusMonths(1).startMs()
        val month = history.filter { it.occurredAt in monthStartMs until nextMonthStartMs }
        val monthExpenses = month.filter { it.type == TransactionType.EXPENSE }
        val names = categories.associate { it.id to it.name }
        val top = monthExpenses
            .groupBy { it.categoryId }
            .map { (id, txs) -> CategorySpend(names[id] ?: "Autres", txs.sumOf { it.amountPositive }) }
            .sortedByDescending { it.amount }
            .take(TOP_CATEGORIES)

        val year = history.filter { it.occurredAt in yearStartMs until nextYearStartMs }
        val yearEarned = year.income()
        val yearSpent = year.expense()
        val bestMonth = year
            .groupBy { YearMonth.from(Instant.ofEpochMilli(it.occurredAt).atZone(zoneId)) }
            .mapValues { (_, txs) -> txs.income() - txs.expense() }
            .maxByOrNull { it.value }

        val forecast = if (history.isEmpty()) null else {
            val result = computeForecastUseCase(
                currentBalance = balance,
                recentTransactions = history,
                recurringRules = rules,
                horizonDays = FORECAST_DAYS,
                conservatism = conservatism,
                predictedSalary = salary,
            )
            val points = result.points.take(FORECAST_DAYS + 1)
            val low = points.minByOrNull { it.projectedBalance }
            if (points.size < 2 || low == null) null else BilanForecast(
                points = points.map { it.projectedBalance },
                min = low.projectedBalance,
                max = points.maxOf { it.projectedBalance },
                minDate = low.date,
            )
        }

        FinanceDebugLogger.logCalc(
            "bilan.compute",
            linkedMapOf(
                "historyCount" to history.size,
                "monthSpent" to monthExpenses.sumOf { it.amountPositive },
                "yearEarned" to yearEarned,
                "yearSpent" to yearSpent,
                "forecastMin" to forecast?.min,
                "forecastMinDate" to forecast?.minDate,
            )
        )

        BilanUiState(
            monthSpent = monthExpenses.sumOf { it.amountPositive },
            monthEarned = month.income(),
            topCategories = top,
            forecast = forecast,
            year = today.year,
            yearEarned = yearEarned,
            yearSpent = yearSpent,
            // Nothing is dated in the future, so Jan 1st = today's balance minus this year's net flow.
            yearStartBalance = balance - (yearEarned - yearSpent),
            balance = balance,
            bestMonthName = bestMonth?.takeIf { it.value > 0 }?.key?.month
                ?.getDisplayName(TextStyle.FULL_STANDALONE, Locale.FRENCH)?.replaceFirstChar { it.uppercase() },
            bestMonthSaved = bestMonth?.value?.coerceAtLeast(0L) ?: 0L,
            iOwe = debts.filter { !it.isCompleted && it.direction == DebtDirection.I_OWE }.sumOf { it.remainingAmount },
            owedToMe = debts.filter { !it.isCompleted && it.direction == DebtDirection.THEY_OWE }.sumOf { it.remainingAmount },
            capacity = PurchasingPower.from(rules, debts, history, salary?.amount, today, zoneId),
            isLoaded = true,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BilanUiState())

    private fun LocalDate.startMs(): Long = atStartOfDay(zoneId).toInstant().toEpochMilli()

    private fun List<Transaction>.income(): Long = filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
    private fun List<Transaction>.expense(): Long = filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

    companion object {
        const val FORECAST_DAYS = 30
        const val TOP_CATEGORIES = 5
    }
}
