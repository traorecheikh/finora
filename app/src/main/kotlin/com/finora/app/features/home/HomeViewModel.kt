package com.finora.app.features.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.*
import java.time.Instant
import java.time.LocalDate
import java.time.DayOfWeek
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
import com.finora.app.core.util.formatFcfa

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
    val pendingWaveCount: Int = 0,
    val safeToSpendToday: Long = 0L,
    val healthScoreHistory: List<HealthScoreHistory> = emptyList(),
    val showWeeklyReview: Boolean = false,
    val weeklyReviewData: WeeklyReviewData? = null,
    val budgetStatuses: List<BudgetStatus> = emptyList()
)

data class WeeklyReviewData(
    val weekIncome: Long,
    val weekExpense: Long,
    val topMerchants: List<Pair<String, Long>>,
    val savingsRate: Double
)

private data class HomeMetadata(
    val previousScore: Int?,
    val userName: String?,
    val payday: Int,
    val pendingWaveCount: Int,
    val weeklyReviewLastShownDate: String?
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
            waveSuggestionRepository.getPendingCount(),
            preferenceManager.weeklyReviewLastShownDate
        ) { score, name, payday, waveCount, lastReviewDate ->
            HomeMetadata(score, name, payday, waveCount, lastReviewDate)
        }
    ) { transactions, budgets, recurringRules, goals, meta ->
        val income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = income - expense
        
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val monthStartMs = today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val thirtyDaysAgoMs = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val txM = transactions.filter { it.occurredAt >= monthStartMs }
        val tx30 = transactions.filter { it.occurredAt >= thirtyDaysAgoMs }
        val incM = txM.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expM = txM.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val flowM = incM - expM
        val flow30 = tx30.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive } -
                     tx30.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

        val forecastResult = computeForecastUseCase(balance, transactions, recurringRules, 365)
        val forecast90Points = forecastResult.points.take(91)
        val low90 = forecast90Points.minOfOrNull { it.projectedBalance } ?: balance

        val runwayFromForecast = forecastResult.points.indexOfFirst { it.projectedBalance <= 0 }
        val runwayDays = if (runwayFromForecast >= 0) runwayFromForecast else 365
        val isRunwayCapped = runwayFromForecast < 0

        val effectiveGoals = goals.map {
            it.copy(currentAmount = balance, isCompleted = balance >= it.targetAmount)
        }

        // All goals are WEALTH_PATHWAY (current balance = progress) — no external reserve needed
        val monthlyGoalReserve = 0L

        val payday = meta.payday.coerceIn(1, 28)
        val paydayStartDate = if (today.dayOfMonth >= payday) today.withDayOfMonth(payday) else today.minusMonths(1).withDayOfMonth(payday)
        val paydayStartMs = paydayStartDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val budgetStatuses = budgets.map { budget ->
            val start = when (budget.period) {
                BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value - 1L).atStartOfDay(zoneId).toInstant().toEpochMilli()
                BudgetPeriod.MONTHLY -> paydayStartMs
            }
            val spent = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= start && (budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId) }.sumOf { it.amountPositive }
            BudgetStatus(budget, spent)
        }
        val overshoot = budgetStatuses.sumOf { (it.spent - it.effectiveLimit).coerceAtLeast(0L) }
        
        val confRes = (low90.coerceAtLeast(0L) * 0.1).toLong()
        
        // MARGE DE MANOEUVRE / SAFE TO SPEND
        // isSafe checks both current month AND last 30 days to detect multi-month declining trends
        val isSafe = (flowM >= 0L && flow30 >= 0L) || balance > abs(minOf(flowM, flow30)) * 4
        val baseSafe = (low90 - overshoot - confRes)
        val liqSafe = (balance * 0.15).toLong()
        val safeToSpend = if (balance > 0 && isSafe) baseSafe.coerceAtLeast(liqSafe) else 0L

        val safeToSpendToday = (safeToSpend / 30L).coerceAtLeast(0L)

        val weekStartMs = today.minusDays(today.dayOfWeek.value - 1L).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val weekTx = transactions.filter { it.occurredAt >= weekStartMs }
        val weekIncome = weekTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val weekExpense = weekTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val topMerchants = weekTx
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.merchant?.takeIf { m -> m.isNotBlank() } ?: "Divers" }
            .mapValues { (_, txs) -> txs.sumOf { it.amountPositive } }
            .entries.sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }
        val weeklyReviewData = WeeklyReviewData(
            weekIncome = weekIncome,
            weekExpense = weekExpense,
            topMerchants = topMerchants,
            savingsRate = if (weekIncome > 0) ((weekIncome - weekExpense).toDouble() / weekIncome).coerceIn(-1.0, 1.0) else 0.0
        )
        val showWeeklyReview = today.dayOfWeek == DayOfWeek.SUNDAY && meta.weeklyReviewLastShownDate != today.toString()

        val adjustedHealthScore = computeHealthScoreUseCase(
            recentTransactions = transactions,
            budgetStatuses = budgetStatuses,
            runwayDays = runwayDays.toDouble(),
            currentBalance = balance,
            previousScore = meta.previousScore
        )

        val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        
        HomeUiState(
            balance = balance,
            safeToSpend = safeToSpend,
            coPilotTip = run {
                val firstOver = budgetStatuses.firstOrNull { it.isOverBudget }
                when {
                    firstOver != null -> "Budget dépassé de ${(firstOver.spent - firstOver.effectiveLimit).formatFcfa()} · Réduis tes dépenses variables."
                    balance > 0L && expM > 0L && balance < expM -> "Solde inférieur à tes dépenses mensuelles. Surveille ta trésorerie."
                    incM > 0L && flowM.toDouble() / incM.toDouble() > 0.20 -> "Excellent ! Tu épargnes ${((flowM.toDouble() / incM.toDouble()) * 100).toInt()}% ce mois."
                    else -> null
                }
            },
            savingsRate = if (income > 0) (income - expense).toDouble() / income else 0.0,
            runwayDays = runwayDays,
            isRunwayCapped = isRunwayCapped,
            healthScore = adjustedHealthScore,
            netWorthTrend = (29 downTo 0).map { d -> 
                val end = today.minusDays(d.toLong()).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                transactions.filter { it.occurredAt < end }.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
            },
            goals = effectiveGoals,
            todayIncome = transactions.filter { it.type == TransactionType.INCOME && it.occurredAt >= todayMs }.sumOf { it.amountPositive },
            todayExpense = transactions.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }.sumOf { it.amountPositive },
            userName = meta.userName,
            pendingWaveCount = meta.pendingWaveCount,
            safeToSpendToday = safeToSpendToday,
            showWeeklyReview = showWeeklyReview,
            weeklyReviewData = weeklyReviewData,
            budgetStatuses = budgetStatuses
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<HomeUiState> = combine(
        computedState,
        healthScoreHistoryDao.getAllHistory()
    ) { state, history ->
        state.copy(healthScoreHistory = history.take(30).reversed())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        viewModelScope.launch {
            uiState.mapNotNull { it.healthScore?.value }.distinctUntilChanged().collect { 
                preferenceManager.setLastHealthScore(it)
                healthScoreHistoryDao.insert(com.finora.app.domain.model.HealthScoreHistory(score = it))
            }
        }
    }

    fun dismissWeeklyReview() {
        viewModelScope.launch {
            preferenceManager.setWeeklyReviewLastShownDate(LocalDate.now().toString())
        }
    }

    companion object {
        private const val RUNWAY_HORIZON_DAYS = 365
        private const val RISK_HORIZON_DAYS = 90
    }
}
