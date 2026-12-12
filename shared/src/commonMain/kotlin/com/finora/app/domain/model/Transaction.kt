package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType { INCOME, EXPENSE }

@kotlinx.serialization.Serializable
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["recurringRuleId", "occurredAt"], unique = true),
        Index(value = ["occurredAt"]),
        Index(value = ["type", "occurredAt"]),
        Index(value = ["categoryId", "occurredAt"]),
        Index(value = ["normalizedMerchant"]),
        Index(value = ["normalizedMerchant", "type", "amountPositive", "occurredAt"])
    ]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val occurredAt: Long,
    val amountPositive: Long,
    val type: TransactionType,
    val categoryId: Long,
    val merchant: String? = null,
    val normalizedMerchant: String? = null,
    val note: String? = null,
    val recurringRuleId: Long? = null,
    val source: String = "manual",
    val metadata: Map<String, String>? = null
)
