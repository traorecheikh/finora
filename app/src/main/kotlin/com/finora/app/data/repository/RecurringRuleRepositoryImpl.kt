package com.finora.app.data.repository

import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.repository.RecurringRuleRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class RecurringRuleRepositoryImpl @Inject constructor(
    private val dao: RecurringRuleDao
) : RecurringRuleRepository {
    override fun getAllRecurringRules(): Flow<List<RecurringRule>> = dao.getAllRules()
    override suspend fun insertRecurringRule(rule: RecurringRule) = dao.insertRule(rule)
    override suspend fun deleteRecurringRule(rule: RecurringRule) = dao.deleteRule(rule)
    override suspend fun reassignRules(sourceCategoryId: Long, targetCategoryId: Long) = dao.reassignRules(sourceCategoryId, targetCategoryId)
}
