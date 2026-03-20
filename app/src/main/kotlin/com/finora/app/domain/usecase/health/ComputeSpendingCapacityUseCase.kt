package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.shared.buildExpenseWindowProfile
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class SpendingCapacityMetrics(
    val budgetStatuses: List<BudgetStatus>,
    val overshoot: Long,
    val recurringUntilPayday: Long,
    val nextPaydayDate: LocalDate,
    val daysUntilPayday: Long,
    val bufferUntilPayday: Long,
    val dailySafeSpendRaw: Long,
    val todayExpense: Long,
    val dailySafeSpend: Long,
    val burnRateDaily: Long,
    val burnRateMonthly: Long,
    val liquidityRatio: Double
)

class ComputeSpendingCapacityUseCase @Inject constructor() {
    operator fun invoke(
        currentBalance: Long,
        transactions: List<Transaction>,
        budgets: List<Budget>,
        recurringRules: List<RecurringRule>,
        payday: Int,
        now: LocalDate = LocalDate.now(ZoneId.systemDefault())
    ): SpendingCapacityMetrics {
        val zoneId = ZoneId.systemDefault()
        val safePayday = payday.coerceIn(1, 28)
        val paydayStartDate =
            if (now.dayOfMonth >= safePayday) now.withDayOfMonth(safePayday)
            else now.minusMonths(1).withDayOfMonth(safePayday)
        val paydayStartMs = paydayStartDate.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val budgetStatuses = budgets.map { budget ->
            val periodStart = when (budget.period) {
                BudgetPeriod.WEEKLY -> now.minusDays(now.dayOfWeek.value - 1L).atStartOfDay(zoneId).toInstant().toEpochMilli()
                BudgetPeriod.MONTHLY -> paydayStartMs
            }
            val spent = transactions
                .asSequence()
                .filter { it.type == TransactionType.EXPENSE }
                .filter { it.occurredAt >= periodStart }
                .filter { budget.scope.key == "global" || it.categoryId == budget.categoryId }
                .sumOf { it.amountPositive }
            BudgetStatus(budget, spent)
        }

        val overshoot = budgetStatuses.sumOf { (it.spent - it.effectiveLimit).coerceAtLeast(0L) }

        val nextPaydayDate =
            if (now.dayOfMonth < safePayday) now.withDayOfMonth(safePayday)
            else now.plusMonths(1).withDayOfMonth(safePayday)

        val recurringUntilPayday = recurringRules
            .asSequence()
            .filter { it.isActive && it.type == TransactionType.EXPENSE }
            .sumOf { rule ->
                var nextDate = Instant.ofEpochMilli(rule.nextDate).atZone(zoneId).toLocalDate()
                var total = 0L
                var guard = 0
                while (!nextDate.isAfter(nextPaydayDate) && guard < 120) {
                    if (!nextDate.isBefore(now)) total += rule.amountPositive
                    nextDate = rule.cadence.advance(nextDate)
                    guard++
                }
                total
            }

        val bufferUntilPayday = (currentBalance - overshoot - recurringUntilPayday).coerceAtLeast(0L)
        val daysUntilPayday = java.time.temporal.ChronoUnit.DAYS.between(now, nextPaydayDate).coerceAtLeast(1L)
        val dailySafeSpendRaw = (bufferUntilPayday / daysUntilPayday).coerceAtLeast(0L)

        val todayMs = now.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val todayExpense = transactions
            .asSequence()
            .filter { it.type == TransactionType.EXPENSE && it.occurredAt >= todayMs }
            .sumOf { it.amountPositive }
        val dailySafeSpend = (dailySafeSpendRaw - todayExpense).coerceAtLeast(0L)

        val expenseProfile = buildExpenseWindowProfile(
            transactions = transactions,
            now = now,
            zoneId = zoneId,
            windowDays = 30,
            includeToday = true
        )
        val exp30 = expenseProfile.adjustedTotal

        val burnRateDaily = exp30 / 30L
        val burnRateMonthly = exp30
        val liquidityRatio = if (exp30 > 0L) currentBalance.toDouble() / exp30.toDouble() else 10.0

        return SpendingCapacityMetrics(
            budgetStatuses = budgetStatuses,
            overshoot = overshoot,
            recurringUntilPayday = recurringUntilPayday,
            nextPaydayDate = nextPaydayDate,
            daysUntilPayday = daysUntilPayday,
            bufferUntilPayday = bufferUntilPayday,
            dailySafeSpendRaw = dailySafeSpendRaw,
            todayExpense = todayExpense,
            dailySafeSpend = dailySafeSpend,
            burnRateDaily = burnRateDaily,
            burnRateMonthly = burnRateMonthly,
            liquidityRatio = liquidityRatio
        )
    }
}
