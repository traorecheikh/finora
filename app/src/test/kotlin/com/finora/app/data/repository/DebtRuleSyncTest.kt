package com.finora.app.data.repository

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class DebtRuleSyncTest {
    private val zone = ZoneId.systemDefault()
    private fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun rule(next: LocalDate, anchor: Int) = RecurringRule(
        id = 1, label = "Remboursement", type = TransactionType.EXPENSE, amountPositive = 25_000,
        cadence = Cadence.MONTHLY, nextDate = ms(next), isActive = false, anchorDay = anchor,
    )

    @Test fun `reopened plan skips missed dates and resumes after today`() {
        val today = LocalDate.of(2026, 12, 10)
        val resumed = DebtRuleSync.resumed(rule(LocalDate.of(2026, 9, 5), 5), today, zone)
        assertTrue(resumed.isActive)
        assertEquals(ms(LocalDate.of(2027, 1, 5)), resumed.nextDate)
    }

    @Test fun `plan due later this month keeps that date`() {
        val today = LocalDate.of(2026, 12, 10)
        assertEquals(ms(LocalDate.of(2026, 12, 20)), DebtRuleSync.resumed(rule(LocalDate.of(2026, 12, 20), 20), today, zone).nextDate)
    }

    @Test fun `a plan due today is not booked again today`() {
        val today = LocalDate.of(2026, 12, 10)
        assertEquals(ms(LocalDate.of(2027, 1, 10)), DebtRuleSync.resumed(rule(today, 10), today, zone).nextDate)
    }
}
