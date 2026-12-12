package com.finora.app.domain.usecase.forecast

import com.finora.app.core.compat.currentTimeMillis
import com.finora.app.core.compat.format

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.domain.model.ConfidenceLevel
import com.finora.app.domain.model.ForecastPoint
import com.finora.app.domain.model.ForecastResult
import com.finora.app.domain.model.PromotionEvent
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.promotionEvents
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.firstOnOrAfter
import com.finora.app.domain.model.nextLocalDate
import com.finora.app.domain.usecase.shared.buildExpenseWindowProfile
import com.finora.app.domain.usecase.forecast.SalaryPrediction
import com.finora.app.core.time.DayOfWeek
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong

class ComputeForecastUseCase() {
    operator fun invoke(
        currentBalance: Long,
        recentTransactions: List<Transaction>,
        recurringRules: List<RecurringRule>,
        horizonDays: Int = 90,
        conservatism: Float = 1.0f,
        predictedSalary: SalaryPrediction? = null
    ): ForecastResult {
        val effectiveHorizon = horizonDays.coerceAtLeast(1)
        // NaN/negative/absurd user settings fall back to neutral instead of crashing or inverting.
        val conservatism = if (conservatism.isFinite()) conservatism.coerceIn(0f, 5f) else 1.0f
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val endHorizon = today.plusDays(effectiveHorizon.toLong())

        val recurringNetByDate = mutableMapOf<LocalDate, Long>()
        recurringRules.filter { it.isActive }.forEach { rule ->
            // Stale or corrupt nextDate (even epoch 0) is jumped to today in O(1), never dropped.
            val anchor = rule.effectiveAnchorDay(zoneId)
            val start = rule.nextLocalDate(zoneId) ?: return@forEach
            var nextDate = rule.cadence.firstOnOrAfter(start, today, anchor)
            val echeanceDate = rule.echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            var guard = 0
            while (!nextDate.isAfter(endHorizon) && guard < 5000) {
                if (echeanceDate != null && nextDate.isAfter(echeanceDate)) break
                val signed = if (rule.type == TransactionType.INCOME) rule.amountPositive else -rule.amountPositive
                recurringNetByDate[nextDate] = (recurringNetByDate[nextDate] ?: 0L) + signed
                nextDate = rule.cadence.advance(nextDate, anchor)
                guard++
            }
        }

        // Project predicted salary only when no explicit recurring income rule already exists.
        // This avoids counting salary twice (recurring rule + prediction).
        if (
            predictedSalary != null &&
            predictedSalary.amount > 0 &&
            shouldInjectPredictedSalary(predictedSalary, recurringRules)
        ) {
            var nextDate = predictedSalary.nextDate
            var guard = 0
            while (!nextDate.isAfter(endHorizon) && guard < 36) { // cap to 3 years
                recurringNetByDate[nextDate] = (recurringNetByDate[nextDate] ?: 0L) + predictedSalary.amount
                nextDate = nextDate.plusMonths(1)
                guard++
            }
        }

        val historyWindowDays = 30
        val historyStart = today.minusDays(historyWindowDays.toLong())
        val expenseProfile = buildExpenseWindowProfile(
            transactions = recentTransactions,
            now = today,
            zoneId = zoneId,
            windowDays = historyWindowDays,
            includeToday = false
        )
        val historicalExpenseByDate = expenseProfile.dailyAdjustedTotals

        val historyStartMs = historyStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayStartMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val observedDays = recentTransactions
            .asSequence()
            .filter { it.occurredAt >= historyStartMs && it.occurredAt < todayStartMs && it.source != "initial" }
            .map { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            .toSet()
            .size

        val historicalSeries = (1..historyWindowDays).map { daysBack ->
            val date = today.minusDays(daysBack.toLong())
            date to -(historicalExpenseByDate[date] ?: 0L)
        }

        val coverageRatio = observedDays.toDouble() / historyWindowDays.toDouble()
        
        val incomeRules = recurringRules.filter { it.isActive && it.type == TransactionType.INCOME }
        val ruleMonthlyIncome = incomeRules.sumOf { monthlyAmountForRule(it) }
        val txIncomeMonthly = run {
            val thirtyDaysAgoMs = today.minusDays(30).atStartOfDay(zoneId).toInstant().toEpochMilli()
            recentTransactions.filter { it.type == TransactionType.INCOME && it.source != "initial" && it.occurredAt >= thirtyDaysAgoMs }.sumOf { it.amountPositive }.toDouble()
        }
        val txExpenseMonthly = run {
            expenseProfile.adjustedTotal.toDouble()
        }
        val totalMonthlyIncome = maxOf(ruleMonthlyIncome, txIncomeMonthly).coerceAtLeast(1.0)
        
        val actualDailyAvg = historicalSeries.sumOf { (_, amt) -> if (amt < 0L) abs(amt).toDouble() else 0.0 } / historyWindowDays.toDouble()
        val priorDailyAvg = if (txExpenseMonthly > 0.0) {
            txExpenseMonthly / 30.0
        } else {
            (totalMonthlyIncome * 0.35) / 30.0
        }
        
        val weight = (observedDays.toDouble() / 15.0).coerceIn(0.1, 1.0)
        val smartDailySpend = -((actualDailyAvg * weight) + (priorDailyAvg * (1.0 - weight)))

        val weekdayDayCount = (1..historyWindowDays).count { d -> !today.minusDays(d.toLong()).isWeekend() }.coerceAtLeast(1)
        val weekendDayCount = (1..historyWindowDays).count { d -> today.minusDays(d.toLong()).isWeekend() }.coerceAtLeast(1)
        val weekdayBaselineRaw: Double
        val weekendBaselineRaw: Double

        if (observedDays >= 5) {
            weekdayBaselineRaw = historicalSeries
                .filterNot { (date, _) -> date.isWeekend() }
                .sumOf { (_, amt) -> if (amt < 0L) amt.toDouble() else 0.0 } / weekdayDayCount
            weekendBaselineRaw = historicalSeries
                .filter { (date, _) -> date.isWeekend() }
                .sumOf { (_, amt) -> if (amt < 0L) amt.toDouble() else 0.0 } / weekendDayCount
        } else {
            weekdayBaselineRaw = smartDailySpend
            weekendBaselineRaw = smartDailySpend
        }

        val overallBaselineRaw = (weekdayBaselineRaw * 5 + weekendBaselineRaw * 2) / 7.0
        val neutralWeekdayBaseline = if (weekdayBaselineRaw == 0.0) overallBaselineRaw else weekdayBaselineRaw
        val neutralWeekendBaseline = if (weekendBaselineRaw == 0.0) overallBaselineRaw else weekendBaselineRaw
        val conservativeWeekdayBaseline = conservativeAdjust(neutralWeekdayBaseline, coverageRatio, conservatism)
        val conservativeWeekendBaseline = conservativeAdjust(neutralWeekendBaseline, coverageRatio, conservatism)

        val historyWindowStartMs = historyStart.atStartOfDay().atZone(com.finora.app.core.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val historyWindowStart = recentTransactions.filter { it.occurredAt >= historyWindowStartMs }.minOfOrNull { it.occurredAt } ?: currentTimeMillis()
        val historyAgeDays = ((currentTimeMillis() - historyWindowStart) / (24 * 3600 * 1000)).toInt()
        val hasActiveRules = recurringRules.any { it.isActive }

        val confidence = when {
            observedDays >= 20 && coverageRatio >= 0.65 && historyAgeDays >= 25 -> ConfidenceLevel.HIGH
            observedDays >= 8 && coverageRatio >= 0.25 && historyAgeDays >= 10 -> ConfidenceLevel.MEDIUM
            observedDays <= 3 && hasActiveRules -> ConfidenceLevel.MEDIUM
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

            val pointConfidence = if (i == 0) ConfidenceLevel.HIGH else when {
                i <= 14 -> confidence
                i <= 45 -> downgradeConfidence(confidence)
                else -> ConfidenceLevel.LOW
            }

            val point = ForecastPoint(
                date = currentDate,
                projectedBalance = if (runningBalance.isFinite()) runningBalance.roundToLong() else 0L,
                confidence = pointConfidence,
                bufferApplied = i > 0
            )
            points.add(point)
            if (lowestPoint == null || runningBalance < lowestPoint.projectedBalance.toDouble()) lowestPoint = point
        }

        val suggestions = mutableListOf<com.finora.app.domain.model.ActionableSuggestion>()
        if (lowestPoint != null && lowestPoint.projectedBalance < 0) {
            val problemDate = lowestPoint.date
            val relevantRules = recurringRules.filter { it.isActive && it.type == TransactionType.EXPENSE }
            relevantRules.forEach { rule ->
                val anchor = rule.effectiveAnchorDay(zoneId)
                val start = rule.nextLocalDate(zoneId) ?: return@forEach
                var occurrenceDate = rule.cadence.firstOnOrAfter(start, today, anchor)
                var guard = 0
                while (!occurrenceDate.isAfter(problemDate) && guard++ < 400) {
                    if (rule.amountPositive > abs(lowestPoint.projectedBalance) * 0.3) {
                        suggestions.add(
                            com.finora.app.domain.model.ActionableSuggestion(
                                title = "Reporter cette dépense",
                                ruleLabel = rule.label,
                                amount = rule.amountPositive,
                                targetDate = occurrenceDate,
                                impactDays = 3
                            )
                        )
                    }
                    occurrenceDate = rule.cadence.advance(occurrenceDate, anchor)
                }
            }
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

        val result = ForecastResult(
            points = points,
            lowestPoint = lowestPoint,
            lowestPointDate = lowestPoint?.date,
            isNegativeProjected = (lowestPoint?.projectedBalance ?: 0L) < 0L,
            divergenceDetected = divergencePercent > 15.0,
            divergencePercent = divergencePercent,
            suggestions = suggestions.sortedByDescending { it.amount }.take(2)
        )

        val recurringIncomeCount = recurringRules.count { it.isActive && it.type == TransactionType.INCOME }
        val recurringExpenseCount = recurringRules.count { it.isActive && it.type == TransactionType.EXPENSE }
        val recurringIncomeHorizon = recurringNetByDate.values.filter { it > 0L }.sum()
        val recurringExpenseHorizonAbs = recurringNetByDate.values.filter { it < 0L }.sum().let { kotlin.math.abs(it) }
        val predictedSalaryInjected = predictedSalary != null &&
            predictedSalary.amount > 0 &&
            recurringNetByDate[predictedSalary.nextDate] != null
        val activeRuleSchedule = recurringRules
            .filter { it.isActive }
            .sortedBy { it.nextDate }
            .joinToString(";") { rule ->
                val next = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
                "${rule.id}:${rule.type}:${rule.amountPositive}:${rule.cadence.key}:$next"
            }
        FinanceDebugLogger.logCalc(
            "forecast.compute",
            linkedMapOf(
                "currentBalance" to currentBalance,
                "horizonDays" to effectiveHorizon,
                "txCount" to recentTransactions.size,
                "ruleCount" to recurringRules.size,
                "activeIncomeRules" to recurringIncomeCount,
                "activeExpenseRules" to recurringExpenseCount,
                "predSalaryAmount" to (predictedSalary?.amount ?: 0L),
                "predSalaryDate" to predictedSalary?.nextDate,
                "predSalaryDaysUntil" to predictedSalary?.nextDate?.let { ChronoUnit.DAYS.between(today, it) },
                "predSalaryInjected" to predictedSalaryInjected,
                "conservatism" to "%.2f".format(com.finora.app.core.compat.Locale.US, conservatism),
                "observedDays30" to observedDays,
                "coverageRatio" to "%.3f".format(com.finora.app.core.compat.Locale.US, coverageRatio),
                "expenseOutlierThreshold" to if (expenseProfile.outlierThreshold == Long.MAX_VALUE) "none" else expenseProfile.outlierThreshold,
                "expenseOutlierCount" to expenseProfile.outlierCount,
                "expenseRaw30" to expenseProfile.rawTotal,
                "expenseAdjusted30" to expenseProfile.adjustedTotal,
                "weekdayBaseline" to weekdayBaselineRaw.roundToLong(),
                "weekendBaseline" to weekendBaselineRaw.roundToLong(),
                "consWeekdayBaseline" to conservativeWeekdayBaseline.roundToLong(),
                "consWeekendBaseline" to conservativeWeekendBaseline.roundToLong(),
                "recIncomeHorizon" to recurringIncomeHorizon,
                "recExpenseHorizon" to recurringExpenseHorizonAbs,
                "activeRuleSchedule" to activeRuleSchedule,
                "lowestPoint" to (lowestPoint?.projectedBalance ?: currentBalance),
                "lowestDate" to lowestPoint?.date,
                "isNegative" to result.isNegativeProjected,
                "suggestions" to result.suggestions.size
            )
        )
        FinanceDebugLogger.logForecastPoints(
            scope = "forecast.compute",
            points = points,
            lowestPointDate = result.lowestPointDate,
            isNegative = result.isNegativeProjected,
            divergencePercent = result.divergencePercent
        )
        return result
    }
}

data class ProjectionSetupStatus(
    val isComplete: Boolean,
    val missingIncomeRuleIds: List<Long>
)

fun projectionSetupStatus(recurringRules: List<RecurringRule>): ProjectionSetupStatus {
    val hasActiveIncomeRule = recurringRules.any { it.isActive && it.type == TransactionType.INCOME }
    return ProjectionSetupStatus(
        isComplete = hasActiveIncomeRule,
        missingIncomeRuleIds = emptyList()
    )
}

fun computeHypothetical5yProjection(
    currentBalance: Long,
    recurringRules: List<RecurringRule>,
    defaultAnnualGrowthPct: Double = 6.0
): Long {
    val zoneId = ZoneId.systemDefault()
    val today = LocalDate.now(zoneId)
    val endHorizon = today.plusYears(5)
    val recurringNetByDate = mutableMapOf<LocalDate, Double>()

    recurringRules.filter { it.isActive && it.type == TransactionType.INCOME }.forEach { rule ->
        val anchor = rule.effectiveAnchorDay(zoneId)
        var occurrence = rule.cadence.firstOnOrAfter(rule.nextLocalDate(zoneId) ?: return@forEach, today, anchor)

        var amount = rule.amountPositive.toDouble()
        val events = rule.promotionEvents().sortedBy { it.effectiveDateEpochMs }
        var eventIdx = 0
        var growthYearCursor = today.year
        val growthPct = rule.hypothesisAnnualGrowthRatePct ?: defaultAnnualGrowthPct
        var guard = 0
        while (!occurrence.isAfter(endHorizon) && guard < 4000) {
            while (eventIdx < events.size) {
                val evDate = Instant.ofEpochMilli(events[eventIdx].effectiveDateEpochMs).atZone(zoneId).toLocalDate()
                if (evDate.isAfter(occurrence)) break
                amount *= events[eventIdx].multiplier
                eventIdx++
            }
            while (growthYearCursor < occurrence.year) {
                amount *= (1.0 + (growthPct / 100.0))
                growthYearCursor++
            }
            recurringNetByDate[occurrence] = (recurringNetByDate[occurrence] ?: 0.0) + amount
            occurrence = rule.cadence.advance(occurrence, anchor)
            guard++
        }
    }

    recurringRules.filter { it.isActive && it.type == TransactionType.EXPENSE }.forEach { rule ->
        val anchor = rule.effectiveAnchorDay(zoneId)
        var occurrence = rule.cadence.firstOnOrAfter(rule.nextLocalDate(zoneId) ?: return@forEach, today, anchor)
        var guard = 0
        while (!occurrence.isAfter(endHorizon) && guard < 4000) {
            recurringNetByDate[occurrence] = (recurringNetByDate[occurrence] ?: 0.0) - rule.amountPositive.toDouble()
            occurrence = rule.cadence.advance(occurrence, anchor)
            guard++
        }
    }

    var running = currentBalance.toDouble()
    var cursor = today
    while (!cursor.isAfter(endHorizon)) {
        running += recurringNetByDate[cursor] ?: 0.0
        cursor = cursor.plusDays(1)
    }
    return if (running.isFinite()) running.roundToLong() else 0L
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

private fun conservativeAdjust(net: Double, coverageRatio: Double, userMultiplier: Float = 1.0f): Double {
    val uncertainty = (1.0 - coverageRatio).coerceIn(0.0, 1.0)
    val positiveDampening = (0.08 + (0.14 * uncertainty)) * userMultiplier.toDouble().coerceAtLeast(0.1)
    val negativePenalty = (0.04 + (0.12 * uncertainty)) * userMultiplier.toDouble()
    return if (net >= 0.0) {
        net * (1.0 - positiveDampening)
    } else {
        net * (1.0 + negativePenalty)
    }
}

private fun monthlyAmountForRule(rule: RecurringRule): Double = when (rule.cadence) {
    com.finora.app.domain.model.Cadence.DAILY -> rule.amountPositive * 30.0
    com.finora.app.domain.model.Cadence.WEEKLY -> rule.amountPositive * 4.345
    com.finora.app.domain.model.Cadence.BIWEEKLY -> rule.amountPositive * 2.1725
    com.finora.app.domain.model.Cadence.BIMONTHLY -> rule.amountPositive / 2.0
    com.finora.app.domain.model.Cadence.MONTHLY -> rule.amountPositive.toDouble()
    com.finora.app.domain.model.Cadence.YEARLY -> rule.amountPositive / 12.0
}

private fun shouldInjectPredictedSalary(
    predictedSalary: SalaryPrediction,
    recurringRules: List<RecurringRule>
): Boolean {
    val zoneId = ZoneId.systemDefault()
    val recurringIncomeRules = recurringRules.filter { it.isActive && it.type == TransactionType.INCOME }
    if (recurringIncomeRules.isEmpty()) return true

    // Skip prediction only if an existing recurring income is both:
    // 1) close in amount and 2) close in next payout date.
    // This prevents suppressing a legit near-term salary prediction when a stale/misaligned rule exists.
    val overlappingRuleExists = recurringIncomeRules.any { rule ->
        val diffRatio = kotlin.math.abs(rule.amountPositive - predictedSalary.amount).toDouble() /
            maxOf(predictedSalary.amount.toDouble(), 1.0)
        if (diffRatio > 0.20) return@any false

        val ruleDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
        val dateGap = kotlin.math.abs(com.finora.app.core.time.ChronoUnit.DAYS.between(ruleDate, predictedSalary.nextDate))
        dateGap <= 7
    }
    return !overlappingRuleExists
}
