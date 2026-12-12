package com.finora.app.domain.repository

import com.finora.app.domain.model.Debt
import kotlinx.coroutines.flow.Flow

/** Result of a manual debt payment. */
data class DebtPaymentResult(
    /** Amount actually booked (capped at what was still due). */
    val appliedAmount: Long,
    val remainingAfter: Long,
    val completed: Boolean,
    /** True when the requested amount was above the remaining amount. */
    val capped: Boolean,
    val transactionId: Long?
)

interface DebtRepository {
    fun getAllDebts(): Flow<List<Debt>>
    fun getActiveDebts(): Flow<List<Debt>>
    suspend fun getDebtById(id: Long): Debt?
    suspend fun insertDebt(debt: Debt): Long
    suspend fun deleteDebt(debt: Debt)
    suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean)
    suspend fun deleteAll()

    /**
     * Books a manual payment in one DB transaction: re-reads the debt, caps the
     * amount at what is still due, updates progress, inserts the transaction
     * (EXPENSE when I owe, INCOME when they owe me) tagged with metadata debt_id,
     * and deactivates the repayment rule once fully paid.
     * Returns null when the debt is missing or already settled.
     */
    suspend fun recordPayment(debtId: Long, requestedAmount: Long, categoryId: Long, occurredAt: Long): DebtPaymentResult? =
        throw UnsupportedOperationException("recordPayment")

    /**
     * Edits a debt in one DB transaction: [change] gets the current row and returns the new one
     * (id kept). When the edit settles the debt, its repayment rule is stopped.
     * Returns the saved debt, or null when it no longer exists.
     */
    suspend fun updateDebt(id: Long, change: (Debt) -> Debt): Debt? {
        val current = getDebtById(id) ?: return null
        val updated = change(current).copy(id = id)
        insertDebt(updated)
        return updated
    }

    /**
     * Deletes the debt and its repayment rule but keeps every booked payment:
     * transactions are unlinked (metadata debt_id removed, recurringRuleId cleared).
     */
    suspend fun deleteDebtKeepingPayments(debtId: Long) {
        getDebtById(debtId)?.let { deleteDebt(it) }
    }
}
