package com.finora.app.data.repository

import com.finora.app.data.local.dao.HealthScoreHistoryDao
import com.finora.app.domain.model.HealthScoreHistory
import com.finora.app.domain.repository.HealthScoreHistoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class HealthScoreHistoryRepositoryImpl @Inject constructor(
    private val dao: HealthScoreHistoryDao
) : HealthScoreHistoryRepository {
    override fun getAllHistory(): Flow<List<HealthScoreHistory>> = dao.getAllHistory()
    override suspend fun insert(entry: HealthScoreHistory) = dao.insert(entry)
    override suspend fun pruneOldHistory(thresholdMs: Long) = dao.pruneOldHistory(thresholdMs)
}
