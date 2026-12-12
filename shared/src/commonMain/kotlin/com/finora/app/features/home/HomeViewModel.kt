package com.finora.app.features.home

import com.finora.app.core.compat.currentTimeMillis
import com.finora.app.core.compat.format

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.*
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.repository.*
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong
import com.finora.app.core.util.formatFcfa
import com.finora.app.core.util.debounceAfterFirst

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
    /** Today's share before today's spending: above zero means today's spending used it up. */
    val todayShare: Long = 0L,
    /** Income minus expenses of the current payday cycle (opening balance excluded), for the "Bilan du mois" link. */
    val monthNet: Long = 0L,
    val userName: String? = null,
    val pendingWaveCount: Int = 0,
    val safeToSpendToday: Long = 0L,
    val isBalanceVisible: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val healthScoreHistory: List<HealthScoreHistory> = emptyList(),
    val salaryPrediction: com.finora.app.domain.usecase.forecast.SalaryPrediction? = null,
    val showWeeklyReview: Boolean = false,
    val weeklyReviewData: WeeklyReviewData? = null,
    val budgetStatuses: List<BudgetStatus> = emptyList(),
    val totalIOwe: Long = 0L,
    val totalOwedToMe: Long = 0L,
    val nextDebtPaymentDate: com.finora.app.core.time.LocalDate? = null,
    val nextDebtPaymentAmount: Long = 0L,
    val overallDebtProgress: Float = 0f,
    /** Probable double entries of the last 30 days (background check, see PossibleDuplicates). */
    val duplicateCount: Int = 0,
    /** Today's operations, newest first (at most [TODAY_LIMIT]); [todayCount] is the full count. */
    val todayEntries: List<Transaction> = emptyList(),
    val todayCount: Int = 0,
    /** Categories by id, so "Aujourd'hui" rows show the same tile and name as Opérations. */
    val categories: Map<Long, com.finora.app.domain.model.Category> = emptyMap(),
    /** Day of the month the salary arrives (1..31); 0 when unknown. */
    val payday: Int = 0,
    /** "Premiers pas": an entry typed or imported (not the opening balance nor a recurring one). */
    val hasOwnEntry: Boolean = false,
    /** "Premiers pas": a recurring income (the salary) exists. */
    val hasIncomeRule: Boolean = false,
    val budgetCount: Int = 0,
    /** False until the first real computation: show placeholders, not "0 FCFA / 0 jours". */
    val isLoaded: Boolean = false
)

/** Rows of "Aujourd'hui" on Home; the full list is in Opérations. */
const val TODAY_LIMIT = 20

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
    val weeklyReviewLastShownDate: String?,
    val isBalanceVisible: Boolean,
    val hapticFeedbackEnabled: Boolean,
    val forecastConservatism: Float
)

