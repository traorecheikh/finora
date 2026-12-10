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
             (:amountDigits != '' AND CAST(t.amountPositive AS TEXT) LIKE '%' || :amountDigits || '%') OR
             EXISTS (
                 SELECT 1
                 FROM categories c
                 WHERE c.id = t.categoryId
                   AND LOWER(c.name) LIKE '%' || LOWER(:query) || '%'
             ))
          AND (:selectedCategoryId IS NULL OR t.categoryId = :selectedCategoryId)
          AND (:startEpochMs IS NULL OR t.occurredAt >= :startEpochMs)
          AND (:endEpochMs IS NULL OR t.occurredAt < :endEpochMs)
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

    @Query("SELECT COUNT(*) FROM transactions")
    fun observeCount(): Flow<Int>

    /** Keyset page in chronological order, for exports that must not hold every row in memory. */
    @Query(
        """
        SELECT * FROM transactions
        WHERE occurredAt > :afterOccurredAt OR (occurredAt = :afterOccurredAt AND id > :afterId)
        ORDER BY occurredAt ASC, id ASC
        LIMIT :limit
        """
    )
    suspend fun getChronologicalPage(afterOccurredAt: Long, afterId: Long, limit: Int): List<Transaction>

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
    suspend fun insertTransaction(transaction: Transaction): Long

    /** Fails (ABORT) instead of silently replacing a row that hits a unique index. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransactionStrict(transaction: Transaction): Long

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    fun observeTransactionById(id: Long): Flow<Transaction?>

    @Query(
        """
        SELECT COALESCE(
            SUM(CASE WHEN type = 'INCOME' THEN amountPositive ELSE -amountPositive END),
            0
        )
        FROM transactions
        """
    )
    fun observeBalance(): Flow<Long>

    @Query(
        """
        SELECT COALESCE(
            SUM(CASE WHEN type = 'INCOME' THEN amountPositive ELSE -amountPositive END),
            0
        )
        FROM transactions
        WHERE occurredAt < :beforeEpochMs
        """
    )
    suspend fun getBalanceBefore(beforeEpochMs: Long): Long

    /** Half-open range [fromEpochMs, toEpochMsExclusive). */
    @Query(
        """
        SELECT * FROM transactions
        WHERE occurredAt >= :fromEpochMs AND occurredAt < :toEpochMsExclusive
        ORDER BY occurredAt DESC, id DESC
        """
    )
    fun observeTransactionsBetween(fromEpochMs: Long, toEpochMsExclusive: Long): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE occurredAt >= :fromEpochMs ORDER BY occurredAt DESC, id DESC")
    fun observeTransactionsSince(fromEpochMs: Long): Flow<List<Transaction>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE type = 'EXPENSE' AND occurredAt >= :fromEpochMs
        ORDER BY occurredAt DESC
        """
    )
    fun observeExpensesSince(fromEpochMs: Long): Flow<List<Transaction>>

    @Query(
        """
        SELECT COUNT(*) > 0 FROM transactions
        WHERE recurringRuleId = :recurringRuleId
          AND occurredAt = :occurredAt
          AND id != :excludeId
        """
    )
    suspend fun existsRecurringOccurrence(recurringRuleId: Long, occurredAt: Long, excludeId: Long): Boolean

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int

    @Query("SELECT id FROM transactions WHERE categoryId = :categoryId")
    suspend fun getIdsByCategory(categoryId: Long): List<Long>

    @Query("UPDATE transactions SET categoryId = :targetCategoryId WHERE id IN (:ids)")
    suspend fun setCategoryForIds(ids: List<Long>, targetCategoryId: Long)

    /**
     * Payments of a debt: occurrences generated by its recurring rule, plus manual
     * payments tagged with metadata `debt_id` (stored as JSON, e.g. {"debt_id":"12"}).
     */
    @Query(
        """
        SELECT * FROM transactions
        WHERE (:recurringRuleId IS NOT NULL AND recurringRuleId = :recurringRuleId)
           OR metadata LIKE :debtMetadataPattern
        ORDER BY occurredAt DESC, id DESC
        """
    )
    fun observeDebtPayments(recurringRuleId: Long?, debtMetadataPattern: String): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE metadata LIKE :debtMetadataPattern")
    suspend fun getByMetadataPattern(debtMetadataPattern: String): List<Transaction>

    @Query("SELECT * FROM transactions WHERE recurringRuleId = :recurringRuleId")
    suspend fun getByRecurringRule(recurringRuleId: Long): List<Transaction>

    @Query("UPDATE transactions SET recurringRuleId = NULL WHERE recurringRuleId = :recurringRuleId")
    suspend fun unlinkRecurringRule(recurringRuleId: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long): Int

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

    /** Net of one time window (income minus expenses), for the day headers of Opérations. */
    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amountPositive ELSE -amountPositive END), 0) " +
            "FROM transactions WHERE occurredAt >= :startMs AND occurredAt < :endMs"
    )
    fun observeNetBetween(startMs: Long, endMs: Long): Flow<Long>

    @Query("SELECT SUM(amountPositive) FROM transactions WHERE type = :type")
    fun getTotalAmountByType(type: String): Flow<Long?>
}
