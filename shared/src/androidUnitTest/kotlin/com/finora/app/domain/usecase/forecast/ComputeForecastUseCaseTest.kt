package com.finora.app.domain.usecase.forecast

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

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
        // With ~90k/day expense and conservative adjustment (coverage ~1.0, uncertainty ~0),
        // penalty ≈ 4%, so conservative baseline ≈ -93,600. Day1 ≈ 455,000 - 93,600 = ~361,400.
        assertTrue("Expected day-1 projection to include baseline spending", day1 in 340_000L..454_999L)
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
        // With salary = 470,000 and minimal daily spend (~5,700/day at low coverage),
        // jump on day 5 = salary + one day of baseline ≈ 470,000 - ~5,700 ≈ 464,300.
        assertTrue("Expected a single salary injection around the due date", jump in 430_000L..480_000L)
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
        // With salary = 370,000 and minimal daily spend (~4,500/day at low coverage),
        // jump on day 2 = salary + one day of baseline ≈ 370,000 - ~4,500 ≈ 365,500.
        assertTrue("Expected predicted salary to be injected on near date", jump in 350_000L..380_000L)
    }

    @Test
    fun `large one off purchase does not poison yearly projection`() {
        val today = LocalDate.now(zoneId)
        val regularExpenses = (1..29).map { daysBack ->
            tx(today.minusDays(daysBack.toLong()), 2_000L, TransactionType.EXPENSE)
        }
        val oneOffLaptop = tx(today.minusDays(3), 250_000L, TransactionType.EXPENSE)
        val monthlySalary = RecurringRule(
            id = 99L,
            label = "Salaire",
            type = TransactionType.INCOME,
            amountPositive = 120_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(5).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            isActive = true
        )

        val result = useCase(
            currentBalance = 480_000L,
            recentTransactions = regularExpenses + oneOffLaptop,
            recurringRules = listOf(monthlySalary),
            horizonDays = 365,
            conservatism = 1.0f,
            predictedSalary = null
        )

        assertTrue(
            "Expected one-off expense to be treated as an outlier instead of forcing bankruptcy",
            result.points[365].projectedBalance > 0L
        )
    }

    @Test
    fun `projection setup is complete when active income rule exists`() {
        val today = LocalDate.now(zoneId)
        val recurringIncome = RecurringRule(
            id = 55L,
            label = "Salaire permanent",
            type = TransactionType.INCOME,
            amountPositive = 470_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(3).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            echeanceDate = null,
            isActive = true
        )

        val status = projectionSetupStatus(listOf(recurringIncome))

        assertTrue(status.isComplete)
        assertEquals(emptyList<Long>(), status.missingIncomeRuleIds)
    }

    @Test
    fun `projection setup is incomplete when no rules provided`() {
        val status = projectionSetupStatus(emptyList())

        assertTrue(!status.isComplete)
    }

    @Test
    fun `projection setup is incomplete when only expense rules exist`() {
        val today = LocalDate.now(zoneId)
        val expenseRule = RecurringRule(
            id = 60L,
            label = "Loyer",
            type = TransactionType.EXPENSE,
            amountPositive = 120_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            isActive = true
        )

        val status = projectionSetupStatus(listOf(expenseRule))

        assertTrue(!status.isComplete)
    }

    @Test
    fun `projection setup is incomplete when income rule is inactive`() {
        val today = LocalDate.now(zoneId)
        val inactiveIncomeRule = RecurringRule(
            id = 61L,
            label = "Salaire inactif",
            type = TransactionType.INCOME,
            amountPositive = 470_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(3).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            isActive = false
        )

        val status = projectionSetupStatus(listOf(inactiveIncomeRule))

        assertTrue(!status.isComplete)
    }

    @Test
    fun `projection setup is complete regardless of echeanceDate`() {
        val today = LocalDate.now(zoneId)
        val incomeRuleNoEcheance = RecurringRule(
            id = 62L,
            label = "Salaire sans échéance",
            type = TransactionType.INCOME,
            amountPositive = 470_000L,
            cadence = Cadence.MONTHLY,
            nextDate = today.plusDays(3).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            echeanceDate = null,
            isActive = true
        )

        val status = projectionSetupStatus(listOf(incomeRuleNoEcheance))

        assertTrue(status.isComplete)
    }

    @Test
    fun `source initial transactions are excluded from forecast baseline`() {
        val today = LocalDate.now(zoneId)
        // Simulate initial balance entry: a large INCOME with source="initial" 10 days ago.
        // If included in the baseline, it would inflate txIncomeMonthly and distort priorDailyAvg.
        val initialBalanceTx = tx(today.minusDays(10), 500_000L, TransactionType.INCOME, source = "initial")
        // Five days of normal 3,000 FCFA/day expenses.
        val normalExpenses = (1..5).map { daysBack ->
            tx(today.minusDays(daysBack.toLong()), 3_000L, TransactionType.EXPENSE)
        }

        val result = useCase(
            currentBalance = 500_000L,
            recentTransactions = listOf(initialBalanceTx) + normalExpenses,
            recurringRules = emptyList(),
            horizonDays = 5,
            conservatism = 1.0f,
            predictedSalary = null
        )

        val day1 = result.points[1].projectedBalance
        // Daily spend baseline should reflect only the 3,000/day normal expenses (not the 500k initial).
        // Conservative adjustment with low coverage (~5/30): penalty ~14%, so spend ≈ 3,000 * 1.14 ≈ 3,420.
        // Day1 ≈ 500,000 - 3,420 = ~496,580. Acceptable range: 490,000..499,999.
        assertTrue("Day-1 balance should reflect only normal expense baseline, not inflated by initial tx", day1 in 490_000L..499_999L)
    }

    private fun tx(date: LocalDate, amount: Long, type: TransactionType, source: String = "manual"): Transaction =
        Transaction(
            occurredAt = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            amountPositive = amount,
            type = type,
            categoryId = 1L,
            source = source
        )
}
