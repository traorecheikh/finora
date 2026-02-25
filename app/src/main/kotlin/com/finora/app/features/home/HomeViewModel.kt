package com.finora.app.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.repository.*
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToLong

data class HomeUiState(
    val balance: Long = 0L,
    val reservedBills7d: Long = 0L,
    val safeToSpend: Long = 0L,
    val coPilotTip: String? = null,
    val savingsRate: Double = 0.0,
    val runwayDays: Int = 0,
    val isRunwayCapped: Boolean = false,
    val healthScore: HealthScore? = null,
    val netWorthTrend: List<Long> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val todayIncome: Long = 0L,
    val todayExpense: Long = 0L,
    val userName: String? = null,
    val pendingWaveCount: Int = 0
)

private data class HomeMetadata(
    val previousScore: Int?,
    val userName: String?,
    val payday: Int,
    val pendingWaveCount: Int
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val preferenceManager: PreferenceManager,
    private val computeForecastUseCase: ComputeForecastUseCase,
    private val computeHealthScoreUseCase: ComputeHealthScoreUseCase,
    private val healthScoreHistoryDao: com.finora.app.data.local.dao.HealthScoreHistoryDao
) : ViewModel() {

    private val computedState = combine(
        transactionRepository.getAllTransactions(),
        budgetRepository.getAllBudgets(),
        recurringRuleRepository.getAllRecurringRules(),
        goalRepository.getAllGoals(),
        combine(
            preferenceManager.lastHealthScore,
            preferenceManager.userName,
            preferenceManager.paydayDay,
            waveSuggestionRepository.getPendingCount()
        ) { score, name, payday, waveCount ->
            HomeMetadata(score, name, payday, waveCount)
        }
    ) { transactions, budgets, recurringRules, goals, meta ->
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = income - expense
        
        // OPTION 1: Include Initial Balance as income for continuity
        val behaviorTransactions = transactions 
        
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val monthStartMs = today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val monthTransactions = behaviorTransactions.filter { it.occurredAt >= monthStartMs }
        val incomeMonthTotal = monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expenseMonthTotal = monthTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val salaryLikeIncomeMonth = monthTransactions
            .filter { FinanceDebugLogger.isSalaryLikeTransaction(it) }
            .sumOf { it.amountPositive }
        val nonSalaryIncomeMonth = (incomeMonthTotal - salaryLikeIncomeMonth).coerceAtLeast(0L)

        val forecastResult = computeForecastUseCase(
            currentBalance = balance,
            recentTransactions = transactions,
            recurringRules = recurringRules,
            horizonDays = RUNWAY_HORIZON_DAYS
        )
        val forecast90Points = forecastResult.points.take(RISK_HORIZON_DAYS + 1)

        val effectiveGoals = goals.map { goal ->
            if (goal.kind == GoalKind.WEALTH_PATHWAY) {
                goal.copy(currentAmount = balance, isCompleted = balance >= goal.targetAmount)
            } else goal
        }

        val budgetStatuses = budgets.map { budget ->
            val periodStart = when (budget.period) {
                BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                BudgetPeriod.MONTHLY -> {
                    val paydayDate = if (meta.payday <= today.lengthOfMonth()) today.withDayOfMonth(meta.payday) else today.withDayOfMonth(today.lengthOfMonth())
                    if (today.isBefore(paydayDate)) paydayDate.minusMonths(1) else paydayDate
                }
            }.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val spent = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= periodStart }
                .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                .sumOf { it.amountPositive }
            BudgetStatus(budget, spent)
        }

        // SAFE TO SPEND CALCULATION
        val monthlyGoalReserve = effectiveGoals
            .filter { it.kind != GoalKind.WEALTH_PATHWAY && !it.isCompleted }
            .sumOf {
            val remaining = (it.targetAmount - it.currentAmount).coerceAtLeast(0L)
            val deadline = it.deadline?.let { ms -> Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate() }
            if (deadline != null) {
                val monthsLeft = java.time.temporal.ChronoUnit.MONTHS.between(today, deadline).coerceAtLeast(1L)
                remaining / monthsLeft
            } else {
                remaining / 12 // Spread goal over a year by default
            }
        }
        
        val forecastLowestPoint = forecast90Points.minOfOrNull { it.projectedBalance } ?: balance
        // Budgets are spending ceilings, not mandatory reservations:
        // only penalize actual over-budget amount.
        val budgetOvershoot = budgetStatuses.sumOf { (it.spent - it.budget.limitAmount).coerceAtLeast(0L) }
        val thirtyDaysAgoMs = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val expenseTx30d = transactions
            .filter { it.type == TransactionType.EXPENSE && it.occurredAt >= thirtyDaysAgoMs }
        val expenseDays30d = expenseTx30d
            .map { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            .distinct()
            .size
        val hasExpenseRecurringRules = recurringRules.any { it.isActive && it.type == TransactionType.EXPENSE }
        val confidenceBufferRatio = when {
            expenseTx30d.isEmpty() && !hasExpenseRecurringRules -> 0.30
            expenseDays30d < 5 -> 0.20
            expenseDays30d < 12 -> 0.12
            else -> 0.07
        }
        val confidenceReserve = (forecastLowestPoint.coerceAtLeast(0L) * confidenceBufferRatio).roundToLong()
        val safeToSpend = (forecastLowestPoint - monthlyGoalReserve - budgetOvershoot - confidenceReserve).coerceAtLeast(0L)

        // CO-PILOT LOGIC
        val paceWarning = budgetStatuses.filter { it.budget.limitAmount > 0 }.map { 
            val progress = today.dayOfMonth.toDouble() / today.lengthOfMonth().toDouble()
            val velocity = if (it.budget.limitAmount * progress > 0) it.spent.toDouble() / (it.budget.limitAmount * progress) else 0.0
            it to velocity
        }.filter { it.second > 1.25 }.maxByOrNull { it.second }?.let { "Alerte : Dépenses rapides sur ${it.first.budget.scope.display}." }

        val goalTip = effectiveGoals.filter { it.kind == GoalKind.WEALTH_PATHWAY && !it.isCompleted }.firstOrNull()?.let { 
            val prog = (balance.toDouble() / it.targetAmount.toDouble().coerceAtLeast(1.0))
            if (prog >= 0.25) "Bel élan ! Vous avez validé ${(prog*100).toInt()}% de '${it.name}'." else null
        }
        val coPilotTip = paceWarning ?: goalTip

        val negativeRunwayIndex = forecastResult.points.indexOfFirst { it.projectedBalance < 0L }
        val isRunwayCapped = negativeRunwayIndex == -1
        val runwayDays = if (isRunwayCapped) forecastResult.points.lastIndex else negativeRunwayIndex
        val adjustedHealthScore = computeHealthScoreUseCase(
            recentTransactions = behaviorTransactions,
            budgetStatuses = budgetStatuses,
            runwayDays = runwayDays.toDouble(),
            currentBalance = balance,
            previousScore = meta.previousScore
        )

        FinanceDebugLogger.logHomeSnapshot(
            recurringRules = recurringRules,
            transactions = transactions,
            incomeTotal = income,
            expenseTotal = expense,
            incomeMonthTotal = incomeMonthTotal,
            expenseMonthTotal = expenseMonthTotal,
            salaryLikeIncomeMonth = salaryLikeIncomeMonth,
            nonSalaryIncomeMonth = nonSalaryIncomeMonth,
            balance = balance,
            safeToSpend = safeToSpend,
            forecastLowestPoint = forecastLowestPoint,
            monthlyGoalReserve = monthlyGoalReserve,
            budgetOvershoot = budgetOvershoot,
            confidenceReserve = confidenceReserve,
            confidenceBufferRatio = confidenceBufferRatio,
            runwayDays = runwayDays,
            isRunwayCapped = isRunwayCapped,
            healthScoreValue = adjustedHealthScore.value,
            pendingWaveCount = meta.pendingWaveCount
        )
        
        val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayIncome = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= todayMs }.sumOf { it.amountPositive }
        val todayExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }.sumOf { it.amountPositive }
        
        // SMART DEFICIT LOGIC: Is a negative flow actually dangerous?
        val isNetFlowMonthSafe = balance > abs(incomeMonthTotal - expenseMonthTotal) * 4

        val netWorthTrend = (29 downTo 0).map { d -> 
            val end = today.minusDays(d.toLong()).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            transactions.filter { it.occurredAt < end }.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        }

        HomeUiState(
            balance = balance,
            safeToSpend = safeToSpend,
            coPilotTip = coPilotTip,
            savingsRate = if (income > 0) (income-expense).toDouble()/income else 0.0,
            runwayDays = runwayDays,
            isRunwayCapped = isRunwayCapped,
            healthScore = adjustedHealthScore,
            netWorthTrend = netWorthTrend,
            goals = effectiveGoals,
            todayIncome = todayIncome,
            todayExpense = todayExpense,
            userName = meta.userName,
            pendingWaveCount = meta.pendingWaveCount
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<HomeUiState> = computedState.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        viewModelScope.launch {
            uiState.mapNotNull { it.healthScore?.value }.distinctUntilChanged().collect { 
                preferenceManager.setLastHealthScore(it)
                healthScoreHistoryDao.insert(com.finora.app.domain.model.HealthScoreHistory(score = it))
            }
        }
    }

    companion object {
        private const val RUNWAY_HORIZON_DAYS = 365
        private const val RISK_HORIZON_DAYS = 90
    }
}
