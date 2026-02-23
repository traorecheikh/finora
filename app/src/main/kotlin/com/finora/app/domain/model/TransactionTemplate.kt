package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transaction_templates",
    indices = [Index(value = ["updatedAt"]), Index(value = ["categoryId"])]
)
data class TransactionTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountPositive: Long,
    val type: TransactionType,
    val categoryId: Long? = null,
    val merchant: String? = null,
    val note: String? = null,
    val usageCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)
