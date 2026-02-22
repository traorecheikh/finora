package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recurring_rules")
data class RecurringRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val type: TransactionType,
    val amountPositive: Double,
    val cadence: Cadence,
    val nextDate: Long,
    val categoryId: Long? = null,
    val isActive: Boolean = true
)
