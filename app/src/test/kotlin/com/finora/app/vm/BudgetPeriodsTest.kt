package com.finora.app.vm

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.budgets.BudgetPeriods
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BudgetPeriodsTest {
    private val zone = ZoneId.of("UTC")

    private fun expense(date: LocalDate, amount: Long, categoryId: Long = 1L) = Transaction(
        occurredAt = date.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000,
        amountPositive = amount, type = TransactionType.EXPENSE, categoryId = categoryId
    )

    @Test
    fun `monthly window is the payday cycle, half open`() {
        val w = BudgetPeriods.window(BudgetPeriod.MONTHLY, payday = 25, date = LocalDate.of(2026, 12, 7))
        assertEquals(LocalDate.of(2026, 11, 25), w.start)
        assertEquals(LocalDate.of(2026, 12, 25), w.endExclusive)
        val prev = BudgetPeriods.window(BudgetPeriod.MONTHLY, 25, LocalDate.of(2026, 12, 7), 1)
        assertEquals(LocalDate.of(2026, 10, 25), prev.start)
        assertEquals(w.start, prev.endExclusive)
    }

    @Test
    fun `payday 31 is clamped to short months`() {
        val w = BudgetPeriods.window(BudgetPeriod.MONTHLY, payday = 31, date = LocalDate.of(2026, 3, 10))
        assertEquals(LocalDate.of(2026, 2, 28), w.start)
        assertEquals(LocalDate.of(2026, 3, 31), w.endExclusive)
    }

    @Test
    fun `carryover uses previous cycle and ignores createdAt (restore safe)`() {
        val today = LocalDate.of(2026, 12, 7)
        val budget = Budget(
            period = BudgetPeriod.MONTHLY, scope = BudgetScope.CATEGORY, categoryId = 1L,
            limitAmount = 100_000, rolloverPolicy = RolloverPolicy.CARRYOVER,
            createdAt = today.atStartOfDay(zone).toInstant().toEpochMilli() // as after a restore
        )
        val expenses = listOf(
            expense(LocalDate.of(2026, 11, 1), 60_000), // previous cycle (Oct 25 - Nov 25)
            expense(LocalDate.of(2026, 11, 30), 10_000), // current cycle
            expense(LocalDate.of(2026, 11, 30), 99_000, categoryId = 2L) // other category
        )
        val status = BudgetPeriods.status(budget, expenses, payday = 25, today = today, zoneId = zone)
        assertEquals(10_000L, status.spent)
        assertEquals(140_000L, status.effectiveLimit)
    }

    @Test
    fun `no spending means zero spent`() {
        val budget = Budget(period = BudgetPeriod.WEEKLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 10_000, rolloverPolicy = RolloverPolicy.NONE)
        val status = BudgetPeriods.status(budget, emptyList(), 1, LocalDate.of(2026, 12, 7), zone)
        assertEquals(0L, status.spent)
        assertEquals(10_000L, status.effectiveLimit)
    }
}
