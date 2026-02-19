package com.finora.app.domain.model

import kotlinx.serialization.Serializable

enum class TransactionType {
    INCOME, EXPENSE
}

data class Transaction(
    val id: Long = 0,
    val occurredAt: Long,
    val amountPositive: Double,
    val type: TransactionType,
    val categoryId: Long,
    val merchant: String? = null,
    val note: String? = null,
    val recurringRuleId: Long? = null,
    val source: String = "manual"
)
