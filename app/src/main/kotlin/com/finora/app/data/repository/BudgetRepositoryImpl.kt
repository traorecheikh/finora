package com.finora.app.data.repository

import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.domain.model.Budget
import com.finora.app.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class BudgetRepositoryImpl @Inject constructor(
    private val dao: BudgetDao
) : BudgetRepository {
    override fun getAllBudgets(): Flow<List<Budget>> = dao.getAllBudgets()
    override suspend fun insertBudget(budget: Budget) = dao.insertBudget(budget)
    override suspend fun deleteBudget(budget: Budget) = dao.deleteBudget(budget)
    override suspend fun deleteAll() = dao.deleteAllBudgets()
}
