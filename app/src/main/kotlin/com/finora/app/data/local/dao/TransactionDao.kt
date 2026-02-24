package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

data class RecurringDiscoveryRow(
    val id: Long,
    val occurredAt: Long,
    val amountPositive: Long,
    val type: TransactionType,
    val normalizedMerchant: String?
)

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE occurredAt >= :fromEpochMs ORDER BY occurredAt DESC")
    suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction>

    @Query(
        """
        SELECT id, occurredAt, amountPositive, type, normalizedMerchant
        FROM transactions
        WHERE normalizedMerchant IS NOT NULL
          AND occurredAt >= :fromEpochMs
          AND (occurredAt > :afterOccurredAt OR (occurredAt = :afterOccurredAt AND id > :afterId))
        ORDER BY occurredAt ASC, id ASC
        LIMIT :limit
        """
    )
    suspend fun getRecurringDiscoveryBatch(
        fromEpochMs: Long,
        afterOccurredAt: Long,
        afterId: Long,
        limit: Int
    ): List<RecurringDiscoveryRow>

    @Query("SELECT * FROM transactions WHERE occurredAt BETWEEN :startMs AND :endMs AND amountPositive = :amount AND type = :type LIMIT 1")
    suspend fun findSimilarTransaction(startMs: Long, endMs: Long, amount: Long, type: TransactionType): Transaction?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: Transaction)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<Transaction>)

    @Update
    suspend fun updateTransaction(transaction: Transaction)

    @Delete
    suspend fun deleteTransaction(transaction: Transaction)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    @Query("UPDATE transactions SET categoryId = :targetCategoryId WHERE categoryId = :sourceCategoryId")
    suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long)

    @Query("SELECT SUM(amountPositive) FROM transactions WHERE type = :type")
    fun getTotalAmountByType(type: String): Flow<Long?>
}
