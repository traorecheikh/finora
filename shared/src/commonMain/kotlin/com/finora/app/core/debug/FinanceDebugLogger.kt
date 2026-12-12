package com.finora.app.core.debug

import com.finora.app.core.compat.lowercase
import com.finora.app.core.compat.uppercase
import com.finora.app.core.compat.titlecase

import com.finora.app.core.compat.format
import com.finora.app.core.platform.BuildInfo

import com.finora.app.core.platform.Log
import com.finora.app.domain.model.ForecastPoint
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.compat.ConcurrentHashMap
import com.finora.app.core.compat.Locale
import kotlin.math.roundToInt

/**
 * Debug-only tracing of financial computations. Every log entry point is a no-op unless
 * [BuildInfo.isDebug]: release builds must never write balances, merchants or amounts to logcat.
 * (Release builds additionally strip com.finora.app.core.platform.Log calls through R8, see proguard-rules.pro.)
 */
object FinanceDebugLogger {
    private val enabled: Boolean = BuildInfo.isDebug
    private const val TAG_HOME = "FinoraHomeDebug"
    private const val TAG_ASSISTANT = "FinoraAssistantDebug"
    private const val TAG_RAW = "FinoraFinanceDebug"
    private const val TAG_CALC = "FinoraCalcDebug"
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    @kotlin.concurrent.Volatile
    private var lastHomeSignature: String = ""

    @kotlin.concurrent.Volatile
    private var lastAssistantSignature: String = ""

    private val lastScopeSignatures = ConcurrentHashMap<String, String>()

    fun logHomeSnapshot(
        recurringRules: List<RecurringRule>,
        transactions: List<Transaction>,
        incomeTotal: Long,
        expenseTotal: Long,
        incomeMonthTotal: Long,
        expenseMonthTotal: Long,
        salaryLikeIncomeMonth: Long,
        nonSalaryIncomeMonth: Long,
        balance: Long,
        safeToSpend: Long,
        forecastLowestPoint: Long,
        monthlyGoalReserve: Long,
        budgetOvershoot: Long,
        confidenceReserve: Long,
        confidenceBufferRatio: Double,
        runwayDays: Int,
        isRunwayCapped: Boolean,
        healthScoreValue: Int,
        pendingWaveCount: Int
    ) {
        if (!enabled) return
        val activeRecurringRules = recurringRules.filter { it.isActive }
        val recurringSignedPerCycle = activeRecurringRules.sumOf {
            if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }
        val txSignature = buildTransactionSignature(transactions)
        val metricsSignature = listOf(
            incomeTotal,
            expenseTotal,
            incomeMonthTotal,
            expenseMonthTotal,
            salaryLikeIncomeMonth,
            nonSalaryIncomeMonth,
            activeRecurringRules.size,
            recurringSignedPerCycle,
            balance,
            safeToSpend,
            forecastLowestPoint,
            monthlyGoalReserve,
            budgetOvershoot,
            confidenceReserve,
            runwayDays,
            healthScoreValue,
            pendingWaveCount
        ).joinToString("|")
        val combinedSignature = "$txSignature|$metricsSignature"
        if (combinedSignature == lastHomeSignature) return
        lastHomeSignature = combinedSignature

        val savingsRatePercent = if (incomeTotal > 0L) (((incomeTotal - expenseTotal).toDouble() / incomeTotal) * 100.0) else 0.0
        Log.i(
            TAG_HOME,
            "HOME_METRICS tx=${transactions.size} income=$incomeTotal expense=$expenseTotal balance=$balance " +
                "incomeMonth=$incomeMonthTotal expenseMonth=$expenseMonthTotal salaryLikeMonth=$salaryLikeIncomeMonth " +
                "nonSalaryIncomeMonth=$nonSalaryIncomeMonth savingsRate=${"%.1f".format(Locale.US, savingsRatePercent)}% " +
                "recurringActive=${activeRecurringRules.size} recurringSignedPerCycle=$recurringSignedPerCycle " +
                "safeToSpend=$safeToSpend forecastLowest=$forecastLowestPoint monthlyGoalReserve=$monthlyGoalReserve " +
                "budgetOvershoot=$budgetOvershoot confidenceReserve=$confidenceReserve confidenceRatio=${"%.3f".format(Locale.US, confidenceBufferRatio)} " +
                "runwayDays=$runwayDays runwayCapped=$isRunwayCapped healthScore=$healthScoreValue pendingWave=$pendingWaveCount"
        )
        logRecurringRules("HOME_RULES", recurringRules)
        logTransactions("HOME_RAW_TX", transactions)
    }

