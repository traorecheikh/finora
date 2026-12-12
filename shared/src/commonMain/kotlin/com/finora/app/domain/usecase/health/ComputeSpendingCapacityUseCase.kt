package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.effectiveAnchorDay
import com.finora.app.domain.model.firstOnOrAfter
import com.finora.app.domain.model.nextLocalDate
import com.finora.app.domain.usecase.shared.buildExpenseWindowProfile
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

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

class ComputeSpendingCapacityUseCase() {
    operator fun invoke(
        currentBalance: Long,
        transactions: List<Transaction>,
        budgets: List<Budget>,
        recurringRules: List<RecurringRule>,
        payday: Int,
        now: LocalDate = LocalDate.now(ZoneId.systemDefault())
    ): SpendingCapacityMetrics {
        val zoneId = ZoneId.systemDefault()
        // Payday 29-31 means "that day, or the last day of shorter months".
        val safePayday = payday.coerceIn(1, 31)
        fun paydayIn(month: LocalDate): LocalDate = month.withDayOfMonth(minOf(safePayday, month.lengthOfMonth()))
        val thisMonthPayday = paydayIn(now)
        val paydayStartDate =
            if (!now.isBefore(thisMonthPayday)) thisMonthPayday
            else paydayIn(now.minusMonths(1))
        val paydayStartMs = paydayStartDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val weekStart = now.minusDays(now.dayOfWeek.value - 1L)
        val weekStartMs = weekStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val weekEndMs = weekStart.plusWeeks(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nextPaydayDate =
            if (now.isBefore(thisMonthPayday)) thisMonthPayday
            else paydayIn(now.plusMonths(1))
        val paydayEndMs = nextPaydayDate.atStartOfDay(zoneId).toInstant().toEpochMilli()

        // One pass over the transactions for every budget (instead of one pass per budget).
        var globalSinceWeek = 0L
        var globalSincePayday = 0L
        val byCategorySinceWeek = HashMap<Long, Long>()
        val byCategorySincePayday = HashMap<Long, Long>()
        val todayMs = now.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val tomorrowMs = now.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        var todayExpense = 0L
        val minStartMs = minOf(paydayStartMs, weekStartMs)
        for (tx in transactions) {
            if (tx.type != TransactionType.EXPENSE || tx.occurredAt < minStartMs) continue
            val amount = tx.amountPositive
            // Half-open windows [start, end): an expense dated ahead belongs to its own period.
            if (tx.occurredAt >= paydayStartMs && tx.occurredAt < paydayEndMs) {
                globalSincePayday += amount
                byCategorySincePayday[tx.categoryId] = (byCategorySincePayday[tx.categoryId] ?: 0L) + amount
            }
            if (tx.occurredAt >= weekStartMs && tx.occurredAt < weekEndMs) {
                globalSinceWeek += amount
                byCategorySinceWeek[tx.categoryId] = (byCategorySinceWeek[tx.categoryId] ?: 0L) + amount
            }
            if (tx.occurredAt in todayMs until tomorrowMs) todayExpense += amount
        }

        val budgetStatuses = budgets.map { budget ->
            val weekly = budget.period == BudgetPeriod.WEEKLY
            val spent = if (budget.scope.key == "global") {
                if (weekly) globalSinceWeek else globalSincePayday
            } else {
                val map = if (weekly) byCategorySinceWeek else byCategorySincePayday
                budget.categoryId?.let { map[it] } ?: 0L
            }
            BudgetStatus(budget, spent)
        }

        val overshoot = budgetStatuses.sumOf { (it.spent - it.effectiveLimit).coerceAtLeast(0L) }

        // Occurrences from today to payday. A stale nextDate (worker not run for months) is jumped
        // forward arithmetically, so old daily rules are still reserved instead of silently dropped.
        val recurringUntilPayday = recurringRules
            .asSequence()
            .filter { it.isActive && it.type == TransactionType.EXPENSE && it.amountPositive > 0L }
            .sumOf { rule ->
                val start = rule.nextLocalDate(zoneId) ?: return@sumOf 0L
                val anchor = rule.effectiveAnchorDay(zoneId)
                val echeance = rule.echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
                var nextDate = rule.cadence.firstOnOrAfter(start, now, anchor)
                var total = 0L
                var guard = 0
                while (!nextDate.isAfter(nextPaydayDate) && guard < 400) {
                    if (echeance != null && nextDate.isAfter(echeance)) break
                    total += rule.amountPositive
                    nextDate = rule.cadence.advance(nextDate, anchor)
                    guard++
                }
                total
            }

        val bufferUntilPayday = currentBalance - recurringUntilPayday
        val daysUntilPayday = com.finora.app.core.time.ChronoUnit.DAYS.between(now, nextPaydayDate).coerceAtLeast(1L)
        // The balance already has today's expenses taken out: spread the start-of-day buffer, then
        // subtract today's spending once (below), not twice.
        val dailySafeSpendRaw = ((bufferUntilPayday + todayExpense) / daysUntilPayday).coerceAtLeast(0L)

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
