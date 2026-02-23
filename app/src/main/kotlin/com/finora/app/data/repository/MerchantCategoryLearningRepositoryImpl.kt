package com.finora.app.data.repository

import com.finora.app.data.local.dao.MerchantCategoryLearningDao
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import javax.inject.Inject

class MerchantCategoryLearningRepositoryImpl @Inject constructor(
    private val dao: MerchantCategoryLearningDao
) : MerchantCategoryLearningRepository {

    override suspend fun getCandidatesForMerchant(normalizedMerchant: String): List<MerchantCategoryLearning> =
        dao.getCandidatesForMerchant(normalizedMerchant.trim().lowercase())

    override suspend fun getRecentMerchantUsage(limit: Int): List<Pair<String, Int>> =
        dao.getRecentMerchantUsage(limit.coerceAtLeast(1))
            .map { it.normalizedMerchant to it.usageCount }

    override suspend fun recordSelection(normalizedMerchant: String, categoryId: Long, usedAt: Long) {
        val key = normalizedMerchant.trim().lowercase()
        if (key.isBlank()) return
        val updated = dao.bumpUsage(key, categoryId, usedAt)
        if (updated == 0) {
            dao.insertLearning(
                MerchantCategoryLearning(
                    normalizedMerchant = key,
                    categoryId = categoryId,
                    usageCount = 1,
                    lastUsedAt = usedAt
                )
            )
        }
    }
}