    fun logAssistantSnapshot(
        recurringRules: List<RecurringRule>,
        transactions: List<Transaction>,
        incomeMonth: Long,
        salaryLikeIncomeMonth: Long,
        nonSalaryIncomeMonth: Long,
        income30d: Long,
        income90d: Long,
        expenseMonth: Long,
        expense30d: Long,
        expense90d: Long,
        currentNetWorth: Long,
        projectedNetWorth30d: Long,
        projectedLowestPoint90d: Long,
        monthlyDisposableIncome: Long,
        dailyDisposableIncome: Long,
        treasuryMargin: Long,
        netFlowMonth: Long,
        netFlow30d: Long,
        netFlow90d: Long,
        burnRateMonthly: Long,
        cashRunwayDays: Int,
        isRunwayCapped: Boolean,
        negativeBalanceRiskPercent90d: Int,
        stabilityScore: Int,
        savingsRate30d: Double,
        avgSavingsRate: Double,
        expenseVolatility30d: Double,
        incomeVolatility90d: Double,
        insightCount: Int
    ) {
        if (!enabled) return
        val activeRecurringRules = recurringRules.filter { it.isActive }
        val recurringSignedPerCycle = activeRecurringRules.sumOf {
            if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }
        val txSignature = buildTransactionSignature(transactions)
        val metricsSignature = listOf(
            incomeMonth,
            salaryLikeIncomeMonth,
            nonSalaryIncomeMonth,
            expenseMonth,
            activeRecurringRules.size,
            recurringSignedPerCycle,
            currentNetWorth,
            projectedNetWorth30d,
            projectedLowestPoint90d,
            monthlyDisposableIncome,
            dailyDisposableIncome,
            treasuryMargin,
            netFlowMonth,
            netFlow30d,
            netFlow90d,
            burnRateMonthly,
            cashRunwayDays,
            isRunwayCapped,
            negativeBalanceRiskPercent90d,
            stabilityScore,
            insightCount
        ).joinToString("|")
        val combinedSignature = "$txSignature|$metricsSignature"
        if (combinedSignature == lastAssistantSignature) return
        lastAssistantSignature = combinedSignature

        Log.i(
            TAG_ASSISTANT,
            "ASSISTANT_METRICS tx=${transactions.size} incomeMonth=$incomeMonth salaryLikeMonth=$salaryLikeIncomeMonth nonSalaryIncomeMonth=$nonSalaryIncomeMonth income30=$income30d income90=$income90d " +
                "expenseMonth=$expenseMonth expense30=$expense30d expense90=$expense90d netWorth=$currentNetWorth " +
                "recurringActive=${activeRecurringRules.size} recurringSignedPerCycle=$recurringSignedPerCycle " +
                "projected30=$projectedNetWorth30d projectedLowest90=$projectedLowestPoint90d " +
                "monthlyDisposable=$monthlyDisposableIncome dailyDisposable=$dailyDisposableIncome treasuryMargin=$treasuryMargin " +
                "netFlowMonth=$netFlowMonth netFlow30=$netFlow30d netFlow90=$netFlow90d burnRateMonthly=$burnRateMonthly " +
                "runwayDays=$cashRunwayDays runwayCapped=$isRunwayCapped negativeRisk90=$negativeBalanceRiskPercent90d " +
                "stabilityScore=$stabilityScore savingsRate30=${"%.1f".format(Locale.US, savingsRate30d)}% " +
                "avgSavings=${"%.1f".format(Locale.US, avgSavingsRate)}% expenseVolatility30=${"%.1f".format(Locale.US, expenseVolatility30d)}% " +
                "incomeVolatility90=${"%.1f".format(Locale.US, incomeVolatility90d)}% insights=$insightCount"
        )
        logRecurringRules("ASSISTANT_RULES", recurringRules)
        logTransactions("ASSISTANT_RAW_TX", transactions)
    }

