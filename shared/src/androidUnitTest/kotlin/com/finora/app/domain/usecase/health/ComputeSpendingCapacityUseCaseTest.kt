package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class ComputeSpendingCapacityUseCaseTest {

    private val useCase = ComputeSpendingCapacityUseCase()
    private val zoneId = ZoneId.systemDefault()

    @Test
    fun `burn rate ignores isolated large purchase`() {
        val today = LocalDate.now(zoneId)
        val txs = buildList {
            repeat(29) { index ->
                add(expense(today.minusDays((index + 1).toLong()), 2_000L))
            }
            add(expense(today.minusDays(3), 250_000L))
        }

        val result = useCase(
            currentBalance = 480_000L,
            transactions = txs,
            budgets = listOf(
                Budget(
                    id = 1L,
                    period = BudgetPeriod.MONTHLY,
                    scope = BudgetScope.GLOBAL,
                    categoryId = null,
                    limitAmount = 500_000L,
                    rolloverPolicy = RolloverPolicy.NONE
                )
            ),
            recurringRules = emptyList(),
            payday = 28,
            now = today
        )

        assertTrue(
            "Expected adjusted burn rate to stay well below the raw 308k monthly spend",
            result.burnRateMonthly < 120_000L
        )
        assertTrue(
            "Expected liquidity ratio to remain healthy after discounting one-off spend",
            result.liquidityRatio > 4.0
        )
    }

    @Test
    fun `buffer until payday does not subtract budget overshoot twice`() {
        val today = LocalDate.now(zoneId)
        val budget = Budget(
            id = 1L,
            period = BudgetPeriod.MONTHLY,
            scope = BudgetScope.GLOBAL,
            categoryId = null,
            limitAmount = 100_000L,
            rolloverPolicy = RolloverPolicy.NONE
        )
        val expenses = listOf(
            expense(today.minusDays(1), 220_000L),
            expense(today.minusDays(2), 15_000L)
        )

        val result = useCase(
            currentBalance = 480_000L,
            transactions = expenses,
            budgets = listOf(budget),
            recurringRules = emptyList(),
            payday = today.plusDays(12).dayOfMonth.coerceAtMost(28),
            now = today
        )

        assertEquals("Overshoot should still be reported for the UI", 135_000L, result.overshoot)
        assertEquals("Cash buffer should reflect actual balance when no future bills exist", 480_000L, result.bufferUntilPayday)
        assertTrue("Daily safe spend should stay meaningfully positive", result.dailySafeSpendRaw > 30_000L)
    }

    @Test
    fun `negative balance produces negative buffer`() {
        val today = LocalDate.now(zoneId)

        val result = useCase(
            currentBalance = -10_000L,
            transactions = emptyList(),
            budgets = emptyList(),
            recurringRules = emptyList(),
            payday = today.plusDays(10).dayOfMonth.coerceAtMost(28),
            now = today
        )

        assertTrue("Buffer should be negative when overdrawn", result.bufferUntilPayday < 0L)
        assertEquals("Daily safe spend must be floored at zero even when overdrawn", 0L, result.dailySafeSpend)
    }

    @Test
    fun `no transactions new user gets zero burn rate`() {
        val today = LocalDate.now(zoneId)

        val result = useCase(
            currentBalance = 100_000L,
            transactions = emptyList(),
            budgets = emptyList(),
            recurringRules = emptyList(),
            payday = today.plusDays(10).dayOfMonth.coerceAtMost(28),
            now = today
        )

        assertEquals("No history should produce zero monthly burn rate", 0L, result.burnRateMonthly)
        assertEquals("No expenses should return sentinel liquidity ratio of 10.0", 10.0, result.liquidityRatio, 0.001)
    }

    @Test
    fun `payday today daysUntilPayday is at least 1`() {
        val today = LocalDate.now(zoneId)
        val paydayToday = today.dayOfMonth.coerceAtMost(28)

        val result = useCase(
            currentBalance = 100_000L,
            transactions = emptyList(),
            budgets = emptyList(),
            recurringRules = emptyList(),
            payday = paydayToday,
            now = today
        )

        assertTrue("daysUntilPayday must be at least 1 to prevent zero-division", result.daysUntilPayday >= 1L)
    }

    @Test
    fun `upcoming recurring bills exceed balance shows correct deficit`() {
        val today = LocalDate.now(zoneId)
        val billDueDate = today.plusDays(3)
        val expenseRule = RecurringRule(
            id = 1L,
            label = "Loyer",
            type = TransactionType.EXPENSE,
            amountPositive = 50_000L,
            cadence = Cadence.MONTHLY,
            nextDate = billDueDate.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            isActive = true
        )

        val result = useCase(
            currentBalance = 20_000L,
            transactions = emptyList(),
            budgets = emptyList(),
            recurringRules = listOf(expenseRule),
            payday = today.plusDays(10).dayOfMonth.coerceAtMost(28),
            now = today
        )

        assertEquals("Buffer should reflect balance minus scheduled bill (20k - 50k)", -30_000L, result.bufferUntilPayday)
        assertEquals("Daily safe spend should be zero when buffer is negative", 0L, result.dailySafeSpend)
    }

    private fun expense(date: LocalDate, amount: Long) = Transaction(
        occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
        amountPositive = amount,
        type = TransactionType.EXPENSE,
        categoryId = 1L,
        source = "manual"
    )
}
