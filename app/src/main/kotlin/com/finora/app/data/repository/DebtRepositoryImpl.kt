package com.finora.app.data.repository

import androidx.room.withTransaction
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.DebtDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.DebtPaymentResult
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebtRepositoryImpl @Inject constructor(
    private val dao: DebtDao,
    private val transactionDao: TransactionDao,
    private val recurringRuleDao: RecurringRuleDao,
    private val database: FinoraDatabase
) : DebtRepository {
    override fun getAllDebts(): Flow<List<Debt>> = dao.getAllDebts()
    override fun getActiveDebts(): Flow<List<Debt>> = dao.getActiveDebts()
    override suspend fun getDebtById(id: Long): Debt? = dao.getDebtById(id)
    override suspend fun insertDebt(debt: Debt): Long = dao.insertDebt(debt)
    override suspend fun deleteDebt(debt: Debt) = dao.deleteDebt(debt)
    override suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean) =
        dao.updateProgress(id, remaining, completed)
    override suspend fun deleteAll() = dao.deleteAll()

    override suspend fun recordPayment(
        debtId: Long,
        requestedAmount: Long,
        categoryId: Long,
        occurredAt: Long
    ): DebtPaymentResult? {
        if (requestedAmount <= 0L) return null
        return database.withTransaction {
            val debt = dao.getDebtById(debtId) ?: return@withTransaction null
            if (debt.isCompleted || debt.remainingAmount <= 0L) return@withTransaction null
            val applied = requestedAmount.coerceAtMost(debt.remainingAmount)
            val remaining = debt.remainingAmount - applied
            val completed = remaining == 0L
            dao.updateProgress(debt.id, remaining, completed)
            if (completed) debt.recurringRuleId?.let { recurringRuleDao.deactivateRule(it) }
            val theyOweMe = debt.direction == DebtDirection.THEY_OWE
            val txId = transactionDao.insertTransaction(
                Transaction(
                    occurredAt = occurredAt,
                    amountPositive = applied,
                    // Money a debtor gives back is income; my own repayment is an expense.
                    type = if (theyOweMe) TransactionType.INCOME else TransactionType.EXPENSE,
                    categoryId = categoryId,
                    merchant = debt.counterparty.ifBlank { debt.label },
                    note = if (theyOweMe) "Remboursement reçu · ${debt.label}" else "Remboursement · ${debt.label}",
                    source = "manual",
                    metadata = mapOf(TransactionRepository.METADATA_DEBT_ID to debt.id.toString())
                )
            )
            DebtPaymentResult(
                appliedAmount = applied,
                remainingAfter = remaining,
                completed = completed,
                capped = applied < requestedAmount,
                transactionId = txId
            )
        }
    }

    override suspend fun updateDebt(id: Long, change: (Debt) -> Debt): Debt? = database.withTransaction {
        val current = dao.getDebtById(id) ?: return@withTransaction null
        val updated = change(current).copy(id = id)
        dao.updateDebt(updated)
        DebtRuleSync.onDirectionChange(current, updated, transactionDao, recurringRuleDao)
        DebtRuleSync.onSettledChange(current, updated, recurringRuleDao)
        updated
    }

    override suspend fun deleteDebtKeepingPayments(debtId: Long) {
        database.withTransaction {
            val debt = dao.getDebtById(debtId) ?: return@withTransaction
            transactionDao.getByMetadataPattern(TransactionRepositoryImpl.debtMetadataPattern(debt.id)).forEach { tx ->
                val cleaned = tx.metadata?.minus(TransactionRepository.METADATA_DEBT_ID)?.takeIf { it.isNotEmpty() }
                transactionDao.updateTransaction(tx.copy(metadata = cleaned))
            }
            debt.recurringRuleId?.let { ruleId ->
                transactionDao.unlinkRecurringRule(ruleId)
                recurringRuleDao.getRuleById(ruleId)?.let { recurringRuleDao.deleteRule(it) }
            }
            dao.deleteDebt(debt)
        }
    }
}
