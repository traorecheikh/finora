package com.finora.app.domain.repository

import com.finora.app.domain.model.Transaction
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow

data class MerchantCategoryObservation(
    val categoryId: Long,
    val observations: Int,
    val lastOccurredAt: Long
)

interface TransactionRepository {
    fun getAllTransactions(): Flow<List<Transaction>>
    fun getPagedTransactions(
        query: String,
        selectedCategoryId: Long?,
        range: Pair<Long, Long>?
    ): Flow<PagingData<Transaction>>
    suspend fun getTransactionById(id: Long): Transaction?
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
    suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservation>
    suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction>
    suspend fun getCurrentBalance(): Long
    suspend fun deleteAll()
}