    private fun logRecurringRules(scope: String, recurringRules: List<RecurringRule>) {
        if (recurringRules.isEmpty()) {
            Log.i(TAG_RAW, "$scope none")
            return
        }
        val active = recurringRules.filter { it.isActive }
        val signedPerCycle = active.sumOf {
            if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }
        Log.i(TAG_RAW, "$scope count=${recurringRules.size} active=${active.size} signedPerCycle=$signedPerCycle")

        val zoneId = ZoneId.systemDefault()
        recurringRules
            .sortedByDescending { it.nextDate }
            .forEach { rule ->
                val nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).format(dateFormatter)
                Log.i(
                    TAG_RAW,
                    "$scope id=${rule.id} label=${rule.label.take(80)} type=${rule.type} amount=${rule.amountPositive} " +
                        "cadence=${rule.cadence.key} nextDate=$nextDate active=${rule.isActive} categoryId=${rule.categoryId ?: "-"}"
                )
            }
    }

    private fun logTransactions(scope: String, transactions: List<Transaction>) {
        if (transactions.isEmpty()) {
            Log.i(TAG_RAW, "$scope none")
            return
        }

        val incomeTotal = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive }
        val expenseTotal = transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val net = incomeTotal - expenseTotal
        Log.i(TAG_RAW, "$scope count=${transactions.size} incomeTotal=$incomeTotal expenseTotal=$expenseTotal net=$net")

        val zoneId = ZoneId.systemDefault()
        transactions.sortedByDescending { it.occurredAt }.forEach { tx ->
            val formattedDate = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).format(dateFormatter)
            val merchant = tx.merchant?.replace('\n', ' ')?.take(120)?.ifBlank { "-" } ?: "-"
            val confidence = tx.metadata?.get("confidence")?.let { value ->
                runCatching { value.toDouble() }.getOrNull()?.times(100.0)?.roundToInt()
            }
            Log.i(
                TAG_RAW,
                "$scope id=${tx.id} date=$formattedDate type=${tx.type} amount=${tx.amountPositive} " +
                    "categoryId=${tx.categoryId} merchant=$merchant source=${tx.source} recurring=${tx.recurringRuleId ?: "-"} " +
                    "confidence=${confidence?.let { "$it%" } ?: "-"}"
            )
        }
    }

    private fun buildTransactionSignature(transactions: List<Transaction>): String {
        if (transactions.isEmpty()) return "0"
        val maxId = transactions.maxOfOrNull { it.id } ?: 0L
        val maxDate = transactions.maxOfOrNull { it.occurredAt } ?: 0L
        val signedTotal = transactions.sumOf {
            if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive
        }
        return "${transactions.size}|$maxId|$maxDate|$signedTotal"
    }

    fun isSalaryLikeTransaction(
        tx: Transaction,
        categoryName: String? = null
    ): Boolean {
        if (tx.type != TransactionType.INCOME) return false

        val salaryKeywords = listOf(
            "salaire", "salary", "payroll", "paie", "wage", "rémunération", "remuneration"
        )
        val fields = buildList {
            add(tx.merchant.orEmpty())
            add(tx.note.orEmpty())
            add(tx.source)
            add(categoryName.orEmpty())
            tx.metadata?.values?.forEach { add(it) }
        }.joinToString(" ").lowercase(Locale.US)

        return salaryKeywords.any { keyword -> fields.contains(keyword) }
    }

    fun logCalc(
        scope: String,
        values: Map<String, Any?>,
        force: Boolean = false
    ) {
        if (!enabled) return
        val signature = values.entries.joinToString("|") { "${it.key}=${it.value}" }
        if (!force && lastScopeSignatures[scope] == signature) return
        lastScopeSignatures[scope] = signature
        val payload = values.entries.joinToString(" ") { "${it.key}=${it.value}" }
        Log.i(TAG_CALC, "$scope $payload")
    }

    fun logForecastPoints(
        scope: String,
        points: List<ForecastPoint>,
        lowestPointDate: LocalDate?,
        isNegative: Boolean,
        divergencePercent: Double
    ) {
        if (!enabled) return
        if (points.isEmpty()) {
            logCalc("$scope.points", mapOf("count" to 0))
            return
        }
        val checkpoints = listOf(0, 1, 2, 7, 14, 30, 60, 90, points.lastIndex)
            .distinct()
            .filter { it in points.indices }
            .associate { idx ->
                "d$idx" to points[idx].projectedBalance
            }
        val lowest = points.minByOrNull { it.projectedBalance }
        logCalc(
            "$scope.points",
            linkedMapOf(
                "count" to points.size,
                "start" to points.first().projectedBalance,
                "end" to points.last().projectedBalance,
                "min" to (lowest?.projectedBalance ?: 0L),
                "minDate" to (lowestPointDate ?: lowest?.date),
                "negative" to isNegative,
                "divergencePct" to "%.2f".format(Locale.US, divergencePercent),
                "confidenceStart" to points.first().confidence,
                "confidenceEnd" to points.last().confidence,
                "checkpoints" to checkpoints
            )
        )
    }
}
