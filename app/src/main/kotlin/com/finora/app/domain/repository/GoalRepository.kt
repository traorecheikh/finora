package com.finora.app.domain.repository

import com.finora.app.domain.model.Goal
import kotlinx.coroutines.flow.Flow

interface GoalRepository {
    fun getAllGoals(): Flow<List<Goal>>
    suspend fun insertGoal(goal: Goal)
    suspend fun updateGoal(goal: Goal)
    suspend fun updateGoalPriority(id: Long, priority: Int)
    suspend fun deleteGoal(goal: Goal)
    suspend fun deleteAll()
}
