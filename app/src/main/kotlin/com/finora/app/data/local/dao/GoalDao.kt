package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.domain.model.Goal
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY priority ASC, id ASC")
    fun getAllGoals(): Flow<List<Goal>>

    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    suspend fun getGoalById(id: Long): Goal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: Goal)

    @Update
    suspend fun updateGoal(goal: Goal)

    @Delete
    suspend fun deleteGoal(goal: Goal)

    @Query("UPDATE goals SET currentAmount = :amount WHERE id = :id")
    suspend fun updateGoalAmount(id: Long, amount: Long)

    @Query("UPDATE goals SET priority = :priority WHERE id = :id")
    suspend fun updateGoalPriority(id: Long, priority: Int)

    @Query("DELETE FROM goals")
    suspend fun deleteAllGoals()
}
