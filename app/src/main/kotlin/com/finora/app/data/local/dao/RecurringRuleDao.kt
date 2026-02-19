package com.finora.app.data.local.dao

import androidx.room.*
import com.finora.app.data.local.entities.RecurringRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringRuleDao {
    @Query("SELECT * FROM recurring_rules")
    fun getAllRules(): Flow<List<RecurringRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: RecurringRuleEntity)

    @Delete
    suspend fun deleteRule(rule: RecurringRuleEntity)

    @Query("SELECT * FROM recurring_rules WHERE isActive = 1")
    fun getActiveRules(): Flow<List<RecurringRuleEntity>>
}
