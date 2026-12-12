package com.finora.app.domain.usecase.debt

import com.finora.app.domain.model.Cadence
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ChronoUnit

data class ReimbursementPlan(
    val cadence: Cadence,
    val amountPerPeriod: Long,
    val totalPeriods: Int,
    val estimatedMonths: Double,
    val monthlyImpact: Long,
    val isAffordable: Boolean,
    val tag: String,
    /**
     * Amount of the final payment. Every other payment is [amountPerPeriod]; the last one takes the
     * remainder so that the plan repays exactly the debt (never less, never more).
     */
    val lastPaymentAmount: Long = amountPerPeriod
) {
    val totalAmount: Long get() = amountPerPeriod * (totalPeriods - 1).coerceAtLeast(0) + lastPaymentAmount
}

class SuggestDebtReimbursementUseCase() {

    operator fun invoke(
        debtAmount: Long,
        deadlineDate: Long?,
        dailySafeSpend: Long,
        startDate: LocalDate? = null,
        now: LocalDate = LocalDate.now()
    ): List<ReimbursementPlan> {
        if (debtAmount <= 0L) return emptyList()
        val effectiveStart = startDate ?: now

        return if (deadlineDate != null) {
            val deadline = runCatching {
                com.finora.app.core.time.Instant.ofEpochMilli(deadlineDate).atZone(com.finora.app.core.time.ZoneId.systemDefault()).toLocalDate()
            }.getOrNull() ?: effectiveStart
            val totalDays = ChronoUnit.DAYS.between(effectiveStart, deadline).coerceAtLeast(1)
            val totalMonths = (totalDays / 30.0).coerceAtLeast(1.0)
            listOf(
                buildPlan(Cadence.WEEKLY, debtAmount, periods = totalDays / 7, totalMonths, dailySafeSpend, "Progressif"),
                buildPlan(Cadence.MONTHLY, debtAmount, periods = totalDays / 30, totalMonths, dailySafeSpend, "Équilibré"),
                buildPlan(Cadence.BIMONTHLY, debtAmount, periods = totalDays / 60, totalMonths, dailySafeSpend, "Flexible")
            )
        } else {
            val horizonMonths = 12.0
            listOf(
                buildPlan(Cadence.WEEKLY, debtAmount, periods = 52, horizonMonths, dailySafeSpend, "Progressif"),
                buildPlan(Cadence.MONTHLY, debtAmount, periods = 12, horizonMonths, dailySafeSpend, "Équilibré"),
                buildPlan(Cadence.BIMONTHLY, debtAmount, periods = 6, horizonMonths, dailySafeSpend, "Flexible")
            )
        }
    }

    /**
     * Splits [debtAmount] into at most [periods] payments (at least one): equal payments rounded up,
     * the last one taking the remainder, so the total is exactly the debt.
     */
    private fun buildPlan(
        cadence: Cadence,
        debtAmount: Long,
        periods: Long,
        estimatedMonths: Double,
        dailySafeSpend: Long,
        tag: String
    ): ReimbursementPlan {
        val maxPeriods = periods.coerceIn(1L, debtAmount)
        val perPeriod = (debtAmount + maxPeriods - 1) / maxPeriods
        val totalPeriods = (debtAmount + perPeriod - 1) / perPeriod
        val last = debtAmount - perPeriod * (totalPeriods - 1)
        return buildPlan(cadence, perPeriod, totalPeriods.toInt(), estimatedMonths, dailySafeSpend, tag, last)
    }

    private fun buildPlan(
        cadence: Cadence,
        amountPerPeriod: Long,
        totalPeriods: Int,
        estimatedMonths: Double,
        dailySafeSpend: Long,
        tag: String,
        lastPaymentAmount: Long
    ): ReimbursementPlan {
        val monthlyImpact: Long = when (cadence) {
            Cadence.WEEKLY -> (amountPerPeriod.toDouble() * 4.345).toLong()
            Cadence.BIMONTHLY -> amountPerPeriod / 2
            Cadence.MONTHLY -> amountPerPeriod
            Cadence.DAILY -> amountPerPeriod * 30
            Cadence.BIWEEKLY -> amountPerPeriod * 2
            Cadence.YEARLY -> amountPerPeriod / 12
        }
        val monthlySafeSpend = dailySafeSpend * 30
        val isAffordable = monthlyImpact <= (monthlySafeSpend * 50L) / 100L
        return ReimbursementPlan(
            cadence = cadence,
            amountPerPeriod = amountPerPeriod,
            totalPeriods = totalPeriods,
            estimatedMonths = estimatedMonths,
            monthlyImpact = monthlyImpact,
            isAffordable = isAffordable,
            tag = tag,
            lastPaymentAmount = lastPaymentAmount
        )
    }
}
