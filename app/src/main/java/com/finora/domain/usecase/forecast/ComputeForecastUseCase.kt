package com.finora.domain.usecase.forecast

import com.finora.domain.model.ConfidenceLevel
import com.finora.domain.model.ForecastPoint
import com.finora.domain.model.ForecastResult
import com.finora.domain.model.RecurringRule
import com.finora.domain.model.Transaction
import com.finora.domain.model.TransactionType
import java.time.LocalDate
import javax.inject.Inject

class ComputeForecastUseCase @Inject constructor() {

    operator fun invoke(
        currentBalance: Double,
        recentTransactions: List<Transaction>,
        recurringRules: List<RecurringRule>,
        horizonDays: Int = 90,
        previousForecast: List<ForecastPoint>? = null,
    ): ForecastResult {

        val conservativeMonthlyIncome  = computeConservativeMonthlyIncome(recentTransactions)
        val estimatedMonthlyExpense    = computeEstimatedMonthlyExpense(recentTransactions)

        // TODO: Implement the forecast projection algorithm.
        //
        // You need to project balance day-by-day for `horizonDays` using:
        //   - conservativeMonthlyIncome (baseline, below median to be conservative)
        //   - estimatedMonthlyExpense (rolling average)
        //   - recurringRules (inject fixed future cash flows on their nextDate)
        //   - a dynamic safety buffer (reduce projected income by X% for uncertainty)
        //
        // Key decisions:
        //   1. How conservative should the income baseline be? (P25? P50? rolling 3-month min?)
        //   2. How large is the dynamic buffer? (5%? 10%? variable by confidence?)
        //   3. How do you assign ConfidenceLevel per point?
        //      (HIGH = first 30 days, MEDIUM = 31-60, LOW = 61-90 is one approach)
        //   4. How do you detect divergence vs a previous forecast?
        //
        // Target: ~8-12 lines of core projection logic inside the day loop.

        val points = buildList {
            var balance = currentBalance
            val dailyNetEstimate = (conservativeMonthlyIncome - estimatedMonthlyExpense) / 30
            val today = LocalDate.now()
            for (dayOffset in 0 until horizonDays) {
                val date = today.plusDays(dayOffset.toLong())
                val recurringForDay = recurringRules
                    .filter { it.active && it.nextDate == date }
                    .sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
                balance += dailyNetEstimate + recurringForDay
                add(
                    ForecastPoint(
                        date             = date,
                        projectedBalance = balance,
                        confidence       = confidenceForDay(dayOffset),
                        bufferApplied    = true,
                    )
                )
            }
        }

        val lowestPoint = points.minByOrNull { it.projectedBalance }
        val divergencePercent = computeDivergence(points, previousForecast)

        return ForecastResult(
            points               = points,
            lowestPoint          = lowestPoint,
            lowestPointDate      = lowestPoint?.date,
            isNegativeProjected  = lowestPoint?.projectedBalance?.let { it < 0 } ?: false,
            divergenceDetected   = divergencePercent > DIVERGENCE_THRESHOLD,
            divergencePercent    = divergencePercent,
        )
    }

    private fun computeConservativeMonthlyIncome(transactions: List<Transaction>): Double {
        val monthlyIncomes = transactions
            .filter { it.type == TransactionType.INCOME }
            .groupBy { it.occurredAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate().withDayOfMonth(1) }
            .values
            .map { it.sumOf { t -> t.amountPositive } }
        return monthlyIncomes.sorted().firstOrNull() ?: 0.0   // minimum month = conservative
    }

    private fun computeEstimatedMonthlyExpense(transactions: List<Transaction>): Double {
        val monthlyExpenses = transactions
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.occurredAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate().withDayOfMonth(1) }
            .values
            .map { it.sumOf { t -> t.amountPositive } }
        return if (monthlyExpenses.isEmpty()) 0.0 else monthlyExpenses.average()
    }

    private fun confidenceForDay(dayOffset: Int): ConfidenceLevel = when {
        dayOffset < 30 -> ConfidenceLevel.HIGH
        dayOffset < 60 -> ConfidenceLevel.MEDIUM
        else           -> ConfidenceLevel.LOW
    }

    private fun computeDivergence(
        current: List<ForecastPoint>,
        previous: List<ForecastPoint>?,
    ): Double {
        if (previous.isNullOrEmpty()) return 0.0
        val today = LocalDate.now()
        val prevToday = previous.firstOrNull { it.date == today } ?: return 0.0
        val currToday = current.firstOrNull { it.date == today } ?: return 0.0
        if (prevToday.projectedBalance == 0.0) return 0.0
        return Math.abs(currToday.projectedBalance - prevToday.projectedBalance) / prevToday.projectedBalance
    }

    companion object {
        private const val DIVERGENCE_THRESHOLD = 0.15   // 15% gap triggers recalibration card
    }
}
