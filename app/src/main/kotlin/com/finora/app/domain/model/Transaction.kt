package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType { INCOME, EXPENSE }

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["recurringRuleId", "occurredAt"], unique = true)]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val occurredAt: Long,
    val amountPositive: Double,
    val type: TransactionType,
    val categoryId: Long,
    val merchant: String? = null,
    val note: String? = null,
    val recurringRuleId: Long? = null,
    val source: String = "manual"
)
