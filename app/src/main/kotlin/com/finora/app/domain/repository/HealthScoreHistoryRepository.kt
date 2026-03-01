package com.finora.app.domain.repository

import com.finora.app.domain.model.HealthScoreHistory
import kotlinx.coroutines.flow.Flow

interface HealthScoreHistoryRepository {
    fun getAllHistory(): Flow<List<HealthScoreHistory>>
    suspend fun insert(entry: HealthScoreHistory)
    suspend fun pruneOldHistory(thresholdMs: Long)
}
