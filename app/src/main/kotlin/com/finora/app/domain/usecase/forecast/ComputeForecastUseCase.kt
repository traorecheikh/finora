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
            
            // 1. Catch up overdue payments (add them to TODAY)
            while (nextDate.isBefore(today) && guard < 1000) {
                val signed = if (rule.type == TransactionType.INCOME) rule.amountPositive else -rule.amountPositive
                recurringNetByDate[today] = (recurringNetByDate[today] ?: 0L) + signed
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
        val winsorizedValues = winsorize(
            values = historicalSeries.map { it.second },
            lowerPercentile = 0.10,
            upperPercentile = 0.90
        )
        val winsorizedSeries = historicalSeries.mapIndexed { index, (date, _) ->
            date to winsorizedValues[index]
        }

        val observedDays = historicalNetByDate.size
        val coverageRatio = observedDays.toDouble() / historyWindowDays.toDouble()
        val weekdayBaselineRaw = winsorizedSeries
            .filterNot { (date, _) -> date.isWeekend() }
            .map { (_, amount) -> amount.toDouble() }
            .averageOrZero()
        val weekendBaselineRaw = winsorizedSeries
            .filter { (date, _) -> date.isWeekend() }
            .map { (_, amount) -> amount.toDouble() }
            .averageOrZero()
        val overallBaselineRaw = winsorizedValues.map { it.toDouble() }.averageOrZero()
        val neutralWeekdayBaseline = if (weekdayBaselineRaw == 0.0) overallBaselineRaw else weekdayBaselineRaw
        val neutralWeekendBaseline = if (weekendBaselineRaw == 0.0) overallBaselineRaw else weekendBaselineRaw
        val conservativeWeekdayBaseline = conservativeAdjust(neutralWeekdayBaseline, coverageRatio)
        val conservativeWeekendBaseline = conservativeAdjust(neutralWeekendBaseline, coverageRatio)

        val confidence = when {
            observedDays >= 20 && coverageRatio >= 0.65 -> ConfidenceLevel.HIGH
            observedDays >= 8 && coverageRatio >= 0.25 -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }

        val points = mutableListOf<ForecastPoint>()
        var runningBalance = currentBalance.toDouble()
        var lowestPoint: ForecastPoint? = null

        for (i in 0..effectiveHorizon) {
            val currentDate = today.plusDays(i.toLong())
            runningBalance += (recurringNetByDate[currentDate] ?: 0L).toDouble()
            if (i > 0) {
                runningBalance += baselineForDate(
                    date = currentDate,
                    weekdayBaseline = conservativeWeekdayBaseline,
                    weekendBaseline = conservativeWeekendBaseline
                )
            }

            val pointConfidence = when {
                i <= 30 -> confidence
                i <= 60 -> downgradeConfidence(confidence)
                else -> downgradeConfidence(downgradeConfidence(confidence))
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

private fun winsorize(
    values: List<Long>,
    lowerPercentile: Double,
    upperPercentile: Double
): List<Long> {
    if (values.isEmpty()) return emptyList()
    val sorted = values.sorted()
    val lower = percentile(sorted, lowerPercentile)
    val upper = percentile(sorted, upperPercentile).coerceAtLeast(lower)
    return values.map { value -> value.coerceIn(lower, upper) }
}

private fun percentile(sortedValues: List<Long>, percentile: Double): Long {
    if (sortedValues.isEmpty()) return 0L
    val index = ((sortedValues.size - 1) * percentile)
        .toInt()
        .coerceIn(0, sortedValues.lastIndex)
    return sortedValues[index]
}

private fun List<Double>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()
