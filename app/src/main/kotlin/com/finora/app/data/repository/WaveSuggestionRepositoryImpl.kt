package com.finora.app.data.repository

import com.finora.app.data.local.dao.WaveSuggestionDao
import com.finora.app.domain.model.WaveSuggestion
import com.finora.app.domain.repository.WaveSuggestionRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class WaveSuggestionRepositoryImpl @Inject constructor(
    private val dao: WaveSuggestionDao
) : WaveSuggestionRepository {

    override suspend fun insert(suggestion: WaveSuggestion): Long = dao.insert(suggestion)

    override fun getPending(): Flow<List<WaveSuggestion>> = dao.getPending()

    override fun getPendingCount(): Flow<Int> = dao.getPendingCount()

    override fun getAcceptedCount(): Flow<Int> = dao.getAcceptedCount()

    override suspend fun getById(id: Long): WaveSuggestion? = dao.getById(id)

    override suspend fun accept(id: Long) = dao.updateStatus(id, "accepted")

    override suspend fun ignore(id: Long) = dao.updateStatus(id, "ignored")

    override suspend fun existsRecentDuplicate(rawText: String, minDetectedAt: Long): Boolean {
        return dao.existsRecentDuplicate(rawText, minDetectedAt)
    }

    override suspend fun ignoreAllPending(): Int = dao.ignoreAllPending()
}
