package com.finora.app.data.repository

import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.entities.RecurringRuleEntity
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.RecurringRuleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class RecurringRuleRepositoryImpl @Inject constructor(
    private val dao: RecurringRuleDao
) : RecurringRuleRepository {

    override fun getAllRecurringRules(): Flow<List<RecurringRule>> {
        return dao.getAllRules().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun insertRecurringRule(rule: RecurringRule) {
        dao.insertRule(rule.toEntity())
    }

    override suspend fun deleteRecurringRule(rule: RecurringRule) {
        dao.deleteRule(rule.toEntity())
    }

    private fun RecurringRuleEntity.toDomain() = RecurringRule(
        id = id,
        label = label,
        type = TransactionType.valueOf(type),
        amountPositive = amountPositive,
        cadence = cadence,
        nextDate = nextDate,
        isActive = isActive
    )

    private fun RecurringRule.toEntity() = RecurringRuleEntity(
        id = id,
        label = label,
        type = type.name,
        amountPositive = amountPositive,
        cadence = cadence,
        nextDate = nextDate,
        isActive = isActive
    )
}
