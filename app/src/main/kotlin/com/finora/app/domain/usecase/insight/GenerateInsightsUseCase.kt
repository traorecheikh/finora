package com.finora.app.domain.usecase.insight

import com.finora.app.core.util.formatFcfa
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import android.util.Log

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
    private val categoryRepository: CategoryRepository,
    private val debtRepository: DebtRepository
) {
    operator fun invoke(): Flow<List<Insight>> {
        return combine(
            transactionRepository.getAllTransactions(),
            categoryRepository.getAllCategories(),
            debtRepository.getAllDebts()
        ) { transactions, categories, debts ->
            invokeSync(
                transactions = transactions,
                categoriesById = categories.associateBy { it.id },
                config = InsightConfig(),
                debts = debts
            )
        }
    }

    fun invokeSync(
        transactions: List<Transaction>,
        categoriesById: Map<Long, Category> = emptyMap(),
        config: InsightConfig = InsightConfig(),
        debts: List<Debt> = emptyList()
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

        val incomeAll = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expenseAll = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val currentBalance = incomeAll - expenseAll

        val income30 = recent.filter { it.type == TransactionType.INCOME && it.source != "initial" }.sumOf { it.amountPositive }
        val expense30 = recent.filter { it.type == TransactionType.EXPENSE && it.source != "initial" }.sumOf { it.amountPositive }

        // Rule 1: Negative balance
        if (currentBalance < 0L) {
            insights += Insight(
                id = "negative_balance",
                kind = "alert",
                title = "Solde négatif détecté",
                action = "Votre solde est négatif (${currentBalance.formatFcfa()}). Réduisez vos dépenses ou ajoutez un revenu.",
                expectedImpact = kotlin.math.abs(currentBalance),
                confidence = 1.0,
                urgency = "critique",
                reasonCode = "BALANCE_BELOW_ZERO"
            )
        }

        // Rule 2: Expenses exceed income over 30 days
        val isStartingMonthPanic = expense30 > 0L && currentBalance > expense30 * 10 // Healthy buffer
        
        if (income30 > 0 && expense30 > income30 && !isStartingMonthPanic) {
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
        if (income30 > 0L && !isStartingMonthPanic) {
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
        val nonInitialTxCount = transactions.count { it.source != "initial" }
        if (income30 == 0L && nonInitialTxCount >= 3 && !isStartingMonthPanic) {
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

        // Rule 5: Large single expense
        if (income30 > 0L) {
            val largeExpense = recent
                .filter { it.type == TransactionType.EXPENSE }
                .maxByOrNull { it.amountPositive }
            
            val sensitivityFactor = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 0.15
                AnomalySensitivity.BALANCED -> 0.25
                AnomalySensitivity.RELAXED -> 0.40
            }
            val dynamicLargeThreshold = (income30 * (sensitivityFactor * 100).toLong()) / 100L
            
            if (largeExpense != null && largeExpense.amountPositive > dynamicLargeThreshold) {
                insights += Insight(
                    id = "large_single_expense",
                    kind = "info",
                    title = "Dépense majeure isolée",
                    action = "Cette dépense (${largeExpense.amountPositive.formatFcfa()}) représente plus de ${(sensitivityFactor * 100).toInt()}% de votre revenu. Une vigilance accrue est conseillée cette semaine.",
                    expectedImpact = largeExpense.amountPositive,
                    confidence = 0.85,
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

        // Rule 7: Lifestyle inflation monitor
        val prior30 = transactions.filter { it.occurredAt in sixtyDaysAgoMs until thirtyDaysAgo.toEpochMilli() }
        val priorIncome = prior30.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val recentDiscretionary = recent.filter { it.type == TransactionType.EXPENSE && isDiscretionary(it, categoriesById, config.discretionaryCategoryIds) }.sumOf { it.amountPositive }
        val priorDiscretionary = prior30.filter { it.type == TransactionType.EXPENSE && isDiscretionary(it, categoriesById, config.discretionaryCategoryIds) }.sumOf { it.amountPositive }

        if (config.lifestyleInflationEnabled && priorIncome > 0L && priorDiscretionary > 0L && income30 > priorIncome) {
            val incomeGrowth = (income30 - priorIncome).toDouble() / priorIncome.toDouble()
            val discretionaryGrowth = (recentDiscretionary - priorDiscretionary).toDouble() / priorDiscretionary.toDouble()
            val growthBuffer = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 0.05
                AnomalySensitivity.BALANCED -> 0.08
                AnomalySensitivity.RELAXED -> 0.12
            }
            if (discretionaryGrowth > (incomeGrowth + growthBuffer)) {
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
            val weekendBaseline = transactions.asSequence().filter { it.type == TransactionType.EXPENSE }.filter { it.occurredAt in ninetyDaysAgoMs until thirtyDaysAgoMs }.filter { val day = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).dayOfWeek; day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY }.map { it.amountPositive }.toList()
            val median = medianLong(weekendBaseline)
            val stdDev = stdDevLong(weekendBaseline, median)
            val sensitivityMultiplier = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 1.5
                AnomalySensitivity.BALANCED -> 2.5
                AnomalySensitivity.RELAXED -> 4.0
            }
            val dynamicThreshold = maxOf(10_000L, (median + (stdDev * sensitivityMultiplier)).toLong())
            val weekendImpulse = recent.asSequence().filter { it.type == TransactionType.EXPENSE }.filter { val day = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).dayOfWeek; day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY }.maxByOrNull { it.amountPositive }
            if (weekendImpulse != null && weekendImpulse.amountPositive >= dynamicThreshold) {
                insights += Insight(
                    id = "weekend_impulse",
                    kind = "warning",
                    title = "Alerte week-end atypique",
                    action = "Dépense de ${weekendImpulse.amountPositive.formatFcfa()} détectée. Surveillez vos prochains loisirs pour garder le cap.",
                    expectedImpact = weekendImpulse.amountPositive - median,
                    confidence = 0.80,
                    urgency = "modérée",
                    reasonCode = "WEEKEND_OUTLIER_HIGH_SPEND"
                )
            }
        }

        // Rule 9: Late-night spike
        if (config.anomalyRulesEnabled && income30 > 0L) {
            val lateNightExpense = recent.asSequence().filter { it.type == TransactionType.EXPENSE }.filter { it.source != "recurring" }.filter { val hour = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).hour; hour in 0..5 }.maxByOrNull { it.amountPositive }
            if (lateNightExpense != null && lateNightExpense.amountPositive > 10_000L) {
                insights += Insight(
                    id = "late_night_spike",
                    kind = "warning",
                    title = "Activité nocturne inhabituelle",
                    action = "Une dépense de ${lateNightExpense.amountPositive.formatFcfa()} a été effectuée tard dans la nuit. Était-ce prévu ?",
                    expectedImpact = lateNightExpense.amountPositive,
                    confidence = 0.75,
                    urgency = "modérée",
                    reasonCode = "LATE_NIGHT_OUTLIER_HIGH_SPEND"
                )
            }
        }

        // Rule 10: IMPROVED Ghost subscription hunter
        if (config.ghostSubscriptionEnabled) {
            data class PatternKey(val merchantKey: String, val amount: Long)
            fun merchantKey(tx: Transaction): String = tx.normalizedMerchant ?: tx.merchant?.lowercase()?.trim() ?: ""

            val patterns = transactions
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter { merchantKey(it).isNotBlank() }
                .groupBy { PatternKey(merchantKey(it), it.amountPositive) }

            patterns.forEach { (key, occurrences) ->
                if (occurrences.size >= 2) {
                    val sortedOccurrences = occurrences.sortedBy { it.occurredAt }
                    val intervals = (0 until sortedOccurrences.size - 1).map { i ->
                        val d1 = Instant.ofEpochMilli(sortedOccurrences[i].occurredAt).atZone(zoneId).toLocalDate()
                        val d2 = Instant.ofEpochMilli(sortedOccurrences[i + 1].occurredAt).atZone(zoneId).toLocalDate()
                        ChronoUnit.DAYS.between(d1, d2)
                    }
                    // All intervals must match the same cadence band — prevents single-coincidence false positives
                    val periodicMatch = intervals.all { it in 6..8 } ||
                        intervals.all { it in 25..35 } ||
                        intervals.all { it in 360..370 }

                    if (periodicMatch) {
                        val merchantLabel = occurrences.first().merchant ?: key.merchantKey
                        val uniqueId = "ghost_sub_${key.merchantKey}_${key.amount}"
                        insights += Insight(
                            id = uniqueId,
                            kind = "warning",
                            title = "Nouvel abonnement potentiel",
                            action = "Charge récurrente détectée : \"$merchantLabel\" (${key.amount.formatFcfa()}). S'agit-il d'un abonnement à suivre ?",
                            expectedImpact = key.amount,
                            confidence = 0.85,
                            urgency = "modérée",
                            reasonCode = "NEW_RECURRING_CHARGE_PATTERN"
                        )
                    }
                }
            }
        }

        val nowMs = now.toEpochMilli()
        val nowLocalDate = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()

        val activeIOweDebts = debts.filter { it.direction == DebtDirection.I_OWE && !it.isCompleted }
        val noPlanDebts = activeIOweDebts.filter { it.recurringRuleId == null }
        if (noPlanDebts.isNotEmpty()) {
            insights += Insight(
                id = "debt_no_plan",
                kind = "tip",
                title = "Dette sans plan de remboursement",
                action = "${noPlanDebts.size} dette${if (noPlanDebts.size > 1) "s" else ""} n'ont pas de plan. Configurez un remboursement pour éviter les oublis.",
                expectedImpact = noPlanDebts.sumOf { it.remainingAmount },
                confidence = 0.9,
                urgency = "modérée",
                reasonCode = "DEBT_NO_PLAN"
            )
        }

        val almostDoneDebts = debts.filter { !it.isCompleted && it.remainingAmount <= (it.originalAmount * 0.10).toLong() }
        almostDoneDebts.forEach { debt ->
            insights += Insight(
                id = "debt_almost_done_${debt.id}",
                kind = "win",
                title = "Dette presque soldée",
                action = "Il ne reste que ${debt.remainingAmount.formatFcfa()} à rembourser à ${debt.counterparty}. Vous y êtes presque !",
                expectedImpact = debt.remainingAmount,
                confidence = 1.0,
                urgency = "positive",
                reasonCode = "DEBT_ALMOST_DONE"
            )
        }

        val overdueCreditorDebts = debts.filter {
            it.direction == DebtDirection.THEY_OWE &&
                !it.isCompleted &&
                it.deadlineDate != null &&
                it.deadlineDate < nowMs
        }
        overdueCreditorDebts.forEach { debt ->
            insights += Insight(
                id = "creditor_overdue_${debt.id}",
                kind = "alert",
                title = "Créance en retard",
                action = "${debt.counterparty} devait vous rembourser ${debt.remainingAmount.formatFcfa()}. La date limite est dépassée.",
                expectedImpact = debt.remainingAmount,
                confidence = 1.0,
                urgency = "élevée",
                reasonCode = "CREDITOR_OVERDUE"
            )
        }

        val result = insights.sortedWith(compareByDescending<Insight> { when (it.urgency.lowercase()) { "critique" -> 4; "élevée" -> 3; "modérée" -> 2; "faible" -> 1; else -> 0 } }.thenByDescending { it.expectedImpact })

        return result
    }

    private fun medianLong(values: List<Long>): Long {
        if (values.isEmpty()) return 0L
        val sorted = values.sorted()
        return if (sorted.size % 2 == 0) {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
        } else {
            sorted[sorted.size / 2]
        }
    }
    private fun stdDevLong(values: List<Long>, median: Long): Double { if (values.size < 2) return 0.0; val variance = values.sumOf { val diff = it.toDouble() - median.toDouble(); diff * diff } / values.size; return kotlin.math.sqrt(variance) }
    private fun isDiscretionary(transaction: Transaction, categoriesById: Map<Long, Category>, customDiscretionaryCategoryIds: Set<Long>?): Boolean { if (customDiscretionaryCategoryIds != null) return transaction.categoryId in customDiscretionaryCategoryIds; val categoryName = categoriesById[transaction.categoryId]?.name?.trim()?.lowercase().orEmpty(); if (categoryName.isBlank()) return true; val essentialKeywords = listOf("loyer", "logement", "rent", "facture", "utilities", "service", "assurance", "insurance", "sante", "health", "education", "school", "impot", "tax", "transport", "carburant", "courses", "groceries", "alimentation"); return essentialKeywords.none { keyword -> categoryName.contains(keyword) } }
}
