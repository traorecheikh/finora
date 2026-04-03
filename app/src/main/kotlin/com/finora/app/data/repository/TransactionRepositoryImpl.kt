package com.finora.app.data.repository

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.data.local.dao.TransactionDao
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
    private val dao: TransactionDao
) : TransactionRepository {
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
        dao.insertTransaction(transaction)
    }
    override suspend fun insertTransactions(transactions: List<Transaction>) = dao.insertTransactions(transactions)
    override suspend fun updateTransaction(transaction: Transaction) = dao.updateTransaction(transaction)
    override suspend fun deleteTransaction(transaction: Transaction) = dao.deleteTransaction(transaction)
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
}