class HomeViewModel(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val debtRepository: DebtRepository,
    private val waveSuggestionRepository: WaveSuggestionRepository,
    private val preferenceManager: PreferenceManager,
    private val computeForecastUseCase: ComputeForecastUseCase,
    private val computeHealthScoreUseCase: ComputeHealthScoreUseCase,
    private val computeSpendingCapacityUseCase: ComputeSpendingCapacityUseCase,
    private val predictSalaryUseCase: com.finora.app.domain.usecase.forecast.PredictSalaryUseCase,
    private val healthScoreHistoryRepository: com.finora.app.domain.repository.HealthScoreHistoryRepository,
    private val detectDuplicatesUseCase: com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase,
    private val categoryRepository: com.finora.app.domain.repository.CategoryRepository,
) : ViewModel() {

    private val historyStartMs: Long = LocalDate.now(ZoneId.systemDefault())
        .minusDays(HISTORY_WINDOW_DAYS)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private val computedState = combine(
        combine(
            // Only the recent window feeds the analytics; the balance comes from a SQL SUM.
            transactionRepository.observeTransactionsSince(historyStartMs).distinctUntilChanged().debounceAfterFirst(200),
            budgetRepository.getAllBudgets().distinctUntilChanged(),
            recurringRuleRepository.getAllRecurringRules().distinctUntilChanged(),
            goalRepository.getAllGoals().distinctUntilChanged(),
            debtRepository.getAllDebts().distinctUntilChanged(),
            transactionRepository.observeBalance().distinctUntilChanged()
        ) { array -> array },
        combine(
            listOf(
                preferenceManager.lastHealthScore.distinctUntilChanged(),
                preferenceManager.userName.distinctUntilChanged(),
                preferenceManager.paydayDay.distinctUntilChanged(),
                waveSuggestionRepository.getPendingCount().distinctUntilChanged(),
                preferenceManager.weeklyReviewLastShownDate.distinctUntilChanged(),
                preferenceManager.isBalanceVisible.distinctUntilChanged(),
                preferenceManager.hapticFeedbackEnabled.distinctUntilChanged(),
                preferenceManager.forecastConservatism.distinctUntilChanged()
            )
        ) { array ->
            HomeMetadata(
                previousScore = array[0] as Int?,
                userName = array[1] as String?,
                payday = array[2] as Int,
                pendingWaveCount = array[3] as Int,
                weeklyReviewLastShownDate = array[4] as String?,
                isBalanceVisible = array[5] as Boolean,
                hapticFeedbackEnabled = array[6] as Boolean,
                forecastConservatism = array[7] as Float
            )
        }
    ) { data, meta ->
        val transactions = data[0] as List<Transaction>
        val budgets = data[1] as List<Budget>
        val recurringRules = data[2] as List<RecurringRule>
        val goals = data[3] as List<Goal>
        val debts = data[4] as List<Debt>
        val balance = data[5] as Long
        
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)

        // Debt metrics
        val activeDebts = debts.filter { d: Debt -> !d.isCompleted }
        val totalIOwe = activeDebts.filter { d: Debt -> d.direction == DebtDirection.I_OWE }.fold(0L) { acc, d -> acc + d.remainingAmount }
        val totalOwedToMe = activeDebts.filter { d: Debt -> d.direction == DebtDirection.THEY_OWE }.fold(0L) { acc, d -> acc + d.remainingAmount }
        
        val iOweDebts = activeDebts.filter { d: Debt -> d.direction == DebtDirection.I_OWE }
        val debtTotalOriginal = iOweDebts.fold(0L) { acc, d -> acc + d.originalAmount }
        val debtTotalRemaining = iOweDebts.fold(0L) { acc, d -> acc + d.remainingAmount }
        val overallDebtProgress = if (debtTotalOriginal > 0) (1f - (debtTotalRemaining.toFloat() / debtTotalOriginal.toFloat())).coerceIn(0f, 1f) else 1f

        // Find next debt payment
        val debtRules = recurringRules.filter { rule: RecurringRule -> activeDebts.any { d: Debt -> d.recurringRuleId == rule.id } }
        var nextDebtPaymentDate: LocalDate? = null
        var nextDebtPaymentAmount = 0L

        debtRules.forEach { rule: RecurringRule ->
            val nextDate = rule.calculateNextOccurrence(today)
            if (nextDate != null && (nextDebtPaymentDate == null || nextDate.isBefore(nextDebtPaymentDate))) {
                nextDebtPaymentDate = nextDate
                nextDebtPaymentAmount = rule.amountPositive
            }
        }

        // "Ce mois-ci" = the payday cycle, like budgets and the spending capacity. The opening
        // balance (source "initial") is money already there, not income of the period.
        val cycle = com.finora.app.features.budgets.BudgetPeriods.window(BudgetPeriod.MONTHLY, meta.payday, today)
        val monthFlow = cycleFlow(transactions, cycle.startMs(zoneId), cycle.endMs(zoneId))
        val thirtyDaysAgoMs = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val tx30 = transactions.filter { t: Transaction -> t.occurredAt >= thirtyDaysAgoMs }
        val incM = monthFlow.first
        val expM = monthFlow.second
        val flowM = incM - expM
        val flow30 = tx30.filter { t: Transaction -> t.type == TransactionType.INCOME }.fold(0L) { acc, tx -> acc + tx.amountPositive } -
                     tx30.filter { t: Transaction -> t.type == TransactionType.EXPENSE }.fold(0L) { acc, tx -> acc + tx.amountPositive }

        val salaryPrediction = predictSalaryUseCase(transactions)
        val forecastResult = computeForecastUseCase(balance, transactions, recurringRules, 365, meta.forecastConservatism, salaryPrediction)
        val forecast90Points = forecastResult.points.take(91)
        val low90 = forecast90Points.minOfOrNull { it.projectedBalance } ?: balance

        val runwayFromForecast = forecastResult.points.indexOfFirst { it.projectedBalance <= 0 }
        val spending = computeSpendingCapacityUseCase(
            currentBalance = balance,
            transactions = transactions,
            budgets = budgets,
            recurringRules = recurringRules,
            payday = meta.payday,
            now = today
        )
        val liquidityRatio = spending.liquidityRatio
        val analyticalRunway = if (spending.burnRateMonthly > 0L) {
            (balance.toDouble() * 30.0 / spending.burnRateMonthly.toDouble()).toInt().coerceIn(0, 3650)
        } else 3650
        val runwayDays = if (runwayFromForecast >= 0) runwayFromForecast else analyticalRunway
        val isRunwayCapped = runwayFromForecast < 0 && analyticalRunway >= 3650

        // Shared rule with the goals screens: the balance is never counted twice.
        val effectiveGoals = com.finora.app.features.goals.GoalAllocation.applyTo(goals, balance)

        // Same period definition and carryover as the budget screen.
        val budgetStatuses = com.finora.app.features.budgets.BudgetPeriods.statuses(
            budgets = budgets,
            expenses = transactions,
            payday = meta.payday,
            today = today,
            zoneId = zoneId
        )
        val overshoot = spending.overshoot
        val nextPaydayDate = spending.nextPaydayDate
        val daysUntilPayday = spending.daysUntilPayday
        val recurringUntilPayday = spending.recurringUntilPayday
        val rawDailyLimit = spending.dailySafeSpendRaw
        val todayExpense = spending.todayExpense
        val safeToSpendToday = spending.dailySafeSpend
        val safeToSpend = spending.bufferUntilPayday
        val todayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val weekStartMs = today.minusDays(today.dayOfWeek.value - 1L).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val weekTx = transactions.filter { t: Transaction -> t.occurredAt >= weekStartMs && t.source != "initial" }
        val weekIncome = weekTx.filter { t: Transaction -> t.type == TransactionType.INCOME }.fold(0L) { acc, tx -> acc + tx.amountPositive }
        val weekExpense = weekTx.filter { t: Transaction -> t.type == TransactionType.EXPENSE }.fold(0L) { acc, tx -> acc + tx.amountPositive }
        val topMerchants = weekTx
            .filter { t: Transaction -> t.type == TransactionType.EXPENSE }
            .groupBy { t: Transaction -> t.merchant?.takeIf { m -> m.isNotBlank() } ?: "Divers" }
            .mapValues { entry -> entry.value.fold(0L) { acc, tx -> acc + tx.amountPositive } }
            .entries.sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }
        val weeklyReviewData = WeeklyReviewData(
            weekIncome = weekIncome,
            weekExpense = weekExpense,
            topMerchants = topMerchants,
            savingsRate = if (weekIncome > 0) ((weekIncome - weekExpense).toDouble() / weekIncome).coerceIn(-1.0, 1.0) else 0.0
        )
        val showWeeklyReview = run {
            val lastShown = meta.weeklyReviewLastShownDate?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            }
            lastShown == null || com.finora.app.core.time.ChronoUnit.DAYS.between(lastShown, today) >= 6
        }

        val adjustedHealthScore = computeHealthScoreUseCase(
            recentTransactions = tx30, // last 30 days for volatility / recency
            budgetStatuses = budgetStatuses,
            runwayDays = runwayDays.toDouble(),
            currentBalance = balance,
            liquidityRatio = liquidityRatio,
            previousScore = meta.previousScore
        )

        val trendPoints = LongArray(30)
        val thirtyDaysAgoStart = today.minusDays(29).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dailyNet = LongArray(30)
        transactions.forEach { tx ->
            if (tx.occurredAt >= thirtyDaysAgoStart) {
                val txDate = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
                val daysAgo = com.finora.app.core.time.ChronoUnit.DAYS.between(txDate, today).toInt()
                if (daysAgo in 0..29) dailyNet[29 - daysAgo] += if (tx.type == TransactionType.INCOME) tx.amountPositive else -tx.amountPositive
            }
        }
        var currentW = balance
        for (i in 29 downTo 0) { trendPoints[i] = currentW; currentW -= dailyNet[i] }

        FinanceDebugLogger.logCalc(
            "home.compute",
            linkedMapOf(
                "txCount" to transactions.size,
                "budgetCount" to budgets.size,
                "ruleCount" to recurringRules.size,
                "goalCount" to goals.size,
                "balance" to balance,
                "incMonth" to incM,
                "expMonth" to expM,
                "flowMonth" to flowM,
                "flow30" to flow30,
                "salaryPredAmount" to (salaryPrediction?.amount ?: 0L),
                "salaryPredDate" to salaryPrediction?.nextDate,
                "payday" to meta.payday,
                "nextPaydayDate" to nextPaydayDate,
                "daysUntilPayday" to daysUntilPayday,
                "recurringUntilPayday" to recurringUntilPayday,
                "overshoot" to overshoot,
                "buffer" to safeToSpend,
                "rawDailyLimit" to rawDailyLimit,
                "todayExpense" to todayExpense,
                "safeToSpendToday" to safeToSpendToday,
                "safeToSpendPeriod" to safeToSpend,
                "runwayFromForecast" to runwayFromForecast,
                "analyticalRunway" to analyticalRunway,
                "runwayDays" to runwayDays,
                "runwayCapped" to isRunwayCapped,
                "liquidityRatio" to "%.4f".format(com.finora.app.core.compat.Locale.US, liquidityRatio),
                "forecastLow90" to low90,
                "healthScore" to adjustedHealthScore.value,
                "pendingWave" to meta.pendingWaveCount
            )
        )
        FinanceDebugLogger.logForecastPoints(
            scope = "home.forecast365",
            points = forecastResult.points,
            lowestPointDate = forecastResult.lowestPointDate,
            isNegative = forecastResult.isNegativeProjected,
            divergencePercent = forecastResult.divergencePercent
        )

        // Half-open [today, tomorrow): an entry dated ahead is not "today".
        val tomorrowMs = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayTx = transactions.filter { it.occurredAt in todayMs until tomorrowMs }

        HomeUiState(
            payday = meta.payday,
            balance = balance,
            safeToSpend = safeToSpend,
            coPilotTip = run {
                val firstOver = budgetStatuses.firstOrNull { it.isOverBudget }
                when {
                    firstOver != null -> "Budget dépassé de ${(firstOver.spent - firstOver.effectiveLimit).formatFcfa()} · Réduisez vos dépenses variables."
                    balance > 0L && expM > 0L && balance < expM -> "Solde inférieur à vos dépenses mensuelles. Surveillez votre trésorerie."
                    incM > 0L && flowM.toDouble() / incM.toDouble() > 0.20 -> "Bravo : vous épargnez ${((flowM.toDouble() / incM.toDouble()) * 100).toInt()} % ce mois-ci.".replace(" %", "\u202F%")
                    else -> null
                }
            },
            savingsRate = if (incM > 0L) flowM.toDouble() / incM.toDouble() else 0.0,
            runwayDays = runwayDays,
            isRunwayCapped = isRunwayCapped,
            healthScore = adjustedHealthScore,
            netWorthTrend = trendPoints.toList(),
            goals = effectiveGoals,
            todayIncome = todayTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive },
            todayExpense = todayTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive },
            todayEntries = todayTx.sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id }).take(TODAY_LIMIT),
            todayCount = todayTx.size,
            userName = meta.userName,
            pendingWaveCount = meta.pendingWaveCount,
            safeToSpendToday = safeToSpendToday,
            todayShare = rawDailyLimit,
            monthNet = flowM,
            isBalanceVisible = meta.isBalanceVisible,
            hapticFeedbackEnabled = meta.hapticFeedbackEnabled,
            salaryPrediction = salaryPrediction,
            showWeeklyReview = showWeeklyReview,
            weeklyReviewData = weeklyReviewData,
            budgetStatuses = budgetStatuses,
            totalIOwe = totalIOwe,
            totalOwedToMe = totalOwedToMe,
            nextDebtPaymentDate = nextDebtPaymentDate,
            nextDebtPaymentAmount = nextDebtPaymentAmount,
            overallDebtProgress = overallDebtProgress,
            hasOwnEntry = transactions.any { it.source != "initial" && it.source != "recurring" },
            hasIncomeRule = recurringRules.any { it.type == TransactionType.INCOME },
            budgetCount = budgets.size,
            isLoaded = true
        )
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    private val duplicateCount: Flow<Int> = transactionRepository
        .observeTransactionsSince(currentTimeMillis() - com.finora.app.features.transactions.PossibleDuplicates.LOOKBACK_MS)
        .distinctUntilChanged()
        .debounce(500)
        .map { com.finora.app.features.transactions.PossibleDuplicates.find(it, detectDuplicatesUseCase).size }
        .onStart { emit(0) }

    val uiState: StateFlow<HomeUiState> = combine(
        computedState,
        healthScoreHistoryRepository.getAllHistory().distinctUntilChanged(),
        duplicateCount,
        categoryRepository.getAllCategories().distinctUntilChanged(),
    ) { state, history, duplicates, categories ->
        state.copy(
            healthScoreHistory = history.take(30).reversed(),
            duplicateCount = duplicates,
            categories = categories.associateBy { it.id },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        viewModelScope.launch {
            uiState.mapNotNull { it.healthScore?.value }.distinctUntilChanged().collect { score ->
                preferenceManager.setLastHealthScore(score)
                healthScoreHistoryRepository.insert(com.finora.app.domain.model.HealthScoreHistory(score = score))
            }
        }
    }

    fun dismissWeeklyReview() {
        viewModelScope.launch {
            preferenceManager.setWeeklyReviewLastShownDate(LocalDate.now().toString())
        }
    }

    fun toggleBalanceVisibility() {
        viewModelScope.launch {
            val current = preferenceManager.isBalanceVisible.first()
            preferenceManager.setBalanceVisible(!current)
        }
    }

    /** True when the user closed the "Premiers pas" card. Starts true so it never flashes. */
    val setupChecklistDismissed: kotlinx.coroutines.flow.StateFlow<Boolean> = preferenceManager.setupChecklistDismissed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun dismissSetupChecklist() {
        viewModelScope.launch { preferenceManager.setSetupChecklistDismissed(true) }
    }

    fun setBalanceVisibility(visible: Boolean) {
        viewModelScope.launch {
            preferenceManager.setBalanceVisible(visible)
        }
    }

    companion object {
        /**
         * (income, expenses) of [startMs, endMs), without the opening balance (source "initial").
         */
        internal fun cycleFlow(transactions: List<Transaction>, startMs: Long, endMs: Long): Pair<Long, Long> {
            var income = 0L
            var expense = 0L
            for (tx in transactions) {
                if (tx.occurredAt < startMs || tx.occurredAt >= endMs || tx.source == "initial") continue
                if (tx.type == TransactionType.INCOME) income += tx.amountPositive else if (tx.type == TransactionType.EXPENSE) expense += tx.amountPositive
            }
            return income to expense
        }

        private const val RUNWAY_HORIZON_DAYS = 365
        private const val RISK_HORIZON_DAYS = 90
        /** History used by salary prediction / forecast / weekly review (they look back <= 1 year). */
        private const val HISTORY_WINDOW_DAYS = 400L
    }
}
