package com.finora.app.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val occurredAt: Long,
    val amountPositive: Double,
    val type: String, // INCOME | EXPENSE
    val categoryId: Long,
    val merchant: String?,
    val note: String?,
    val recurringRuleId: Long?,
    val source: String // manual | import
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String?,
    val color: Int?
)

@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val type: String,
    val amountPositive: Double,
    val cadence: String, // weekly | monthly | etc.
    val nextDate: Long,
    val isActive: Boolean = true
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: String, // weekly | monthly
    val scope: String, // global | category
    val categoryId: Long?,
    val limitAmount: Double,
    val rolloverPolicy: String // none | carryover
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Double,
    val currentAmount: Double = 0.0,
    val deadline: Long?,
    val isCompleted: Boolean = false
)
