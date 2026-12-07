package com.finora.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.finora.app.domain.model.TransactionTemplate
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionTemplateDao {
    @Query("SELECT * FROM transaction_templates ORDER BY usageCount DESC, updatedAt DESC")
    fun getAllTemplates(): Flow<List<TransactionTemplate>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: TransactionTemplate): Long

    @Delete
    suspend fun deleteTemplate(template: TransactionTemplate)

    @Query("SELECT id FROM transaction_templates WHERE categoryId = :categoryId")
    suspend fun getIdsByCategory(categoryId: Long): List<Long>

    @Query("UPDATE transaction_templates SET categoryId = :targetCategoryId WHERE id IN (:ids)")
    suspend fun setCategoryForIds(ids: List<Long>, targetCategoryId: Long?)

    @Query("UPDATE transaction_templates SET usageCount = usageCount + 1, updatedAt = :updatedAt WHERE id = :templateId")
    suspend fun bumpTemplateUsage(templateId: Long, updatedAt: Long = System.currentTimeMillis())
}
