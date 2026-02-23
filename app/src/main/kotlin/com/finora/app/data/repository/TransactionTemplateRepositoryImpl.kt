package com.finora.app.data.repository

import com.finora.app.data.local.dao.TransactionTemplateDao
import com.finora.app.domain.model.TransactionTemplate
import com.finora.app.domain.repository.TransactionTemplateRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class TransactionTemplateRepositoryImpl @Inject constructor(
    private val dao: TransactionTemplateDao
) : TransactionTemplateRepository {
    override fun getAllTemplates(): Flow<List<TransactionTemplate>> = dao.getAllTemplates()

    override suspend fun insertTemplate(template: TransactionTemplate): Long =
        dao.insertTemplate(template)

    override suspend fun deleteTemplate(template: TransactionTemplate) =
        dao.deleteTemplate(template)

    override suspend fun bumpTemplateUsage(templateId: Long, updatedAt: Long) =
        dao.bumpTemplateUsage(templateId, updatedAt)
}
