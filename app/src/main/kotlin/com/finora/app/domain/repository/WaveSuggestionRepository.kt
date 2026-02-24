package com.finora.app.domain.repository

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
}
