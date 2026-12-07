package com.finora.app.domain.repository

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.WaveSuggestion
import kotlinx.coroutines.flow.Flow

interface WaveSuggestionRepository {
    suspend fun insert(suggestion: WaveSuggestion): Long
    fun getPending(): Flow<List<WaveSuggestion>>
    fun getPendingCount(): Flow<Int>
    fun getAcceptedCount(): Flow<Int>
    suspend fun getById(id: Long): WaveSuggestion?
    suspend fun accept(id: Long)
    suspend fun ignore(id: Long)
    suspend fun existsRecentDuplicate(rawText: String, minDetectedAt: Long): Boolean
    suspend fun ignoreAllPending(): Int

    /**
     * Atomically moves the suggestion from pending to accepted and books [transaction].
     * Returns the new transaction id, or null when the suggestion was no longer pending
     * (already accepted/ignored elsewhere, e.g. from the notification).
     */
    suspend fun acceptAndBook(id: Long, transaction: Transaction): Long? =
        throw UnsupportedOperationException("acceptAndBook")

    /** Atomic pending -> ignored. Returns false when it was not pending anymore. */
    suspend fun ignoreIfPending(id: Long): Boolean =
        throw UnsupportedOperationException("ignoreIfPending")

    /** Ids still pending (used to cancel their notifications). */
    suspend fun getPendingIds(): List<Long> = emptyList()

    /**
     * Undo of accept/ignore: puts the suggestion back to pending and deletes the
     * transaction booked for it (if any), in one DB transaction.
     */
    suspend fun revertToPending(id: Long, bookedTransactionId: Long?): Boolean =
        throw UnsupportedOperationException("revertToPending")

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_IGNORED = "ignored"
    }
}
