package com.finora.app.domain.usecase.forecast

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.ForecastPoint
import com.finora.app.domain.model.ForecastResult
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class ComputeForecastUseCase @Inject constructor() {
    operator fun invoke(
        currentBalance: Double,
        recentTransactions: List<Transaction>,
        recurringRules: List<RecurringRule>,
        horizonDays: Int = 90
    ): ForecastResult {
        val effectiveHorizon = horizonDays.coerceAtLeast(1)
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val endHorizon = today.plusDays(effectiveHorizon.toLong())

        val recurringNetByDate = mutableMapOf<LocalDate, Double>()
        recurringRules.filter { it.isActive }.forEach { rule ->
            var nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
            while (nextDate.isBefore(today)) nextDate = rule.cadence.advance(nextDate)
            while (!nextDate.isAfter(endHorizon)) {
                val signed = if (rule.type == TransactionType.INCOME) rule.amountPositive else -rule.amountPositive
                recurringNetByDate[nextDate] = (recurringNetByDate[nextDate] ?: 0.0) + signed
                nextDate = rule.cadence.advance(nextDate)
            }
        }

        val windowStart = today.minusDays(30)
        val dailyNetByDate = recentTransactions
            .asSequence()
            .map { t ->
                val date = Instant.ofEpochMilli(t.occurredAt).atZone(zoneId).toLocalDate()
                val signed = if (t.type == TransactionType.INCOME) t.amountPositive else -t.amountPositive
                date to signed
            }
            .filter { (date, _) -> !date.isBefore(windowStart) && date.isBefore(today) }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, amounts) -> amounts.sum() }

        val observedDays = dailyNetByDate.size
        val baselineDailyNet = if (observedDays == 0) 0.0 else dailyNetByDate.values.sum() / 30.0
        val conservativeBaselineDailyNet = baselineDailyNet * 0.90 - (kotlin.math.abs(baselineDailyNet) * 0.05)
        val confidence = when {
            observedDays >= 21 -> ConfidenceLevel.HIGH
            observedDays >= 10 -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }

        val points = mutableListOf<ForecastPoint>()
        var runningBalance = currentBalance
        var lowestPoint: ForecastPoint? = null

        for (i in 0..effectiveHorizon) {
            val currentDate = today.plusDays(i.toLong())
            runningBalance += recurringNetByDate[currentDate] ?: 0.0
            if (i > 0) runningBalance += conservativeBaselineDailyNet

            val pointConfidence = when {
                i <= 30 -> confidence
                i <= 60 -> when (confidence) {
                    ConfidenceLevel.HIGH -> ConfidenceLevel.MEDIUM
                    else -> ConfidenceLevel.LOW
                }
                else -> ConfidenceLevel.LOW
            }

            val point = ForecastPoint(date = currentDate, projectedBalance = runningBalance, confidence = pointConfidence, bufferApplied = true)
            points.add(point)
            if (lowestPoint == null || runningBalance < lowestPoint.projectedBalance) lowestPoint = point
        }

        val divergencePercent = if (currentBalance != 0.0 && points.size > 30) {
            val baselineAt30 = currentBalance + baselineDailyNet * 30
            kotlin.math.abs((points[30].projectedBalance - baselineAt30) / currentBalance) * 100
        } else 0.0

        return ForecastResult(
            points = points,
            lowestPoint = lowestPoint,
            lowestPointDate = lowestPoint?.date,
            isNegativeProjected = (lowestPoint?.projectedBalance ?: 0.0) < 0,
            divergenceDetected = divergencePercent > 15.0,
            divergencePercent = divergencePercent
        )
    }
}

private fun Cadence.advance(date: LocalDate): LocalDate = when (this) {
    Cadence.DAILY -> date.plusDays(1)
    Cadence.WEEKLY -> date.plusWeeks(1)
    Cadence.BIWEEKLY -> date.plusWeeks(2)
    Cadence.MONTHLY -> date.plusMonths(1)
    Cadence.YEARLY -> date.plusYears(1)
}
