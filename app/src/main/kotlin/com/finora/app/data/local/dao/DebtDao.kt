package com.finora.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.finora.app.domain.model.Debt
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts ORDER BY createdAt DESC")
    fun getAllDebts(): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE isCompleted = 0 ORDER BY createdAt DESC")
    fun getActiveDebts(): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE id = :id LIMIT 1")
    suspend fun getDebtById(id: Long): Debt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: Debt): Long

    @Delete
    suspend fun deleteDebt(debt: Debt)

    @Query("SELECT * FROM debts WHERE recurringRuleId = :ruleId LIMIT 1")
    suspend fun getDebtByRecurringRuleId(ruleId: Long): Debt?

    @Update
    suspend fun updateDebt(debt: Debt)

    @Query("UPDATE debts SET remainingAmount = :remaining, isCompleted = :completed WHERE id = :id")
    suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean)

    @Query("SELECT id FROM debts WHERE categoryId = :categoryId")
    suspend fun getIdsByCategory(categoryId: Long): List<Long>

    @Query("UPDATE debts SET categoryId = :targetCategoryId WHERE id IN (:ids)")
    suspend fun setCategoryForIds(ids: List<Long>, targetCategoryId: Long?)

    @Query("DELETE FROM debts")
    suspend fun deleteAll()
}
