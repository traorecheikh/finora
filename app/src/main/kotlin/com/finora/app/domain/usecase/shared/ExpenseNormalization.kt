package com.finora.app.domain.usecase.shared

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ExpenseNormalizationProfile(
    val dailyTotals: Map<LocalDate, Long>,
    val normalizedDailyTotals: Map<LocalDate, Long>,
    val normalizedTotal: Long,
    val outlierDays: Set<LocalDate>,
    val outlierTransactionCount: Int
)

fun buildExpenseNormalizationProfile(
    transactions: List<Transaction>,
    today: LocalDate,
    zoneId: ZoneId,
    historyWindowDays: Int = 30
): ExpenseNormalizationProfile {
    val historyStart = today.minusDays(historyWindowDays.toLong())
    val expenseTxs = transactions
        .asSequence()
        .filter { it.source != "initial" }
        .filter { it.type == TransactionType.EXPENSE }
        .filter {
            val date = Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate()
            !date.isBefore(historyStart) && date.isBefore(today)
        }
        .toList()

    if (expenseTxs.isEmpty()) {
        return ExpenseNormalizationProfile(
            dailyTotals = emptyMap(),
            normalizedDailyTotals = emptyMap(),
            normalizedTotal = 0L,
            outlierDays = emptySet(),
            outlierTransactionCount = 0
        )
    }

    val expenseTxAmounts = expenseTxs.map { it.amountPositive }.sorted()
    val medianTxAmount = median(expenseTxAmounts)
    val txP90 = percentile(expenseTxAmounts, 0.90)
    val transactionOutlierThreshold = maxOf(
        50_000L,
        medianTxAmount * 12L,
        txP90 * 2L
    )

    val dailyTotals = expenseTxs
        .groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
        .mapValues { (_, txsForDay) -> txsForDay.sumOf { it.amountPositive } }

    val dailyAmounts = dailyTotals.values.filter { it > 0L }.sorted()
    val medianDayAmount = median(dailyAmounts)
    val dayP85 = percentile(dailyAmounts, 0.85)
    val dailyOutlierThreshold = maxOf(
        25_000L,
        medianDayAmount * 4L,
        dayP85 * 2L
    )

    val normalizedDailyTotals = dailyTotals.mapValues { (_, amount) ->
        amount.coerceAtMost(dailyOutlierThreshold)
    }
    val outlierDays = dailyTotals
        .filterValues { it > dailyOutlierThreshold }
        .keys
    val outlierTransactionCount = expenseTxs.count { it.amountPositive > transactionOutlierThreshold }

    return ExpenseNormalizationProfile(
        dailyTotals = dailyTotals,
        normalizedDailyTotals = normalizedDailyTotals,
        normalizedTotal = normalizedDailyTotals.values.sum(),
        outlierDays = outlierDays,
        outlierTransactionCount = outlierTransactionCount
    )
}

private fun median(values: List<Long>): Long {
    if (values.isEmpty()) return 0L
    val middle = values.size / 2
    return if (values.size % 2 == 0) {
        (values[middle - 1] + values[middle]) / 2L
    } else {
        values[middle]
    }
}

private fun percentile(values: List<Long>, percentile: Double): Long {
    if (values.isEmpty()) return 0L
    val index = ((values.lastIndex) * percentile).toInt().coerceIn(0, values.lastIndex)
    return values[index]
}
