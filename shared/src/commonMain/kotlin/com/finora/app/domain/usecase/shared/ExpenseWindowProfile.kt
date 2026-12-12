package com.finora.app.domain.usecase.shared

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlin.math.roundToLong

data class ExpenseWindowProfile(
    val rawTotal: Long,
    val adjustedTotal: Long,
    val outlierThreshold: Long,
    val outlierCount: Int,
    val dailyAdjustedTotals: Map<LocalDate, Long>
)

fun buildExpenseWindowProfile(
    transactions: List<Transaction>,
    now: LocalDate,
    zoneId: ZoneId = ZoneId.systemDefault(),
    windowDays: Int = 30,
    includeToday: Boolean = true
): ExpenseWindowProfile {
    val endExclusive = if (includeToday) now.plusDays(1) else now
    val startInclusive = endExclusive.minusDays(windowDays.toLong())

    // Compare raw epoch millis against the window bounds; only in-window rows pay for a date conversion.
    val startMs = startInclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val endMs = endExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
    val expenses = ArrayList<Transaction>()
    for (tx in transactions) {
        if (tx.type == TransactionType.EXPENSE && tx.occurredAt >= startMs && tx.occurredAt < endMs && tx.source != "initial") {
            expenses += tx
        }
    }

    val threshold = inferExpenseOutlierThreshold(expenses)
    var outlierCount = 0
    var rawTotal = 0L
    var adjustedTotal = 0L
    val dailyAdjustedTotals = linkedMapOf<LocalDate, Long>()

    expenses.forEach { tx ->
        rawTotal += tx.amountPositive
        val adjustedAmount = if (threshold == Long.MAX_VALUE) {
            tx.amountPositive
        } else {
            tx.amountPositive.coerceAtMost(threshold)
        }
        if (adjustedAmount < tx.amountPositive) outlierCount++
        adjustedTotal += adjustedAmount
        val date = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
        dailyAdjustedTotals[date] = (dailyAdjustedTotals[date] ?: 0L) + adjustedAmount
    }

    return ExpenseWindowProfile(
        rawTotal = rawTotal,
        adjustedTotal = adjustedTotal,
        outlierThreshold = threshold,
        outlierCount = outlierCount,
        dailyAdjustedTotals = dailyAdjustedTotals
    )
}

private fun inferExpenseOutlierThreshold(expenses: List<Transaction>): Long {
    val amounts = expenses
        .map { it.amountPositive }
        .filter { it > 0L }
        .sorted()

    if (amounts.size < 6) return Long.MAX_VALUE

    val median = percentile(amounts, 0.50)
    val p90 = percentile(amounts, 0.90)
    val p95 = percentile(amounts, 0.95)

    val inferred = maxOf(
        median * 8.0,
        p90 * 1.5,
        p95 * 1.2,
        25_000.0
    ).roundToLong()

    return inferred.coerceAtLeast(1L)
}

private fun percentile(sortedAmounts: List<Long>, percentile: Double): Double {
    if (sortedAmounts.isEmpty()) return 0.0
    if (sortedAmounts.size == 1) return sortedAmounts.first().toDouble()

    val clamped = percentile.coerceIn(0.0, 1.0)
    val position = clamped * (sortedAmounts.size - 1)
    val lowerIndex = position.toInt()
    val upperIndex = kotlin.math.ceil(position).toInt().coerceAtMost(sortedAmounts.lastIndex)
    if (lowerIndex == upperIndex) return sortedAmounts[lowerIndex].toDouble()

    val weight = position - lowerIndex
    val lower = sortedAmounts[lowerIndex].toDouble()
    val upper = sortedAmounts[upperIndex].toDouble()
    return lower + (upper - lower) * weight
}
