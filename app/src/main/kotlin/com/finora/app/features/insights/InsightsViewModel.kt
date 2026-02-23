package com.finora.app.features.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finora.app.data.local.datastore.PreferenceManager
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.InsightConfig
import com.finora.app.domain.usecase.insight.Insight
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class InsightsUiState(
    val insights: List<Insight> = emptyList(),
    val currentNetWorth: Long = 0L,
    val projectedNetWorth30d: Long = 0L,
    val netWorthTrend: List<Long> = emptyList(),
    val netWorthChangePercent: Double = 0.0,
    val savingsRate30d: Double = 0.0,
    val avgSavingsRate: Double = 0.0
)

enum class InsightDestination {
    TRANSACTIONS,
    BUDGETS,
    RECURRING_RULES,
    GOALS,
    FORECAST
}

data class InsightsEvent(val destination: InsightDestination)

private data class InsightActionPlan(
    val buttonLabel: String,
    val destination: InsightDestination
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val preferenceManager: PreferenceManager,
    private val generateInsightsUseCase: GenerateInsightsUseCase,
    private val computeForecastUseCase: com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
) : ViewModel() {

    private val _appliedInsightIds = MutableStateFlow<Set<String>>(emptySet())
    private val _event = MutableSharedFlow<InsightsEvent>()
    val event: SharedFlow<InsightsEvent> = _event.asSharedFlow()

    private val insightConfigFlow = combine(
        preferenceManager.anomalySensitivity,
        preferenceManager.discretionaryCategoryIds,
        preferenceManager.insightAnomalyRulesEnabled,
        preferenceManager.insightLifestyleInflationEnabled,
        preferenceManager.insightGhostSubscriptionEnabled
    ) { anomalySensitivity, discretionaryCategoryIds, anomalyRulesEnabled, lifestyleInflationEnabled, ghostSubscriptionEnabled ->
        InsightConfig(
            anomalySensitivity = anomalySensitivity,
            discretionaryCategoryIds = discretionaryCategoryIds,
            anomalyRulesEnabled = anomalyRulesEnabled,
            lifestyleInflationEnabled = lifestyleInflationEnabled,
            ghostSubscriptionEnabled = ghostSubscriptionEnabled
        )
    }

    val uiState: StateFlow<InsightsUiState> = combine(
        transactionRepository.getAllTransactions(),
        categoryRepository.getAllCategories(),
        recurringRuleRepository.getAllRecurringRules(),
        insightConfigFlow,
        _appliedInsightIds
    ) { transactions, categories, recurringRules, insightConfig, appliedInsightIds ->
        val now = Instant.now()
        val thirtyDaysAgo = now.minusSeconds(30L * 24 * 3600)
        val sixtyDaysAgo = now.minusSeconds(60L * 24 * 3600)

        val recent = transactions.filter { Instant.ofEpochMilli(it.occurredAt).isAfter(thirtyDaysAgo) }
        val prior = transactions.filter {
            val t = Instant.ofEpochMilli(it.occurredAt)
            t.isAfter(sixtyDaysAgo) && !t.isAfter(thirtyDaysAgo)
        }

        val currentNetWorth = transactions.sumOf {
            if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }
        val recentBalance = recent.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        val priorBalance = prior.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        val changePercent = if (priorBalance != 0L) ((recentBalance - priorBalance).toDouble() / kotlin.math.abs(priorBalance).toDouble()) * 100.0 else 0.0

        val income30 = recent.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense30 = recent.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val savingsRate = if (income30 > 0L) ((income30 - expense30).toDouble() / income30.toDouble()) * 100.0 else 0.0

        val rollingSavingsRates = (0 until 6).mapNotNull { idx ->
            val end = now.minusSeconds((idx * 30L * 24 * 3600))
            val start = end.minusSeconds(30L * 24 * 3600)
            val window = transactions.filter { tx ->
                val t = Instant.ofEpochMilli(tx.occurredAt)
                !t.isBefore(start) && t.isBefore(end)
            }
            val income = window.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
            val expense = window.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
            if (income > 0L) ((income - expense).toDouble() / income.toDouble()) * 100.0 else null
        }
        val averageSavingsRate = if (rollingSavingsRates.isEmpty()) savingsRate else rollingSavingsRates.average()

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val netWorthTrend = (29 downTo 0).map { daysBack ->
            val dayEndExclusive = today.minusDays(daysBack.toLong()).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            transactions.filter { it.occurredAt < dayEndExclusive }
                .sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
        }
        
        // Use proper forecast logic instead of linear extrapolation
        val forecastResult = computeForecastUseCase(
            currentBalance = currentNetWorth,
            recentTransactions = transactions,
            recurringRules = recurringRules,
            horizonDays = 30
        )
        val projectedNetWorth30d = forecastResult.points.lastOrNull()?.projectedBalance ?: currentNetWorth

        val generatedInsights = generateInsightsUseCase.invokeSync(
            transactions = transactions,
            categoriesById = categories.associateBy { it.id },
            config = insightConfig
        )

        InsightsUiState(
            insights = generatedInsights.filterNot { it.id in appliedInsightIds },
            currentNetWorth = currentNetWorth,
            projectedNetWorth30d = projectedNetWorth30d,
            netWorthTrend = netWorthTrend,
            netWorthChangePercent = changePercent,
            savingsRate30d = savingsRate,
            avgSavingsRate = averageSavingsRate
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InsightsUiState()
    )

    fun actionLabelFor(insight: Insight): String = resolveAction(insight).buttonLabel

    fun onApplyInsight(insight: Insight) {
        if (insight.id in _appliedInsightIds.value) return
        val action = resolveAction(insight)
        _appliedInsightIds.update { it + insight.id }
        viewModelScope.launch {
            _event.emit(InsightsEvent(destination = action.destination))
        }
    }

    private fun resolveAction(insight: Insight): InsightActionPlan {
        return when (insight.reasonCode) {
            "BALANCE_BELOW_ZERO" -> InsightActionPlan(
                buttonLabel = "Corriger",
                destination = InsightDestination.TRANSACTIONS
            )
            "EXPENSES_OVER_INCOME_30D" -> InsightActionPlan(
                buttonLabel = "Budgets",
                destination = InsightDestination.BUDGETS
            )
            "SAVINGS_RATE_BELOW_TARGET" -> InsightActionPlan(
                buttonLabel = "Budgets",
                destination = InsightDestination.BUDGETS
            )
            "NO_INCOME_30D" -> InsightActionPlan(
                buttonLabel = "Ajouter revenu",
                destination = InsightDestination.TRANSACTIONS
            )
            "LARGE_SINGLE_EXPENSE" -> InsightActionPlan(
                buttonLabel = "Vérifier",
                destination = InsightDestination.TRANSACTIONS
            )
            "DISCRETIONARY_GROWTH_OVER_INCOME" -> InsightActionPlan(
                buttonLabel = "Budgets",
                destination = InsightDestination.BUDGETS
            )
            "WEEKEND_OUTLIER_HIGH_SPEND", "LATE_NIGHT_OUTLIER_HIGH_SPEND" -> InsightActionPlan(
                buttonLabel = "Contrôler",
                destination = InsightDestination.TRANSACTIONS
            )
            "NEW_RECURRING_CHARGE_PATTERN" -> InsightActionPlan(
                buttonLabel = "Abonnements",
                destination = InsightDestination.RECURRING_RULES
            )
            "SAVINGS_RATE_HEALTHY" -> InsightActionPlan(
                buttonLabel = "Objectifs",
                destination = InsightDestination.GOALS
            )
            else -> InsightActionPlan(
                buttonLabel = "Projection",
                destination = InsightDestination.FORECAST
            )
        }
    }
}
