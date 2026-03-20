package com.finora.app.domain.usecase.health

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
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

    private fun expense(date: LocalDate, amount: Long) = Transaction(
        occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
        amountPositive = amount,
        type = TransactionType.EXPENSE,
        categoryId = 1L,
        source = "manual"
    )
}
