package com.finora.app.domain.usecase.debt

/**
 * Remaining-amount maths for debts, kept pure so the repositories, the screens and the tests
 * agree. "Paid" is always originalAmount - remainingAmount.
 */
object DebtAmounts {
    /**
     * Remaining after [paidDelta] more is paid ([paidDelta] < 0 gives money back, e.g. a payment
     * deleted or lowered). Clamped to 0..[originalAmount].
     */
    fun applyPaid(originalAmount: Long, remainingAmount: Long, paidDelta: Long): Long {
        val upper = originalAmount.coerceAtLeast(0L)
        return (remainingAmount - paidDelta).coerceIn(0L, upper)
    }

    /** A new debt that is already partly repaid: original minus what was paid, never below 0. */
    fun remainingForNew(originalAmount: Long, alreadyPaid: Long): Long =
        (originalAmount - alreadyPaid.coerceAtLeast(0L)).coerceIn(0L, originalAmount.coerceAtLeast(0L))

    /**
     * The original amount is corrected: what was already paid stays paid.
     * newRemaining = newOriginal - (oldOriginal - oldRemaining), never below 0.
     */
    fun remainingAfterOriginalChange(oldOriginal: Long, oldRemaining: Long, newOriginal: Long): Long {
        val paid = (oldOriginal - oldRemaining).coerceAtLeast(0L)
        return (newOriginal - paid).coerceAtLeast(0L)
    }

    /** Amount already paid on a debt. */
    fun paid(originalAmount: Long, remainingAmount: Long): Long =
        (originalAmount - remainingAmount).coerceAtLeast(0L)
}
