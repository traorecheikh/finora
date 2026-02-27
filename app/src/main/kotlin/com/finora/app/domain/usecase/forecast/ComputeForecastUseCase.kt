package com.finora.app.domain.usecase.forecast

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.ForecastPoint
import com.finora.app.domain.model.ForecastResult
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToLong

class ComputeForecastUseCase @Inject constructor() {
    operator fun invoke(
        currentBalance: Long,
        recentTransactions: List<Transaction>,
        recurringRules: List<RecurringRule>,
        horizonDays: Int = 90
    ): ForecastResult {
        val effectiveHorizon = horizonDays.coerceAtLeast(1)
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val endHorizon = today.plusDays(effectiveHorizon.toLong())

        val recurringNetByDate = mutableMapOf<LocalDate, Long>()
        recurringRules.filter { it.isActive }.forEach { rule ->
            var nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
            var guard = 0
            
            // 1. Catch up overdue rule date without injecting historical arrears into today.
            // Adding all missed payments to "today" inflates forecast, runway and safe-to-spend.
            while (nextDate.isBefore(today) && guard < 1000) {
                nextDate = rule.cadence.advance(nextDate)
                guard++
            }
            
            // 2. Project future payments
            while (!nextDate.isAfter(endHorizon)) {
                val signed = if (rule.type == TransactionType.INCOME) rule.amountPositive else -rule.amountPositive
                recurringNetByDate[nextDate] = (recurringNetByDate[nextDate] ?: 0L) + signed
                nextDate = rule.cadence.advance(nextDate)
                guard++
                if (guard >= 2000) break // Safety break
            }
        }

        val historyWindowDays = 30
        val historyStart = today.minusDays(historyWindowDays.toLong())
        val historicalNetByDate = recentTransactions
            .asSequence()
            .filter { it.source != "initial" }
            .map { t ->
                val date = Instant.ofEpochMilli(t.occurredAt).atZone(zoneId).toLocalDate()
                val signed = if (t.type == TransactionType.INCOME) t.amountPositive else -t.amountPositive
                date to signed
            }
            .filter { (date, _) -> !date.isBefore(historyStart) && date.isBefore(today) }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, amounts) -> amounts.sum() }

        val historicalSeries = (1..historyWindowDays).map { daysBack ->
            val date = today.minusDays(daysBack.toLong())
            date to (historicalNetByDate[date] ?: 0L)
        }

        val observedDays = historicalNetByDate.size
        val coverageRatio = observedDays.toDouble() / historyWindowDays.toDouble()
        
        // SAWTOOTH BASELINE: Expense-only average burn rate produces realistic payday-driven projection.
        // median(daily_net) ≈ 0 on sparse data (most days = 0 transactions), giving a flat useless line.
        // When recurring income exists, income spikes are already scheduled as discrete future events
        // via recurringNetByDate, so the baseline should capture spending velocity only.
        val hasRecurringIncome = recurringRules.any { it.isActive && it.type == TransactionType.INCOME }
        val weekdayDayCount = (1..historyWindowDays).count { d -> !today.minusDays(d.toLong()).isWeekend() }.coerceAtLeast(1)
        val weekendDayCount = (1..historyWindowDays).count { d -> today.minusDays(d.toLong()).isWeekend() }.coerceAtLeast(1)
        val weekdayBaselineRaw: Double
        val weekendBaselineRaw: Double
        val overallBaselineRaw: Double

        if (hasRecurringIncome) {
            weekdayBaselineRaw = historicalSeries
                .filterNot { (date, _) -> date.isWeekend() }
                .sumOf { (_, amt) -> if (amt < 0L) amt.toDouble() else 0.0 } / weekdayDayCount
            weekendBaselineRaw = historicalSeries
                .filter { (date, _) -> date.isWeekend() }
                .sumOf { (_, amt) -> if (amt < 0L) amt.toDouble() else 0.0 } / weekendDayCount
            overallBaselineRaw = historicalSeries
                .sumOf { (_, amt) -> if (amt < 0L) amt.toDouble() else 0.0 } / historyWindowDays
        } else {
            weekdayBaselineRaw = historicalSeries.filterNot { (date, _) -> date.isWeekend() }.map { it.second.toDouble() }.median()
            weekendBaselineRaw = historicalSeries.filter { (date, _) -> date.isWeekend() }.map { it.second.toDouble() }.median()
            overallBaselineRaw = historicalSeries.map { it.second.toDouble() }.median()
        }

        val neutralWeekdayBaseline = if (weekdayBaselineRaw == 0.0) overallBaselineRaw else weekdayBaselineRaw
        val neutralWeekendBaseline = if (weekendBaselineRaw == 0.0) overallBaselineRaw else weekendBaselineRaw
        val conservativeWeekdayBaseline = conservativeAdjust(neutralWeekdayBaseline, coverageRatio)
        val conservativeWeekendBaseline = conservativeAdjust(neutralWeekendBaseline, coverageRatio)

        val historyWindowStart = recentTransactions.minOfOrNull { it.occurredAt } ?: System.currentTimeMillis()
        val historyAgeDays = ((System.currentTimeMillis() - historyWindowStart) / (24 * 3600 * 1000)).toInt()
        val hasActiveRules = recurringRules.any { it.isActive }

        val confidence = when {
            observedDays >= 20 && coverageRatio >= 0.65 && historyAgeDays >= 25 -> ConfidenceLevel.HIGH
            observedDays >= 8 && coverageRatio >= 0.25 && historyAgeDays >= 10 -> ConfidenceLevel.MEDIUM
            observedDays == 0 && hasActiveRules -> ConfidenceLevel.MEDIUM // Rule-based projection with no transaction history yet
            else -> ConfidenceLevel.LOW
        }

        val points = mutableListOf<ForecastPoint>()
        var runningBalance = currentBalance.toDouble()
        var lowestPoint: ForecastPoint? = null

        for (i in 0..effectiveHorizon) {
            val currentDate = today.plusDays(i.toLong())
            val recurringOnDay = recurringNetByDate[currentDate] ?: 0L
            runningBalance += recurringOnDay.toDouble()
            
            if (i > 0) {
                runningBalance += baselineForDate(
                    date = currentDate,
                    weekdayBaseline = conservativeWeekdayBaseline,
                    weekendBaseline = conservativeWeekendBaseline
                )
            }

            // Confidence logic: 
            // 1. If today, it's certain.
            // 2. If it's a rule-only change, we keep high confidence for that delta.
            // 3. The random component decays over time.
            val pointConfidence = if (i == 0) ConfidenceLevel.HIGH else when {
                i <= 14 -> confidence // High trust for first 2 weeks
                i <= 45 -> downgradeConfidence(confidence)
                else -> ConfidenceLevel.LOW // Distrust after 45 days for random spending
            }

            val point = ForecastPoint(
                date = currentDate,
                projectedBalance = runningBalance.roundToLong(),
                confidence = pointConfidence,
                bufferApplied = i > 0
            )
            points.add(point)
            if (lowestPoint == null || runningBalance < lowestPoint.projectedBalance.toDouble()) lowestPoint = point
        }

        val day30Index = minOf(30, effectiveHorizon)
        val pointAt30 = points.getOrNull(day30Index)
        val divergencePercent = if (pointAt30 != null && day30Index > 0) {
            val recurringProjectionAt30 = (0..day30Index).sumOf { day ->
                recurringNetByDate[today.plusDays(day.toLong())] ?: 0L
            }.toDouble()
            val neutralBaselineAt30 = (1..day30Index).sumOf { day ->
                baselineForDate(
                    date = today.plusDays(day.toLong()),
                    weekdayBaseline = neutralWeekdayBaseline,
                    weekendBaseline = neutralWeekendBaseline
                )
            }
            val neutralProjectionAt30 = currentBalance.toDouble() + recurringProjectionAt30 + neutralBaselineAt30
            val delta = abs(pointAt30.projectedBalance.toDouble() - neutralProjectionAt30)
            val activityScale = maxOf(
                abs(neutralWeekdayBaseline),
                abs(neutralWeekendBaseline),
                abs(overallBaselineRaw)
            ) * day30Index.toDouble()
            val normalization = maxOf(
                abs(currentBalance.toDouble()),
                activityScale,
                25_000.0
            )
            (delta / normalization) * 100.0
        } else 0.0

        return ForecastResult(
            points = points,
            lowestPoint = lowestPoint,
            lowestPointDate = lowestPoint?.date,
            isNegativeProjected = (lowestPoint?.projectedBalance ?: 0L) < 0L,
            divergenceDetected = divergencePercent > 15.0,
            divergencePercent = divergencePercent
        )
    }
}

