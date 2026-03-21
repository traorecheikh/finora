package com.finora.app.data.repository

import com.finora.app.core.debug.FinanceDebugLogger
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.promotionEvents
import com.finora.app.domain.repository.RecurringRuleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class RecurringRuleRepositoryImpl @Inject constructor(
    private val dao: RecurringRuleDao
) : RecurringRuleRepository {
    override fun getAllRecurringRules(): Flow<List<RecurringRule>> = dao.getAllRules().onEach { rules ->
        val zone = ZoneId.systemDefault()
        val schedule = rules.sortedBy { it.nextDate }.joinToString(";") { r ->
            val d = Instant.ofEpochMilli(r.nextDate).atZone(zone).toLocalDate()
            val e = r.echeanceDate?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: "-"
            val g = r.hypothesisAnnualGrowthRatePct ?: "-"
            val p = r.promotionEvents().size
            "${r.id}:${r.type}:${r.amountPositive}:${r.cadence.key}:$d:echeance=$e:growth=$g:promotions=$p:active=${r.isActive}"
        }
        FinanceDebugLogger.logCalc(
            "recurring.repo.flow",
            linkedMapOf(
                "count" to rules.size,
                "activeCount" to rules.count { it.isActive },
                "incomeCount" to rules.count { it.isActive && it.type == com.finora.app.domain.model.TransactionType.INCOME },
                "expenseCount" to rules.count { it.isActive && it.type == com.finora.app.domain.model.TransactionType.EXPENSE },
                "schedule" to schedule
            )
        )
    }
    override suspend fun insertRecurringRuleAndGetId(rule: RecurringRule): Long = dao.insertRuleAndGetId(rule)

    override suspend fun insertRecurringRule(rule: RecurringRule) {
        FinanceDebugLogger.logCalc(
            "recurring.repo.insert",
            linkedMapOf(
                "id" to rule.id,
                "label" to rule.label,
                "type" to rule.type,
                "amount" to rule.amountPositive,
                "cadence" to rule.cadence.key,
                "nextDate" to Instant.ofEpochMilli(rule.nextDate).atZone(ZoneId.systemDefault()).toLocalDate(),
                "categoryId" to rule.categoryId,
                "isActive" to rule.isActive
            ),
            force = true
        )
        dao.insertRule(rule)
    }
    override suspend fun deleteRecurringRule(rule: RecurringRule) {
        FinanceDebugLogger.logCalc(
            "recurring.repo.delete",
            linkedMapOf(
                "id" to rule.id,
                "label" to rule.label,
                "type" to rule.type,
                "amount" to rule.amountPositive,
                "cadence" to rule.cadence.key,
                "nextDate" to Instant.ofEpochMilli(rule.nextDate).atZone(ZoneId.systemDefault()).toLocalDate(),
                "isActive" to rule.isActive
            ),
            force = true
        )
        dao.deleteRule(rule)
    }
    override suspend fun reassignRules(sourceCategoryId: Long, targetCategoryId: Long) = dao.reassignRules(sourceCategoryId, targetCategoryId)
    override suspend fun deleteAll() = dao.deleteAllRules()
}
