package com.finora.app.features.budgets

import com.finora.app.domain.model.BudgetPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import com.finora.app.core.time.LocalDate

class BudgetHistoryLabelTest {
    private val today = LocalDate.of(2026, 12, 10)

    private fun label(period: BudgetPeriod, start: LocalDate, end: LocalDate, current: Boolean = false) =
        BudgetHistoryViewModel.periodLabel(period, BudgetPeriods.Window(start, end), today, current)

    @Test
    fun `calendar month is named in full, capitalised`() {
        assertEquals("Novembre", label(BudgetPeriod.MONTHLY, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun `payday cycle takes the month it mostly covers`() {
        assertEquals("Décembre (en cours)", label(BudgetPeriod.MONTHLY, LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 25), current = true))
    }

    @Test
    fun `another year shows the year`() {
        assertEquals("Octobre 2025", label(BudgetPeriod.MONTHLY, LocalDate.of(2025, 10, 1), LocalDate.of(2025, 11, 1)))
    }

    @Test
    fun `week is named by its first day`() {
        assertEquals("Semaine du 30 novembre", label(BudgetPeriod.WEEKLY, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 7)))
    }
}
