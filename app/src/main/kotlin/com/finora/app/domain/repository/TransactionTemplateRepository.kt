package com.finora.app.domain.repository

import com.finora.app.domain.model.TransactionTemplate
import kotlinx.coroutines.flow.Flow

interface TransactionTemplateRepository {
    fun getAllTemplates(): Flow<List<TransactionTemplate>>
    suspend fun insertTemplate(template: TransactionTemplate): Long
    suspend fun deleteTemplate(template: TransactionTemplate)
    suspend fun bumpTemplateUsage(templateId: Long, updatedAt: Long = System.currentTimeMillis())
}
