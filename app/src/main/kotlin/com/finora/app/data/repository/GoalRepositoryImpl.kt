package com.finora.app.data.repository

import com.finora.app.data.local.dao.GoalDao
import com.finora.app.domain.model.Goal
import com.finora.app.domain.repository.GoalRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GoalRepositoryImpl @Inject constructor(
    private val dao: GoalDao
) : GoalRepository {
    override fun getAllGoals(): Flow<List<Goal>> = dao.getAllGoals()
    override suspend fun insertGoal(goal: Goal) = dao.insertGoal(goal)
    override suspend fun updateGoal(goal: Goal) = dao.updateGoal(goal)
    override suspend fun updateGoalPriority(id: Long, priority: Int) = dao.updateGoalPriority(id, priority)
    override suspend fun deleteGoal(goal: Goal) = dao.deleteGoal(goal)
    override suspend fun deleteAll() = dao.deleteAllGoals()
    override suspend fun getGoalById(id: Long): Goal? = dao.getGoalById(id)
}
