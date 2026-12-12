package com.finora.app.domain.model

import com.finora.app.core.compat.currentTimeMillis

import androidx.room.Entity
import androidx.room.PrimaryKey

@kotlinx.serialization.Serializable
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: BudgetPeriod,
    val scope: BudgetScope,
    val categoryId: Long?,
    val limitAmount: Long,
    val rolloverPolicy: RolloverPolicy,
    val createdAt: Long = currentTimeMillis()
)

data class BudgetStatus(
    val budget: Budget,
    val spent: Long,
    val effectiveLimit: Long = budget.limitAmount,
    /** Days left in the current period, today included (null when unknown). */
    val daysLeft: Int? = null,
) {
    val isOverBudget: Boolean get() = spent > effectiveLimit
}
