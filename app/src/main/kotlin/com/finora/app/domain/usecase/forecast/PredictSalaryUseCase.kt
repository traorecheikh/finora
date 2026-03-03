package com.finora.app.domain.usecase.forecast

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class SalaryPrediction(
    val amount: Long,
    val nextDate: LocalDate,
    val confidence: Double,
    val merchant: String?,
    val daysUntil: Long
)

class PredictSalaryUseCase @Inject constructor() {
    operator fun invoke(transactions: List<Transaction>): SalaryPrediction? {
        val zoneId = ZoneId.systemDefault()
        val now = LocalDate.now(zoneId)
        
        // 1. Filter large income transactions (Potential salaries)
        // Usually > 50,000 FCFA for it to be a main income in many contexts, but let's be flexible
        val incomes = transactions
            .filter { it.type == TransactionType.INCOME && it.source != "initial" }
            .sortedByDescending { it.occurredAt }
            
        if (incomes.isEmpty()) {
            FinanceDebugLogger.logCalc(
                "salary.predict",
                linkedMapOf(
                    "txCount" to transactions.size,
                    "incomeCount" to 0,
                    "groupCount" to 0,
                    "candidateCount" to 0,
                    "selectedAmount" to 0L,
                    "selectedDate" to null
                )
            )
            return null
        }
        
        // 2. Group by merchant or amount similarity (within 5% range)
        val groups = incomes
            .filter { it.normalizedMerchant != null }
            .groupBy { it.normalizedMerchant!! }
        
        val candidates = groups.mapNotNull { (key, group) ->
            if (group.size < 2) return@mapNotNull null
            
            val dates = group.map { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            val intervals = mutableListOf<Long>()
            for (i in 0 until dates.size - 1) {
                intervals.add(ChronoUnit.DAYS.between(dates[i+1], dates[i]))
            }
            
            // Check for monthly periodicity (approx 25-35 days)
            val isMonthly = intervals.all { it in 25..35 }
            if (!isMonthly) return@mapNotNull null
            
            val avgAmount = group.map { it.amountPositive }.average().toLong()
            val lastDate = dates.first()
            
            // Calculate average day of month
            val avgDayOfMonth = dates.map { it.dayOfMonth }.average().toInt()
            
            // Predict next date: lastDate + 1 month, but target the average day of month
            var predictedDate = lastDate.plusMonths(1)
            try {
                predictedDate = predictedDate.withDayOfMonth(avgDayOfMonth.coerceIn(1, predictedDate.lengthOfMonth()))
            } catch (e: Exception) {
                // Fallback to simple month advance if dayOfMonth is invalid (e.g. 31st)
            }
            
            // If predicted date is in the past, move it forward
            while (predictedDate.isBefore(now)) {
                predictedDate = predictedDate.plusMonths(1)
            }
            
            val confidence = (group.size.toDouble() / 6.0).coerceAtMost(1.0)
            
            SalaryPrediction(
                amount = avgAmount,
                nextDate = predictedDate,
                confidence = confidence,
                merchant = group.first().merchant,
                daysUntil = ChronoUnit.DAYS.between(now, predictedDate)
            )
        }.sortedByDescending { it.confidence }
        
        val selected = candidates.firstOrNull()
        FinanceDebugLogger.logCalc(
            "salary.predict",
            linkedMapOf(
                "txCount" to transactions.size,
                "incomeCount" to incomes.size,
                "groupCount" to groups.size,
                "candidateCount" to candidates.size,
                "selectedAmount" to (selected?.amount ?: 0L),
                "selectedDate" to selected?.nextDate,
                "selectedDaysUntil" to selected?.daysUntil,
                "selectedConfidence" to "%.3f".format(java.util.Locale.US, selected?.confidence ?: 0.0),
                "selectedMerchant" to selected?.merchant
            )
        )
        return selected
    }
}
