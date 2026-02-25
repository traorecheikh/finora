package com.finora.app.features.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.ai.GeminiService
import com.finora.app.core.ai.SimulationResult
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.core.util.formatFcfa
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.GoalKind
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.repository.GoalRepository
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.InsightConfig
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.features.goals.GoalWithEta
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.temporal.WeekFields
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import androidx.compose.ui.graphics.Color
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen
import com.finora.app.ui.theme.FinoraOrange
import com.finora.app.ui.theme.FinoraRed

data class Message(
    val text: String,
    val isFromUser: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

enum class AssistantMode {
    ANALYSE, PATRIMOINE
}

enum class AnchorType { PEAK, VALLEY }

data class InsightAnchor(
    val dayIndex: Int,
    val label: String,
    val type: AnchorType,
    val amountChange: Long,
    val formattedDate: String
)

data class CategorySpend(
    val categoryName: String,
    val amount: Long,
    val color: Color,
    val percentage: Float
)

data class DailySpend(
    val day: String,
    val amount: Long
)

data class AssistantUiState(
    val selectedMode: AssistantMode = AssistantMode.ANALYSE,
    val insights: List<Insight> = emptyList(),
    val anchors: List<InsightAnchor> = emptyList(),
    val spendingDistribution: List<CategorySpend> = emptyList(),
    val dailySpendingTrend: List<DailySpend> = emptyList(),
    val savingsMomentum: Float = 1f, // Meaningful momentum
    val simulationResult: SimulationResult? = null,
    val currentNetWorth: Long = 0L,
    val projectedNetWorth30d: Long = 0L,
    val projectedLowestPoint90d: Long = 0L,
    val netWorthTrend: List<Long> = emptyList(),
    val savingsRate30d: Double = 0.0,
    val avgSavingsRate: Double = 0.0,
    val monthlyDisposableIncome: Long = 0L,
    val dailyDisposableIncome: Long = 0L,
    val treasuryMargin: Long = 0L,
    val netFlowMonth: Long = 0L,
    val isNetFlowMonthSafe: Boolean = true,
    val netFlow30d: Long = 0L,
    val isNetFlow30dSafe: Boolean = true,
    val netFlow90d: Long = 0L,
    val burnRateMonthly: Long = 0L,
    val cashRunwayDays: Int = 0,
    val isRunwayCapped: Boolean = false,
    val expenseVolatility30d: Double = 0.0,
    val incomeVolatility90d: Double = 0.0,
    val negativeBalanceRiskPercent90d: Int = 0,
    val stabilityScore: Int = 0,
    val healthScore: com.finora.app.domain.model.HealthScore? = null,
    val goals: List<GoalWithEta> = emptyList(),
    val chatHistory: List<Message> = emptyList(),
    val isProcessing: Boolean = false
)

enum class InsightDestination {
    TRANSACTIONS,
    BUDGETS,
    RECURRING_RULES,
    GOALS,
    FORECAST
}

data class AssistantEvent(val destination: InsightDestination)

data class InsightActionPlan(
    val buttonLabel: String,
    val destination: InsightDestination
)

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val preferenceManager: PreferenceManager,
    private val generateInsightsUseCase: GenerateInsightsUseCase,
    private val computeForecastUseCase: com.finora.app.domain.usecase.forecast.ComputeForecastUseCase,
    private val computeHealthScoreUseCase: ComputeHealthScoreUseCase,
    private val coreIdentityEngine: com.finora.app.core.ai.CoreIdentityEngine,
    private val geminiService: GeminiService
) : ViewModel() {

    private val _chatHistory = MutableStateFlow<List<Message>>(
        listOf(
            Message("Bonjour ! Je suis Finora. Comment puis-je vous aider aujourd'hui ?", false)
        )
    )
    private val _isProcessing = MutableStateFlow(false)
    private val _aiInsights = MutableStateFlow<List<Insight>>(emptyList())
    private val _selectedMode = MutableStateFlow(AssistantMode.ANALYSE)
    @Volatile private var aiRefreshInFlight = false
    @Volatile private var lastAiRefreshWindowBucket: Long = -1L
    @Volatile private var lastAiTransactionFingerprint: String = ""

    private val _event = MutableSharedFlow<AssistantEvent>()
    val event: SharedFlow<AssistantEvent> = _event.asSharedFlow()

    private val insightConfigFlow = combine(
        preferenceManager.anomalySensitivity,
        preferenceManager.discretionaryCategoryIds,
        preferenceManager.insightAnomalyRulesEnabled,
        preferenceManager.insightLifestyleInflationEnabled,
        preferenceManager.insightGhostSubscriptionEnabled
    ) { sensitivity, discretionary, anomaly, lifestyle, ghost ->
        InsightConfig(
            anomalySensitivity = sensitivity,
            discretionaryCategoryIds = discretionary,
            anomalyRulesEnabled = anomaly,
            lifestyleInflationEnabled = lifestyle,
            ghostSubscriptionEnabled = ghost
        )
    }

    val uiState: StateFlow<AssistantUiState> = combine(
        transactionRepository.getAllTransactions(),
        budgetRepository.getAllBudgets(),
        categoryRepository.getAllCategories(),
        recurringRuleRepository.getAllRecurringRules(),
        goalRepository.getAllGoals(),
        insightConfigFlow,
        preferenceManager.dismissedInsightKeys,
        preferenceManager.paydayDay,
        preferenceManager.lastHealthScore,
        _aiInsights,
        _chatHistory,
        _isProcessing,
        _selectedMode
    ) { args ->
        // ... (existing variable extractions) ...
        val transactions = args[0] as List<com.finora.app.domain.model.Transaction>
        val budgets = args[1] as List<com.finora.app.domain.model.Budget>
        val categories = args[2] as List<com.finora.app.domain.model.Category>
        val recurringRules = args[3] as List<com.finora.app.domain.model.RecurringRule>
        val goals = args[4] as List<com.finora.app.domain.model.Goal>
        val insightConfig = args[5] as InsightConfig
        val dismissedKeys = args[6] as Set<String>
        val payday = args[7] as Int
        val previousHealthScore = args[8] as Int?
        val aiInsights = args[9] as List<Insight>
        val chat = args[10] as List<Message>
        val processing = args[11] as Boolean
        val selectedMode = args[12] as AssistantMode

        val currentNetWorth = transactions.sumOf {
            if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }

        android.util.Log.i("FinoraDeepDebug", "UI_STATE_RECOMPUTE mode=$selectedMode tx=${transactions.size} balance=$currentNetWorth")

        // --- NEW: Trigger Neural Mirroring & Simulation ---
        var momentum = 1f
        var simulation: SimulationResult? = null
        
        try {
            momentum = kotlinx.coroutines.runBlocking { coreIdentityEngine.getSavingsMomentum() }
            if (goals.isNotEmpty()) {
                simulation = kotlinx.coroutines.runBlocking { 
                    coreIdentityEngine.simulateOptimalPath(
                        currentBalance = currentNetWorth,
                        goalTarget = goals.first().targetAmount
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("FinoraDeepDebug", "NEURAL_ENGINE_FAILURE", e)
        }
        // --------------------------------------------------

        val now = Instant.now()
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val monthStartMs = today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val thirtyDaysAgo = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val ninetyDaysAgo = today.minusDays(90).atStartOfDay(zoneId).toInstant().toEpochMilli()

        // OPTION 1: Include Initial Balance as income for continuity
        val behaviorTransactions = transactions 
        
        val tx30 = behaviorTransactions.filter { it.occurredAt >= thirtyDaysAgo }
        val tx90 = behaviorTransactions.filter { it.occurredAt >= ninetyDaysAgo }
        val txMonth = behaviorTransactions.filter { it.occurredAt >= monthStartMs }

        val income30 = tx30.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense30 = tx30.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val income90 = tx90.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense90 = tx90.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val incomeMonth = txMonth.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expenseMonth = txMonth.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

        val netFlowMonth = incomeMonth - expenseMonth
        val netFlow30 = income30 - expense30
        val netFlow90 = income90 - expense90
        val burnRateMonthly = expense30

        val savingsRate = if (income30 > 0L) ((income30 - expense30).toDouble() / income30.toDouble()) * 100.0 else 0.0
        val avgSavingsRate = computeAverageSavingsRate(behaviorTransactions, zoneId, today)

        val netWorthTrend = (29 downTo 0).map { daysBack ->
            val dayEndExclusive =
                today.minusDays(daysBack.toLong()).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            transactions.filter { it.occurredAt < dayEndExclusive }
                .sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        }

        // --- Detective Logic: Find Significant Events (Option 1) ---
        val anchors = mutableListOf<InsightAnchor>()
        if (netWorthTrend.size >= 3) {
            val extremaIndices = mutableListOf<Pair<Int, AnchorType>>()
            for (i in 1 until netWorthTrend.size - 1) {
                if (netWorthTrend[i] > netWorthTrend[i - 1] && netWorthTrend[i] > netWorthTrend[i + 1]) {
                    extremaIndices += i to AnchorType.PEAK
                } else if (netWorthTrend[i] < netWorthTrend[i - 1] && netWorthTrend[i] < netWorthTrend[i + 1]) {
                    extremaIndices += i to AnchorType.VALLEY
                }
            }
            
            // Take the 3 most significant (biggest absolute change)
            extremaIndices.map { (idx, type) ->
                val change = abs(netWorthTrend[idx] - netWorthTrend[idx - 1])
                Triple(idx, type, change)
            }.sortedByDescending { it.third }.take(3).forEach { (idx, type, change) ->
                val dateAtIdx = today.minusDays((29 - idx).toLong())
                val startOfDay = dateAtIdx.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val endOfDay = dateAtIdx.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                
                val biggestTx = transactions
                    .filter { it.occurredAt in startOfDay until endOfDay }
                    .maxByOrNull { it.amountPositive }
                
                val label = when {
                    biggestTx != null && type == AnchorType.PEAK -> "Entrée: ${biggestTx.merchant ?: "Revenu"}"
                    biggestTx != null && type == AnchorType.VALLEY -> "Dépense: ${biggestTx.merchant ?: "Achat"}"
                    type == AnchorType.PEAK -> "Sommet atteint"
                    else -> "Point bas"
                }
                
                val dateString = dateAtIdx.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.FRENCH))
                anchors += InsightAnchor(idx, label, type, if (type == AnchorType.PEAK) change else -change, dateString)
            }
        }
        // -----------------------------------------------------------

        val forecastRunway = computeForecastUseCase(
            currentBalance = currentNetWorth,
            recentTransactions = transactions,
            recurringRules = recurringRules,
            horizonDays = RUNWAY_HORIZON_DAYS
        )
        val forecast90Points = forecastRunway.points.take(RISK_HORIZON_DAYS + 1)
        val projectedNetWorth30d = forecast90Points.getOrNull(30)?.projectedBalance
            ?: forecast90Points.lastOrNull()?.projectedBalance
            ?: currentNetWorth
        val projectedLowestPoint90d = forecast90Points.minOfOrNull { it.projectedBalance } ?: currentNetWorth
        val negativeRunwayIndex = forecastRunway.points.indexOfFirst { it.projectedBalance < 0L }
        val isRunwayCapped = negativeRunwayIndex == -1
        val cashRunwayDays = if (isRunwayCapped) forecastRunway.points.lastIndex else negativeRunwayIndex

        val effectiveGoals = goals.map { goal ->
            if (goal.kind == GoalKind.WEALTH_PATHWAY) {
                goal.copy(
                    currentAmount = currentNetWorth,
                    isCompleted = currentNetWorth >= goal.targetAmount
                )
            } else {
                goal
            }
        }

        val monthlyGoalReserve = effectiveGoals
            .filter { it.kind != GoalKind.WEALTH_PATHWAY && !it.isCompleted }
            .sumOf {
                val remaining = (it.targetAmount - it.currentAmount).coerceAtLeast(0L)
                val deadline = it.deadline?.let { ms -> Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate() }
                if (deadline != null) {
                    val monthsLeft = java.time.temporal.ChronoUnit.MONTHS.between(today, deadline).coerceAtLeast(1L)
                    remaining / monthsLeft
                } else {
                    remaining / 12
                }
            }

        val budgetStatuses = budgets.map { budget ->
            val periodStart = when (budget.period) {
                BudgetPeriod.WEEKLY -> today.minusDays(today.dayOfWeek.value.toLong() - 1)
                BudgetPeriod.MONTHLY -> {
                    val paydayDate = if (payday <= today.lengthOfMonth()) today.withDayOfMonth(payday) else today.withDayOfMonth(today.lengthOfMonth())
                    if (today.isBefore(paydayDate)) paydayDate.minusMonths(1) else paydayDate
                }
            }.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val spent = transactions
                .filter { it.type == TransactionType.EXPENSE && it.occurredAt >= periodStart }
                .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
                .sumOf { it.amountPositive }
            BudgetStatus(budget, spent)
        }
        val budgetOvershoot = budgetStatuses.sumOf { (it.spent - it.budget.limitAmount).coerceAtLeast(0L) }
        val expenseDays30d = tx30
            .filter { it.type == TransactionType.EXPENSE }
            .map { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            .distinct()
            .size
        val hasExpenseRecurringRules = recurringRules.any { it.isActive && it.type == TransactionType.EXPENSE }
        val confidenceBufferRatio = when {
            expense30 == 0L && !hasExpenseRecurringRules -> 0.30
            expenseDays30d < 5 -> 0.20
            expenseDays30d < 12 -> 0.12
            else -> 0.07
        }
        val confidenceReserve = (projectedLowestPoint90d.coerceAtLeast(0L) * confidenceBufferRatio).roundToLong()
        val treasuryMargin = (projectedLowestPoint90d - monthlyGoalReserve - budgetOvershoot - confidenceReserve).coerceAtLeast(0L)

        val categoriesById = categories.associateBy { it.id }
        val salaryLikeIncomeMonth = txMonth
            .filter { tx ->
                val categoryName = categoriesById[tx.categoryId]?.name
                FinanceDebugLogger.isSalaryLikeTransaction(tx, categoryName = categoryName)
            }
            .sumOf { it.amountPositive }
        val nonSalaryIncomeMonth = (incomeMonth - salaryLikeIncomeMonth).coerceAtLeast(0L)

        // FIX: Reste à vivre must be 'Semantic', not just behavioral flow.
        val monthlyDisposableIncome = (currentNetWorth - monthlyGoalReserve - confidenceReserve).coerceAtLeast(0L)
        
        val daysRemainingInMonth = (today.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        val dailyDisposableIncome = monthlyDisposableIncome / daysRemainingInMonth

        val expenseVolatility30d = dailyVolatilityPercent(behaviorTransactions, today, zoneId, 30, TransactionType.EXPENSE)
        val incomeVolatility90d = dailyVolatilityPercent(behaviorTransactions, today, zoneId, 90, TransactionType.INCOME)
        val negativeBalanceRiskPercent90d = computeNegativeBalanceRiskPercent(forecast90Points, expense30)

        // SMART DEFICIT LOGIC: Is a negative flow actually dangerous?
        val isNetFlowMonthSafe = currentNetWorth > abs(netFlowMonth) * 4
        val isNetFlow30dSafe = currentNetWorth > abs(netFlow30) * 4

        val healthScore = computeHealthScoreUseCase(
            recentTransactions = transactions, // FIX: Use all transactions to match Dashboard
            budgetStatuses = budgetStatuses,
            runwayDays = cashRunwayDays.toDouble(),
            currentBalance = currentNetWorth,
            previousScore = previousHealthScore
        )
        val stabilityScore = healthScore.value

        // --- Calculate Spending Distribution for Assistant Charts ---
        val totalExpense30d = tx30.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val spendingDistribution = if (totalExpense30d > 0) {
            tx30.filter { it.type == TransactionType.EXPENSE }
                .groupBy { it.categoryId }
                .map { (catId, txs) ->
                    val cat = categoriesById[catId]
                    val amount = txs.sumOf { it.amountPositive }
                    CategorySpend(
                        categoryName = cat?.name ?: "Autre",
                        amount = amount,
                        color = cat?.color?.let { Color(it) } ?: FinoraBlue,
                        percentage = amount.toFloat() / totalExpense30d.toFloat()
                    )
                }.sortedByDescending { it.amount }.take(5)
        } else emptyList()

        // --- Calculate Daily Spending Trend (Last 14 Days) ---
        val dailySpendingTrend = (13 downTo 0).map { daysBack ->
            val date = today.minusDays(daysBack.toLong())
            val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val amount = behaviorTransactions
                .filter { it.type == TransactionType.EXPENSE && it.occurredAt in start until end }
                .sumOf { it.amountPositive }
            DailySpend(
                day = date.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM")),
                amount = amount
            )
        }
        // -------------------------------------------------------------

        val generatedInsights = generateInsightsUseCase.invokeSync(
            transactions = transactions, // FIX: Use full history to avoid 'Solde Négatif' hallucinations
            categoriesById = categoriesById,
            config = insightConfig
        )
        val dynamicInsights = buildMetricDrivenInsights(
            today = today,
            tx30 = tx30,
            categoriesById = categoriesById,
            netFlow30d = netFlow30,
            netFlow90d = netFlow90,
            monthlyDisposableIncome = monthlyDisposableIncome,
            treasuryMargin = treasuryMargin,
            burnRateMonthly = burnRateMonthly,
            cashRunwayDays = cashRunwayDays,
            isRunwayCapped = isRunwayCapped,
            projectedLowestPoint90d = projectedLowestPoint90d,
            negativeBalanceRiskPercent90d = negativeBalanceRiskPercent90d,
            savingsRate30d = savingsRate,
            avgSavingsRate = avgSavingsRate,
            expenseVolatility30d = expenseVolatility30d,
            incomeVolatility90d = incomeVolatility90d,
            currentNetWorth = currentNetWorth
        )
        val transactionFingerprint = buildTransactionFingerprint(transactions)
        maybeRefreshGeminiInsights(
            transactionFingerprint = transactionFingerprint,
            contextData = buildAiInsightContext(
                today = today,
                currentNetWorth = currentNetWorth,
                projectedNetWorth30d = projectedNetWorth30d,
                projectedLowestPoint90d = projectedLowestPoint90d,
                savingsRate30d = savingsRate,
                avgSavingsRate = avgSavingsRate,
                netFlowMonth = netFlowMonth,
                netFlow30d = netFlow30,
                netFlow90d = netFlow90,
                burnRateMonthly = burnRateMonthly,
                monthlyDisposableIncome = monthlyDisposableIncome,
                dailyDisposableIncome = dailyDisposableIncome,
                treasuryMargin = treasuryMargin,
                cashRunwayDays = cashRunwayDays,
                isRunwayCapped = isRunwayCapped,
                expenseVolatility30d = expenseVolatility30d,
                incomeVolatility90d = incomeVolatility90d,
                negativeBalanceRiskPercent90d = negativeBalanceRiskPercent90d,
                stabilityScore = stabilityScore
            )
        )

        val limitedAiInsights = aiInsights.take(MAX_AI_INSIGHTS)
        val allInsights = (generatedInsights + dynamicInsights + limitedAiInsights)
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<Insight> { urgencyRank(it.urgency) }
                    .thenByDescending { it.expectedImpact }
            )

        FinanceDebugLogger.logAssistantSnapshot(
            recurringRules = recurringRules,
            transactions = transactions,
            incomeMonth = incomeMonth,
            salaryLikeIncomeMonth = salaryLikeIncomeMonth,
            nonSalaryIncomeMonth = nonSalaryIncomeMonth,
            income30d = income30,
            income90d = income90,
            expenseMonth = expenseMonth,
            expense30d = expense30,
            expense90d = expense90,
            currentNetWorth = currentNetWorth,
            projectedNetWorth30d = projectedNetWorth30d,
            projectedLowestPoint90d = projectedLowestPoint90d,
            monthlyDisposableIncome = monthlyDisposableIncome,
            dailyDisposableIncome = dailyDisposableIncome,
            treasuryMargin = treasuryMargin,
            netFlowMonth = netFlowMonth,
            netFlow30d = netFlow30,
            netFlow90d = netFlow90,
            burnRateMonthly = burnRateMonthly,
            cashRunwayDays = cashRunwayDays,
            isRunwayCapped = isRunwayCapped,
            negativeBalanceRiskPercent90d = negativeBalanceRiskPercent90d,
            stabilityScore = stabilityScore,
            savingsRate30d = savingsRate,
            avgSavingsRate = avgSavingsRate,
            expenseVolatility30d = expenseVolatility30d,
            incomeVolatility90d = incomeVolatility90d,
            insightCount = allInsights.size
        )

        AssistantUiState(
            selectedMode = selectedMode,
            insights = allInsights
                .filterNot { it.id in dismissedKeys }
                .take(MAX_VISIBLE_INSIGHTS),
            anchors = anchors,
            spendingDistribution = spendingDistribution,
            dailySpendingTrend = dailySpendingTrend,
            savingsMomentum = momentum,
            simulationResult = simulation,
            currentNetWorth = currentNetWorth,
            projectedNetWorth30d = projectedNetWorth30d,
            projectedLowestPoint90d = projectedLowestPoint90d,
            netWorthTrend = netWorthTrend,
            savingsRate30d = savingsRate,
            avgSavingsRate = avgSavingsRate,
            monthlyDisposableIncome = monthlyDisposableIncome,
            dailyDisposableIncome = dailyDisposableIncome,
            treasuryMargin = treasuryMargin,
            netFlowMonth = netFlowMonth,
            isNetFlowMonthSafe = isNetFlowMonthSafe,
            netFlow30d = netFlow30,
            isNetFlow30dSafe = isNetFlow30dSafe,
            netFlow90d = netFlow90,
            burnRateMonthly = burnRateMonthly,
            cashRunwayDays = cashRunwayDays,
            isRunwayCapped = isRunwayCapped,
            expenseVolatility30d = expenseVolatility30d,
            incomeVolatility90d = incomeVolatility90d,
            negativeBalanceRiskPercent90d = negativeBalanceRiskPercent90d,
            stabilityScore = stabilityScore,
            healthScore = healthScore,
            goals = effectiveGoals.map { GoalWithEta(it) },
            chatHistory = chat,
            isProcessing = processing
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AssistantUiState()
    )

    fun onModeSelected(mode: AssistantMode) {
        _selectedMode.value = mode
    }

    fun onAnchorClicked(anchor: InsightAnchor) {
        _selectedMode.value = AssistantMode.ANALYSE
        val query = if (anchor.type == AnchorType.PEAK) {
            "Peux-tu m'expliquer cette hausse de ${anchor.amountChange.formatFcfa()} le ${anchor.formattedDate} ?"
        } else {
            "Pourquoi y a-t-il eu cette baisse le ${anchor.formattedDate} ?"
        }
        onSendMessage(query)
    }

    fun onSendMessage(text: String) {
        if (text.isBlank()) return

        viewModelScope.launch {
            _chatHistory.update { it + Message(text, true) }
            _isProcessing.value = true

            // Wait for uiState to have actual data (stabilityScore > 0 or has insights)
            // if we just launched the screen.
            uiState.filter { it.stabilityScore > 0 || it.insights.isNotEmpty() }.first()

            val contextData = buildContextData()
            val assistantMessageId = System.currentTimeMillis() + 1
            _chatHistory.update { it + Message("", false, timestamp = assistantMessageId) }

            var currentFullText = ""
            geminiService.generateStreamingResponse(text, contextData)
                .collect { chunk ->
                    currentFullText += chunk
                    _chatHistory.update { history ->
                        history.map { msg ->
                            if (msg.timestamp == assistantMessageId) msg.copy(text = currentFullText)
                            else msg
                        }
                    }
                }

            _isProcessing.value = false
        }
    }

    private fun buildContextData(): String {
        val state = uiState.value
        val now = LocalDate.now()

        // Distinguish between behavior income and starting capital for AI context
        val startingBalance = state.currentNetWorth - state.netFlowMonth

        val goalsContext = if (state.goals.isEmpty()) "Aucun objectif"
        else state.goals.joinToString("\n") { g ->
            "- Objectif: ${g.goal.name} | Cible: ${g.goal.targetAmount.formatFcfa()} | Actuel: ${g.goal.currentAmount.formatFcfa()} | Progrès: ${
                ((g.goal.currentAmount.toDouble() / g.goal.targetAmount.toDouble().coerceAtLeast(1.0)) * 100).toInt()
            }%"
        }

        return """
            [SNAPSHOT DU ${now}]
            - Solde actuel : ${state.currentNetWorth.formatFcfa()}
            - Solde de départ (capital) : ${startingBalance.formatFcfa()}
            - Solde projeté à 30 jours : ${state.projectedNetWorth30d.formatFcfa()}
            - Point bas projeté (90j) : ${state.projectedLowestPoint90d.formatFcfa()}
            - Taux d'épargne actuel : ${"%.1f".format(state.savingsRate30d)}%
            - Flux net mensuel : ${state.netFlowMonth.formatFcfa()} (Revenus - Dépenses hors capital initial)
            - Flux net 30 jours : ${state.netFlow30d.formatFcfa()}
            - Reste à vivre mensuel : ${state.monthlyDisposableIncome.formatFcfa()}
            - Reste à vivre journalier : ${state.dailyDisposableIncome.formatFcfa()}
            - Autonomie : ${if (state.isRunwayCapped) "${state.cashRunwayDays}+ jours" else "${state.cashRunwayDays} jours"}
            - Score de stabilité financière : ${state.stabilityScore}/100

            [NOTE IMPORTANTE]
            L'utilisateur a un capital de départ de ${startingBalance.formatFcfa()}. 
            Si le flux net mensuel est négatif mais que le solde est élevé, ne panique pas, c'est juste le premier mois.

            [OBJECTIFS ACTIFS]
            $goalsContext

            [SIGNAUX D'ALERTE]
            ${state.insights.take(6).joinToString("\n") { "- ${it.title}: ${it.action}" }}
        """.trimIndent()
    }

    private fun maybeRefreshGeminiInsights(
        transactionFingerprint: String,
        contextData: String
    ) {
        if (aiRefreshInFlight || transactionFingerprint.isBlank()) return

        val currentWindowBucket = System.currentTimeMillis() / AI_REFRESH_WINDOW_MS
        val hasTransactionChange = transactionFingerprint != lastAiTransactionFingerprint
        val canRefreshInWindow = lastAiRefreshWindowBucket < 0L || currentWindowBucket > lastAiRefreshWindowBucket
        if (!hasTransactionChange || !canRefreshInWindow) return

        aiRefreshInFlight = true
        lastAiRefreshWindowBucket = currentWindowBucket
        lastAiTransactionFingerprint = transactionFingerprint

        viewModelScope.launch {
            try {
                val raw = geminiService.generateInsightCards(contextData)
                val parsed = parseGeminiInsightCards(raw)
                if (parsed.isNotEmpty()) {
                    _aiInsights.value = parsed
                }
            } catch (_: Exception) {
                // Keep previous AI insights if Gemini is unavailable.
            } finally {
                aiRefreshInFlight = false
            }
        }
    }

    private fun parseGeminiInsightCards(raw: String): List<Insight> {
        val payload = extractJsonArrayPayload(raw) ?: return emptyList()
        return try {
            val arr = JSONArray(payload)
            (0 until arr.length()).mapNotNull { index ->
                val obj = arr.optJSONObject(index) ?: return@mapNotNull null
                val title = compactInsightTitle(obj.optString("title"))
                val action = obj.optString("action").trim()
                if (title.isBlank() || action.isBlank()) return@mapNotNull null

                val urgency = normalizeUrgency(obj.optString("urgency"))
                val expectedImpact = obj.optLong("expectedImpact").coerceAtLeast(0L)
                val confidence = obj.optDouble("confidence", 0.65).coerceIn(0.0, 1.0)
                val titleKey = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

                Insight(
                    id = "ai_${titleKey}_${index}",
                    kind = "ai",
                    title = title,
                    action = action,
                    expectedImpact = expectedImpact,
                    confidence = confidence,
                    urgency = urgency,
                    reasonCode = "AI_GEMINI_INSIGHT"
                )
            }.take(MAX_AI_INSIGHTS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun actionLabelFor(insight: Insight): String = resolveAction(insight).buttonLabel

    fun onApplyInsight(insight: Insight) {
        val action = resolveAction(insight)
        viewModelScope.launch {
            preferenceManager.dismissInsight(insight.id)
            _event.emit(AssistantEvent(destination = action.destination))
        }
    }

    fun onDismissInsight(insight: Insight) {
        viewModelScope.launch {
            preferenceManager.dismissInsight(insight.id)
        }
    }

    private fun resolveAction(insight: Insight): InsightActionPlan {
        return when (insight.reasonCode) {
            "BALANCE_BELOW_ZERO" -> InsightActionPlan("Corriger", InsightDestination.TRANSACTIONS)
            "EXPENSES_OVER_INCOME_30D" -> InsightActionPlan("Budgets", InsightDestination.BUDGETS)
            "SAVINGS_RATE_BELOW_TARGET" -> InsightActionPlan("Budgets", InsightDestination.BUDGETS)
            "NO_INCOME_30D" -> InsightActionPlan("Ajouter revenu", InsightDestination.TRANSACTIONS)
            "LARGE_SINGLE_EXPENSE" -> InsightActionPlan("Vérifier", InsightDestination.TRANSACTIONS)
            "DISCRETIONARY_GROWTH_OVER_INCOME" -> InsightActionPlan("Budgets", InsightDestination.BUDGETS)
            "WEEKEND_OUTLIER_HIGH_SPEND", "LATE_NIGHT_OUTLIER_HIGH_SPEND" -> InsightActionPlan(
                "Contrôler",
                InsightDestination.TRANSACTIONS
            )

            "NEW_RECURRING_CHARGE_PATTERN" -> InsightActionPlan("Abonnements", InsightDestination.RECURRING_RULES)
            "SAVINGS_RATE_HEALTHY" -> InsightActionPlan("Objectifs", InsightDestination.GOALS)
            "DYNAMIC_TREASURY_TRAJECTORY" -> InsightActionPlan("Projection", InsightDestination.FORECAST)
            "DYNAMIC_CASHFLOW_QUALITY", "DYNAMIC_VOLATILITY_REGIME" -> InsightActionPlan("Budgets", InsightDestination.BUDGETS)
            "DYNAMIC_MOMENTUM" -> InsightActionPlan("Objectifs", InsightDestination.GOALS)
            "AI_GEMINI_INSIGHT" -> InsightActionPlan("Appliquer", InsightDestination.BUDGETS)
            else -> InsightActionPlan("Projection", InsightDestination.FORECAST)
        }
    }

    companion object {
        private const val AI_REFRESH_WINDOW_MS = 5 * 60 * 60 * 1000L
        private const val RUNWAY_HORIZON_DAYS = 365
        private const val RISK_HORIZON_DAYS = 90
        private const val MAX_AI_INSIGHTS = 2
        private const val MAX_VISIBLE_INSIGHTS = 3
    }
}

private fun urgencyRank(urgency: String): Int = when (urgency.lowercase()) {
    "critique" -> 5
    "élevée" -> 4
    "modérée" -> 3
    "faible" -> 2
    "aucune" -> 1
    else -> 0
}

private fun normalizeUrgency(raw: String): String = when (raw.trim().lowercase()) {
    "critique", "critical" -> "critique"
    "élevée", "elevee", "haute", "high" -> "élevée"
    "modérée", "moderee", "moyenne", "medium" -> "modérée"
    else -> "faible"
}

private const val INSIGHT_TITLE_MAX_CHARS = 42
private const val MIN_ACTIVE_DAYS_FOR_VOLATILITY = 4
private const val MAX_VOLATILITY_PERCENT = 120.0

private fun compactInsightTitle(raw: String): String {
    val normalized = raw.replace(Regex("\\s+"), " ").trim()
    if (normalized.isBlank()) return ""

    val firstClause = normalized
        .substringBefore(":")
        .substringBefore(" - ")
        .trim()

    val candidate = if (firstClause.length in 8..INSIGHT_TITLE_MAX_CHARS) firstClause else normalized
    if (candidate.length <= INSIGHT_TITLE_MAX_CHARS) return candidate
    return candidate
        .take(INSIGHT_TITLE_MAX_CHARS)
        .trimEnd()
        .removeSuffix(".")
        .removeSuffix(",")
        .plus("...")
}

private fun extractJsonArrayPayload(raw: String): String? {
    val cleaned = raw
        .replace("```json", "", ignoreCase = true)
        .replace("```", "")
        .trim()
    val start = cleaned.indexOf('[')
    val end = cleaned.lastIndexOf(']')
    if (start == -1 || end <= start) return null
    return cleaned.substring(start, end + 1)
}

private fun buildTransactionFingerprint(transactions: List<Transaction>): String {
    if (transactions.isEmpty()) return ""
    val maxId = transactions.maxOfOrNull { it.id } ?: 0L
    val maxOccurredAt = transactions.maxOfOrNull { it.occurredAt } ?: 0L
    val signedTotal = transactions.sumOf {
        if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
    }
    return "${transactions.size}|$maxId|$maxOccurredAt|$signedTotal"
}

private fun buildAiInsightContext(
    today: LocalDate,
    currentNetWorth: Long,
    projectedNetWorth30d: Long,
    projectedLowestPoint90d: Long,
    savingsRate30d: Double,
    avgSavingsRate: Double,
    netFlowMonth: Long,
    netFlow30d: Long,
    netFlow90d: Long,
    burnRateMonthly: Long,
    monthlyDisposableIncome: Long,
    dailyDisposableIncome: Long,
    treasuryMargin: Long,
    cashRunwayDays: Int,
    isRunwayCapped: Boolean,
    expenseVolatility30d: Double,
    incomeVolatility90d: Double,
    negativeBalanceRiskPercent90d: Int,
    stabilityScore: Int
): String {
    return """
        Date: $today
        Solde actuel: ${currentNetWorth.formatFcfa()}
        Solde projeté 30j: ${projectedNetWorth30d.formatFcfa()}
        Point bas 90j: ${projectedLowestPoint90d.formatFcfa()}
        Flux net mois: ${netFlowMonth.formatFcfa()}
        Flux net 30j: ${netFlow30d.formatFcfa()}
        Flux net 90j: ${netFlow90d.formatFcfa()}
        Burn rate mensuel: ${burnRateMonthly.formatFcfa()}
        Reste à vivre mensuel: ${monthlyDisposableIncome.formatFcfa()}
        Reste à vivre journalier: ${dailyDisposableIncome.formatFcfa()}
        Marge de manoeuvre: ${treasuryMargin.formatFcfa()}
        Autonomie: ${if (isRunwayCapped) "${cashRunwayDays}+ jours" else "$cashRunwayDays jours"}
        Volatilité dépenses 30j: ${"%.1f".format(expenseVolatility30d)}%
        Volatilité revenus 90j: ${"%.1f".format(incomeVolatility90d)}%
        Taux épargne 30j: ${"%.1f".format(savingsRate30d)}%
        Taux épargne moyen: ${"%.1f".format(avgSavingsRate)}%
        Risque solde négatif 90j: ${negativeBalanceRiskPercent90d}%
        Score stabilité: $stabilityScore/100
    """.trimIndent()
}

private fun buildMetricDrivenInsights(
    today: LocalDate,
    tx30: List<Transaction>,
    categoriesById: Map<Long, Category>,
    netFlow30d: Long,
    netFlow90d: Long,
    monthlyDisposableIncome: Long,
    treasuryMargin: Long,
    burnRateMonthly: Long,
    cashRunwayDays: Int,
    isRunwayCapped: Boolean,
    projectedLowestPoint90d: Long,
    negativeBalanceRiskPercent90d: Int,
    savingsRate30d: Double,
    avgSavingsRate: Double,
    expenseVolatility30d: Double,
    incomeVolatility90d: Double,
    currentNetWorth: Long // ADDED
): List<Insight> {
    val iso = WeekFields.ISO.weekOfWeekBasedYear()
    val weekKey = today.get(iso)
    val variant = today.dayOfYear % 3
    
    // SAFEGUARD: If we have high net worth, suppress panic-level urgencies for behavioral flow
    val isWealthyBuffer = currentNetWorth > abs(netFlow30d) * 5

    val coverageConfidence = when {
        tx30.size >= 35 -> 0.90
        tx30.size >= 20 -> 0.82
        tx30.size >= 10 -> 0.72
        else -> 0.60
    }

    val expenseByCategory = tx30
        .asSequence()
        .filter { it.type == TransactionType.EXPENSE }
        .groupBy { it.categoryId }
        .mapValues { (_, items) -> items.sumOf { it.amountPositive } }
    val topCategoryEntry = expenseByCategory.maxByOrNull { it.value }
    val topCategoryName = topCategoryEntry?.key?.let { categoriesById[it]?.name } ?: "dépenses variables"
    val topCategoryAmount = topCategoryEntry?.value ?: 0L
    val optimizationImpact = (topCategoryAmount * 0.10).roundToLong()

    val insights = mutableListOf<Insight>()

    val trajectoryUrgency = when {
        negativeBalanceRiskPercent90d >= 70 || projectedLowestPoint90d < 0L -> if (isWealthyBuffer) "modérée" else "élevée"
        negativeBalanceRiskPercent90d >= 40 -> "modérée"
        else -> "faible"
    }
    val trajectoryAction = when (variant) {
        0 -> "Point bas 90j: ${projectedLowestPoint90d.formatFcfa()}, risque négatif ${negativeBalanceRiskPercent90d}%. Maintenez une zone tampon hebdomadaire."
        1 -> "Trajectoire 90j sous surveillance: plancher ${projectedLowestPoint90d.formatFcfa()} et risque ${negativeBalanceRiskPercent90d}%. Ralentissez les dépenses non essentielles cette semaine."
        else -> "Stress-test 90 jours: point critique ${projectedLowestPoint90d.formatFcfa()}, probabilité négative ${negativeBalanceRiskPercent90d}%. Conservez un buffer avant chaque sortie importante."
    }
    insights += Insight(
        id = "dynamic_trajectory_w$weekKey",
        kind = "strategy",
        title = "Trajectoire de trésorerie",
        action = trajectoryAction,
        expectedImpact = abs(projectedLowestPoint90d.coerceAtMost(0L)),
        confidence = coverageConfidence,
        urgency = trajectoryUrgency,
        reasonCode = "DYNAMIC_TREASURY_TRAJECTORY"
    )

    val cashflowUrgency = when {
        monthlyDisposableIncome < 0L || netFlow30d < 0L -> if (isWealthyBuffer) "faible" else "élevée"
        netFlow30d < netFlow90d / 3 -> "modérée"
        else -> "faible"
    }
    val cashflowAction = when {
        topCategoryAmount > 0L -> "Premier levier: ${topCategoryName} (${topCategoryAmount.formatFcfa()} sur 30j). Une réduction de 10% libère ~${optimizationImpact.formatFcfa()}."
        else -> "Activez le suivi des catégories pour identifier un levier prioritaire et sécuriser votre flux mensuel."
    }
    insights += Insight(
        id = "dynamic_cashflow_w$weekKey",
        kind = "strategy",
        title = "Qualité du flux de trésorerie",
        action = cashflowAction,
        expectedImpact = optimizationImpact.coerceAtLeast(abs(monthlyDisposableIncome.coerceAtMost(0L))),
        confidence = coverageConfidence,
        urgency = cashflowUrgency,
        reasonCode = "DYNAMIC_CASHFLOW_QUALITY"
    )

    val volatilityUrgency = when {
        expenseVolatility30d >= 55.0 || incomeVolatility90d >= 70.0 -> "élevée"
        expenseVolatility30d >= 35.0 || incomeVolatility90d >= 45.0 -> "modérée"
        else -> "faible"
    }
    val volatilityAction = when {
        volatilityUrgency == "faible" ->
            "Régime stable (dépenses ${"%.1f".format(expenseVolatility30d)}%, revenus ${"%.1f".format(incomeVolatility90d)}%). Vous pouvez planifier des objectifs plus agressifs."
        else ->
            "Volatilité élevée (dépenses ${"%.1f".format(expenseVolatility30d)}%, revenus ${"%.1f".format(incomeVolatility90d)}%). Sécurisez 2-3 semaines de buffer avant nouveaux engagements."
    }
    insights += Insight(
        id = "dynamic_volatility_w$weekKey",
        kind = "strategy",
        title = "Régime de volatilité",
        action = volatilityAction,
        expectedImpact = burnRateMonthly,
        confidence = coverageConfidence,
        urgency = volatilityUrgency,
        reasonCode = "DYNAMIC_VOLATILITY_REGIME"
    )

    val savingsDelta = savingsRate30d - avgSavingsRate
    val momentumUrgency = when {
        savingsDelta <= -8.0 -> "élevée"
        savingsDelta < 0.0 -> "modérée"
        else -> "faible"
    }
    val runwayText = if (isRunwayCapped) "${cashRunwayDays}+ jours" else "$cashRunwayDays jours"
    val momentumAction = when {
        savingsDelta >= 0.0 ->
            "Momentum positif: épargne ${"%.1f".format(savingsRate30d)}% vs moyenne ${"%.1f".format(avgSavingsRate)}%. Autonomie: $runwayText."
        else ->
            "Momentum en baisse: épargne ${"%.1f".format(savingsRate30d)}% vs moyenne ${"%.1f".format(avgSavingsRate)}%. Marge actuelle: ${treasuryMargin.formatFcfa()}."
    }
    insights += Insight(
        id = "dynamic_momentum_w$weekKey",
        kind = "strategy",
        title = "Momentum financier",
        action = momentumAction,
        expectedImpact = treasuryMargin.coerceAtLeast(0L),
        confidence = coverageConfidence,
        urgency = momentumUrgency,
        reasonCode = "DYNAMIC_MOMENTUM"
    )

    return insights
}

private fun computeAverageSavingsRate(
    transactions: List<Transaction>,
    zoneId: ZoneId,
    today: LocalDate
): Double {
    val windowStart = today.minusMonths(6).withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    val byMonth = transactions
        .asSequence()
        .filter { it.occurredAt >= windowStart }
        .groupBy {
            YearMonth.from(Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate())
        }
    val monthlyRates = byMonth.values.mapNotNull { monthTx ->
        val income = monthTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = monthTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        if (income <= 0L) null else ((income - expense).toDouble() / income.toDouble()) * 100.0
    }
    return if (monthlyRates.isEmpty()) 0.0 else monthlyRates.average()
}

private fun isEssentialExpense(
    tx: Transaction,
    categoriesById: Map<Long, Category>
): Boolean {
    val essentialKeywords = listOf(
        "logement", "loyer", "rent",
        "facture", "factures", "services", "utilities",
        "sante", "santé", "health", "assurance", "insurance",
        "transport", "carburant", "bus", "taxi", "brt",
        "courses", "alimentation", "groceries", "food",
        "education", "éducation", "school"
    )
    val categoryName = categoriesById[tx.categoryId]?.name?.trim()?.lowercase().orEmpty()
    val merchantName = tx.merchant?.trim()?.lowercase().orEmpty()
    return essentialKeywords.any { keyword ->
        categoryName.contains(keyword) || merchantName.contains(keyword)
    }
}

private fun dailyVolatilityPercent(
    transactions: List<Transaction>,
    today: LocalDate,
    zoneId: ZoneId,
    days: Int,
    type: TransactionType
): Double {
    if (days <= 1) return 0.0
    val dailySeries = (days - 1 downTo 0).map { daysBack ->
        val dayStart = today.minusDays(daysBack.toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = today.minusDays(daysBack.toLong()).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        transactions
            .asSequence()
            .filter { it.type == type && it.occurredAt >= dayStart && it.occurredAt < dayEnd }
            .sumOf { it.amountPositive }
            .toDouble()
    }
    val activeDailySeries = dailySeries.filter { it > 0.0 }
    if (activeDailySeries.size < MIN_ACTIVE_DAYS_FOR_VOLATILITY) return 0.0

    val mean = activeDailySeries.average()
    if (mean <= 0.0) return 0.0
    val variance = activeDailySeries.map { (it - mean) * (it - mean) }.average()
    return ((kotlin.math.sqrt(variance) / mean) * 100.0).coerceIn(0.0, MAX_VOLATILITY_PERCENT)
}

private fun computeNegativeBalanceRiskPercent(
    forecastPoints: List<com.finora.app.domain.model.ForecastPoint>,
    expense30: Long
): Int {
    if (forecastPoints.isEmpty()) return 0
    val weights = forecastPoints.map { point ->
        when (point.confidence) {
            ConfidenceLevel.HIGH -> 1.0
            ConfidenceLevel.MEDIUM -> 0.7
            ConfidenceLevel.LOW -> 0.4
        } to point.projectedBalance
    }
    val totalWeight = weights.sumOf { it.first }.coerceAtLeast(1.0)
    val negativeWeight = weights.filter { it.second < 0L }.sumOf { it.first }
    val baseRisk = negativeWeight / totalWeight

    val lowest = forecastPoints.minOfOrNull { it.projectedBalance } ?: 0L
    val severity = if (lowest < 0L) {
        abs(lowest).toDouble() / maxOf(expense30.toDouble(), 1.0)
    } else {
        0.0
    }
    val severityBoost = (severity * 0.35).coerceIn(0.0, 0.35)
    return ((baseRisk + severityBoost).coerceIn(0.0, 1.0) * 100.0).roundToInt()
}
