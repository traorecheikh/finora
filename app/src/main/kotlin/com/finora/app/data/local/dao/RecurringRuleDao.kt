package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.domain.model.RecurringRule
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringRuleDao {
    @Query("SELECT * FROM recurring_rules")
    fun getAllRules(): Flow<List<RecurringRule>>

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1")
    fun getActiveRules(): Flow<List<RecurringRule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: RecurringRule)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRuleAndGetId(rule: RecurringRule): Long

    @Delete
    suspend fun deleteRule(rule: RecurringRule)

    @Query("UPDATE recurring_rules SET categoryId = :targetCategoryId WHERE categoryId = :sourceCategoryId")
    suspend fun reassignRules(sourceCategoryId: Long, targetCategoryId: Long)

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getRuleById(id: Long): RecurringRule?

    @Query("UPDATE recurring_rules SET isActive = 0 WHERE id = :id")
    suspend fun deactivateRule(id: Long)

    @Query("SELECT id FROM recurring_rules WHERE categoryId = :categoryId")
    suspend fun getIdsByCategory(categoryId: Long): List<Long>

    @Query("UPDATE recurring_rules SET categoryId = :targetCategoryId WHERE id IN (:ids)")
    suspend fun setCategoryForIds(ids: List<Long>, targetCategoryId: Long?)

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAllRules()
}
