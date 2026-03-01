package com.finora.app.domain.repository

import com.finora.app.domain.model.Transaction
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    fun getAllTransactions(): Flow<List<Transaction>>
    suspend fun insertTransaction(transaction: Transaction)
    suspend fun insertTransactions(transactions: List<Transaction>)
    suspend fun updateTransaction(transaction: Transaction)
    suspend fun deleteTransaction(transaction: Transaction)
    suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long)
    suspend fun findSimilarTransaction(
        startMs: Long,
        endMs: Long,
        amount: Long,
        type: com.finora.app.domain.model.TransactionType
    ): com.finora.app.domain.model.Transaction?
    suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction>
    suspend fun deleteAll()
}
