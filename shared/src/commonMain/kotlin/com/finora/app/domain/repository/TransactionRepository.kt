package com.finora.app.domain.repository

import com.finora.app.domain.model.Transaction
import com.finora.app.core.paging.PagedData
import com.finora.app.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class MerchantCategoryObservation(
    val categoryId: Long,
    val observations: Int,
    val lastOccurredAt: Long
)

interface TransactionRepository {
    /** Income minus expenses in [startMs, endMs). */
    fun observeNetBetween(startMs: Long, endMs: Long): Flow<Long> = kotlinx.coroutines.flow.flowOf(0L)
    fun getAllTransactions(): Flow<List<Transaction>>
    fun getPagedTransactions(
        query: String,
        selectedCategoryId: Long?,
        range: Pair<Long, Long>?
    ): Flow<PagedData<Transaction>>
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

    // ---- Targeted queries (defaults keep test fakes compiling) ----

    /** Inserts and returns the row id. */
    suspend fun insertTransactionAndGetId(transaction: Transaction): Long {
        insertTransaction(transaction)
        return transaction.id
    }

    fun observeCount(): Flow<Int> = getAllTransactions().map { it.size }

    /** Rows after (afterOccurredAt, afterId) in chronological order, at most [limit]. */
    suspend fun getChronologicalPage(afterOccurredAt: Long, afterId: Long, limit: Int): List<Transaction> =
        getAllTransactions().first()
            .filter { it.occurredAt > afterOccurredAt || (it.occurredAt == afterOccurredAt && it.id > afterId) }
            .sortedWith(compareBy<Transaction>({ it.occurredAt }, { it.id }))
            .take(limit)

    fun observeTransactionById(id: Long): Flow<Transaction?> =
        getAllTransactions().map { list -> list.firstOrNull { it.id == id } }

    fun observeBalance(): Flow<Long> = getAllTransactions().map { list ->
        list.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }
    }

    suspend fun getBalanceBefore(beforeEpochMs: Long): Long =
        getAllTransactions().first().filter { it.occurredAt < beforeEpochMs }
            .sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive }

    /** Half-open range [fromEpochMs, toEpochMsExclusive). */
    fun observeTransactionsBetween(fromEpochMs: Long, toEpochMsExclusive: Long): Flow<List<Transaction>> =
        getAllTransactions().map { list -> list.filter { it.occurredAt >= fromEpochMs && it.occurredAt < toEpochMsExclusive } }

    fun observeTransactionsSince(fromEpochMs: Long): Flow<List<Transaction>> =
        getAllTransactions().map { list -> list.filter { it.occurredAt >= fromEpochMs } }

    fun observeExpensesSince(fromEpochMs: Long): Flow<List<Transaction>> =
        getAllTransactions().map { list -> list.filter { it.type == TransactionType.EXPENSE && it.occurredAt >= fromEpochMs } }

    /** True when another transaction of the same recurring rule already sits on [occurredAt]. */
    suspend fun existsRecurringOccurrence(recurringRuleId: Long, occurredAt: Long, excludeId: Long): Boolean =
        getAllTransactions().first().any {
            it.recurringRuleId == recurringRuleId && it.occurredAt == occurredAt && it.id != excludeId
        }

    suspend fun countByCategory(categoryId: Long): Int =
        getAllTransactions().first().count { it.categoryId == categoryId }

    /** Recurring occurrences of [recurringRuleId] plus manual payments tagged with [debtId]. */
    fun observeDebtPayments(debtId: Long, recurringRuleId: Long?): Flow<List<Transaction>> =
        getAllTransactions().map { list ->
            list.filter {
                (recurringRuleId != null && it.recurringRuleId == recurringRuleId) ||
                    it.metadata?.get(METADATA_DEBT_ID) == debtId.toString()
            }
        }

    suspend fun deleteTransactionById(id: Long) {
        getTransactionById(id)?.let { deleteTransaction(it) }
    }

    companion object {
        /** How far back screens and analyses read: enough for a year plus a month of comparison. */
        const val HISTORY_WINDOW_DAYS = 400L

        fun historyStartMs(zoneId: com.finora.app.core.time.ZoneId = com.finora.app.core.time.ZoneId.systemDefault()): Long =
            com.finora.app.core.time.LocalDate.now(zoneId).minusDays(HISTORY_WINDOW_DAYS).atStartOfDay(zoneId).toInstant().toEpochMilli()

        const val METADATA_DEBT_ID = "debt_id"
        const val METADATA_FEE = "fee_amount"
    }
}
