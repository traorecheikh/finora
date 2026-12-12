package com.finora.app.domain.usecase.capacity

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.capacity.PurchasingPower.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class PurchasingPowerTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val today = LocalDate.of(2026, 12, 9)
    private fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun rule(id: Long, type: TransactionType, amount: Long, cadence: Cadence = Cadence.MONTHLY) =
        RecurringRule(id = id, label = "r$id", type = type, amountPositive = amount, cadence = cadence, nextDate = ms(today.plusDays(5)))

    private fun tx(daysAgo: Long, amount: Long, type: TransactionType = TransactionType.EXPENSE, ruleId: Long? = null) =
        Transaction(occurredAt = ms(today.minusDays(daysAgo)), amountPositive = amount, type = type, categoryId = 1, recurringRuleId = ruleId)

    @Test fun `salary, chauffeur and a loan give the expected budget`() {
        val rules = listOf(
            rule(1, TransactionType.INCOME, 600_000),
            rule(2, TransactionType.EXPENSE, 100_000), // chauffeur: 5 000 x 20 work days
            rule(3, TransactionType.EXPENSE, 120_000), // loan repayment
        )
        val debts = listOf(Debt(label = "Prêt", counterparty = "Banque", direction = DebtDirection.I_OWE, originalAmount = 1_440_000, remainingAmount = 960_000, createdAt = 0, recurringRuleId = 3))
        // 270 000 of day-to-day spending over 90 days = 91 333 a month (90 / 30.44 months)
        val txs = (0 until 90).map { tx(it.toLong(), 3_000) } + tx(3, 120_000, ruleId = 3) + tx(10, 100_000, ruleId = 2)
        val b = PurchasingPower.from(rules, debts, txs, detectedSalary = null, today = today, zoneId = zone)

        assertEquals(600_000L, b.income)
        assertEquals(100_000L, b.fixedCharges)
        assertEquals(120_000L, b.loanRepayments)
        assertEquals((270_000 / (90 / 30.44)).toLong(), b.dailySpending)
        assertEquals(600_000L - 100_000 - 120_000 - b.dailySpending, b.free)
        assertEquals(0.20, b.debtRatio, 1e-9)
        assertEquals(60_000L, b.roomForNewLoan) // 180 000 - 120 000
        assertEquals(Verdict.HEALTHY, b.verdict)
    }

    @Test fun `a loan above 30 percent of income is risky even when money is left`() {
        val b = PurchasingPower.Budget(income = 500_000, fixedCharges = 0, loanRepayments = 160_000, dailySpending = 0)
        assertEquals(Verdict.RISKY, b.verdict)
        assertEquals(0L, b.roomForNewLoan)
    }

    @Test fun `exactly 30 percent is still allowed`() {
        val b = PurchasingPower.Budget(income = 500_000, fixedCharges = 0, loanRepayments = 150_000, dailySpending = 0)
        assertEquals(Verdict.HEALTHY, b.verdict)
    }

    @Test fun `spending more than earning is risky, little left is tight`() {
        assertEquals(Verdict.RISKY, PurchasingPower.Budget(100_000, 80_000, 0, 30_000).verdict)
        assertEquals(Verdict.TIGHT, PurchasingPower.Budget(100_000, 80_000, 0, 15_000).verdict)
    }

    @Test fun `pay rise, car loan and no more chauffeur`() {
        val now = PurchasingPower.Budget(income = 600_000, fixedCharges = 100_000, loanRepayments = 0, dailySpending = 150_000)
        val carLoan = PurchasingPower.monthlyRepayment(6_000_000, 48, 9.0)
        val after = PurchasingPower.apply(
            now,
            PurchasingPower.Scenario(income = 800_000, extraCharges = 60_000 /* fuel, insurance */, removedCharges = 100_000, newLoanRepayment = carLoan),
        )
        assertEquals(800_000L, after.income)
        assertEquals(60_000L, after.fixedCharges)
        assertEquals(carLoan, after.loanRepayments)
        assertEquals(800_000L - 60_000 - carLoan - 150_000, after.free)
    }

    @Test fun `repayment covers the loan exactly`() {
        // Zero rate: rounded up, so 48 payments never fall short.
        assertEquals(125_000L, PurchasingPower.monthlyRepayment(6_000_000, 48))
        assertEquals(33_334L, PurchasingPower.monthlyRepayment(100_000, 3))
        // 9 % over 48 months: standard annuity 149 310.25 -> 149 311
        assertEquals(149_311L, PurchasingPower.monthlyRepayment(6_000_000, 48, 9.0))
        // Paying it back with interest leaves nothing owed.
        var balance = 6_000_000.0
        repeat(48) { balance = balance * (1 + 0.09 / 12) - 149_311 }
        assertTrue("left $balance", balance <= 0.0)
    }

    @Test fun `max principal is the inverse of the repayment`() {
        val p = PurchasingPower.maxPrincipal(180_000, 48, 9.0)
        assertTrue(PurchasingPower.monthlyRepayment(p, 48, 9.0) <= 180_000)
        assertTrue(PurchasingPower.monthlyRepayment(p + 10_000, 48, 9.0) > 180_000)
        assertEquals(180_000L * 12, PurchasingPower.maxPrincipal(180_000, 12))
    }

    @Test fun `without salary rule the detected salary, then observed income, is used`() {
        val incomes = listOf(tx(5, 500_000, TransactionType.INCOME), tx(35, 500_000, TransactionType.INCOME), tx(65, 500_000, TransactionType.INCOME))
        assertEquals(550_000L, PurchasingPower.from(emptyList(), emptyList(), incomes, 550_000L, today, zone).income)
        assertEquals((1_500_000 / (90 / 30.44)).toLong(), PurchasingPower.from(emptyList(), emptyList(), incomes, null, today, zone).income)
    }

    @Test fun `a debt without rule but with deadline is spread over the months left`() {
        val d = Debt(label = "Ami", counterparty = "Moussa", direction = DebtDirection.I_OWE, originalAmount = 300_000, remainingAmount = 300_000, createdAt = 0, deadlineDate = ms(LocalDate.of(2027, 3, 15)))
        val lent = d.copy(direction = DebtDirection.THEY_OWE)
        val b = PurchasingPower.from(emptyList(), listOf(d, lent), emptyList(), 600_000L, today, zone)
        assertEquals(100_000L, b.loanRepayments) // Dec -> Mar = 3 months
    }

    @Test fun `weekly and daily rules are converted to a month`() {
        assertEquals(108_625L, PurchasingPower.monthlyAmount(rule(1, TransactionType.EXPENSE, 25_000, Cadence.WEEKLY)))
        assertEquals(150_000L, PurchasingPower.monthlyAmount(rule(1, TransactionType.EXPENSE, 5_000, Cadence.DAILY)))
    }

    @Test fun `a manual payment of a debt spread by deadline is not counted again as day-to-day spending`() {
        val d = Debt(id = 7, label = "Ami", counterparty = "Moussa", direction = DebtDirection.I_OWE, originalAmount = 300_000, remainingAmount = 200_000, createdAt = 0, deadlineDate = ms(LocalDate.of(2027, 2, 15)))
        val payment = tx(10, 100_000).copy(metadata = mapOf(com.finora.app.domain.repository.TransactionRepository.METADATA_DEBT_ID to "7"))
        val b = PurchasingPower.from(emptyList(), listOf(d), listOf(payment, tx(3, 30_440)), 600_000L, today, zone)
        assertEquals(100_000L, b.loanRepayments) // 200 000 over Dec -> Feb
        assertEquals((30_440 / (90 / 30.44)).toLong(), b.dailySpending)
    }

    @Test fun `a rule whose end date is past no longer counts`() {
        val ended = rule(1, TransactionType.EXPENSE, 50_000).copy(echeanceDate = ms(today.minusDays(1)))
        val endsToday = rule(2, TransactionType.EXPENSE, 20_000).copy(echeanceDate = ms(today))
        val oldSalary = rule(3, TransactionType.INCOME, 900_000).copy(echeanceDate = ms(today.minusMonths(2)))
        val salary = rule(4, TransactionType.INCOME, 600_000)
        val b = PurchasingPower.from(listOf(ended, endsToday, oldSalary, salary), emptyList(), emptyList(), null, today, zone)
        assertEquals(20_000L, b.fixedCharges)
        assertEquals(600_000L, b.income)
    }
}
