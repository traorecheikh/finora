package com.finora.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.finora.app.domain.model.WaveSuggestion
import kotlinx.coroutines.flow.Flow

@Dao
interface WaveSuggestionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(suggestion: WaveSuggestion): Long

    @Query("SELECT * FROM wave_suggestions WHERE status = 'pending' ORDER BY detectedAt DESC")
    fun getPending(): Flow<List<WaveSuggestion>>

    @Query("SELECT COUNT(*) FROM wave_suggestions WHERE status = 'pending'")
    fun getPendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM wave_suggestions WHERE status = 'accepted'")
    fun getAcceptedCount(): Flow<Int>

    @Query("SELECT * FROM wave_suggestions WHERE id = :id")
    suspend fun getById(id: Long): WaveSuggestion?

    @Query("UPDATE wave_suggestions SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query(
        "SELECT COUNT(*) > 0 FROM wave_suggestions " +
            "WHERE rawText = :rawText AND detectedAt >= :minDetectedAt"
    )
    suspend fun existsRecentDuplicate(rawText: String, minDetectedAt: Long): Boolean

    /** Compare-and-set on status. Returns the number of rows changed (0 or 1). */
    @Query("UPDATE wave_suggestions SET status = :toStatus WHERE id = :id AND status = :fromStatus")
    suspend fun transitionStatus(id: Long, fromStatus: String, toStatus: String): Int

    @Query("SELECT id FROM wave_suggestions WHERE status = 'pending'")
    suspend fun getPendingIds(): List<Long>

    @Query("UPDATE wave_suggestions SET status = 'ignored' WHERE status = 'pending'")
    suspend fun ignoreAllPending(): Int
}
