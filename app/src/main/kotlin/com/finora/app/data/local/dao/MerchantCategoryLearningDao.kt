package com.finora.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.finora.app.domain.model.MerchantCategoryLearning

data class MerchantCategoryUsage(
    val normalizedMerchant: String,
    val usageCount: Int
)

@Dao
interface MerchantCategoryLearningDao {
    @Query(
        """
        SELECT * FROM merchant_category_learning
        WHERE normalizedMerchant = :normalizedMerchant
        ORDER BY usageCount DESC, lastUsedAt DESC
        """
    )
    suspend fun getCandidatesForMerchant(normalizedMerchant: String): List<MerchantCategoryLearning>

    @Query(
        """
        SELECT normalizedMerchant, SUM(usageCount) AS usageCount
        FROM merchant_category_learning
        GROUP BY normalizedMerchant
        ORDER BY MAX(lastUsedAt) DESC
        LIMIT :limit
        """
    )
    suspend fun getRecentMerchantUsage(limit: Int): List<MerchantCategoryUsage>

    @Query(
        """
        UPDATE merchant_category_learning
        SET usageCount = usageCount + 1, lastUsedAt = :usedAt
        WHERE normalizedMerchant = :normalizedMerchant AND categoryId = :categoryId
        """
    )
    suspend fun bumpUsage(normalizedMerchant: String, categoryId: Long, usedAt: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLearning(item: MerchantCategoryLearning)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLearning(items: List<MerchantCategoryLearning>)

    @Query("SELECT * FROM merchant_category_learning WHERE categoryId = :categoryId")
    suspend fun getByCategory(categoryId: Long): List<MerchantCategoryLearning>

    @Query("DELETE FROM merchant_category_learning WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query(
        """
        DELETE FROM merchant_category_learning
        WHERE categoryId = :categoryId AND normalizedMerchant IN (:merchants)
        """
    )
    suspend fun deleteForMerchants(categoryId: Long, merchants: List<String>)
}
