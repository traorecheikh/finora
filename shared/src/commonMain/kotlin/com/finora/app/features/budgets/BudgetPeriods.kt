package com.finora.app.features.budgets

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.ZoneId

/**
 * One definition of a budget period, used by the budget screen, the budget history
 * and home:
 *  - WEEKLY : Monday 00:00 to next Monday 00:00
 *  - MONTHLY: payday cycle, from payday (clamped to the month length) to next payday
 * All windows are half-open [start, endExclusive).
 */
object BudgetPeriods {

    data class Window(val start: LocalDate, val endExclusive: LocalDate) {
        fun startMs(zoneId: ZoneId): Long = start.atStartOfDay(zoneId).toInstant().toEpochMilli()
        fun endMs(zoneId: ZoneId): Long = endExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private fun paydayIn(month: YearMonth, payday: Int): LocalDate =
        month.atDay(payday.coerceIn(1, 31).coerceAtMost(month.lengthOfMonth()))

    /** Start of the payday cycle that contains [date]. */
    fun cycleStart(date: LocalDate, payday: Int): LocalDate {
        val thisMonth = paydayIn(YearMonth.from(date), payday)
        return if (date.isBefore(thisMonth)) paydayIn(YearMonth.from(date).minusMonths(1), payday) else thisMonth
    }

    /** Window of [period] containing [date], shifted back by [periodsBack]. */
    fun window(period: BudgetPeriod, payday: Int, date: LocalDate, periodsBack: Int = 0): Window = when (period) {
        BudgetPeriod.WEEKLY -> {
            val monday = date.minusDays(date.dayOfWeek.value - 1L).minusWeeks(periodsBack.toLong())
            Window(monday, monday.plusWeeks(1))
        }
        BudgetPeriod.MONTHLY -> {
            val startMonth = YearMonth.from(cycleStart(date, payday)).minusMonths(periodsBack.toLong())
            Window(paydayIn(startMonth, payday), paydayIn(startMonth.plusMonths(1), payday))
        }
    }

    /** Earliest instant needed to compute current + previous periods of [budgets]. */
    fun earliestNeededStart(budgets: List<Budget>, payday: Int, today: LocalDate): LocalDate {
        val weekly = window(BudgetPeriod.WEEKLY, payday, today, 1).start
        val monthly = window(BudgetPeriod.MONTHLY, payday, today, 1).start
        return if (budgets.isEmpty()) minOf(weekly, monthly) else budgets.minOf { b ->
            if (b.period == BudgetPeriod.WEEKLY) weekly else monthly
        }
    }

    fun spentIn(budget: Budget, expenses: List<Transaction>, window: Window, zoneId: ZoneId): Long {
        val startMs = window.startMs(zoneId)
        val endMs = window.endMs(zoneId)
        return expenses.asSequence()
            .filter { it.type == TransactionType.EXPENSE }
            .filter { it.occurredAt >= startMs && it.occurredAt < endMs }
            .filter { budget.scope == BudgetScope.GLOBAL || it.categoryId == budget.categoryId }
            .sumOf { it.amountPositive }
    }

    /**
     * Status for the current period. CARRYOVER adds what was left (or removes the
     * overspend) of the previous period only, and only when the budget already existed
     * then: a budget created during the current period starts at its plain limit instead
     * of limit + an untouched (fully "unspent") previous period.
     * Backups keep Budget.createdAt (restore copies the column), so a restored budget keeps
     * its carryover; only a backup without that column gets "now" and loses one carry.
     */
    fun status(budget: Budget, expenses: List<Transaction>, payday: Int, today: LocalDate, zoneId: ZoneId): BudgetStatus {
        val current = window(budget.period, payday, today)
        val spent = spentIn(budget, expenses, current, zoneId)
        val previous = window(budget.period, payday, today, 1)
        val existedBefore = budget.createdAt < previous.endMs(zoneId)
        val carry = if (budget.rolloverPolicy == RolloverPolicy.CARRYOVER && existedBefore) {
            budget.limitAmount - spentIn(budget, expenses, previous, zoneId)
        } else 0L
        val daysLeft = com.finora.app.core.time.ChronoUnit.DAYS.between(today, current.endExclusive).toInt().coerceAtLeast(1)
        return BudgetStatus(budget = budget, spent = spent, effectiveLimit = budget.limitAmount + carry, daysLeft = daysLeft)
    }

    fun statuses(budgets: List<Budget>, expenses: List<Transaction>, payday: Int, today: LocalDate, zoneId: ZoneId): List<BudgetStatus> =
        budgets.map { status(it, expenses, payday, today, zoneId) }
}
