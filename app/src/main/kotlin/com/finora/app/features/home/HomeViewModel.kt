package com.finora.app.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.HealthScore
import com.finora.app.domain.model.TransactionType
import java.time.Instant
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val balance: Long = 0L,
    val reservedBills7d: Long = 0L,
    val safeToSpend: Long = 0L,
    val coPilotTip: String? = null,
    val savingsRate: Double = 0.0,
    val runwayDays: Int = 0,
    val healthScore: HealthScore? = null,
    val netWorthTrend: List<Long> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val todayIncome: Long = 0L,
    val todayExpense: Long = 0L,
    val userName: String? = null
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

    private val computedState = combine(
        transactionRepository.getAllTransactions(),
        budgetRepository.getAllBudgets(),
        recurringRuleRepository.getAllRecurringRules(),
        goalRepository.getAllGoals(),
        combine(preferenceManager.lastHealthScore, preferenceManager.userName) { score, name -> Pair(score, name) }
    ) { transactions, budgets, recurringRules, goals, (previousScore, userName) ->
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = income - expense
        val savingsRate = if (income > 0L) (income - expense).toDouble() / income.toDouble() else 0.0
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val horizon = today.plusDays(7)
        val reservedBills7d = recurringRules
            .filter { it.isActive && it.type == TransactionType.EXPENSE }
            .sumOf { rule ->
                var nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
                var total = 0L
                while (nextDate.isBefore(today)) nextDate = rule.cadence.advance(nextDate)
                while (!nextDate.isAfter(horizon)) {
                    total += rule.amountPositive
                    nextDate = rule.cadence.advance(nextDate)
                }
                total
            }
        val safeToSpend = balance - reservedBills7d
        val coPilotTip = recurringRules
            .asSequence()
            .filter { it.isActive && it.type == TransactionType.EXPENSE }
            .map { rule ->
                val dueDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
                rule to dueDate
            }
            .filter { (_, dueDate) -> !dueDate.isBefore(today) && !dueDate.isAfter(today.plusDays(2)) }
            .sortedBy { (_, dueDate) -> dueDate }
            .firstOrNull()
            ?.let { (rule, dueDate) ->
                "Assistant : \"${
                    rule.label
                }\" arrive le ${dueDate.dayOfMonth}. Voulez-vous l'enregistrer dès maintenant ?"
            }

        val forecastResult = computeForecastUseCase(
            currentBalance = balance,
            recentTransactions = transactions,
            recurringRules = recurringRules
        )

        val runwayDays = forecastResult.points
            .indexOfFirst { it.projectedBalance < 0L }
            .let { idx -> if (idx == -1) 90 else idx }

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

        val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayIncome = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= todayMs }.sumOf { it.amountPositive }
        val todayExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }.sumOf { it.amountPositive }

        val netWorthTrend = (29 downTo 0).map { daysBack ->
            val dayEndExclusive = today.minusDays(daysBack.toLong()).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            transactions.filter { it.occurredAt < dayEndExclusive }
                .sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        }

        HomeUiState(
            balance = balance,
            reservedBills7d = reservedBills7d,
            safeToSpend = safeToSpend,
            coPilotTip = coPilotTip,
            savingsRate = savingsRate,
            runwayDays = runwayDays,
            healthScore = healthScore,
            netWorthTrend = netWorthTrend,
            goals = goals,
            todayIncome = todayIncome,
            todayExpense = todayExpense,
            userName = userName
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<HomeUiState> = computedState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            uiState
                .mapNotNull { it.healthScore?.value }
                .distinctUntilChanged()
                .collect { value -> preferenceManager.setLastHealthScore(value) }
        }
    }
}
