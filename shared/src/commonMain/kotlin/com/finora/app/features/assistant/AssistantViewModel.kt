package com.finora.app.features.assistant

import com.finora.app.core.compat.currentTimeMillis
import com.finora.app.core.compat.format

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.platform.AssistantAi
import com.finora.app.core.ai.SimulationResult
import com.finora.app.core.ai.CoreIdentityEngine
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.core.util.formatFcfa
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.*
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.InsightConfig
import com.finora.app.domain.usecase.insight.Insight
import com.finora.app.features.goals.GoalWithEta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.time.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class Message(val text: String, val isFromUser: Boolean, val timestamp: Long = currentTimeMillis())
enum class AssistantMode { ANALYSE, PATRIMOINE }
enum class AnchorType { PEAK, VALLEY }
data class InsightAnchor(val dayIndex: Int, val label: String, val type: AnchorType, val amountChange: Long, val formattedDate: String)
data class CategorySpend(val categoryName: String, val amount: Long, val color: Color, val percentage: Float)
data class DailySpend(val day: String, val amount: Long)

enum class InsightDestination { TRANSACTIONS, BUDGETS, RECURRING_RULES, GOALS, FORECAST, DEBTS }
data class AssistantEvent(val destination: InsightDestination)
data class InsightActionPlan(val buttonLabel: String, val destination: InsightDestination)

data class Pathway(val id: String, val name: String, val target: Long, val icon: androidx.compose.ui.graphics.vector.ImageVector, val result: com.finora.app.core.ai.GoalSimulationResult? = null)

data class AssistantUiState(
    val selectedMode: AssistantMode = AssistantMode.ANALYSE,
    val insights: List<Insight> = emptyList(),
    val anchors: List<InsightAnchor> = emptyList(),
    val spendingDistribution: List<CategorySpend> = emptyList(),
    val dailySpendingTrend: List<DailySpend> = emptyList(),
    val savingsMomentum: Float = 1f,
    val simulationResult: SimulationResult? = null,
    val currentNetWorth: Long = 0L,
    val projectedNetWorth30d: Long = 0L,
    val projectedNetWorth6m: Long = 0L,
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
    val burnRateMonthly: Long = 0L,
    val burnRateDaily: Long = 0L,
    val cashRunwayDays: Int = 0,
    val isRunwayCapped: Boolean = false,
    val stabilityScore: Int = 0,
    val liquidityRatio: Float = 0f,
    val diversificationScore: Int = 0,
    val projection1y: Long = 0L,
    val projectionSetupBlocked: Boolean = false,
    val projectionSetupMissingCount: Int = 0,
    val daysUntilPayday: Int = 0,
    val recurringUntilPayday: Long = 0L,
    val budgetOvershoot: Long = 0L,
    val budgetPressureCount: Int = 0,
    val emergencyFundTarget: Long = 0L,
    val emergencyFundGap: Long = 0L,
    val topExpenseCategoryName: String = "N/A",
    val topExpenseCategoryAmount: Long = 0L,
    val topExpenseCategoryShare: Int = 0,
    val healthScore: HealthScore? = null,
    val goals: List<GoalWithEta> = emptyList(),
    val pathways: List<Pathway> = emptyList(),
    val chatHistory: List<Message> = emptyList(),
    val isProcessing: Boolean = false,
    val isLoading: Boolean = true,
    /** False when this APK has no usable Gemini key (missing or signature mismatch). */
    val isAssistantAvailable: Boolean = true,
    /** True once the user agreed to send financial context to the AI. Nothing is sent before. */
    val aiConsentGiven: Boolean = false,
    /** UI should show the consent dialog (acceptAiConsent / declineAiConsent). */
    val showAiConsentDialog: Boolean = false
)

