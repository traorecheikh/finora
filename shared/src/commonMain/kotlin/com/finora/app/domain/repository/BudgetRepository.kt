package com.finora.app.domain.repository

import com.finora.app.domain.model.Budget
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {
    fun getAllBudgets(): Flow<List<Budget>>
    suspend fun insertBudget(budget: Budget)
    suspend fun deleteBudget(budget: Budget)
    suspend fun deleteAll()
}
