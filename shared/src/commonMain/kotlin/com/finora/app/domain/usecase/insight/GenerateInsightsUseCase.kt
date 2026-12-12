package com.finora.app.domain.usecase.insight

import com.finora.app.core.compat.format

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
import com.finora.app.core.time.DayOfWeek
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit
import com.finora.app.core.platform.Log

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

class GenerateInsightsUseCase(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val debtRepository: DebtRepository
) {
    operator fun invoke(): Flow<List<Insight>> {
        return combine(
            transactionRepository.observeTransactionsSince(TransactionRepository.historyStartMs()),
            transactionRepository.observeBalance(),
            categoryRepository.getAllCategories(),
            debtRepository.getAllDebts()
        ) { transactions, balance, categories, debts ->
            invokeSync(
                transactions = transactions,
                currentBalance = balance,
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
        debts: List<Debt> = emptyList(),
        /** Balance over all history; null = sum of [transactions] (when they are the whole history). */
        currentBalance: Long? = null
    ): List<Insight> {
        val insights = mutableListOf<Insight>()
        val now = Instant.now()
        val thirtyDaysAgo = now.minusSeconds(30L * 24 * 3600)
        val thirtyDaysAgoMs = thirtyDaysAgo.toEpochMilli()
        val sixtyDaysAgoMs = now.minusSeconds(60L * 24 * 3600).toEpochMilli()
        val ninetyDaysAgoMs = now.minusSeconds(90L * 24 * 3600).toEpochMilli()
        val oneTwentyDaysAgoMs = now.minusSeconds(120L * 24 * 3600).toEpochMilli()
        val zoneId = ZoneId.systemDefault()

        // Single pass with raw epoch comparisons (no per-row Instant/ZonedDateTime allocation).
        val recent = ArrayList<Transaction>()
        var incomeAll = 0L
        var expenseAll = 0L
        for (t in transactions) {
            if (t.type == TransactionType.INCOME) incomeAll += t.amountPositive else expenseAll += t.amountPositive
            if (t.occurredAt > thirtyDaysAgoMs) recent += t
        }
        val currentBalance = currentBalance ?: (incomeAll - expenseAll)

        val income30 = recent.filter { it.type == TransactionType.INCOME && it.source != "initial" }.sumOf { it.amountPositive }
        val expense30 = recent.filter { it.type == TransactionType.EXPENSE && it.source != "initial" }.sumOf { it.amountPositive }

        // Rule 1: Negative balance
        if (currentBalance < 0L) {
            insights += Insight(
                id = "negative_balance",
                kind = "alert",
                title = "Solde négatif",
                action = "Solde : ${currentBalance.formatFcfa()}. Réduisez vos dépenses.",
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
                title = "Plus de dépenses que de revenus",
                action = "${expense30.formatFcfa()} dépensés pour ${income30.formatFcfa()} reçus.",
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
                    title = "Épargne faible",
                    action = "Épargne : ${"%.1f".format(com.finora.app.core.compat.Locale.FRENCH, savingsRate * 100).removeSuffix(",0")} %. Visez 20 %.",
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
                action = "Aucun revenu depuis 30 jours.",
                expectedImpact = 0L,
                confidence = 0.85,
                urgency = "élevée",
                reasonCode = "NO_INCOME_30D"
            )
        }

        // Rule 5: Large single expense
        if (income30 > 0L) {
            val largeExpense = recent
                .filter { it.type == TransactionType.EXPENSE && !it.isDebtRepayment() }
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
                    title = "Grosse dépense",
                    action = "${largeExpense.amountPositive.formatFcfa()} : plus de ${(sensitivityFactor * 100).toInt()} % du revenu.",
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
                title = "Dépenses maîtrisées",
                action = "Vous épargnez ${"%.1f".format(com.finora.app.core.compat.Locale.FRENCH, ((income30 - expense30).toDouble() / income30.toDouble()) * 100).removeSuffix(",0")} % ce mois.",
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
                    title = "Train de vie en hausse",
                    action = "Vos loisirs augmentent plus vite que vos revenus.",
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
            // With little weekend history, the threshold is a share of income that depends on sensitivity
            // (otherwise every sensitivity collapses to the same 10 000 floor).
            val incomeShare = when (config.anomalySensitivity) {
                AnomalySensitivity.STRICT -> 0.10
                AnomalySensitivity.BALANCED -> 0.15
                AnomalySensitivity.RELAXED -> 0.20
            }
            val statThreshold = (median + (stdDev * sensitivityMultiplier)).toLong()
            val dynamicThreshold = if (weekendBaseline.size < 3) {
                maxOf(10_000L, statThreshold, (income30 * incomeShare).toLong())
            } else {
                maxOf(10_000L, statThreshold)
            }
            val weekendImpulse = recent.asSequence().filter { it.type == TransactionType.EXPENSE && !it.isDebtRepayment() }.filter { val day = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).dayOfWeek; day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY }.maxByOrNull { it.amountPositive }
            if (weekendImpulse != null && weekendImpulse.amountPositive > dynamicThreshold) {
                insights += Insight(
                    id = "weekend_impulse",
                    kind = "warning",
                    title = "Week-end coûteux",
                    action = "${weekendImpulse.amountPositive.formatFcfa()} dépensés ce week-end.",
                    expectedImpact = (weekendImpulse.amountPositive - median).coerceAtLeast(0L),
                    confidence = 0.80,
                    urgency = "modérée",
                    reasonCode = "WEEKEND_OUTLIER_HIGH_SPEND"
                )
            }
        }

        // Rule 9: Late-night spike
        if (config.anomalyRulesEnabled && income30 > 0L) {
            val lateNightExpense = recent.asSequence().filter { it.type == TransactionType.EXPENSE && !it.isDebtRepayment() }.filter { it.source != "recurring" }.filter {
                // Exactly 00:00:00.000 is a date-only entry (manual date picker, import), not a purchase at midnight.
                val time = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId)
                time.hour in 0..5 && !(time.hour == 0 && time.minute == 0 && time.second == 0 && time.nano == 0)
            }.maxByOrNull { it.amountPositive }
            if (lateNightExpense != null && lateNightExpense.amountPositive > 10_000L) {
                insights += Insight(
                    id = "late_night_spike",
                    kind = "warning",
                    title = "Dépense nocturne",
                    action = "${lateNightExpense.amountPositive.formatFcfa()} dépensés la nuit. Prévu ?",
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

            // Only patterns still alive (charged in the last 30 days) can be a subscription to act on;
            // older rows are looked up against those keys instead of grouping the whole history.
            val ghostWindowStartMs = now.minusSeconds(400L * 24 * 3600).toEpochMilli()
            val patterns = HashMap<PatternKey, MutableList<Transaction>>()
            for (t in recent) {
                if (t.type != TransactionType.EXPENSE) continue
                val k = merchantKey(t)
                if (k.isBlank()) continue
                patterns.getOrPut(PatternKey(k, t.amountPositive)) { ArrayList(2) }
            }
            if (patterns.isNotEmpty()) {
                for (t in transactions) {
                    if (t.type != TransactionType.EXPENSE || t.occurredAt < ghostWindowStartMs) continue
                    val k = t.normalizedMerchant ?: t.merchant?.lowercase()?.trim() ?: continue
                    patterns[PatternKey(k, t.amountPositive)]?.add(t)
                }
            }

            patterns.forEach { (key, occurrences) ->
                if (occurrences.size >= 2) {
                    val sortedOccurrences = occurrences.sortedBy { it.occurredAt }
                    val intervals = (0 until sortedOccurrences.size - 1).map { i ->
                        val d1 = Instant.ofEpochMilli(sortedOccurrences[i].occurredAt).atZone(zoneId).toLocalDate()
                        val d2 = Instant.ofEpochMilli(sortedOccurrences[i + 1].occurredAt).atZone(zoneId).toLocalDate()
                        ChronoUnit.DAYS.between(d1, d2)
                    }
                    // All intervals must match the same cadence band — prevents single-coincidence false positives
                    // Monthly or yearly only: same-price weekly purchases are groceries/transport, not subscriptions.
                    val periodicMatch = intervals.all { it in 25..35 } ||
                        intervals.all { it in 360..370 }

                    if (periodicMatch) {
                        val merchantLabel = occurrences.first().merchant ?: key.merchantKey
                        val uniqueId = "ghost_sub_${key.merchantKey}_${key.amount}"
                        insights += Insight(
                            id = uniqueId,
                            kind = "warning",
                            title = "Abonnement possible",
                            action = "$merchantLabel : ${key.amount.formatFcfa()} chaque mois. À suivre ?",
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
                title = "Dette sans plan",
                action = "${noPlanDebts.size} dette${if (noPlanDebts.size > 1) "s" else ""} sans remboursement prévu.",
                expectedImpact = noPlanDebts.sumOf { it.remainingAmount },
                confidence = 0.9,
                urgency = "modérée",
                reasonCode = "DEBT_NO_PLAN"
            )
        }

        // A 0/0 or already-zero debt is not "almost" anything; only a real, still-open balance counts.
        val almostDoneDebts = debts.filter {
            !it.isCompleted && it.originalAmount > 0L && it.remainingAmount > 0L &&
                it.remainingAmount <= it.originalAmount / 10L
        }
        almostDoneDebts.forEach { debt ->
            val iOwe = debt.direction == DebtDirection.I_OWE
            insights += Insight(
                id = "debt_almost_done_${debt.id}",
                kind = "win",
                title = if (iOwe) "Dette presque soldée" else "Créance presque récupérée",
                action = if (iOwe) {
                    "Plus que ${debt.remainingAmount.formatFcfa()} à rendre à ${debt.counterparty}."
                } else {
                    "${debt.counterparty} vous doit encore ${debt.remainingAmount.formatFcfa()}."
                },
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
                action = "${debt.counterparty} vous doit ${debt.remainingAmount.formatFcfa()}, échéance dépassée.",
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

/**
 * A repayment recorded from Dettes: paying back what is owed is not impulse spending, so it never
 * triggers the "grosse dépense", week-end or late-night alerts.
 */
private fun Transaction.isDebtRepayment(): Boolean = metadata?.containsKey(TransactionRepository.METADATA_DEBT_ID) == true
