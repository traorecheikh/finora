package com.finora.app.domain.usecase.category

import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.RecurringRuleRepository
import com.finora.app.domain.repository.TransactionRepository
import javax.inject.Inject

class DeleteCategoryUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
) {
    /**
     * Safely deletes a category by reassigning all associated data to the 
     * default category first.
     */
    suspend operator fun invoke(categoryId: Long) {
        val defaultId = resolveDefaultCategoryIdUseCase()
        if (categoryId == defaultId) return // Cannot delete the fallback category

        // 1. Reassign everything to 'Sans catégorie'
        transactionRepository.reassignTransactions(categoryId, defaultId)
        
        // Use the DAO method directly via repository if available, 
        // otherwise I'll need to add it.
        // I already added reassignRules to RecurringRuleDao.
        // I need to add it to the repository as well.
        recurringRuleRepository.reassignRules(categoryId, defaultId)

        // 2. Delete the category
        categoryRepository.getCategoryById(categoryId)?.let {
            categoryRepository.deleteCategory(it)
        }
    }
}
