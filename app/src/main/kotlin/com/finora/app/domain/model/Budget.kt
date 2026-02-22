package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: BudgetPeriod,
    val scope: BudgetScope,
    val categoryId: Long?,
    val limitAmount: Double,
    val rolloverPolicy: RolloverPolicy
)

data class BudgetStatus(
    val budget: Budget,
    val spent: Double
) {
    val isOverBudget: Boolean get() = spent > budget.limitAmount
}
