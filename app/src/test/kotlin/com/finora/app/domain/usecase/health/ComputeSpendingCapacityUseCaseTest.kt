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
    fun `buffer until payday does not subtract budget overshoot twice`() {
        val now = LocalDate.now(zoneId)
        val budget = Budget(
            period = BudgetPeriod.MONTHLY,
            scope = BudgetScope.GLOBAL,
            categoryId = null,
            limitAmount = 100_000L,
            rolloverPolicy = RolloverPolicy.NONE
        )
        val expenses = listOf(
            tx(now.minusDays(1), 220_000L),
            tx(now.minusDays(2), 15_000L)
        )

        val result = useCase(
            currentBalance = 480_000L,
            transactions = expenses,
            budgets = listOf(budget),
            recurringRules = emptyList(),
            payday = now.plusDays(12).dayOfMonth.coerceAtMost(28),
            now = now
        )

        assertEquals("Overshoot should still be reported for the UI", 135_000L, result.overshoot)
        assertEquals("Cash buffer should reflect actual balance when no future bills exist", 480_000L, result.bufferUntilPayday)
        assertTrue("Daily safe spend should stay meaningfully positive", result.dailySafeSpendRaw > 30_000L)
    }

    private fun tx(date: LocalDate, amount: Long): Transaction =
        Transaction(
            occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            amountPositive = amount,
            type = TransactionType.EXPENSE,
            categoryId = 1L,
            source = "manual"
        )
}
