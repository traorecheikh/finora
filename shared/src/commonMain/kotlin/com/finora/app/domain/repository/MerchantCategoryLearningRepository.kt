package com.finora.app.domain.repository

import com.finora.app.core.compat.currentTimeMillis

import com.finora.app.domain.model.MerchantCategoryLearning

interface MerchantCategoryLearningRepository {
    suspend fun getCandidatesForMerchant(normalizedMerchant: String): List<MerchantCategoryLearning>
    suspend fun getRecentMerchantUsage(limit: Int = 120): List<Pair<String, Int>>
    suspend fun recordSelection(normalizedMerchant: String, categoryId: Long, usedAt: Long = currentTimeMillis())
}
