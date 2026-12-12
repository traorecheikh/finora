package com.finora.app.vm

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.onboarding.OnboardingMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class OnboardingMathTest {

    private fun net(initial: Long, salary: Long) = OnboardingMath.openingEntries(initial, salary)
        .sumOf { if (it.type == TransactionType.INCOME) it.amount else -it.amount }

    @Test
    fun `resulting balance always equals the typed current balance`() {
        assertEquals(80_000L, net(80_000, 100_000))
        assertEquals(150_000L, net(150_000, 100_000)) // balance above salary left is kept
        assertEquals(100_000L, net(100_000, 100_000))
        assertEquals(50_000L, net(50_000, 0))
        assertEquals(0L, net(0, 0))
    }

    @Test
    fun `rule due today starts at its next occurrence`() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val rule = RecurringRule(
            label = "Loyer", type = TransactionType.EXPENSE, amountPositive = 150_000,
            cadence = Cadence.MONTHLY, nextDate = today.atStartOfDay(zone).toInstant().toEpochMilli()
        )
        val first = Instant.ofEpochMilli(OnboardingMath.firstDueAfterToday(rule, today, zone)).atZone(zone).toLocalDate()
        assertTrue(first.isAfter(today))
        assertTrue(!first.isAfter(today.plusMonths(1)))
    }

    @Test
    fun `future rule keeps its date`() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.plusDays(3).atStartOfDay(zone).toInstant().toEpochMilli()
        val rule = RecurringRule(label = "Internet", type = TransactionType.EXPENSE, amountPositive = 20_000, cadence = Cadence.MONTHLY, nextDate = start)
        assertEquals(start, OnboardingMath.firstDueAfterToday(rule, today, zone))
    }
}
