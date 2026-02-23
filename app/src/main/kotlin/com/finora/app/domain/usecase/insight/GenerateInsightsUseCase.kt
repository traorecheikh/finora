package com.finora.app.domain.usecase.insight

import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

data class Insight(
    val id: String,
    val kind: String,
    val title: String,
    val action: String,
    val expectedImpact: Long,
    val confidence: Double,
    val urgency: String,
    val reasonCode: String = ""
)

data class InsightConfig(
    val anomalySensitivity: AnomalySensitivity = AnomalySensitivity.BALANCED,
    val discretionaryCategoryIds: Set<Long>? = null,
    val anomalyRulesEnabled: Boolean = true,
    val lifestyleInflationEnabled: Boolean = true,
    val ghostSubscriptionEnabled: Boolean = true
)

class GenerateInsightsUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository
) {
    operator fun invoke(): Flow<List<Insight>> {
        return combine(
            transactionRepository.getAllTransactions(),
            categoryRepository.getAllCategories()
        ) { transactions, categories ->
            invokeSync(
                transactions = transactions,
                categoriesById = categories.associateBy { it.id },
                config = InsightConfig()
            )
        }
    }

    fun invokeSync(
        transactions: List<Transaction>,
        categoriesById: Map<Long, Category> = emptyMap(),
        config: InsightConfig = InsightConfig()
    ): List<Insight> {
        val insights = mutableListOf<Insight>()
        val now = Instant.now()
        val thirtyDaysAgo = now.minusSeconds(30L * 24 * 3600)
        val thirtyDaysAgoMs = thirtyDaysAgo.toEpochMilli()
        val sixtyDaysAgoMs = now.minusSeconds(60L * 24 * 3600).toEpochMilli()
        val ninetyDaysAgoMs = now.minusSeconds(90L * 24 * 3600).toEpochMilli()
        val oneTwentyDaysAgoMs = now.minusSeconds(120L * 24 * 3600).toEpochMilli()
        val zoneId = ZoneId.systemDefault()

        val recent = transactions.filter {
            Instant.ofEpochMilli(it.occurredAt).isAfter(thirtyDaysAgo)
        }

        val income30 = recent.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense30 = recent.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val balance = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive } -
                transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }

        // Rule 1: Negative balance
        if (balance < 0L) {
            insights += Insight(
                id = "negative_balance",
                kind = "alert",
                title = "Solde négatif détecté",
                action = "Votre solde est négatif. Réduisez vos dépenses ou ajoutez un revenu.",
                expectedImpact = kotlin.math.abs(balance),
                confidence = 1.0,
                urgency = "critique",
                reasonCode = "BALANCE_BELOW_ZERO"
            )
        }

        // Rule 2: Expenses exceed income over 30 days
        if (income30 > 0 && expense30 > income30) {
            insights += Insight(
                id = "expenses_exceed_income",
                kind = "warning",
                title = "Dépenses supérieures aux revenus",
                action = "Ce mois-ci, vos dépenses (${expense30.formatFcfa()}) dépassent vos revenus (${income30.formatFcfa()}).",
                expectedImpact = expense30 - income30,
                confidence = 0.95,
                urgency = "élevée",
                reasonCode = "EXPENSES_OVER_INCOME_30D"
            )
        }

        // Rule 3: Low savings rate
        if (income30 > 0L) {
            val savingsRate = (income30 - expense30).toDouble() / income30.toDouble()
            if (savingsRate in 0.0..0.10) {
                val targetSavings = (income30 * 20L) / 100L
                val currentSavings = (income30 - expense30).coerceAtLeast(0L)
                insights += Insight(
                    id = "low_savings_rate",
                    kind = "tip",
                    title = "Taux d'épargne faible",
                    action = "Votre taux d'épargne est de ${"%.1f".format(savingsRate * 100)}%. Visez au moins 20%.",
                    expectedImpact = (targetSavings - currentSavings).coerceAtLeast(0L),
                    confidence = 0.9,
                    urgency = "modérée",
                    reasonCode = "SAVINGS_RATE_BELOW_TARGET"
                )
            }
        }

        // Rule 4: No income in the last 30 days
        if (income30 == 0L && transactions.isNotEmpty()) {
            insights += Insight(
                id = "no_recent_income",
                kind = "alert",
                title = "Aucun revenu récent",
                action = "Aucun revenu enregistré au cours des 30 derniers jours. Vérifiez vos sources de revenus.",
                expectedImpact = 0L,
                confidence = 0.85,
                urgency = "élevée",
                reasonCode = "NO_INCOME_30D"
            )
        }

        // Rule 5: Large single expense (> 30% of monthly income)
        if (income30 > 0L) {
            val largeExpense = recent
                .filter { it.type == TransactionType.EXPENSE }
                .maxByOrNull { it.amountPositive }
            if (largeExpense != null && largeExpense.amountPositive > (income30 * 30L) / 100L) {
                insights += Insight(
                    id = "large_single_expense",
                    kind = "info",
                    title = "Dépense importante détectée",
                    action = "Une dépense de ${largeExpense.amountPositive.formatFcfa()} représente plus de 30% de vos revenus mensuels.",
                    expectedImpact = largeExpense.amountPositive,
                    confidence = 0.8,
                    urgency = "faible",
                    reasonCode = "LARGE_SINGLE_EXPENSE"
                )
            }
        }

        // Rule 6: Positive — good savings rate
        if (income30 > 0L && expense30 < (income30 * 70L) / 100L) {
            insights += Insight(
                id = "good_savings",
                kind = "positive",
                title = "Bonne maîtrise des dépenses",
                action = "Vous épargnez ${"%.1f".format(((income30 - expense30).toDouble() / income30.toDouble()) * 100)}% de vos revenus ce mois. Continuez ainsi !",
                expectedImpact = income30 - expense30,
                confidence = 0.9,
                urgency = "aucune",
                reasonCode = "SAVINGS_RATE_HEALTHY"
            )
        }

        // Rule 7: Lifestyle inflation monitor (discretionary growth > income growth)
        val prior30 = transactions.filter {
            val timestamp = it.occurredAt
            timestamp in sixtyDaysAgoMs until thirtyDaysAgo.toEpochMilli()
        }
        val priorIncome = prior30.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val recentDiscretionary = recent
            .filter {
                it.type == TransactionType.EXPENSE &&
                    isDiscretionary(it, categoriesById, config.discretionaryCategoryIds)
            }
            .sumOf { it.amountPositive }
        val priorDiscretionary = prior30
            .filter {
                it.type == TransactionType.EXPENSE &&
                    isDiscretionary(it, categoriesById, config.discretionaryCategoryIds)
            }
            .sumOf { it.amountPositive }

        if (config.lifestyleInflationEnabled && priorIncome > 0L && priorDiscretionary > 0L && income30 > priorIncome) {
            val incomeGrowth = (income30 - priorIncome).toDouble() / priorIncome.toDouble()
            val discretionaryGrowth = (recentDiscretionary - priorDiscretionary).toDouble() / priorDiscretionary.toDouble()
            val growthBuffer = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 0.05
                AnomalySensitivity.BALANCED -> 0.08
                AnomalySensitivity.RELAXED -> 0.12
            }
            val minDelta = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 15_000L
                AnomalySensitivity.BALANCED -> 20_000L
                AnomalySensitivity.RELAXED -> 30_000L
            }
            if (
                discretionaryGrowth > (incomeGrowth + growthBuffer) &&
                recentDiscretionary > priorDiscretionary + minDelta
            ) {
                insights += Insight(
                    id = "lifestyle_inflation",
                    kind = "warning",
                    title = "Inflation de style de vie détectée",
                    action = "Vos revenus ont augmenté, mais vos dépenses discrétionnaires progressent plus vite. Ajustez vos plafonds de loisirs et shopping.",
                    expectedImpact = (recentDiscretionary - priorDiscretionary).coerceAtLeast(0L),
                    confidence = 0.74,
                    urgency = "modérée",
                    reasonCode = "DISCRETIONARY_GROWTH_OVER_INCOME"
                )
            }
        }

        // Rule 8: Weekend impulse anomaly
        if (config.anomalyRulesEnabled && income30 > 0L) {
            val weekendThreshold = maxOf(30_000L, (income30 * 15L) / 100L)
                .let { base -> (base.toDouble() * config.anomalySensitivity.thresholdMultiplier).toLong() }
            val weekendBaseline = transactions
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter { it.occurredAt in ninetyDaysAgoMs until thirtyDaysAgoMs }
                .filter {
                    val day = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).dayOfWeek
                    day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
                }
                .map { it.amountPositive }
                .toList()
            val weekendMedian = medianLong(weekendBaseline)
            val weekendBaselineFactor = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 1.4
                AnomalySensitivity.BALANCED -> 1.8
                AnomalySensitivity.RELAXED -> 2.2
            }
            val weekendDynamicThreshold = maxOf(
                weekendThreshold,
                (weekendMedian.toDouble() * weekendBaselineFactor).toLong()
            )
            val weekendImpulse = recent
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter {
                    val day = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).dayOfWeek
                    day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
                }
                .maxByOrNull { it.amountPositive }

            if (weekendImpulse != null && weekendImpulse.amountPositive >= weekendDynamicThreshold) {
                insights += Insight(
                    id = "weekend_impulse",
                    kind = "warning",
                    title = "Dépense impulsive du week-end",
                    action = "Dépense inhabituelle le week-end (${weekendImpulse.amountPositive.formatFcfa()}). Marquez-la comme planifiée ou évitable.",
                    expectedImpact = weekendImpulse.amountPositive,
                    confidence = 0.72,
                    urgency = "modérée",
                    reasonCode = "WEEKEND_OUTLIER_HIGH_SPEND"
                )
            }
        }

        // Rule 9: Late-night high spend anomaly
        if (config.anomalyRulesEnabled && income30 > 0L) {
            val lateNightThreshold = maxOf(20_000L, (income30 * 10L) / 100L)
                .let { base -> (base.toDouble() * config.anomalySensitivity.thresholdMultiplier).toLong() }
            val lateNightBaseline = transactions
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter { it.occurredAt in ninetyDaysAgoMs until thirtyDaysAgoMs }
                .filter {
                    val hour = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).hour
                    hour in 0..5
                }
                .map { it.amountPositive }
                .toList()
            val lateNightMedian = medianLong(lateNightBaseline)
            val lateNightBaselineFactor = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 1.3
                AnomalySensitivity.BALANCED -> 1.7
                AnomalySensitivity.RELAXED -> 2.1
            }
            val lateNightDynamicThreshold = maxOf(
                lateNightThreshold,
                (lateNightMedian.toDouble() * lateNightBaselineFactor).toLong()
            )
            val lateNightExpense = recent
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter {
                    val hour = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).hour
                    hour in 0..5
                }
                .maxByOrNull { it.amountPositive }
            if (lateNightExpense != null && lateNightExpense.amountPositive >= lateNightDynamicThreshold) {
                insights += Insight(
                    id = "late_night_spike",
                    kind = "warning",
                    title = "Dépense nocturne inhabituelle",
                    action = "Dépense élevée enregistrée entre minuit et 5h (${lateNightExpense.amountPositive.formatFcfa()}). Vérifiez si elle était planifiée.",
                    expectedImpact = lateNightExpense.amountPositive,
                    confidence = 0.71,
                    urgency = "modérée",
                    reasonCode = "LATE_NIGHT_OUTLIER_HIGH_SPEND"
                )
            }
        }

        // Rule 10: Ghost subscription hunter (new recurring pattern)
        data class PatternKey(val merchantKey: String, val amountPositive: Long)

        fun merchantKey(tx: Transaction): String {
            val normalized = tx.normalizedMerchant?.trim()?.lowercase()
            if (!normalized.isNullOrBlank()) return normalized
            return tx.merchant?.trim()?.lowercase().orEmpty()
        }

        val expenseWithMerchant = if (config.ghostSubscriptionEnabled) {
            transactions
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter { merchantKey(it).isNotBlank() }
                .toList()
        } else {
            emptyList()
        }

        val recentPatterns = expenseWithMerchant
            .asSequence()
            .filter { it.occurredAt >= sixtyDaysAgoMs }
            .groupBy { PatternKey(merchantKey(it), it.amountPositive) }

        val historicalPatterns = expenseWithMerchant
            .asSequence()
            .filter { it.occurredAt in oneTwentyDaysAgoMs until sixtyDaysAgoMs }
            .groupBy { PatternKey(merchantKey(it), it.amountPositive) }
            .keys

        val ghostCandidate = recentPatterns
            .asSequence()
            .filter { (key, occurrences) ->
                val minOccurrences = when (config.anomalySensitivity) {
                    AnomalySensitivity.STRICT -> 2
                    AnomalySensitivity.BALANCED -> 2
                    AnomalySensitivity.RELAXED -> 3
                }
                occurrences.size >= minOccurrences && key !in historicalPatterns
            }
            .maxByOrNull { (_, occurrences) -> occurrences.size }

        if (config.ghostSubscriptionEnabled && ghostCandidate != null) {
            val (patternKey, occurrences) = ghostCandidate
            val merchantLabel = occurrences.firstOrNull()?.merchant?.ifBlank { null } ?: patternKey.merchantKey
            insights += Insight(
                id = "ghost_subscription",
                kind = "warning",
                title = "Nouvel abonnement détecté",
                action = "Charge récurrente récente: \"$merchantLabel\" (${patternKey.amountPositive.formatFcfa()}). Vérifiez si cet abonnement est voulu.",
                expectedImpact = patternKey.amountPositive,
                confidence = 0.78,
                urgency = "modérée",
                reasonCode = "NEW_RECURRING_CHARGE_PATTERN"
            )
        }

        return insights.sortedWith(
            compareByDescending<Insight> {
                when (it.urgency.lowercase()) {
                    "critique" -> 4
                    "élevée" -> 3
                    "modérée" -> 2
                    "faible" -> 1
                    else -> 0
                }
            }.thenByDescending { it.expectedImpact }
        )
    }

    private fun medianLong(values: List<Long>): Long {
        if (values.isEmpty()) return 0L
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    private fun isDiscretionary(
        transaction: Transaction,
        categoriesById: Map<Long, Category>,
        customDiscretionaryCategoryIds: Set<Long>?
    ): Boolean {
        if (customDiscretionaryCategoryIds != null) {
            return transaction.categoryId in customDiscretionaryCategoryIds
        }
        val categoryName = categoriesById[transaction.categoryId]
            ?.name
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (categoryName.isBlank()) return true

        val essentialKeywords = listOf(
            "loyer", "logement", "rent", "facture", "utilities", "service", "assurance",
            "insurance", "sante", "health", "education", "school", "impot", "tax",
            "transport", "carburant", "courses", "groceries", "alimentation"
        )
        return essentialKeywords.none { keyword -> categoryName.contains(keyword) }
    }
}
