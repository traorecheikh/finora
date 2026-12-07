package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.domain.model.Budget
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun getAllBudgets(): Flow<List<Budget>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudget(budget: Budget)

    @Delete
    suspend fun deleteBudget(budget: Budget)

    @Query("SELECT * FROM budgets WHERE categoryId = :categoryId")
    suspend fun getByCategory(categoryId: Long): List<Budget>

    @Query("UPDATE budgets SET categoryId = :targetCategoryId WHERE id IN (:ids)")
    suspend fun setCategoryForIds(ids: List<Long>, targetCategoryId: Long)

    @Query("DELETE FROM budgets WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAllBudgets()
}
