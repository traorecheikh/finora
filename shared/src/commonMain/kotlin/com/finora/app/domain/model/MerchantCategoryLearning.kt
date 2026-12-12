package com.finora.app.domain.model

import com.finora.app.core.compat.currentTimeMillis

import androidx.room.Entity
import androidx.room.Index

@kotlinx.serialization.Serializable
@Entity(
    tableName = "merchant_category_learning",
    primaryKeys = ["normalizedMerchant", "categoryId"],
    indices = [
        Index(value = ["normalizedMerchant"]),
        Index(value = ["categoryId"]),
        Index(value = ["lastUsedAt"])
    ]
)
data class MerchantCategoryLearning(
    val normalizedMerchant: String,
    val categoryId: Long,
    val usageCount: Int = 1,
    val lastUsedAt: Long = currentTimeMillis()
)
