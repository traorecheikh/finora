package com.finora.app.domain.usecase.recurring

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.stress.FakeCategoryRepo
import com.finora.app.stress.FakeDebtRepo
import com.finora.app.stress.FakeRuleRepo
import com.finora.app.stress.FakeTxRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

/** Older versions stored an income's next pay date as its end date; the processor repairs it. */
class IncomeEndDateRepairTest {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now(zone)
    private fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun run(vararg rules: RecurringRule): FakeRuleRepo = runBlocking {
        val rr = FakeRuleRepo(rules.toList())
        ProcessRecurringRulesUseCase(rr, FakeTxRepo(), ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo()).invoke()
        rr
    }

    private fun rule(id: Long, type: TransactionType, next: LocalDate, end: LocalDate?, debtId: Long? = null) = RecurringRule(
        id = id, label = "R$id", type = type, amountPositive = 1_000, cadence = Cadence.MONTHLY,
        nextDate = ms(next), echeanceDate = end?.let(::ms), debtId = debtId, anchorDay = next.dayOfMonth,
    )

    @Test fun `income end date in the future becomes the next pay date`() {
        val payDay = today.plusDays(10)
        val rr = run(rule(1, TransactionType.INCOME, next = today.plusMonths(1), end = payDay))
        val fixed = rr.flow.value.single()
        assertNull(fixed.echeanceDate)
        assertEquals(ms(payDay), fixed.nextDate)
        assertEquals(payDay.dayOfMonth, fixed.anchorDay)
    }

    @Test fun `income end date in the past is just cleared`() {
        val next = today.plusMonths(1)
        val fixed = run(rule(1, TransactionType.INCOME, next = next, end = today.minusDays(3))).flow.value.single()
        assertNull(fixed.echeanceDate)
        assertEquals(ms(next), fixed.nextDate)
    }

    @Test fun `expense and debt-linked income keep their end date`() {
        val end = today.plusMonths(6)
        val rr = run(
            rule(1, TransactionType.EXPENSE, next = today.plusDays(5), end = end),
            rule(2, TransactionType.INCOME, next = today.plusDays(5), end = end, debtId = 7),
        )
        rr.flow.value.forEach { assertEquals(ms(end), it.echeanceDate) }
    }
}
