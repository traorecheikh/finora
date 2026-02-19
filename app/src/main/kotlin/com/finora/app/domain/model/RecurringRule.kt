package com.finora.app.domain.model

data class RecurringRule(
    val id: Long = 0,
    val label: String,
    val type: TransactionType,
    val amountPositive: Double,
    val cadence: String,
    val nextDate: Long,
    val isActive: Boolean = true
)
