package com.finora.app.features.debts

import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneOffset

class DebtEditTest {
    private val debt = Debt(
        id = 7, label = "Awa", counterparty = "Awa", direction = DebtDirection.I_OWE,
        originalAmount = 100_000, remainingAmount = 70_000, createdAt = 0,
    )

    private fun edit(original: Long = 100_000, paid: Long? = null, name: String = "Awa") = DebtEdit(
        counterparty = name, direction = DebtDirection.I_OWE, originalAmount = original,
        alreadyPaid = paid, deadline = null, interestRatePercent = null,
    )

    @Test fun originalChangeKeepsPaid() {
        val out = debt.withEdit(edit(original = 150_000))
        assertEquals(150_000L, out.originalAmount)
        assertEquals(120_000L, out.remainingAmount)
        assertFalse(out.isCompleted)
    }

    @Test fun typedAlreadyPaidWins() {
        val out = debt.withEdit(edit(original = 150_000, paid = 50_000))
        assertEquals(100_000L, out.remainingAmount)
    }

    @Test fun loweredBelowPaidSettles() {
        val out = debt.withEdit(edit(original = 20_000))
        assertEquals(0L, out.remainingAmount)
        assertTrue(out.isCompleted)
    }

    @Test fun settledDebtRaisedReopens() {
        val settled = debt.copy(remainingAmount = 0, isCompleted = true)
        val out = settled.withEdit(edit(original = 120_000))
        assertEquals(20_000L, out.remainingAmount)
        assertFalse(out.isCompleted)
    }

    @Test fun renameFollowsCounterpartyAndKeepsId() {
        val out = debt.withEdit(edit(name = "Awa Diop"))
        assertEquals(7L, out.id)
        assertEquals("Awa Diop", out.label)
        assertEquals("Awa Diop", out.counterparty)
    }

    @Test fun deadlineAndInterest() {
        val out = debt.withEdit(
            edit().copy(deadline = LocalDate.of(2027, 3, 1), interestRatePercent = 12.5),
            zone = ZoneOffset.UTC,
        )
        assertEquals(LocalDate.of(2027, 3, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), out.deadlineDate)
        assertEquals(12.5, out.interestRatePercent!!, 0.0)
        assertNull(debt.withEdit(edit()).deadlineDate)
    }

    @Test fun rateParsing() {
        assertNull(parseRatePercent(" "))
        assertEquals(12.5, parseRatePercent("12,5")!!, 0.0)
        assertTrue(parseRatePercent("150")!!.isNaN())
        assertEquals("12,5", 12.5.rateText())
        assertEquals("3", 3.0.rateText())
        assertEquals("12,53", sanitizeRateInput("12,5,3%"))
    }
}
