package com.finora.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class FinoraSnapshot(
    val version: Int = 1,
    val timestamp: Long,
    val transactions: List<TransactionSnapshot>,
    val categories: List<CategorySnapshot>,
    val recurringRules: List<RecurringRuleSnapshot>,
    val budgets: List<BudgetSnapshot>,
    val goals: List<GoalSnapshot>
)

@Serializable
data class TransactionSnapshot(
    val occurredAt: Long,
    val amountPositive: Long,
    val type: TransactionType,
    val categoryId: Long,
    val merchant: String? = null,
    val note: String? = null,
    val source: String
)

@Serializable
data class CategorySnapshot(
    val id: Long,
    val name: String,
    val color: Int? = null,
    val icon: String? = null
)

@Serializable
data class RecurringRuleSnapshot(
    val label: String,
    val type: TransactionType,
    val amountPositive: Long,
    val cadence: Cadence,
    val nextDate: Long,
    val echeanceDate: Long? = null,
    val hypothesisAnnualGrowthRatePct: Double? = null,
    val promotionEventsJson: String? = null,
    val categoryId: Long? = null,
    val isActive: Boolean = true,
    val anchorDay: Int? = null
)

@Serializable
data class BudgetSnapshot(
    val period: BudgetPeriod,
    val scope: BudgetScope,
    val categoryId: Long? = null,
    val limitAmount: Long,
    val rolloverPolicy: RolloverPolicy = RolloverPolicy.NONE
)

@Serializable
data class GoalSnapshot(
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long = 0L,
    val deadline: Long? = null,
    val isCompleted: Boolean = false,
    val kind: GoalKind = GoalKind.WEALTH_PATHWAY,
    val priority: Int = 0
)
