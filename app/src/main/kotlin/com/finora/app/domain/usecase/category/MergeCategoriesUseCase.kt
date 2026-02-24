package com.finora.app.domain.usecase.category

import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.data.local.dao.RecurringRuleDao
import com.finora.app.data.local.dao.TransactionDao
import com.finora.app.domain.model.Category
import javax.inject.Inject

class MergeCategoriesUseCase @Inject constructor(
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val recurringRuleDao: RecurringRuleDao
) {
    /**
     * Reassigns all transactions and rules from [sourceCategoryId] to [targetCategoryId],
     * and then deletes the source category.
     */
    suspend operator fun invoke(sourceCategoryId: Long, targetCategoryId: Long) {
        if (sourceCategoryId == targetCategoryId) return
        
        val sourceCategory = categoryDao.getCategoryById(sourceCategoryId) ?: return
        val targetCategory = categoryDao.getCategoryById(targetCategoryId) ?: return

        // Perform migration
        transactionDao.reassignTransactions(sourceCategoryId, targetCategoryId)
        recurringRuleDao.reassignRules(sourceCategoryId, targetCategoryId)
        
        // Remove the old category
        categoryDao.deleteCategory(sourceCategory)
    }
}
