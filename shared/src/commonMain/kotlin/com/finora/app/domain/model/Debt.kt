package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DebtDirection { I_OWE, THEY_OWE }

@kotlinx.serialization.Serializable
@Entity(tableName = "debts")
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val counterparty: String,
    val direction: DebtDirection,
    val originalAmount: Long,
    val remainingAmount: Long,
    val createdAt: Long,
    val deadlineDate: Long? = null,
    val notes: String? = null,
    val isCompleted: Boolean = false,
    val recurringRuleId: Long? = null,
    val categoryId: Long? = null,
    val interestRatePercent: Double? = null
)