class AssistantViewModel(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val preferenceManager: PreferenceManager,
    private val generateInsightsUseCase: GenerateInsightsUseCase,
    private val computeForecastUseCase: com.finora.app.domain.usecase.forecast.ComputeForecastUseCase,
    private val computeHealthScoreUseCase: ComputeHealthScoreUseCase,
    private val computeSpendingCapacityUseCase: ComputeSpendingCapacityUseCase,
    private val predictSalaryUseCase: com.finora.app.domain.usecase.forecast.PredictSalaryUseCase,
    private val coreIdentityEngine: CoreIdentityEngine,
    private val debtRepository: com.finora.app.domain.repository.DebtRepository,
    private val simulationRepository: com.finora.app.domain.repository.SimulationRepository,
    private val geminiService: AssistantAi
) : ViewModel() {

    private val _selectedMode = MutableStateFlow(AssistantMode.ANALYSE)
    private val _chatHistory = MutableStateFlow<List<Message>>(emptyList())
    private val _isProcessing = MutableStateFlow(false)
    private val _showAiConsentDialog = MutableStateFlow(false)
    private var pendingMessageAfterConsent: String? = null
    private val aiConsent: StateFlow<Boolean> = preferenceManager.aiConsentAccepted
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private val assistantAvailable: Boolean by lazy { geminiService.isAvailable() }
    private val _event = MutableSharedFlow<AssistantEvent>()
    val event = _event.asSharedFlow()

    // 1. Heavy Calculation Flow (Triggered by data changes, NOT by tab switches)
    private val calculatedData: Flow<AssistantUiState> = combine(
        // Last 400 days plus the SQL balance: never every row (1M rows would not fit in memory).
        combine(
            transactionRepository.observeTransactionsSince(TransactionRepository.historyStartMs()),
            transactionRepository.observeBalance()
        ) { txs, balance -> txs to balance }.distinctUntilChanged(),
        budgetRepository.getAllBudgets().distinctUntilChanged(),
        categoryRepository.getAllCategories().distinctUntilChanged(),
        recurringRuleRepository.getAllRecurringRules().distinctUntilChanged(),
        goalRepository.getAllGoals().distinctUntilChanged(),
        preferenceManager.dismissedInsightExpirations.distinctUntilChanged(),
        preferenceManager.paydayDay.distinctUntilChanged(),
        preferenceManager.forecastHorizonDays.distinctUntilChanged(),
        preferenceManager.forecastConservatism.distinctUntilChanged()
    ) { array ->
        @Suppress("UNCHECKED_CAST")
        val history = array[0] as Pair<List<Transaction>, Long>
        val (txs, worth) = history
        val budgets = array[1] as List<Budget>
        val cats = array[2] as List<Category>
        val rules = array[3] as List<RecurringRule>
        val goals = array[4] as List<Goal>
        val dismissedExpirations = array[5] as Map<String, Long>
        val payday = array[6] as Int
        val horizon = array[7] as Int
        val conservatism = array[8] as Float

        val zoneId = ZoneId.systemDefault()
        val now = LocalDate.now(zoneId)
        val thirtyDaysAgo = now.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val ninetyDaysAgo = now.minusDays(90).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val monthStart = now.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val activeDismissed = dismissedExpirations.filter { (_, time) -> (currentTimeMillis() - time) < 7 * 24 * 3600 * 1000L }.keys

        val tx30 = txs.filter { it.occurredAt >= thirtyDaysAgo }
        val inc30 = tx30.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val exp30 = tx30.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val flow30 = inc30 - exp30
        
        val incM = txs.filter { it.occurredAt >= monthStart && it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expM = txs.filter { it.occurredAt >= monthStart && it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val flowM = incM - expM
        
        val isSafe = flowM >= 0L || worth > kotlin.math.abs(flowM) * 4

        // Simulations
        val predictedSalary = predictSalaryUseCase(txs)
        val projectionSetup = com.finora.app.domain.usecase.forecast.projectionSetupStatus(rules)
        val projectionBlocked = !projectionSetup.isComplete
        val forecast = if (!projectionBlocked) {
            computeForecastUseCase(worth, txs, rules, horizon, conservatism, predictedSalary)
        } else null
        val forecast365 = if (!projectionBlocked) {
            computeForecastUseCase(worth, txs, rules, 365, conservatism, predictedSalary)
        } else null
        val low90 = forecast?.points?.take(91)?.minOfOrNull { it.projectedBalance } ?: worth
        val p30 = forecast?.points?.getOrNull(minOf(30, horizon))?.projectedBalance ?: worth
        val p180 = forecast365?.points?.getOrNull(180)?.projectedBalance ?: worth
        val p365 = forecast365?.points?.lastOrNull()?.projectedBalance ?: worth
        val runwayFromForecast = forecast?.points?.indexOfFirst { it.projectedBalance <= 0 } ?: -1

        val catMap = cats.associateBy { it.id }
        val spendingDist = if (exp30 > 0) {
            tx30.filter { it.type == TransactionType.EXPENSE }.groupBy { it.categoryId }.map { (id, list) ->
                val amt = list.sumOf { it.amountPositive }
                CategorySpend(catMap[id]?.name ?: "Sans catégorie", amt, catMap[id]?.color?.let { Color(it) } ?: Color.Unspecified, amt.toFloat() / exp30.toFloat())
            }.sortedByDescending { it.amount }.take(5)
        } else emptyList()

        val spending = computeSpendingCapacityUseCase(
            currentBalance = worth,
            transactions = txs,
            budgets = budgets,
            recurringRules = rules,
            payday = payday,
            now = now
        )
        val liqRatio = spending.liquidityRatio.toFloat()
        val allExpenseShares = if (exp30 > 0L) {
            tx30.filter { it.type == TransactionType.EXPENSE }
                .groupBy { it.categoryId }
                .values.map { group -> group.sumOf { it.amountPositive }.toDouble() / exp30.toDouble() }
        } else emptyList()
        val divScore = if (allExpenseShares.isEmpty()) 0 else {
            val hhi = allExpenseShares.sumOf { it * it }
            ((1.0 - hhi) * 100).toInt().coerceIn(0, 100)
        }
        val analyticalRunway = if (spending.burnRateMonthly > 0L) {
            (worth.toDouble() * 30.0 / spending.burnRateMonthly.toDouble()).toInt().coerceIn(0, 3650)
        } else 3650
        val runwayDays = if (runwayFromForecast >= 0) runwayFromForecast else analyticalRunway
        val isRunwayCapped = runwayFromForecast < 0 && analyticalRunway >= 3650
        val cashRunwayDays = runwayDays

        val budgetStatuses = spending.budgetStatuses
        val overshoot = spending.overshoot
        val nextPaydayDate = spending.nextPaydayDate
        val recurringUntilPayday = spending.recurringUntilPayday
        val margin = spending.bufferUntilPayday
        val daysUntilPayday = spending.daysUntilPayday
        val rawDailyLimit = spending.dailySafeSpendRaw
        val todayExp = spending.todayExpense
        val dailyDisp = spending.dailySafeSpend
        val budgetPressureCount = budgetStatuses.count { it.isOverBudget }
        val emergencyFundTarget = (spending.burnRateMonthly * 6L).coerceAtLeast(0L)
        val emergencyFundGap = (emergencyFundTarget - worth).coerceAtLeast(0L)
        val topExpenseCategory = spendingDist.firstOrNull()

        val health = computeHealthScoreUseCase(
            recentTransactions = tx30,
            budgetStatuses = budgetStatuses,
            runwayDays = runwayDays.toDouble(),
            currentBalance = worth,
            liquidityRatio = liqRatio.toDouble(),
            previousScore = null
        )

        val dailyTrend = (13 downTo 0).map { d ->
            val dt = now.minusDays(d.toLong()); val s = dt.atStartOfDay(zoneId).toInstant().toEpochMilli(); val e = dt.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            DailySpend(dt.format(DAY_MONTH_SHORT), txs.filter { it.type == TransactionType.EXPENSE && it.occurredAt in s until e }.sumOf { it.amountPositive })
        }

        val trendPoints = LongArray(30)
        val thirtyDaysAgoStart = now.minusDays(29).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dailyNet = LongArray(30)
        txs.forEach { tx ->
            if (tx.occurredAt >= thirtyDaysAgoStart) {
                val txDate = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
                val daysAgo = ChronoUnit.DAYS.between(txDate, now).toInt()
                if (daysAgo in 0..29) dailyNet[29 - daysAgo] += if (tx.type == TransactionType.INCOME) tx.amountPositive else -tx.amountPositive
            }
        }
        var currentW = worth
        for (i in 29 downTo 0) { trendPoints[i] = currentW; currentW -= dailyNet[i] }

        // Same allocation rule as Goals/Home (no money counted twice).
        val goalCompletionMap = com.finora.app.features.goals.GoalAllocation.allocate(goals, worth)
            .mapValues { (_, p) -> Pair(p.isCompleted, p.allocated) }
        val nonCompletedGoals = goals.mapNotNull { g ->
            val (isCompleted, allocatedAmount) = goalCompletionMap[g.id] ?: Pair(false, 0L)
            if (isCompleted) null else g.copy(currentAmount = allocatedAmount, isCompleted = false)
        }
        val bulkSimResult = if (nonCompletedGoals.isNotEmpty()) {
            val fingerprint = "${worth}_${nonCompletedGoals.map { it.id }.sorted().joinToString(",")}"
            if (simulationRepository.isCacheValid(fingerprint)) {
                simulationRepository.latestResult.value
            } else {
                val result = coreIdentityEngine.simulateOptimalPath(worth, nonCompletedGoals)
                simulationRepository.storeResult(result, fingerprint)
                result
            }
        } else null
        val goalsWithEta = goals.map { g ->
            val (isCompleted, allocatedAmount) = goalCompletionMap[g.id] ?: Pair(false, 0L)
            val effectiveGoal = g.copy(currentAmount = allocatedAmount, isCompleted = isCompleted)
            if (effectiveGoal.isCompleted) {
                GoalWithEta(effectiveGoal, 0.0, "Fortune validée ✨", false)
            } else {
                val goalSim = bulkSimResult?.goalResults?.find { it.goalId == g.id }
                val reachDate = goalSim?.estimatedDate
                val isDelayed = if (g.deadline != null) {
                    val dl = Instant.ofEpochMilli(g.deadline).atZone(zoneId).toLocalDate()
                    dl.isBefore(now) || (reachDate?.isAfter(dl) ?: false) || ((goalSim?.confidenceScore ?: 0f) < 0.7f)
                } else (goalSim?.confidenceScore ?: 0f) < 0.5f
                val estimatedMonths = reachDate?.let { rd -> val m = ChronoUnit.MONTHS.between(now, rd); if (m > 0) m.toDouble() else null }
                GoalWithEta(effectiveGoal, estimatedMonths, goalSim?.estimatedDateLabel ?: "Calcul en cours…", isDelayed)
            }
        }

        val trendAvg = if (trendPoints.isNotEmpty()) trendPoints.average() else 0.0
        val anchorFormatter = DateTimeFormatter.ofPattern("d MMMM", com.finora.app.core.compat.Locale.FRENCH)
        val computedAnchors = buildList {
            if (trendPoints.size >= 3) {
                for (i in 1 until trendPoints.size - 1) {
                    val prev = trendPoints[i - 1]; val curr = trendPoints[i]; val next = trendPoints[i + 1]
                    val isPeak = curr.toDouble() > prev.toDouble() && curr.toDouble() > next.toDouble() && curr.toDouble() > trendAvg * 1.05
                    val isValley = curr.toDouble() < prev.toDouble() && curr.toDouble() < next.toDouble() && curr.toDouble() < trendAvg * 0.95
                    if (isPeak || isValley) {
                        val date = now.minusDays((29 - i).toLong())
                        add(InsightAnchor(i, if (isPeak) "+${(curr - prev).formatFcfa()}" else "−${(prev - curr).formatFcfa()}", if (isPeak) AnchorType.PEAK else AnchorType.VALLEY, if (isPeak) curr - prev else prev - curr, date.format(anchorFormatter)))
                    }
                }
            }
        }.take(3)

        fun boundedTarget(raw: Long, min: Long, max: Long): Long =
            raw.coerceIn(min, max)

        val monthlyBurn = exp30 // last 30d spend approximates a month here
        val libertyTarget = boundedTarget(monthlyBurn * 24, 5_000_000L, 60_000_000L) // ~24 months de dépenses
        val immoTarget = boundedTarget(monthlyBurn * 12, 8_000_000L, 40_000_000L)      // ~1 an de dépenses
        val travelTarget = boundedTarget((monthlyBurn / 2).coerceAtLeast(1L), 500_000L, 5_000_000L) // escapade réaliste

        val pathwayPresets = listOf(
            Pathway("liberte", "Liberté (24m)", libertyTarget, Icons.Rounded.Whatshot),
            Pathway("immo", "Achat Immo", immoTarget, Icons.Rounded.HomeWork),
            Pathway("voyage", "Voyage Rêve", travelTarget, Icons.Rounded.FlightTakeoff),
            Pathway("secours", "Fonds de secours", exp30 * 6, Icons.Rounded.Shield)
        )
        val pathwayResults = pathwayPresets.map { p ->
            val virtualGoal = Goal(id = -1, name = p.name, targetAmount = p.target)
            val pathSim = coreIdentityEngine.simulateOptimalPath(worth, listOf(virtualGoal))
            p.copy(result = pathSim.goalResults.firstOrNull())
        }
        val activeDebts = debtRepository.getAllDebts().first()
        val computedInsights = (generateInsightsUseCase.invokeSync(txs, catMap, InsightConfig(), debts = activeDebts))
            .filterNot { it.id in activeDismissed }
            .take(3)

        FinanceDebugLogger.logCalc(
            "assistant.compute",
            linkedMapOf(
                "txCount" to txs.size,
                "budgetCount" to budgets.size,
                "ruleCount" to rules.size,
                "goalCount" to goals.size,
                "worth" to worth,
                "inc30" to inc30,
                "exp30" to exp30,
                "flow30" to flow30,
                "incMonth" to incM,
                "expMonth" to expM,
                "flowMonth" to flowM,
                "salaryPredAmount" to (predictedSalary?.amount ?: 0L),
                "salaryPredDate" to predictedSalary?.nextDate,
                "horizon" to horizon,
                "conservatism" to "%.2f".format(com.finora.app.core.compat.Locale.US, conservatism),
                "projected30" to p30,
                "projected6m" to p180,
                "projected1y" to p365,
                "projectedLow90" to low90,
                "projectionBlocked" to projectionBlocked,
                "projectionMissingCount" to projectionSetup.missingIncomeRuleIds.size,
                "runwayFromForecast" to runwayFromForecast,
                "analyticalRunway" to analyticalRunway,
                "runwayDays" to runwayDays,
                "runwayCapped" to isRunwayCapped,
                "payday" to payday,
                "nextPaydayDate" to nextPaydayDate,
                "daysUntilPayday" to daysUntilPayday,
                "recurringUntilPayday" to recurringUntilPayday,
                "overshoot" to overshoot,
                "buffer" to margin,
                "rawDailyLimit" to rawDailyLimit,
                "todayExpense" to todayExp,
                "dailyDisposable" to dailyDisp,
                "monthlyMargin" to margin,
                "healthScore" to health.value,
                "liquidityRatio" to "%.4f".format(com.finora.app.core.compat.Locale.US, liqRatio),
                "burnRateDaily" to (exp30 / 30L),
                "insightCount" to computedInsights.size
            )
        )
        FinanceDebugLogger.logForecastPoints(
            scope = "assistant.forecastH",
            points = forecast?.points ?: emptyList(),
            lowestPointDate = forecast?.lowestPointDate,
            isNegative = forecast?.isNegativeProjected ?: false,
            divergencePercent = forecast?.divergencePercent ?: 0.0
        )

        AssistantUiState(
            insights = computedInsights,
            anchors = computedAnchors,
            spendingDistribution = spendingDist,
            dailySpendingTrend = dailyTrend,
            currentNetWorth = worth,
            projectedNetWorth30d = p30,
            projectedNetWorth6m = p180,
            projectedLowestPoint90d = low90,
            netWorthTrend = trendPoints.toList(),
            monthlyDisposableIncome = margin,
            dailyDisposableIncome = dailyDisp,
            treasuryMargin = margin,
            netFlowMonth = flowM,
            isNetFlowMonthSafe = isSafe,
            netFlow30d = flow30,
            isNetFlow30dSafe = flow30 >= 0L || worth > kotlin.math.abs(flow30) * 4,
            savingsMomentum = (if (inc30 > 0L) flow30.toDouble() / inc30.toDouble() else if (exp30 == 0L) 1.0 else 0.0).toFloat().coerceIn(0f, 1.5f),
            savingsRate30d = if (inc30 > 0L) flow30.toDouble() / inc30.toDouble() else 0.0,
            avgSavingsRate = run { val tx90 = txs.filter { it.occurredAt >= ninetyDaysAgo }; val inc90 = tx90.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }; val flow90 = tx90.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }; if (inc90 > 0L) flow90.toDouble() / inc90.toDouble() else 0.0 },
            burnRateMonthly = spending.burnRateMonthly,
            burnRateDaily = spending.burnRateDaily,
            cashRunwayDays = cashRunwayDays,
            isRunwayCapped = isRunwayCapped,
            stabilityScore = health.value,
            liquidityRatio = liqRatio,
            diversificationScore = divScore,
            projection1y = p365,
            projectionSetupBlocked = projectionBlocked,
            projectionSetupMissingCount = projectionSetup.missingIncomeRuleIds.size,
            daysUntilPayday = daysUntilPayday.toInt(),
            recurringUntilPayday = recurringUntilPayday,
            budgetOvershoot = overshoot,
            budgetPressureCount = budgetPressureCount,
            emergencyFundTarget = emergencyFundTarget,
            emergencyFundGap = emergencyFundGap,
            topExpenseCategoryName = topExpenseCategory?.categoryName ?: "N/A",
            topExpenseCategoryAmount = topExpenseCategory?.amount ?: 0L,
            topExpenseCategoryShare = ((topExpenseCategory?.percentage ?: 0f) * 100f).roundToInt(),
            healthScore = health,
            goals = goalsWithEta,
            pathways = pathwayResults,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    // 2. Final UI Flow (Instant Tab Switching)
    val uiState: StateFlow<AssistantUiState> = combine(
        calculatedData,
        _selectedMode,
        _chatHistory,
        _isProcessing,
        combine(aiConsent, _showAiConsentDialog) { consent, dialog -> consent to dialog }
    ) { data, mode, chat, proc, (consent, dialog) ->
        data.copy(
            selectedMode = mode,
            chatHistory = chat,
            isProcessing = proc,
            isAssistantAvailable = assistantAvailable,
            aiConsentGiven = consent,
            showAiConsentDialog = dialog
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantUiState(isLoading = true))

    /** User accepted sending financial context to the AI; sends the message that was waiting, if any. */
    fun acceptAiConsent() {
        viewModelScope.launch {
            preferenceManager.setAiConsentAccepted(true)
            _showAiConsentDialog.value = false
            pendingMessageAfterConsent?.let { pending ->
                pendingMessageAfterConsent = null
                onSendMessage(pending)
            }
        }
    }

    fun declineAiConsent() {
        pendingMessageAfterConsent = null
        _showAiConsentDialog.value = false
    }

    /** Lets the user withdraw consent later (e.g. from settings). */
    fun revokeAiConsent() {
        viewModelScope.launch { preferenceManager.setAiConsentAccepted(false) }
    }

    fun onModeSelected(m: AssistantMode) { _selectedMode.value = m }
    fun onAnchorClicked(a: InsightAnchor) {
        _selectedMode.value = AssistantMode.ANALYSE
        onSendMessage(if (a.type == AnchorType.PEAK) "Pourquoi cette hausse du ${a.formattedDate} ?" else "Pourquoi cette baisse du ${a.formattedDate} ?")
    }
    fun onSendMessage(t: String) {
        if (t.isBlank()) return
        if (!assistantAvailable) {
            _chatHistory.update { it + Message(t, true) + Message(com.finora.app.core.ai.AssistantMessages.UNAVAILABLE, false) }
            return
        }
        viewModelScope.launch {
            // Consent gate: no financial data leaves the device before explicit agreement.
            if (!preferenceManager.aiConsentAccepted.first()) {
                pendingMessageAfterConsent = t
                _showAiConsentDialog.value = true
                return@launch
            }
            _chatHistory.update { it + Message(t, true) }
            _isProcessing.value = true
            val assistantMessageId = currentTimeMillis() + 1
            _chatHistory.update { it + Message("", false, timestamp = assistantMessageId) }
            try {
                geminiService.generateStreamingResponse(t, buildFinancialContext(uiState.value)).collect { chunk ->
                    _chatHistory.update { h -> h.map { if (it.timestamp == assistantMessageId) it.copy(text = it.text + chunk) else it } }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = (e as? com.finora.app.core.ai.AssistantException)?.userMessage
                    ?: com.finora.app.core.ai.AssistantMessages.GENERIC
                _chatHistory.update { h ->
                    h.map {
                        if (it.timestamp == assistantMessageId) {
                            // Keep any partial answer, then append the short French error.
                            it.copy(text = if (it.text.isBlank()) message else it.text + "\n\n" + message)
                        } else it
                    }
                }
            } finally {
                _isProcessing.value = false
            }
        }
    }

    private fun buildFinancialContext(s: AssistantUiState): String = buildString {
        appendLine("PATRIMOINE NET: ${s.currentNetWorth.formatFcfa()}")
        appendLine("SCORE SANTÉ: ${s.healthScore?.value ?: s.stabilityScore}/100")
        appendLine("MARGE TRÉSORERIE: ${s.treasuryMargin.formatFcfa()}")
        appendLine("DÉPENSABLE/JOUR: ${s.dailyDisposableIncome.formatFcfa()}")
        appendLine("PROJECTION 30J: ${s.projectedNetWorth30d.formatFcfa()}")
        if (s.insights.isNotEmpty()) s.insights.forEach { ins -> appendLine("- ${ins.title}: ${ins.action}") }
    }

    fun onApplyInsight(i: Insight) {
        viewModelScope.launch {
            val dest = when {
                i.reasonCode == "NEW_RECURRING_CHARGE_PATTERN" -> InsightDestination.RECURRING_RULES
                // Advice about a debt opens the debts, not the list of operations.
                i.reasonCode.startsWith("DEBT_") || i.reasonCode == "CREDITOR_OVERDUE" -> InsightDestination.DEBTS
                i.reasonCode.contains("BUDGET") || i.reasonCode == "DISCRETIONARY_GROWTH_OVER_INCOME" || i.reasonCode == "SAVINGS_RATE_BELOW_TARGET" -> InsightDestination.BUDGETS
                else -> InsightDestination.TRANSACTIONS
            }
            _event.emit(AssistantEvent(dest))
        }
    }
    fun onDismissInsight(i: Insight) { viewModelScope.launch { preferenceManager.dismissInsight(i.id) } }
    fun actionLabelFor(i: Insight): String = when {
        i.reasonCode == "NEW_RECURRING_CHARGE_PATTERN" -> "Voir les paiements récurrents"
        i.reasonCode.startsWith("DEBT_") || i.reasonCode == "CREDITOR_OVERDUE" -> "Voir les dettes"
        i.reasonCode == "SAVINGS_RATE_BELOW_TARGET" || i.reasonCode == "DISCRETIONARY_GROWTH_OVER_INCOME" -> "Voir les budgets"
        else -> "Voir les opérations"
    }
}

private val DAY_MONTH_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", com.finora.app.core.compat.Locale.FRENCH)
