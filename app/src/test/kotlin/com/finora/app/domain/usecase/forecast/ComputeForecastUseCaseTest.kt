package com.finora.app.domain.usecase.forecast

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ComputeForecastUseCaseTest {

    private val useCase = ComputeForecastUseCase()
    private val zoneId = ZoneId.systemDefault()

    @Test
    fun `uses expense baseline even when each day also has income`() {
        val today = LocalDate.now(zoneId)
        val txs = (1..30).flatMap { daysBack ->
            val date = today.minusDays(daysBack.toLong())
            listOf(
                tx(date, 100_000L, TransactionType.INCOME),
                tx(date, 90_000L, TransactionType.EXPENSE)
            )
        }

        val result = useCase(
            currentBalance = 455_000L,
            recentTransactions = txs,
            recurringRules = emptyList(),
            horizonDays = 90,
            conservatism = 1.0f,
            predictedSalary = null
        )

        val day1 = result.points[1].projectedBalance
        assertTrue("Expected day-1 projection to include baseline spending", day1 < 455_000L)
    }

    @Test
    fun `does not double count predicted salary when recurring income already exists`() {
        val today = LocalDate.now(zoneId)
        val recurringIncome = RecurringRule(
            id = 42L,
            label = "Salaire",
            type = TransactionType.INCOME,
            amountPositive = 470_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(5).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            isActive = true
        )
        val predictedSalary = SalaryPrediction(
            amount = 470_000L,
            nextDate = today.plusDays(5),
            confidence = 0.9,
            merchant = "Employer",
            daysUntil = 5
        )

        val result = useCase(
            currentBalance = 455_000L,
            recentTransactions = emptyList(),
            recurringRules = listOf(recurringIncome),
            horizonDays = 10,
            conservatism = 1.0f,
            predictedSalary = predictedSalary
        )

        val day4 = result.points[4].projectedBalance
        val day5 = result.points[5].projectedBalance
        val jump = day5 - day4
        assertTrue("Expected a single salary injection around the due date", jump in 300_000L..700_000L)
    }

    @Test
    fun `keeps predicted salary when recurring income date is far away`() {
        val today = LocalDate.now(zoneId)
        val recurringIncomeFar = RecurringRule(
            id = 43L,
            label = "Salaire ancien",
            type = TransactionType.INCOME,
            amountPositive = 370_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(20).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            isActive = true
        )
        val predictedSalaryNear = SalaryPrediction(
            amount = 370_000L,
            nextDate = today.plusDays(2),
            confidence = 0.9,
            merchant = "Employer",
            daysUntil = 2
        )

        val result = useCase(
            currentBalance = 455_000L,
            recentTransactions = emptyList(),
            recurringRules = listOf(recurringIncomeFar),
            horizonDays = 5,
            conservatism = 1.0f,
            predictedSalary = predictedSalaryNear
        )

        val day1 = result.points[1].projectedBalance
        val day2 = result.points[2].projectedBalance
        val jump = day2 - day1
        assertTrue("Expected predicted salary to be injected on near date", jump in 250_000L..550_000L)
    }

    private fun tx(date: LocalDate, amount: Long, type: TransactionType): Transaction =
        Transaction(
            occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            amountPositive = amount,
            type = type,
            categoryId = 1L,
            source = "manual"
        )
}
