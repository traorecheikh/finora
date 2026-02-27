package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: BudgetPeriod,
    val scope: BudgetScope,
    val categoryId: Long?,
    val limitAmount: Long,
    val rolloverPolicy: RolloverPolicy,
    val createdAt: Long = System.currentTimeMillis()
)

data class BudgetStatus(
    val budget: Budget,
    val spent: Long,
    val effectiveLimit: Long = budget.limitAmount
) {
    val isOverBudget: Boolean get() = spent > effectiveLimit
}
