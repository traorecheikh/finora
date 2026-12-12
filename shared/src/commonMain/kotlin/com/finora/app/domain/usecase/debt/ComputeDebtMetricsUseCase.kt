package com.finora.app.domain.usecase.debt

import com.finora.app.core.compat.Math

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlin.math.ln

data class DebtMetrics(
    val debt: Debt,
    val paidAmount: Long,
    val progressFraction: Float,
    val nextPaymentDate: LocalDate?,
    val nextPaymentAmount: Long,
    val estimatedPayoffDate: LocalDate?,
    val totalPaymentsLeft: Int,
    val monthlyImpact: Long,
    /** True when each payment is not larger than the interest it accrues: the debt never shrinks. */
    val neverPaidOff: Boolean = false
)

class ComputeDebtMetricsUseCase() {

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

        var neverPaidOff = false
        if (recurringRule != null && recurringRule.amountPositive > 0L) {
            val P = debt.remainingAmount.coerceAtLeast(0L).toDouble()
            val M = recurringRule.amountPositive.toDouble()
            val annualRate = debt.interestRatePercent
            val periods: Double? = if (annualRate != null && annualRate > 0.0) {
                val periodsPerYear = when (recurringRule.cadence) {
                    Cadence.MONTHLY -> 12.0
                    Cadence.WEEKLY -> 52.0
                    Cadence.BIWEEKLY -> 26.0
                    Cadence.BIMONTHLY -> 6.0
                    Cadence.DAILY -> 365.0
                    Cadence.YEARLY -> 1.0
                }
                val r = annualRate / 100.0 / periodsPerYear
                when {
                    P <= 0.0 -> 0.0
                    // Payment does not even cover the interest: the balance grows forever.
                    !r.isFinite() || M <= r * P -> null
                    else -> kotlin.math.ceil(-ln(1.0 - r * P / M) / ln(1.0 + r))
                }
            } else {
                kotlin.math.ceil(P / M)
            }
            if (periods == null || !periods.isFinite()) {
                neverPaidOff = true
                totalPaymentsLeft = 0
                estimatedPayoffDate = null
            } else {
                val periodsLeft = periods.coerceAtLeast(0.0).toLong()
                totalPaymentsLeft = periodsLeft.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                // Arithmetic jump (no loop): a 1 FCFA/day plan on a huge debt must not hang or overflow.
                estimatedPayoffDate = payoffDateAfter(nextPaymentDate ?: now, recurringRule, (periodsLeft - 1).coerceAtLeast(0))
            }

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
            monthlyImpact = monthlyImpact,
            neverPaidOff = neverPaidOff
        )
    }

    /** Date of the payment [steps] occurrences after [first]; null if it is beyond the calendar. */
    private fun payoffDateAfter(first: LocalDate, rule: RecurringRule, steps: Long): LocalDate? = runCatching {
        val anchor = rule.effectiveAnchorDay()
        when (rule.cadence) {
            Cadence.DAILY -> first.plusDays(steps)
            Cadence.WEEKLY -> first.plusWeeks(steps)
            Cadence.BIWEEKLY -> first.plusWeeks(Math.multiplyExact(steps, 2L))
            Cadence.MONTHLY, Cadence.BIMONTHLY, Cadence.YEARLY -> {
                val months = when (rule.cadence) { Cadence.MONTHLY -> 1L; Cadence.BIMONTHLY -> 2L; else -> 12L }
                val d = first.plusMonths(Math.multiplyExact(steps, months))
                d.withDayOfMonth(anchor.coerceIn(1, 31).coerceAtMost(d.lengthOfMonth()))
            }
        }
    }.getOrNull()
}