private fun baselineForDate(
    date: LocalDate,
    weekdayBaseline: Double,
    weekendBaseline: Double
): Double {
    return if (date.isWeekend()) weekendBaseline else weekdayBaseline
}

private fun LocalDate.isWeekend(): Boolean {
    return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
}

private fun downgradeConfidence(level: ConfidenceLevel): ConfidenceLevel = when (level) {
    ConfidenceLevel.HIGH -> ConfidenceLevel.MEDIUM
    ConfidenceLevel.MEDIUM, ConfidenceLevel.LOW -> ConfidenceLevel.LOW
}

private fun conservativeAdjust(net: Double, coverageRatio: Double): Double {
    val uncertainty = (1.0 - coverageRatio).coerceIn(0.0, 1.0)
    val positiveDampening = 0.08 + (0.14 * uncertainty)
    val negativePenalty = 0.04 + (0.12 * uncertainty)
    return if (net >= 0.0) {
        net * (1.0 - positiveDampening)
    } else {
        net * (1.0 + negativePenalty)
    }
}

private fun List<Double>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()

private fun List<Double>.median(): Double {
    if (isEmpty()) return 0.0
    val sorted = sorted()
    return if (size % 2 == 0) {
        (sorted[size / 2 - 1] + sorted[size / 2]) / 2.0
    } else {
        sorted[size / 2]
    }
}
