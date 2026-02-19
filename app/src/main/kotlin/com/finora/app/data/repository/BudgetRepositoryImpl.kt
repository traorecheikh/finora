package com.finora.app.data.repository

import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.entities.BudgetEntity
import com.finora.app.domain.model.Budget
import com.finora.app.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class BudgetRepositoryImpl @Inject constructor(
    private val dao: BudgetDao
) : BudgetRepository {

    override fun getAllBudgets(): Flow<List<Budget>> {
        return dao.getAllBudgets().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun insertBudget(budget: Budget) {
        dao.insertBudget(budget.toEntity())
    }

    override suspend fun deleteBudget(budget: Budget) {
        dao.deleteBudget(budget.toEntity())
    }

    private fun BudgetEntity.toDomain() = Budget(
        id = id,
        period = period,
        scope = scope,
        categoryId = categoryId,
        limitAmount = limitAmount,
        rolloverPolicy = rolloverPolicy
    )

    private fun Budget.toEntity() = BudgetEntity(
        id = id,
        period = period,
        scope = scope,
        categoryId = categoryId,
        limitAmount = limitAmount,
        rolloverPolicy = rolloverPolicy
    )
}
