package com.finora.app.data.repository

import androidx.room.withTransaction
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.dao.WaveSuggestionDao
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.WaveSuggestionRepository
import com.finora.app.domain.repository.WaveSuggestionRepository.Companion.STATUS_ACCEPTED
import com.finora.app.domain.repository.WaveSuggestionRepository.Companion.STATUS_IGNORED
import com.finora.app.domain.repository.WaveSuggestionRepository.Companion.STATUS_PENDING
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WaveSuggestionRepositoryImpl @Inject constructor(
    private val dao: WaveSuggestionDao,
    private val transactionDao: TransactionDao,
    private val database: FinoraDatabase
) : WaveSuggestionRepository {

    override suspend fun insert(suggestion: WaveSuggestion): Long = dao.insert(suggestion)

    override fun getPending(): Flow<List<WaveSuggestion>> = dao.getPending()

    override fun getPendingCount(): Flow<Int> = dao.getPendingCount()

    override fun getAcceptedCount(): Flow<Int> = dao.getAcceptedCount()

    override suspend fun getById(id: Long): WaveSuggestion? = dao.getById(id)

    override suspend fun accept(id: Long) {
        dao.transitionStatus(id, STATUS_PENDING, STATUS_ACCEPTED)
    }

    override suspend fun ignore(id: Long) {
        dao.transitionStatus(id, STATUS_PENDING, STATUS_IGNORED)
    }

    override suspend fun existsRecentDuplicate(rawText: String, minDetectedAt: Long): Boolean {
        return dao.existsRecentDuplicate(rawText, minDetectedAt)
    }

    override suspend fun ignoreAllPending(): Int = dao.ignoreAllPending()

    override suspend fun acceptAndBook(id: Long, transaction: Transaction): Long? =
        database.withTransaction {
            val changed = dao.transitionStatus(id, STATUS_PENDING, STATUS_ACCEPTED)
            if (changed != 1) null else transactionDao.insertTransaction(transaction)
        }

    override suspend fun ignoreIfPending(id: Long): Boolean =
        dao.transitionStatus(id, STATUS_PENDING, STATUS_IGNORED) == 1

    override suspend fun getPendingIds(): List<Long> = dao.getPendingIds()

    override suspend fun revertToPending(id: Long, bookedTransactionId: Long?): Boolean =
        database.withTransaction {
            val current = dao.getById(id) ?: return@withTransaction false
            if (current.status == STATUS_PENDING) return@withTransaction false
            bookedTransactionId?.let { transactionDao.deleteById(it) }
            dao.updateStatus(id, STATUS_PENDING)
            true
        }
}
