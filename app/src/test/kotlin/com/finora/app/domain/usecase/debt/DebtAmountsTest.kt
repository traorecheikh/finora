package com.finora.app.domain.usecase.debt

import org.junit.Assert.assertEquals
import org.junit.Test

class DebtAmountsTest {
    @Test fun paymentRaisedLowersRemaining() = assertEquals(30_000L, DebtAmounts.applyPaid(100_000, 40_000, 10_000))
    @Test fun paymentDeletedPutsItBack() = assertEquals(50_000L, DebtAmounts.applyPaid(100_000, 40_000, -10_000))
    @Test fun neverBelowZero() = assertEquals(0L, DebtAmounts.applyPaid(100_000, 5_000, 10_000))
    @Test fun neverAboveOriginal() = assertEquals(100_000L, DebtAmounts.applyPaid(100_000, 95_000, -10_000))

    @Test fun newDebtAlreadyPartlyRepaid() = assertEquals(60_000L, DebtAmounts.remainingForNew(100_000, 40_000))
    @Test fun newDebtNothingRepaid() = assertEquals(100_000L, DebtAmounts.remainingForNew(100_000, 0))
    @Test fun newDebtOverpaidClampsToZero() = assertEquals(0L, DebtAmounts.remainingForNew(100_000, 150_000))

    @Test fun originalRaisedKeepsWhatWasPaid() =
        // 30 000 paid of 100 000; the debt was really 120 000.
        assertEquals(90_000L, DebtAmounts.remainingAfterOriginalChange(100_000, 70_000, 120_000))

    @Test fun originalLoweredKeepsWhatWasPaid() =
        assertEquals(50_000L, DebtAmounts.remainingAfterOriginalChange(100_000, 70_000, 80_000))

    @Test fun originalLoweredBelowPaidClampsToZero() =
        assertEquals(0L, DebtAmounts.remainingAfterOriginalChange(100_000, 70_000, 20_000))

    @Test fun paid() = assertEquals(30_000L, DebtAmounts.paid(100_000, 70_000))
}
