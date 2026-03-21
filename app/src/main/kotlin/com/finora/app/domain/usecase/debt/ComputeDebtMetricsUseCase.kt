package com.finora.app.domain.usecase.debt

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.RecurringRule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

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
            val periodsLeft = kotlin.math.ceil(
                debt.remainingAmount.toDouble() / recurringRule.amountPositive.toDouble()
            ).toInt().coerceAtLeast(0)
            totalPaymentsLeft = periodsLeft
            var payoffDate = nextPaymentDate ?: now
            repeat(periodsLeft) { payoffDate = recurringRule.cadence.advance(payoffDate) }
            estimatedPayoffDate = payoffDate

            monthlyImpact = when (recurringRule.cadence) {
                Cadence.WEEKLY -> recurringRule.amountPositive * 4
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
