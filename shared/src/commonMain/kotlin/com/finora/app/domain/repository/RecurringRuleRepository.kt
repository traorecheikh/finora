package com.finora.app.domain.repository

import com.finora.app.domain.model.RecurringRule
import kotlinx.coroutines.flow.Flow

interface RecurringRuleRepository {
    fun getAllRecurringRules(): Flow<List<RecurringRule>>
    suspend fun insertRecurringRule(rule: RecurringRule)
    suspend fun insertRecurringRuleAndGetId(rule: RecurringRule): Long
    suspend fun deleteRecurringRule(rule: RecurringRule)
    suspend fun reassignRules(sourceCategoryId: Long, targetCategoryId: Long)
    suspend fun deleteAll()
}
