package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.domain.model.HealthScoreHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface HealthScoreHistoryDao {
    @Query("SELECT * FROM health_score_history ORDER BY recordedAt DESC")
    fun getAllHistory(): Flow<List<HealthScoreHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HealthScoreHistory)

    @Query("DELETE FROM health_score_history WHERE recordedAt < :thresholdMs")
    suspend fun pruneOldHistory(thresholdMs: Long)
}
