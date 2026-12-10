package com.finora.app.data.repository

import androidx.room.withTransaction
import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.DebtDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Debt
import com.finora.app.domain.usecase.debt.DebtAmounts
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.finora.app.domain.repository.MerchantCategoryObservation
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

class TransactionRepositoryImpl @Inject constructor(
    private val dao: TransactionDao,
    private val debtDao: DebtDao,
    private val recurringRuleDao: RecurringRuleDao,
    private val database: FinoraDatabase
) : TransactionRepository {
    override fun observeNetBetween(startMs: Long, endMs: Long): Flow<Long> = dao.observeNetBetween(startMs, endMs)

    override fun getPagedTransactions(
        query: String,
        selectedCategoryId: Long?,
        range: Pair<Long, Long>?
    ): Flow<PagingData<Transaction>> {
        val amountDigits = query.replace(Regex("[^0-9]"), "")
        return Pager(
            config = PagingConfig(
                pageSize = 50,
                prefetchDistance = 20,
                initialLoadSize = 50,
                enablePlaceholders = false
            ),
            pagingSourceFactory = {
                dao.getPagedTransactions(
                    query = query.trim(),
                    amountDigits = amountDigits,
                    selectedCategoryId = selectedCategoryId,
                    startEpochMs = range?.first,
                    endEpochMs = range?.second
                )
            }
        ).flow
    }

    override fun getAllTransactions(): Flow<List<Transaction>> = dao.getAllTransactions().onEach { txs ->
        // Four passes over every row just to log them: debug builds only.
        if (!com.finora.app.BuildConfig.DEBUG) return@onEach
        val income = txs.filter { it.type == com.finora.app.domain.model.TransactionType.INCOME }.sumOf { it.amountPositive }
        val expense = txs.filter { it.type == com.finora.app.domain.model.TransactionType.EXPENSE }.sumOf { it.amountPositive }
        val recurringIncome = txs.filter { it.type == com.finora.app.domain.model.TransactionType.INCOME && it.recurringRuleId != null }.sumOf { it.amountPositive }
        val recurringExpense = txs.filter { it.type == com.finora.app.domain.model.TransactionType.EXPENSE && it.recurringRuleId != null }.sumOf { it.amountPositive }
        FinanceDebugLogger.logCalc(
            "tx.repo.flow",
            linkedMapOf(
                "count" to txs.size,
                "income" to income,
                "expense" to expense,
                "balance" to (income - expense),
                "recurringIncome" to recurringIncome,
                "recurringExpense" to recurringExpense,
                "lastId" to (txs.maxOfOrNull { it.id } ?: 0L),
                "lastOccurredAt" to (txs.maxOfOrNull { it.occurredAt } ?: 0L)
            )
        )
    }

    override suspend fun getTransactionById(id: Long): Transaction? = dao.getTransactionById(id)
    override suspend fun insertTransaction(transaction: Transaction) {
        FinanceDebugLogger.logCalc(
            "tx.repo.insert",
            linkedMapOf(
                "id" to transaction.id,
                "type" to transaction.type,
                "amount" to transaction.amountPositive,
                "occurredAt" to transaction.occurredAt,
                "categoryId" to transaction.categoryId,
                "merchant" to transaction.merchant,
                "source" to transaction.source,
                "recurringRuleId" to transaction.recurringRuleId,
                "note" to transaction.note
            ),
            force = true
        )
        insertApplyingDebt(transaction)
    }

    override suspend fun insertTransactionAndGetId(transaction: Transaction): Long {
        FinanceDebugLogger.logCalc(
            "tx.repo.insert",
            linkedMapOf(
                "id" to transaction.id,
                "type" to transaction.type,
                "amount" to transaction.amountPositive,
                "source" to transaction.source
            ),
            force = true
        )
        return insertApplyingDebt(transaction)
    }

    override fun observeTransactionById(id: Long): Flow<Transaction?> = dao.observeTransactionById(id)

    override fun observeCount(): Flow<Int> = dao.observeCount()

    override suspend fun getChronologicalPage(afterOccurredAt: Long, afterId: Long, limit: Int): List<Transaction> =
        dao.getChronologicalPage(afterOccurredAt, afterId, limit)

    override fun observeBalance(): Flow<Long> = dao.observeBalance()

    override suspend fun getBalanceBefore(beforeEpochMs: Long): Long = dao.getBalanceBefore(beforeEpochMs)

    override fun observeTransactionsBetween(fromEpochMs: Long, toEpochMsExclusive: Long): Flow<List<Transaction>> =
        dao.observeTransactionsBetween(fromEpochMs, toEpochMsExclusive)

    override fun observeTransactionsSince(fromEpochMs: Long): Flow<List<Transaction>> =
        dao.observeTransactionsSince(fromEpochMs)

    override fun observeExpensesSince(fromEpochMs: Long): Flow<List<Transaction>> =
        dao.observeExpensesSince(fromEpochMs)

    override suspend fun existsRecurringOccurrence(recurringRuleId: Long, occurredAt: Long, excludeId: Long): Boolean =
        dao.existsRecurringOccurrence(recurringRuleId, occurredAt, excludeId)

    override suspend fun countByCategory(categoryId: Long): Int = dao.countByCategory(categoryId)

    override fun observeDebtPayments(debtId: Long, recurringRuleId: Long?): Flow<List<Transaction>> =
        dao.observeDebtPayments(recurringRuleId, debtMetadataPattern(debtId))

    override suspend fun deleteTransactionById(id: Long) {
        database.withTransaction {
            val old = dao.getTransactionById(id)
            dao.deleteById(id)
            old?.let { giveBackToDebt(it) }
        }
    }
    override suspend fun insertTransactions(transactions: List<Transaction>) = dao.insertTransactions(transactions)

    /**
     * A debt payment edited here moves its debt too: the amount difference is applied to the
     * debt's remaining amount (both rows in one DB transaction). Moving a payment from one debt to
     * another (or unlinking it) gives it back to the first and books it on the second.
     */
    override suspend fun updateTransaction(transaction: Transaction) {
        database.withTransaction {
            val old = dao.getTransactionById(transaction.id)
            dao.updateTransaction(transaction)
            if (old == null) return@withTransaction
            val oldDebtId = linkedDebt(old)?.id
            val newDebtId = linkedDebt(transaction)?.id
            if (oldDebtId != null && oldDebtId == newDebtId) {
                shiftDebt(oldDebtId, transaction.amountPositive - old.amountPositive)
            } else {
                oldDebtId?.let { shiftDebt(it, -old.amountPositive) }
                newDebtId?.let { shiftDebt(it, transaction.amountPositive) }
            }
        }
    }

    /** Deleting a debt payment puts its amount back on the debt (same DB transaction). */
    override suspend fun deleteTransaction(transaction: Transaction) {
        database.withTransaction {
            // The stored row is the truth: the caller's copy may be stale.
            val old = dao.getTransactionById(transaction.id) ?: transaction
            dao.deleteTransaction(transaction)
            if (old.id != 0L) giveBackToDebt(old)
        }
    }

    /**
     * Single inserts (undo of a delete, "Payer maintenant" on a repayment rule) that belong to a
     * debt count as a payment on it. Recurring batches go through [insertTransactions]: the
     * recurring processor updates the debt itself. A row that already exists (REPLACE) only
     * moves the debt by the difference.
     */
    private suspend fun insertApplyingDebt(transaction: Transaction): Long = database.withTransaction {
        val existing = if (transaction.id != 0L) dao.getTransactionById(transaction.id) else null
        val id = dao.insertTransaction(transaction)
        val newDebtId = linkedDebt(transaction)?.id
        val oldDebtId = existing?.let { linkedDebt(it)?.id }
        if (oldDebtId != null && oldDebtId == newDebtId) {
            shiftDebt(oldDebtId, transaction.amountPositive - existing.amountPositive)
        } else {
            if (existing != null) oldDebtId?.let { shiftDebt(it, -existing.amountPositive) }
            newDebtId?.let { shiftDebt(it, transaction.amountPositive) }
        }
        id
    }

    private suspend fun giveBackToDebt(deleted: Transaction) {
        linkedDebt(deleted)?.let { shiftDebt(it.id, -deleted.amountPositive) }
    }

    /** The debt a payment belongs to: by its debt_id metadata, else by its repayment rule. */
    private suspend fun linkedDebt(tx: Transaction): Debt? {
        tx.metadata?.get(TransactionRepository.METADATA_DEBT_ID)?.toLongOrNull()
            ?.let { debtDao.getDebtById(it) }
            ?.let { return it }
        return tx.recurringRuleId?.let { debtDao.getDebtByRecurringRuleId(it) }
    }

    /**
     * [paidDelta] more paid on the debt (negative: money put back). Remaining stays within
     * 0..originalAmount; a debt that reaches 0 is settled and its rule stopped, one that leaves 0
     * is open again.
     */
    private suspend fun shiftDebt(debtId: Long, paidDelta: Long) {
        if (paidDelta == 0L) return
        val debt = debtDao.getDebtById(debtId) ?: return
        val remaining = DebtAmounts.applyPaid(debt.originalAmount, debt.remainingAmount, paidDelta)
        val completed = remaining == 0L
        if (remaining == debt.remainingAmount && completed == debt.isCompleted) return
        debtDao.updateProgress(debt.id, remaining, completed)
        DebtRuleSync.onSettledChange(debt, debt.copy(remainingAmount = remaining, isCompleted = completed), recurringRuleDao)
    }

    override suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long) = dao.reassignTransactions(sourceCategoryId, targetCategoryId)
    override suspend fun findSimilarTransaction(
        startMs: Long,
        endMs: Long,
        amount: Long,
        type: com.finora.app.domain.model.TransactionType
    ) = dao.findSimilarTransaction(startMs, endMs, amount, type)

    override suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservation> =
        dao.getCategoryObservationsForMerchant(normalizedMerchant.trim().lowercase())
            .map { row ->
                MerchantCategoryObservation(
                    categoryId = row.categoryId,
                    observations = row.observations,
                    lastOccurredAt = row.lastOccurredAt
                )
            }

    override suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction> =
        dao.getTransactionsSince(fromEpochMs)

    override suspend fun getCurrentBalance(): Long = dao.getCurrentBalance()

    override suspend fun deleteAll() = dao.deleteAllTransactions()

    companion object {
        /** Matches the JSON-encoded metadata map produced by Converters.fromMap. */
        fun debtMetadataPattern(debtId: Long): String =
            "%\"${TransactionRepository.METADATA_DEBT_ID}\":\"$debtId\"%"
    }
}
