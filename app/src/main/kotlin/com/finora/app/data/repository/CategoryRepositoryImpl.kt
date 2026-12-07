package com.finora.app.data.repository

import androidx.room.withTransaction
import com.finora.app.data.local.FinoraDatabase
import com.finora.app.data.local.dao.BudgetDao
import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.data.local.dao.DebtDao
import com.finora.app.data.local.dao.MerchantCategoryLearningDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.data.local.dao.TransactionTemplateDao
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.repository.CategoryRemoval
import com.finora.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class CategoryRepositoryImpl @Inject constructor(
    private val dao: CategoryDao,
    private val database: FinoraDatabase,
    private val transactionDao: TransactionDao,
    private val recurringRuleDao: RecurringRuleDao,
    private val templateDao: TransactionTemplateDao,
    private val debtDao: DebtDao,
    private val budgetDao: BudgetDao,
    private val learningDao: MerchantCategoryLearningDao
) : CategoryRepository {
    override fun getAllCategories(): Flow<List<Category>> = dao.getAllCategories()
    override suspend fun getCategoryById(id: Long): Category? = dao.getCategoryById(id)
    override suspend fun insertCategory(category: Category): Long = dao.insertCategory(category)
    override suspend fun deleteCategory(category: Category) = dao.deleteCategory(category)
    override suspend fun deleteAll() = dao.deleteAllCategories()
    override suspend fun updateCategory(category: Category) = dao.updateCategory(category)

    override suspend fun removeCategory(categoryId: Long, targetCategoryId: Long, isMerge: Boolean): CategoryRemoval? {
        if (categoryId == targetCategoryId) return null
        return database.withTransaction {
            val category = dao.getCategoryById(categoryId) ?: return@withTransaction null
            dao.getCategoryById(targetCategoryId) ?: return@withTransaction null

            val txIds = transactionDao.getIdsByCategory(categoryId)
            val ruleIds = recurringRuleDao.getIdsByCategory(categoryId)
            val templateIds = templateDao.getIdsByCategory(categoryId)
            val debtIds = debtDao.getIdsByCategory(categoryId)
            txIds.chunked(CHUNK).forEach { transactionDao.setCategoryForIds(it, targetCategoryId) }
            if (ruleIds.isNotEmpty()) recurringRuleDao.setCategoryForIds(ruleIds, targetCategoryId)
            if (templateIds.isNotEmpty()) templateDao.setCategoryForIds(templateIds, targetCategoryId)
            if (debtIds.isNotEmpty()) debtDao.setCategoryForIds(debtIds, targetCategoryId)

            // Budgets
            val sourceBudgets = budgetDao.getByCategory(categoryId).filter { it.scope == BudgetScope.CATEGORY }
            val targetPeriods = budgetDao.getByCategory(targetCategoryId).map { it.period }.toSet()
            val (toMove, toDelete) = if (isMerge) {
                sourceBudgets.partition { it.period !in targetPeriods }
            } else {
                emptyList<com.finora.app.domain.model.Budget>() to sourceBudgets
            }
            if (toMove.isNotEmpty()) budgetDao.setCategoryForIds(toMove.map { it.id }, targetCategoryId)
            if (toDelete.isNotEmpty()) budgetDao.deleteByIds(toDelete.map { it.id })

            // Merchant learning
            val sourceLearning = learningDao.getByCategory(categoryId)
            var targetBefore = emptyList<MerchantCategoryLearning>()
            if (isMerge && sourceLearning.isNotEmpty()) {
                val merchants = sourceLearning.map { it.normalizedMerchant }.toSet()
                targetBefore = learningDao.getByCategory(targetCategoryId).filter { it.normalizedMerchant in merchants }
                val targetByMerchant = targetBefore.associateBy { it.normalizedMerchant }
                val merged = sourceLearning.map { src ->
                    val existing = targetByMerchant[src.normalizedMerchant]
                    MerchantCategoryLearning(
                        normalizedMerchant = src.normalizedMerchant,
                        categoryId = targetCategoryId,
                        usageCount = src.usageCount + (existing?.usageCount ?: 0),
                        lastUsedAt = maxOf(src.lastUsedAt, existing?.lastUsedAt ?: 0L)
                    )
                }
                learningDao.upsertLearning(merged)
            }
            learningDao.deleteByCategory(categoryId)

            dao.deleteCategory(category)

            CategoryRemoval(
                category = category,
                targetCategoryId = targetCategoryId,
                isMerge = isMerge,
                transactionIds = txIds,
                ruleIds = ruleIds,
                templateIds = templateIds,
                debtIds = debtIds,
                movedBudgetIds = toMove.map { it.id },
                deletedBudgets = toDelete,
                sourceLearning = sourceLearning,
                targetLearningBefore = targetBefore
            )
        }
    }

    override suspend fun restoreCategory(removal: CategoryRemoval) {
        database.withTransaction {
            val id = removal.category.id
            dao.insertCategory(removal.category)
            removal.transactionIds.chunked(CHUNK).forEach { transactionDao.setCategoryForIds(it, id) }
            if (removal.ruleIds.isNotEmpty()) recurringRuleDao.setCategoryForIds(removal.ruleIds, id)
            if (removal.templateIds.isNotEmpty()) templateDao.setCategoryForIds(removal.templateIds, id)
            if (removal.debtIds.isNotEmpty()) debtDao.setCategoryForIds(removal.debtIds, id)
            if (removal.movedBudgetIds.isNotEmpty()) budgetDao.setCategoryForIds(removal.movedBudgetIds, id)
            removal.deletedBudgets.forEach { budgetDao.insertBudget(it) }
            if (removal.sourceLearning.isNotEmpty()) {
                if (removal.isMerge) {
                    // Drop the merged rows, then put back the target rows as they were.
                    val merchants = removal.sourceLearning.map { it.normalizedMerchant }
                    merchants.chunked(CHUNK).forEach { learningDao.deleteForMerchants(removal.targetCategoryId, it) }
                    if (removal.targetLearningBefore.isNotEmpty()) learningDao.upsertLearning(removal.targetLearningBefore)
                }
                learningDao.upsertLearning(removal.sourceLearning)
            }
        }
    }

    private companion object {
        /** Stay below SQLite's bound-variable limit. */
        const val CHUNK = 500
    }
}
