package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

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

    private fun expense(date: LocalDate, amount: Long) = Transaction(
        occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
        amountPositive = amount,
        type = TransactionType.EXPENSE,
        categoryId = 1L,
        source = "manual"
    )
}
