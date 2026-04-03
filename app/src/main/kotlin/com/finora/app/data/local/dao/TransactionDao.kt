package com.finora.app.data.local.dao

import androidx.room.*
import androidx.paging.PagingSource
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

data class MerchantCategoryObservationRow(
    val categoryId: Long,
    val observations: Int,
    val lastOccurredAt: Long
)

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT t.*
        FROM transactions t
        WHERE
            (:query = '' OR
             LOWER(COALESCE(t.merchant, '')) LIKE '%' || LOWER(:query) || '%' OR
             LOWER(COALESCE(t.note, '')) LIKE '%' || LOWER(:query) || '%' OR
             CAST(t.amountPositive AS TEXT) LIKE '%' || :amountDigits || '%' OR
             EXISTS (
                 SELECT 1
                 FROM categories c
                 WHERE c.id = t.categoryId
                   AND LOWER(c.name) LIKE '%' || LOWER(:query) || '%'
             ))
          AND (:selectedCategoryId IS NULL OR t.categoryId = :selectedCategoryId)
          AND (:startEpochMs IS NULL OR t.occurredAt >= :startEpochMs)
          AND (:endEpochMs IS NULL OR t.occurredAt <= :endEpochMs)
        ORDER BY t.occurredAt DESC, t.id DESC
        """
    )
    fun getPagedTransactions(
        query: String,
        amountDigits: String,
        selectedCategoryId: Long?,
        startEpochMs: Long?,
        endEpochMs: Long?
    ): PagingSource<Int, Transaction>

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): Transaction?

    @Query("SELECT * FROM transactions WHERE occurredAt >= :fromEpochMs ORDER BY occurredAt DESC")
    suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction>

    @Query(
        """
        SELECT COALESCE(
            SUM(CASE WHEN type = 'INCOME' THEN amountPositive ELSE -amountPositive END),
            0
        )
        FROM transactions
        """
    )
    suspend fun getCurrentBalance(): Long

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

    @Query(
        """
        SELECT categoryId, COUNT(*) AS observations, MAX(occurredAt) AS lastOccurredAt
        FROM transactions
        WHERE normalizedMerchant = :normalizedMerchant
        GROUP BY categoryId
        ORDER BY observations DESC, lastOccurredAt DESC
        """
    )
    suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservationRow>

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
