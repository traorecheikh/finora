package com.finora.app.domain.usecase.forecast

import com.finora.app.core.compat.format

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit

data class SalaryPrediction(
    val amount: Long,
    val nextDate: LocalDate,
    val confidence: Double,
    val merchant: String?,
    val daysUntil: Long
)

/**
 * Detects a monthly income (salary) and predicts its next date and amount.
 *
 * - Same-day incomes from one source are merged (salary split into two transfers).
 * - Incomes without a merchant are grouped by similar amount instead of being ignored.
 * - One late/early month does not break the pattern (up to 25% irregular intervals).
 * - Month-end payers (30th, 31st, 1st alternating) are predicted at month end, not mid-month:
 *   the payday is the median day counted either from the start or from the end of the month,
 *   whichever is more stable.
 * Only the last [HISTORY_DAYS] days are considered, so the cost stays flat on large histories.
 */
class PredictSalaryUseCase() {
    private data class Payment(val date: LocalDate, val amount: Long, val merchant: String?)

    operator fun invoke(transactions: List<Transaction>, now: LocalDate = LocalDate.now(ZoneId.systemDefault())): SalaryPrediction? {
        val zoneId = ZoneId.systemDefault()
        val fromMs = now.minusDays(HISTORY_DAYS).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val toMs = now.plusDays(2).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val incomes = transactions.filter {
            it.type == TransactionType.INCOME && it.source != "initial" && it.amountPositive > 0L &&
                it.occurredAt in fromMs until toMs
        }
        if (incomes.isEmpty()) {
            logResult(transactions.size, 0, 0, null)
            return null
        }

        // 1. Group by source: merchant when known, otherwise by similar amount.
        val withMerchant = incomes.filter { !it.normalizedMerchant.isNullOrBlank() }
            .groupBy { "m:" + it.normalizedMerchant!!.trim().lowercase() }
        val withoutMerchant = clusterByAmount(incomes.filter { it.normalizedMerchant.isNullOrBlank() })
        val groups: Map<String, List<Transaction>> = withMerchant + withoutMerchant

        val candidates = groups.values.mapNotNull { group ->
            // 2. Merge same-day transfers of one source into one payment.
            val payments = group
                .groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
                .map { (date, txs) -> Payment(date, txs.sumOf { it.amountPositive }, txs.firstNotNullOfOrNull { it.merchant }) }
                .sortedBy { it.date }
            predictFor(payments, now)
        }.sortedWith(compareByDescending<SalaryPrediction> { it.confidence }.thenByDescending { it.amount })

        val selected = candidates.firstOrNull()
        logResult(transactions.size, incomes.size, candidates.size, selected)
        return selected
    }

    private fun predictFor(payments: List<Payment>, now: LocalDate): SalaryPrediction? {
        if (payments.size < 2) return null
        val intervals = payments.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.date, b.date) }
        val irregular = intervals.count { it !in 24..38 }
        // Tolerate one late month in a year, but not a random pattern.
        if (irregular > intervals.size / 4) return null
        if (intervals.any { it < 10 }) {
            // Two payments 10 days apart are not a monthly salary... unless one is the late month.
            if (irregular > 1 || payments.size < 4) return null
        }

        val days = payments.map { it.date.dayOfMonth }
        val fromStart = days.map { it - 1 }                                  // 0 = 1st
        val fromEnd = payments.map { p ->                                     // -1 = last day, 0 = 1st of next month
            if (p.date.dayOfMonth <= 15) p.date.dayOfMonth - 1 else p.date.dayOfMonth - p.date.lengthOfMonth() - 1
        }
        val startMedian = median(fromStart)
        val endMedian = median(fromEnd)
        val useEnd = spread(fromEnd, endMedian) < spread(fromStart, startMedian)

        val last = payments.last().date
        fun dateIn(month: LocalDate): LocalDate = if (useEnd && endMedian < 0) {
            month.plusMonths(1).withDayOfMonth(1).plusDays(endMedian.toLong())
        } else {
            val offset = if (useEnd) endMedian else startMedian
            month.withDayOfMonth((offset + 1).coerceIn(1, month.lengthOfMonth()))
        }
        val lastMonth = last.withDayOfMonth(1)
        var predicted = (-1L..2L).map { dateIn(lastMonth.plusMonths(it)) }
            .firstOrNull { it.isAfter(last.plusDays(15)) } ?: dateIn(lastMonth.plusMonths(1))
        if (predicted.isBefore(now)) {
            val monthsBehind = ChronoUnit.MONTHS.between(predicted.withDayOfMonth(1), now.withDayOfMonth(1))
            predicted = dateIn(predicted.withDayOfMonth(1).plusMonths(monthsBehind))
            if (predicted.isBefore(now)) predicted = dateIn(predicted.withDayOfMonth(1).plusMonths(1))
        }

        val recent = payments.takeLast(3)
        val amount = recent.sumOf { it.amount } / recent.size
        val regularity = 1.0 - irregular.toDouble() / intervals.size.coerceAtLeast(1)
        val confidence = ((payments.size.toDouble() / 6.0).coerceAtMost(1.0) * regularity).coerceIn(0.0, 1.0)
        return SalaryPrediction(
            amount = amount,
            nextDate = predicted,
            confidence = confidence,
            merchant = payments.lastOrNull { it.merchant != null }?.merchant,
            daysUntil = ChronoUnit.DAYS.between(now, predicted)
        )
    }

    /** Greedy clustering of merchant-less incomes: amounts within 15% of the cluster's first amount. */
    private fun clusterByAmount(incomes: List<Transaction>): Map<String, List<Transaction>> {
        if (incomes.isEmpty()) return emptyMap()
        val sorted = incomes.sortedBy { it.amountPositive }
        val clusters = LinkedHashMap<String, MutableList<Transaction>>()
        var current: MutableList<Transaction>? = null
        var base = 0L
        for (tx in sorted) {
            if (current == null || tx.amountPositive > base + base * 15 / 100) {
                base = tx.amountPositive
                current = mutableListOf()
                clusters["a:$base"] = current
            }
            current.add(tx)
        }
        return clusters
    }

    private fun median(values: List<Int>): Int {
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    private fun spread(values: List<Int>, center: Int): Double = values.sumOf { kotlin.math.abs(it - center) }.toDouble() / values.size

    private fun logResult(txCount: Int, incomeCount: Int, candidateCount: Int, selected: SalaryPrediction?) {
        FinanceDebugLogger.logCalc(
            "salary.predict",
            linkedMapOf(
                "txCount" to txCount,
                "incomeCount" to incomeCount,
                "candidateCount" to candidateCount,
                "selectedAmount" to (selected?.amount ?: 0L),
                "selectedDate" to selected?.nextDate,
                "selectedDaysUntil" to selected?.daysUntil,
                "selectedConfidence" to "%.3f".format(com.finora.app.core.compat.Locale.US, selected?.confidence ?: 0.0)
            )
        )
    }

    private companion object {
        const val HISTORY_DAYS = 400L
    }
}
