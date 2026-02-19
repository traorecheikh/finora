package com.finora.app.domain.usecase.forecast

import com.finora.app.domain.model.*
import com.finora.app.domain.repository.BudgetRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

class ComputeForecastUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val recurringRuleRepository: RecurringRuleRepository
) {
    fun invoke(
        currentBalance: Double,
        recentTransactions: List<Transaction>,
        recurringRules: List<RecurringRule>,
        horizonDays: Int = 90
    ): ForecastResult {

        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val endHorizon = today.plusDays(horizonDays.toLong())

        // 1. Generate all future transaction events from recurring rules
        val events = mutableListOf<ForecastEvent>()

        recurringRules.filter { it.isActive }.forEach { rule ->
            var nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()

            // If nextDate is in the past, we should probably catch up or ignore?
            // For simplicity, let's assume nextDate is the next valid occurrence.
            // If it's before today, we fast forward.
            while (nextDate.isBefore(today)) {
                nextDate = advanceDate(nextDate, rule.cadence)
            }

            while (!nextDate.isAfter(endHorizon)) {
                val amount = if (rule.type == TransactionType.INCOME) rule.amountPositive else -rule.amountPositive
                events.add(ForecastEvent(nextDate, amount))
                nextDate = advanceDate(nextDate, rule.cadence)
            }
        }

        // 2. Simulate balance day by day
        val points = mutableListOf<ForecastPoint>()
        var runningBalance = currentBalance
        var lowestPoint: ForecastPoint? = null

        // Map events by date for O(1) lookup during iteration
        val eventsByDate = events.groupBy { it.date }

        for (i in 0..horizonDays) {
            val currentDate = today.plusDays(i.toLong())
            val dailyEvents = eventsByDate[currentDate] ?: emptyList()

            dailyEvents.forEach { event ->
                runningBalance += event.amount
            }

            val point = ForecastPoint(
                date = currentDate,
                projectedBalance = runningBalance,
                confidence = ConfidenceLevel.MEDIUM, // Placeholder logic
                bufferApplied = false
            )
            points.add(point)

            if (lowestPoint == null || runningBalance < lowestPoint.projectedBalance) {
                lowestPoint = point
            }
        }

        return ForecastResult(
            points = points,
            lowestPoint = lowestPoint,
            lowestPointDate = lowestPoint?.date,
            isNegativeProjected = (lowestPoint?.projectedBalance ?: 0.0) < 0,
            divergenceDetected = false,
            divergencePercent = 0.0
        )
    }

    private fun advanceDate(date: LocalDate, cadence: String): LocalDate {
        return when (cadence.lowercase()) {
            "weekly", "hebdomadaire" -> date.plusWeeks(1)
            "monthly", "mensuel" -> date.plusMonths(1)
            "yearly", "annuel" -> date.plusYears(1)
            "daily", "quotidien" -> date.plusDays(1)
            "biweekly", "bi-hebdomadaire" -> date.plusWeeks(2)
            else -> date.plusMonths(1) // Default to monthly if unknown
        }
    }

    private data class ForecastEvent(val date: LocalDate, val amount: Double)
}
