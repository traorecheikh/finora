package com.finora.app.vm

import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.bilan.BilanViewModel
import com.finora.app.features.budgets.BudgetPeriods
import com.finora.app.features.home.HomeViewModel
import com.finora.app.features.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** "Ce mois" on Home / Bilan follows the payday cycle, and moving the payday moves the salary. */
class PaydayCycleMathTest {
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

    private fun salary(next: LocalDate, anchor: Int? = null, id: Long = 1, cadence: Cadence = Cadence.MONTHLY, type: TransactionType = TransactionType.INCOME) =
        RecurringRule(id = id, label = "Salaire", type = type, amountPositive = 600_000, cadence = cadence, nextDate = ms(next), anchorDay = anchor)

    @Test fun `moving the payday later moves a pending salary within the same month`() {
        val today = LocalDate.of(2026, 12, 10)
        val moved = SettingsViewModel.movePaydayRules(listOf(salary(LocalDate.of(2026, 12, 25), 25)), 25, 30, today, zone)
        assertEquals(1, moved.size)
        assertEquals(30, moved[0].anchorDay)
        assertEquals(LocalDate.of(2026, 12, 30), date(moved[0].nextDate))
        assertEquals("Salaire déplacé au 30", SettingsViewModel.paydayMovedMessage(moved, 30))
    }

    @Test fun `a salary already booked this cycle is not booked twice when the payday moves later`() {
        // Dec 25 salary booked, next one Jan 25; moving to the 30th must not create Dec 30.
        val today = LocalDate.of(2026, 12, 27)
        val moved = SettingsViewModel.movePaydayRules(listOf(salary(LocalDate.of(2027, 1, 25), 25)), 25, 30, today, zone)
        assertEquals(LocalDate.of(2027, 1, 30), date(moved[0].nextDate))
    }

    @Test fun `moving the payday to a day already past this month goes to next month, never the past`() {
        val today = LocalDate.of(2026, 12, 10)
        val moved = SettingsViewModel.movePaydayRules(listOf(salary(LocalDate.of(2026, 12, 25))), 25, 5, today, zone)
        assertEquals(5, moved[0].anchorDay)
        assertEquals(LocalDate.of(2027, 1, 5), date(moved[0].nextDate))
    }

    @Test fun `payday 31 lands on the last day of short months`() {
        val today = LocalDate.of(2027, 2, 3)
        val moved = SettingsViewModel.movePaydayRules(listOf(salary(LocalDate.of(2027, 2, 25), 25)), 25, 31, today, zone)
        assertEquals(31, moved[0].anchorDay)
        assertEquals(LocalDate.of(2027, 2, 28), date(moved[0].nextDate))
    }

    @Test fun `today itself is a valid new date`() {
        val today = LocalDate.of(2026, 12, 10)
        val moved = SettingsViewModel.movePaydayRules(listOf(salary(LocalDate.of(2026, 12, 25), 25)), 25, 10, today, zone)
        assertEquals(today, date(moved[0].nextDate))
    }

    @Test fun `only active monthly incomes on the old payday move`() {
        val today = LocalDate.of(2026, 12, 10)
        val rules = listOf(
            salary(LocalDate.of(2026, 12, 25), 25, id = 1),
            salary(LocalDate.of(2026, 12, 20), 20, id = 2), // other day
            salary(LocalDate.of(2026, 12, 25), 25, id = 3, type = TransactionType.EXPENSE), // rent
            salary(LocalDate.of(2026, 12, 25), 25, id = 4, cadence = Cadence.WEEKLY),
            salary(LocalDate.of(2026, 12, 25), 25, id = 5).copy(isActive = false),
            salary(LocalDate.of(2026, 12, 25), null, id = 6), // anchor derived from nextDate
        )
        val moved = SettingsViewModel.movePaydayRules(rules, 25, 28, today, zone)
        assertEquals(listOf(1L, 6L), moved.map { it.id })
        assertEquals("2 revenus déplacés au 28", SettingsViewModel.paydayMovedMessage(moved, 28))
        assertTrue(SettingsViewModel.movePaydayRules(rules, 25, 25, today, zone).isEmpty())
        assertNull(SettingsViewModel.paydayMovedMessage(emptyList(), 28))
    }
}
