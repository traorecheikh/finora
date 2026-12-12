package com.finora.app.vm

import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.bilan.BilanViewModel
import com.finora.app.features.budgets.BudgetPeriods
import com.finora.app.features.home.HomeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.ZoneId

/** "Ce mois" on Home / Bilan follows the payday cycle. */
class PaydayCycleSharedMathTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    private fun tx(d: LocalDate, amount: Long, type: TransactionType, source: String = "manual") =
        Transaction(occurredAt = ms(d) + 3_600_000, amountPositive = amount, type = type, categoryId = 1, source = source)

    @Test fun `home month flow uses the payday cycle and ignores the opening balance`() {
        val today = LocalDate.of(2026, 12, 10)
        val cycle = BudgetPeriods.window(BudgetPeriod.MONTHLY, 25, today) // Nov 25 - Dec 25
        val txs = listOf(
            tx(LocalDate.of(2026, 11, 25), 600_000, TransactionType.INCOME), // salary that opens the cycle
            tx(LocalDate.of(2026, 11, 26), 2_000_000, TransactionType.INCOME, source = "initial"),
            tx(LocalDate.of(2026, 11, 24), 50_000, TransactionType.EXPENSE), // previous cycle
            tx(LocalDate.of(2026, 12, 2), 80_000, TransactionType.EXPENSE),
            tx(LocalDate.of(2026, 12, 25), 70_000, TransactionType.EXPENSE), // next cycle
        )
        val (income, expense) = HomeViewModel.cycleFlow(txs, cycle.startMs(zone), cycle.endMs(zone))
        assertEquals(600_000L, income)
        assertEquals(80_000L, expense)
    }

    @Test fun `payday 1 keeps the calendar month`() {
        val cycle = BudgetPeriods.window(BudgetPeriod.MONTHLY, 1, LocalDate.of(2026, 12, 10))
        assertEquals(LocalDate.of(2026, 12, 1), cycle.start)
        assertEquals(LocalDate.of(2027, 1, 1), cycle.endExclusive)
        assertEquals(YearMonth.of(2026, 12), BilanViewModel.monthOfCycle(cycle))
    }

    @Test fun `bilan names the month holding most of the cycle`() {
        val c1 = BudgetPeriods.window(BudgetPeriod.MONTHLY, 25, LocalDate.of(2026, 12, 10))
        assertEquals(YearMonth.of(2026, 12), BilanViewModel.monthOfCycle(c1))
        val c2 = BudgetPeriods.window(BudgetPeriod.MONTHLY, 25, LocalDate.of(2026, 12, 27))
        assertEquals(YearMonth.of(2027, 1), BilanViewModel.monthOfCycle(c2))
        val c3 = BudgetPeriods.window(BudgetPeriod.MONTHLY, 5, LocalDate.of(2026, 12, 27))
        assertEquals(YearMonth.of(2026, 12), BilanViewModel.monthOfCycle(c3))
    }
}
