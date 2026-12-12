package com.finora.app.domain.usecase.debt

import com.finora.app.core.compat.currentTimeMillis

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class ComputeDebtMetricsUseCaseTest {

    private val useCase = ComputeDebtMetricsUseCase()
    private val zoneId = ZoneId.systemDefault()

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun epochOf(date: LocalDate): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    private fun debt(
        originalAmount: Long,
        remainingAmount: Long,
        recurringRuleId: Long? = null,
        deadlineDate: Long? = null,
        isCompleted: Boolean = false,
        interestRatePercent: Double? = null
    ) = Debt(
        id = 1L,
        label = "Test Debt",
        counterparty = "Test",
        direction = DebtDirection.I_OWE,
        originalAmount = originalAmount,
        remainingAmount = remainingAmount,
        createdAt = currentTimeMillis(),
        deadlineDate = deadlineDate,
        isCompleted = isCompleted,
        recurringRuleId = recurringRuleId,
        interestRatePercent = interestRatePercent
    )

    private fun monthlyRule(
        amountPositive: Long,
        nextDate: LocalDate
    ) = RecurringRule(
        id = 1L,
        label = "Monthly repayment",
        type = TransactionType.EXPENSE,
        amountPositive = amountPositive,
        cadence = Cadence.MONTHLY,
        nextDate = epochOf(nextDate)
    )

    private fun weeklyRule(
        amountPositive: Long,
        nextDate: LocalDate
    ) = RecurringRule(
        id = 2L,
        label = "Weekly repayment",
        type = TransactionType.EXPENSE,
        amountPositive = amountPositive,
        cadence = Cadence.WEEKLY,
        nextDate = epochOf(nextDate)
    )

    // ── tests ─────────────────────────────────────────────────────────────────

    @Test
    fun `payoff date is the final payment date not one cadence past it`() {
        // 30 000 remaining, 10 000 per month → exactly 3 payments needed.
        // nextPaymentDate = Apr 1 → payments land Apr 1, May 1, Jun 1.
        // The payoff date must be Jun 1 (3rd payment), NOT Jul 1.
        val nextPaymentDate = LocalDate.of(2026, 4, 1)
        val rule = monthlyRule(amountPositive = 10_000L, nextDate = nextPaymentDate)
        val d = debt(originalAmount = 30_000L, remainingAmount = 30_000L, recurringRuleId = rule.id)

        val metrics = useCase(d, rule)

        assertEquals(
            "estimatedPayoffDate should be the 3rd payment (Jun 1), not one period beyond it",
            LocalDate.of(2026, 6, 1),
            metrics.estimatedPayoffDate
        )
        assertEquals(3, metrics.totalPaymentsLeft)
    }

    @Test
    fun `weekly monthly impact uses 4_345 factor`() {
        // 10 000 XOF per week → monthly impact = floor(10 000 * 4.345) = 43 450
        val nextPaymentDate = LocalDate.of(2026, 4, 7)
        val rule = weeklyRule(amountPositive = 10_000L, nextDate = nextPaymentDate)
        val d = debt(originalAmount = 200_000L, remainingAmount = 200_000L, recurringRuleId = rule.id)

        val metrics = useCase(d, rule)

        assertEquals(
            "Monthly impact for a weekly rule must be amountPositive * 4.345 truncated to Long",
            43_450L,
            metrics.monthlyImpact
        )
    }

    @Test
    fun `no recurring rule returns zero monthly impact and null payoff unless deadline set`() {
        val deadline = LocalDate.of(2027, 1, 1)
        val d = debt(
            originalAmount = 50_000L,
            remainingAmount = 30_000L,
            recurringRuleId = null,
            deadlineDate = epochOf(deadline)
        )

        val metrics = useCase(d, recurringRule = null)

        assertEquals("monthlyImpact must be 0 when there is no recurring rule", 0L, metrics.monthlyImpact)
        assertEquals("totalPaymentsLeft must be 0 when there is no recurring rule", 0, metrics.totalPaymentsLeft)
        assertNotNull("estimatedPayoffDate should fall back to deadlineDate when set", metrics.estimatedPayoffDate)
        assertEquals(
            "estimatedPayoffDate must equal the deadlineDate",
            deadline,
            metrics.estimatedPayoffDate
        )
    }

    @Test
    fun `no recurring rule and no deadline date returns null payoff date`() {
        val d = debt(
            originalAmount = 50_000L,
            remainingAmount = 30_000L,
            recurringRuleId = null,
            deadlineDate = null
        )

        val metrics = useCase(d, recurringRule = null)

        assertNull(
            "estimatedPayoffDate must be null when there is no rule and no deadline",
            metrics.estimatedPayoffDate
        )
    }

    @Test
    fun `completed debt has zero periods left and payoff date equals next payment date`() {
        // remainingAmount = 0 → periodsLeft = ceil(0/10000) = 0
        // repeat((0-1).coerceAtLeast(0)) = repeat(0) → no advance → payoffDate stays at nextPaymentDate
        val nextPaymentDate = LocalDate.of(2026, 4, 1)
        val rule = monthlyRule(amountPositive = 10_000L, nextDate = nextPaymentDate)
        val d = debt(
            originalAmount = 30_000L,
            remainingAmount = 0L,
            recurringRuleId = rule.id,
            isCompleted = true
        )

        val metrics = useCase(d, rule)

        assertEquals("periodsLeft must be 0 for a fully paid debt", 0, metrics.totalPaymentsLeft)
        assertEquals(
            "estimatedPayoffDate must equal nextPaymentDate when no advance iterations occur",
            nextPaymentDate,
            metrics.estimatedPayoffDate
        )
        assertEquals("paidAmount must equal originalAmount for a completed debt", 30_000L, metrics.paidAmount)
    }

    @Test
    fun `progressFraction clamps between 0 and 1 when remaining exceeds original`() {
        // Data corruption guard: remainingAmount > originalAmount should not produce fraction > 1
        val d = debt(originalAmount = 10_000L, remainingAmount = 99_999L)

        val metrics = useCase(d, recurringRule = null)

        assertTrue(
            "progressFraction must be >= 0.0 even with corrupted remaining > original",
            metrics.progressFraction >= 0f
        )
        assertTrue(
            "progressFraction must be <= 1.0 even with corrupted remaining > original",
            metrics.progressFraction <= 1f
        )
    }

    @Test
    fun `progressFraction is correct for partial repayment`() {
        // 10 000 paid out of 40 000 → 25 %
        val d = debt(originalAmount = 40_000L, remainingAmount = 30_000L)

        val metrics = useCase(d, recurringRule = null)

        assertEquals(0.25f, metrics.progressFraction, 0.0001f)
    }
}
