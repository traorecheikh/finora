package com.finora.app.features.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.core.ai.GeminiService
import com.finora.app.core.ai.SimulationResult
import com.finora.app.core.ai.CoreIdentityEngine
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.core.util.formatFcfa
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.*
import com.finora.app.domain.repository.*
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
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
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

data class Message(val text: String, val isFromUser: Boolean, val timestamp: Long = System.currentTimeMillis())
enum class AssistantMode { ANALYSE, PATRIMOINE }
enum class AnchorType { PEAK, VALLEY }
data class InsightAnchor(val dayIndex: Int, val label: String, val type: AnchorType, val amountChange: Long, val formattedDate: String)
data class CategorySpend(val categoryName: String, val amount: Long, val color: Color, val percentage: Float)
data class DailySpend(val day: String, val amount: Long)

enum class InsightDestination { TRANSACTIONS, BUDGETS, RECURRING_RULES, GOALS, FORECAST }
data class AssistantEvent(val destination: InsightDestination)
data class InsightActionPlan(val buttonLabel: String, val destination: InsightDestination)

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
    val cashRunwayDays: Int = 0,
    val isRunwayCapped: Boolean = false,
    val stabilityScore: Int = 0,
    val healthScore: HealthScore? = null,
    val goals: List<GoalWithEta> = emptyList(),
    val chatHistory: List<Message> = emptyList(),
    val isProcessing: Boolean = false
)

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val goalRepository: GoalRepository,
    private val simulationRepository: SimulationRepository,
    private val preferenceManager: PreferenceManager,
    private val generateInsightsUseCase: GenerateInsightsUseCase,
    private val computeForecastUseCase: com.finora.app.domain.usecase.forecast.ComputeForecastUseCase,
    private val computeHealthScoreUseCase: ComputeHealthScoreUseCase,
    private val coreIdentityEngine: CoreIdentityEngine,
    private val geminiService: GeminiService
) : ViewModel() {

    private val _chatHistory = MutableStateFlow(listOf(Message("Bonjour ! Je suis ton mentor Finora.", false)))
    private val _isProcessing = MutableStateFlow(false)
    private val _aiInsights = MutableStateFlow<List<Insight>>(emptyList())
    private val _selectedMode = MutableStateFlow(AssistantMode.ANALYSE)
    private val _momentum = MutableStateFlow(1f)
    private val _event = MutableSharedFlow<AssistantEvent>()
    val event: SharedFlow<AssistantEvent> = _event.asSharedFlow()

    init {
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                transactionRepository.getAllTransactions().onStart { emit(emptyList()) },
                recurringRuleRepository.getAllRecurringRules().onStart { emit(emptyList()) },
                goalRepository.getAllGoals().onStart { emit(emptyList()) }
            ) { txs, rules, goals ->
                val fingerprint = "${txs.size}|${txs.sumOf { it.id }}|${rules.size}|${goals.size}"
                if (!simulationRepository.isCacheValid(fingerprint)) {
                    val balance = txs.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
                    _momentum.value = coreIdentityEngine.getSavingsMomentum()
                    if (goals.isNotEmpty()) {
                        simulationRepository.storeResult(coreIdentityEngine.simulateOptimalPath(balance, goals), fingerprint)
                    }
                }
            }.collect()
        }
    }

    val uiState: StateFlow<AssistantUiState> = combine(
        transactionRepository.getAllTransactions().onStart { emit(emptyList()) },
        budgetRepository.getAllBudgets().onStart { emit(emptyList()) },
        categoryRepository.getAllCategories().onStart { emit(emptyList()) },
        recurringRuleRepository.getAllRecurringRules().onStart { emit(emptyList()) },
        goalRepository.getAllGoals().onStart { emit(emptyList()) },
        preferenceManager.dismissedInsightKeys.onStart { emit(emptySet()) },
        _aiInsights, _chatHistory, _isProcessing, _selectedMode, _momentum,
        simulationRepository.latestResult.onStart { emit(null) },
        preferenceManager.paydayDay.onStart { emit(1) }
    ) { args ->
        val txs = args[0] as List<Transaction>; val budgets = args[1] as List<Budget>; val cats = args[2] as List<Category>
        val rules = args[3] as List<RecurringRule>; val goals = args[4] as List<Goal>
        val dismissed = args[5] as Set<String>; val aiIn = args[6] as List<Insight>
        val chat = args[7] as List<Message>; val proc = args[8] as Boolean; val mode = args[9] as AssistantMode
        val mom = args[10] as Float; val sim = args[11] as SimulationResult?
        val payday = (args[12] as Int).coerceIn(1, 28)

        if (txs.isEmpty()) return@combine AssistantUiState(chatHistory = chat, isProcessing = proc, selectedMode = mode)

        val now = LocalDate.now(); val zoneId = ZoneId.systemDefault()
        val worth = txs.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        val monthStart = now.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val thirtyDaysAgo = now.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val txM = txs.filter { it.occurredAt >= monthStart }
        val tx30 = txs.filter { it.occurredAt >= thirtyDaysAgo }
        
        val incM = txM.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expM = txM.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val inc30 = tx30.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val exp30 = tx30.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

        val flowM = incM - expM; val flow30 = inc30 - exp30
        val isSafe = flow30 >= 0L || worth > abs(flow30) * 4
        
        val forecast = computeForecastUseCase(worth, txs, rules, 90)
        val low90 = forecast.points.minOfOrNull { it.projectedBalance } ?: worth
        val p30 = forecast.points.getOrNull(30)?.projectedBalance ?: worth

        // All goals are WEALTH_PATHWAY — no external monthly reserve needed
        val paydayStartDate = if (now.dayOfMonth >= payday) now.withDayOfMonth(payday) else now.minusMonths(1).withDayOfMonth(payday)
        val paydayStartMs = paydayStartDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val budgetStatuses = budgets.map { b ->
            val start = if (b.period == BudgetPeriod.WEEKLY) now.minusDays(now.dayOfWeek.value - 1L).atStartOfDay(zoneId).toInstant().toEpochMilli() else paydayStartMs
            val spent = txs.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= start && (b.scope == BudgetScope.GLOBAL || it.categoryId == b.categoryId) }.sumOf { it.amountPositive }
            BudgetStatus(b, spent)
        }
        val overshoot = budgetStatuses.sumOf { (it.spent - it.effectiveLimit).coerceAtLeast(0L) }

        val confRes = (low90.coerceAtLeast(0L) * 0.1).toLong()
        val margin = if (worth > 0 && isSafe) (low90 - overshoot - confRes).coerceAtLeast((worth * 0.15).toLong()) else 0L
        val disp = (worth - confRes).coerceAtLeast(0L)

        val health = computeHealthScoreUseCase(txs, budgetStatuses, 365.0, worth, null)
        val catMap = cats.associateBy { it.id }
        
        val spendingDist = if (exp30 > 0) {
            tx30.filter { it.type == TransactionType.EXPENSE }.groupBy { it.categoryId }.map { (id, list) ->
                val amt = list.sumOf { it.amountPositive }
                CategorySpend(catMap[id]?.name ?: "Autre", amt, catMap[id]?.color?.let { Color(it) } ?: FinoraBlue, amt.toFloat() / exp30.toFloat())
            }.sortedByDescending { it.amount }.take(5)
        } else emptyList()

        val dailyTrend = (13 downTo 0).map { d ->
            val dt = now.minusDays(d.toLong()); val s = dt.atStartOfDay(zoneId).toInstant().toEpochMilli(); val e = dt.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            DailySpend(dt.format(DateTimeFormatter.ofPattern("dd/MM")), txs.filter { it.type == TransactionType.EXPENSE && it.occurredAt in s until e }.sumOf { it.amountPositive })
        }

        // Fast O(N) Net Worth Trend
        val trendPoints = LongArray(30)
        val thirtyDaysAgoStart = now.minusDays(29).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dailyNet = LongArray(30)
        txs.forEach { tx ->
            if (tx.occurredAt >= thirtyDaysAgoStart) {
                val txDate = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
                val daysAgo = java.time.temporal.ChronoUnit.DAYS.between(txDate, now).toInt()
                if (daysAgo in 0..29) {
                    dailyNet[29 - daysAgo] += if (tx.type == TransactionType.INCOME) tx.amountPositive else -tx.amountPositive
                }
            }
        }
        var currentW = worth
        for (i in 29 downTo 0) {
            trendPoints[i] = currentW
            currentW -= dailyNet[i]
        }

        AssistantUiState(
            selectedMode = mode,
            insights = (generateInsightsUseCase.invokeSync(txs, catMap, InsightConfig()) + aiIn).filterNot { it.id in dismissed }.take(3),
            spendingDistribution = spendingDist,
            dailySpendingTrend = dailyTrend,
            savingsMomentum = mom,
            simulationResult = sim,
            currentNetWorth = worth,
            projectedNetWorth30d = p30,
            projectedLowestPoint90d = low90,
            netWorthTrend = trendPoints.toList(),
            monthlyDisposableIncome = disp,
            dailyDisposableIncome = disp / 30L,
            treasuryMargin = margin,
            netFlowMonth = flowM,
            isNetFlowMonthSafe = isSafe,
            savingsRate30d = if (inc30 > 0L) flow30.toDouble() / inc30.toDouble() else 0.0,
            burnRateMonthly = exp30,
            cashRunwayDays = if (exp30 > 0L) (worth.toDouble() / (exp30.toDouble() / 30)).toInt().coerceIn(0, 365) else 365,
            stabilityScore = health.value,
            healthScore = health,
            goals = goals.map { g ->
                val effectiveGoal = g.copy(currentAmount = worth, isCompleted = worth >= g.targetAmount)
                if (effectiveGoal.isCompleted) {
                    GoalWithEta(effectiveGoal, 0.0, "Fortune validée ✨", false)
                } else {
                    val goalSim = sim?.goalResults?.find { it.goalId == g.id }
                    val dateLabel = goalSim?.estimatedDateLabel ?: "Calcul en cours..."
                    val deadlineDate = g.deadline?.let { dl ->
                        Instant.ofEpochMilli(dl).atZone(zoneId).toLocalDate()
                    }
                    val deadlineLabel = deadlineDate?.let { dl ->
                        if (dl.isBefore(now)) {
                            "⚠ Échéance dépassée le ${dl.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
                        } else {
                            "Échéance: ${dl.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
                        }
                    } ?: ""
                    val actionableLine = goalSim?.let { gs ->
                        if (gs.monthlySavingsDelta > 0L) {
                            "⚠ Trajectoire insuffisante. Augmentez votre épargne de ${gs.monthlySavingsDelta.formatFcfa()}/mois pour tenir l'échéance."
                        } else if (gs.confidenceScore > 0.7f && deadlineDate != null && !deadlineDate.isBefore(now)) {
                            "Trajectoire optimale maintenue."
                        } else null
                    } ?: ""
                    val isDelayed = if (g.deadline != null) {
                        val dl = deadlineDate!!
                        dl.isBefore(now) ||
                            (parseSimulatedDate(goalSim?.estimatedDateLabel ?: "")?.isAfter(dl) ?: false) ||
                            ((goalSim?.confidenceScore ?: 0f) < 0.7f)
                    } else {
                        (goalSim?.confidenceScore ?: 0f) < 0.5f
                    }
                    GoalWithEta(effectiveGoal, null, listOf(dateLabel, deadlineLabel, actionableLine).filter { it.isNotBlank() }.joinToString("\n"), isDelayed)
                }
            },
            chatHistory = chat,
            isProcessing = proc
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantUiState())

    fun onModeSelected(m: AssistantMode) { _selectedMode.value = m }
    fun onAnchorClicked(a: InsightAnchor) {
        _selectedMode.value = AssistantMode.ANALYSE
        onSendMessage(if (a.type == AnchorType.PEAK) "Explique cette hausse du ${a.formattedDate}" else "Pourquoi cette baisse du ${a.formattedDate} ?")
    }
    fun onSendMessage(t: String) {
        if (t.isBlank()) return
        viewModelScope.launch {
            _chatHistory.update { it + Message(t, true) }
            _isProcessing.value = true
            val assistantMessageId = System.currentTimeMillis() + 1
            _chatHistory.update { it + Message("", false, timestamp = assistantMessageId) }
            try {
                geminiService.generateStreamingResponse(t, buildFinancialContext(uiState.value)).collect { chunk ->
                    _chatHistory.update { h -> h.map { if (it.timestamp == assistantMessageId) it.copy(text = it.text + chunk) else it } }
                }
            } catch (e: Exception) {
                _chatHistory.update { h ->
                    h.map { if (it.timestamp == assistantMessageId) it.copy(text = "Désolé, une erreur s'est produite. Réessaie dans un moment.") else it }
                }
            } finally {
                _isProcessing.value = false
            }
        }
    }

    private fun parseSimulatedDate(label: String): java.time.LocalDate? {
        val months = mapOf(
            "janvier" to 1, "février" to 2, "mars" to 3, "avril" to 4,
            "mai" to 5, "juin" to 6, "juillet" to 7, "août" to 8,
            "septembre" to 9, "octobre" to 10, "novembre" to 11, "décembre" to 12
        )
        val parts = label.lowercase().trim().split(" ")
        if (parts.size < 2) return null
        val month = months[parts[0]] ?: return null
        val year = parts[1].toIntOrNull() ?: return null
        return java.time.LocalDate.of(year, month, 1)
    }

    private fun buildFinancialContext(s: AssistantUiState): String = buildString {
        appendLine("PATRIMOINE NET: ${s.currentNetWorth.formatFcfa()}")
        appendLine("SCORE SANTÉ: ${s.healthScore?.value ?: s.stabilityScore}/100 (tendance: ${s.healthScore?.trend})")
        appendLine("TAUX D'ÉPARGNE 30J: ${"%.1f".format(s.savingsRate30d * 100)}%")
        appendLine("FLUX MENSUEL: ${s.netFlowMonth.formatFcfa()}")
        appendLine("BRÛLURE MENSUELLE: ${s.burnRateMonthly.formatFcfa()}")
        appendLine("RUNWAY: ${s.cashRunwayDays}j")
        appendLine("MARGE TRÉSORERIE: ${s.treasuryMargin.formatFcfa()}")
        appendLine("DÉPENSABLE/JOUR: ${s.dailyDisposableIncome.formatFcfa()}")
        appendLine("PROJECTION 30J: ${s.projectedNetWorth30d.formatFcfa()}")
        appendLine("POINT BAS 90J: ${s.projectedLowestPoint90d.formatFcfa()}")
        if (s.spendingDistribution.isNotEmpty()) {
            appendLine("TOP CATÉGORIES (30j):")
            s.spendingDistribution.take(3).forEach { cat ->
                appendLine("  - ${cat.categoryName}: ${cat.amount.formatFcfa()} (${"%.0f".format(cat.percentage * 100)}%)")
            }
        }
        if (s.insights.isNotEmpty()) {
            appendLine("ALERTES ACTIVES:")
            s.insights.forEach { ins -> appendLine("  - [${ins.urgency}] ${ins.title}: ${ins.action}") }
        }
        if (s.goals.isNotEmpty()) {
            appendLine("OBJECTIFS PATRIMOINE:")
            s.goals.forEach { g -> appendLine("  - ${g.goal.name}: cible ${g.goal.targetAmount.formatFcfa()}, statut \"${g.statusLabel}\"") }
        }
    }

    fun onApplyInsight(i: Insight) {
        viewModelScope.launch {
            val dest = when {
                i.reasonCode == "NEW_RECURRING_CHARGE_PATTERN" -> InsightDestination.RECURRING_RULES
                i.reasonCode.contains("BUDGET") || i.reasonCode == "DISCRETIONARY_GROWTH_OVER_INCOME" || i.reasonCode == "SAVINGS_RATE_BELOW_TARGET" -> InsightDestination.BUDGETS
                else -> InsightDestination.TRANSACTIONS
            }
            _event.emit(AssistantEvent(dest))
        }
    }
    fun onDismissInsight(i: Insight) { viewModelScope.launch { preferenceManager.dismissInsight(i.id) } }
    fun actionLabelFor(i: Insight): String = when {
        i.reasonCode == "NEW_RECURRING_CHARGE_PATTERN" -> "Gérer abonnements"
        i.reasonCode == "SAVINGS_RATE_BELOW_TARGET" || i.reasonCode == "DISCRETIONARY_GROWTH_OVER_INCOME" -> "Voir budgets"
        i.kind == "positive" -> "Voir transactions"
        else -> "Voir transactions"
    }
}
