package com.finora.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class RecurringAnchorDayTest {
    private val zone = ZoneId.systemDefault()

    private fun rule(date: LocalDate, anchorDay: Int?) = RecurringRule(
        label = "Loyer", type = TransactionType.EXPENSE, amountPositive = 1_000, cadence = Cadence.MONTHLY,
        nextDate = date.atStartOfDay(zone).toInstant().toEpochMilli(), anchorDay = anchorDay
    )

    @Test fun `31st rule goes Jan 31 to Feb 28 to Mar 31`() {
        val r = rule(LocalDate.of(2027, 1, 31), anchorDay = 31)
        val anchor = r.effectiveAnchorDay(zone)
        val feb = Cadence.MONTHLY.advance(LocalDate.of(2027, 1, 31), anchor)
        val mar = Cadence.MONTHLY.advance(feb, anchor)
        assertEquals(LocalDate.of(2027, 2, 28), feb)
        assertEquals(LocalDate.of(2027, 3, 31), mar)
    }

    @Test fun `anchor column survives a nextDate normalized to Feb 28`() {
        val r = rule(LocalDate.of(2027, 2, 28), anchorDay = 31)
        assertEquals(31, r.effectiveAnchorDay(zone))
        assertEquals(LocalDate.of(2027, 3, 31), Cadence.MONTHLY.advance(LocalDate.of(2027, 2, 28), r.effectiveAnchorDay(zone)))
        assertEquals(LocalDate.of(2027, 3, 31), r.calculateNextOccurrence(LocalDate.of(2027, 3, 1)))
    }

    @Test fun `null anchor falls back to the day of nextDate, month-end meaning 31`() {
        assertEquals(15, rule(LocalDate.of(2027, 4, 15), anchorDay = null).effectiveAnchorDay(zone))
        assertEquals(31, rule(LocalDate.of(2027, 4, 30), anchorDay = null).effectiveAnchorDay(zone))
    }

    @Test fun `explicit anchor 30 is kept on a month-end nextDate`() {
        assertEquals(30, rule(LocalDate.of(2027, 4, 30), anchorDay = 30).effectiveAnchorDay(zone))
    }
}
