package com.finora.app.domain.usecase.debt

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.RecurringRule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.ln

data class DebtMetrics(
    val debt: Debt,
    val paidAmount: Long,
    val progressFraction: Float,
    val nextPaymentDate: LocalDate?,
    val nextPaymentAmount: Long,
    val estimatedPayoffDate: LocalDate?,
    val totalPaymentsLeft: Int,
    val monthlyImpact: Long
)

class ComputeDebtMetricsUseCase @Inject constructor() {

    operator fun invoke(
        debt: Debt,
        recurringRule: RecurringRule?,
        now: LocalDate = LocalDate.now()
    ): DebtMetrics {
        val paidAmount = (debt.originalAmount - debt.remainingAmount).coerceAtLeast(0L)
        val progressFraction = if (debt.originalAmount > 0L) {
            (paidAmount.toFloat() / debt.originalAmount.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val nextPaymentDate: LocalDate? = recurringRule?.let {
            Instant.ofEpochMilli(it.nextDate).atZone(ZoneId.systemDefault()).toLocalDate()
        }
        val nextPaymentAmount: Long = recurringRule?.amountPositive ?: 0L

        val estimatedPayoffDate: LocalDate?
        val totalPaymentsLeft: Int
        val monthlyImpact: Long

        if (recurringRule != null && recurringRule.amountPositive > 0L) {
            val P = debt.remainingAmount.toDouble()
            val M = recurringRule.amountPositive.toDouble()
            val annualRate = debt.interestRatePercent
            val periodsLeft: Int
            if (annualRate != null && annualRate > 0.0) {
                val periodsPerYear = when (recurringRule.cadence) {
                    Cadence.MONTHLY -> 12.0
                    Cadence.WEEKLY -> 52.0
                    Cadence.BIWEEKLY -> 26.0
                    Cadence.BIMONTHLY -> 6.0
                    Cadence.DAILY -> 365.0
                    Cadence.YEARLY -> 1.0
                }
                val r = annualRate / 100.0 / periodsPerYear
                if (M <= r * P) {
                    periodsLeft = kotlin.math.ceil(P / M).toInt().coerceAtLeast(0)
                } else {
                    periodsLeft = kotlin.math.ceil(-ln(1.0 - r * P / M) / ln(1.0 + r)).toInt().coerceAtLeast(0)
                }
            } else {
                periodsLeft = kotlin.math.ceil(P / M).toInt().coerceAtLeast(0)
            }
            totalPaymentsLeft = periodsLeft
            var payoffDate = nextPaymentDate ?: now
            repeat((periodsLeft - 1).coerceAtLeast(0)) { payoffDate = recurringRule.cadence.advance(payoffDate) }
            estimatedPayoffDate = payoffDate

            monthlyImpact = when (recurringRule.cadence) {
                Cadence.WEEKLY -> (recurringRule.amountPositive.toDouble() * 4.345).toLong()
                Cadence.BIWEEKLY -> recurringRule.amountPositive * 2
                Cadence.BIMONTHLY -> recurringRule.amountPositive / 2
                Cadence.MONTHLY -> recurringRule.amountPositive
                Cadence.DAILY -> recurringRule.amountPositive * 30
                Cadence.YEARLY -> recurringRule.amountPositive / 12
            }
        } else {
            totalPaymentsLeft = 0
            estimatedPayoffDate = debt.deadlineDate?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
            }
            monthlyImpact = 0L
        }

        return DebtMetrics(
            debt = debt,
            paidAmount = paidAmount,
            progressFraction = progressFraction,
            nextPaymentDate = nextPaymentDate,
            nextPaymentAmount = nextPaymentAmount,
            estimatedPayoffDate = estimatedPayoffDate,
            totalPaymentsLeft = totalPaymentsLeft,
            monthlyImpact = monthlyImpact
        )
    }
}
