package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.domain.model.Goal
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals")
    fun getAllGoals(): Flow<List<Goal>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: Goal)

    @Delete
    suspend fun deleteGoal(goal: Goal)

    @Query("UPDATE goals SET currentAmount = :amount WHERE id = :id")
    suspend fun updateGoalAmount(id: Long, amount: Long)

    @Query("DELETE FROM goals")
    suspend fun deleteAllGoals()
}
