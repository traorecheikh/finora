package com.finora.app.domain.usecase.debt

import com.finora.app.domain.model.Cadence
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class ReimbursementPlan(
    val cadence: Cadence,
    val amountPerPeriod: Long,
    val totalPeriods: Int,
    val estimatedMonths: Double,
    val monthlyImpact: Long,
    val isAffordable: Boolean,
    val tag: String
)

class SuggestDebtReimbursementUseCase @Inject constructor() {

    operator fun invoke(
        debtAmount: Long,
        deadlineDate: Long?,
        dailySafeSpend: Long,
        startDate: LocalDate? = null,
        now: LocalDate = LocalDate.now()
    ): List<ReimbursementPlan> {
        val effectiveStart = startDate ?: now
        val plans = mutableListOf<ReimbursementPlan>()

        if (deadlineDate != null) {
            val deadline = java.time.Instant.ofEpochMilli(deadlineDate)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            val totalDays = ChronoUnit.DAYS.between(effectiveStart, deadline).coerceAtLeast(1)
            val totalWeeks = (totalDays / 7.0).coerceAtLeast(1.0)
            val totalBimonths = (totalDays / 60.0).coerceAtLeast(1.0)
            val totalMonths = (totalDays / 30.0).coerceAtLeast(1.0)

            plans += buildPlan(
                cadence = Cadence.WEEKLY,
                amountPerPeriod = (debtAmount / totalWeeks).toLong().coerceAtLeast(1L),
                totalPeriods = totalWeeks.toInt().coerceAtLeast(1),
                estimatedMonths = totalMonths,
                dailySafeSpend = dailySafeSpend,
                tag = "Progressif"
            )
            plans += buildPlan(
                cadence = Cadence.MONTHLY,
                amountPerPeriod = (debtAmount / totalMonths).toLong().coerceAtLeast(1L),
                totalPeriods = totalMonths.toInt().coerceAtLeast(1),
                estimatedMonths = totalMonths,
                dailySafeSpend = dailySafeSpend,
                tag = "Équilibré"
            )
            plans += buildPlan(
                cadence = Cadence.BIMONTHLY,
                amountPerPeriod = (debtAmount / totalBimonths).toLong().coerceAtLeast(1L),
                totalPeriods = totalBimonths.toInt().coerceAtLeast(1),
                estimatedMonths = totalMonths,
                dailySafeSpend = dailySafeSpend,
                tag = "Flexible"
            )
        } else {
            val horizonMonths = 12.0
            plans += buildPlan(
                cadence = Cadence.WEEKLY,
                amountPerPeriod = (debtAmount / 52.0).toLong().coerceAtLeast(1L),
                totalPeriods = 52,
                estimatedMonths = horizonMonths,
                dailySafeSpend = dailySafeSpend,
                tag = "Progressif"
            )
            plans += buildPlan(
                cadence = Cadence.MONTHLY,
                amountPerPeriod = (debtAmount / 12.0).toLong().coerceAtLeast(1L),
                totalPeriods = 12,
                estimatedMonths = horizonMonths,
                dailySafeSpend = dailySafeSpend,
                tag = "Équilibré"
            )
            plans += buildPlan(
                cadence = Cadence.BIMONTHLY,
                amountPerPeriod = (debtAmount / 6.0).toLong().coerceAtLeast(1L),
                totalPeriods = 6,
                estimatedMonths = horizonMonths,
                dailySafeSpend = dailySafeSpend,
                tag = "Flexible"
            )
        }

        return plans
    }

    private fun buildPlan(
        cadence: Cadence,
        amountPerPeriod: Long,
        totalPeriods: Int,
        estimatedMonths: Double,
        dailySafeSpend: Long,
        tag: String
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
            tag = tag
        )
    }
}
