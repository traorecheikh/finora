package com.finora.app.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.model.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val balance: Double = 0.0,
    val savingsRate: Double = 0.0,
    val runwayDays: Int = 0,
    val healthScore: HealthScore? = null,
    val netWorthTrend: List<Double> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val todayIncome: Double = 0.0,
    val todayExpense: Double = 0.0
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val preferenceManager: PreferenceManager,
    private val computeForecastUseCase: ComputeForecastUseCase,
    private val computeHealthScoreUseCase: ComputeHealthScoreUseCase
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        transactionRepository.getAllTransactions(),
        budgetRepository.getAllBudgets(),
        recurringRuleRepository.getAllRecurringRules(),
        goalRepository.getAllGoals(),
        preferenceManager.lastHealthScore
    ) { transactions, budgets, recurringRules, goals, previousScore ->
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = income - expense
        val savingsRate = if (income > 0) (income - expense) / income else 0.0

        val forecastResult = computeForecastUseCase(
            currentBalance = balance,
            recentTransactions = transactions,
            recurringRules = recurringRules
        )

        val runwayDays = forecastResult.points
            .indexOfFirst { it.projectedBalance < 0 }
            .let { idx -> if (idx == -1) 90 else idx }

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val budgetStatuses = budgets.map { budget ->
            val periodStart = when (budget.period) {
                BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                BudgetPeriod.MONTHLY -> today.withDayOfMonth(1)
            }.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val spent = transactions
                .filter { it.type == TransactionType.EXPENSE }
                .filter { it.occurredAt >= periodStart }
                .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                .sumOf { it.amountPositive }
            BudgetStatus(budget, spent)
        }

        val healthScore = computeHealthScoreUseCase(
            recentTransactions = transactions,
            budgetStatuses = budgetStatuses,
            runwayDays = runwayDays.toDouble(),
            currentBalance = balance,
            previousScore = previousScore
        )

        // Persist the new score asynchronously
        viewModelScope.launch { preferenceManager.setLastHealthScore(healthScore.value) }

        val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayIncome = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= todayMs }.sumOf { it.amountPositive }
        val todayExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }.sumOf { it.amountPositive }

        val netWorthTrend = (29 downTo 0).map { daysBack ->
            val dayEnd = today.minusDays((daysBack - 1).toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli()
            transactions.filter { it.occurredAt < dayEnd }
                .sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        }

        HomeUiState(
            balance = balance,
            savingsRate = savingsRate,
            runwayDays = runwayDays,
            healthScore = healthScore,
            netWorthTrend = netWorthTrend,
            goals = goals,
            todayIncome = todayIncome,
            todayExpense = todayExpense
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )
}
