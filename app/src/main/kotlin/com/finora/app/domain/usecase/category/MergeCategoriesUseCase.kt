package com.finora.app.domain.usecase.category

import com.finora.app.domain.repository.CategoryRemoval
import com.finora.app.domain.repository.CategoryRepository
import javax.inject.Inject

class MergeCategoriesUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository
) {
    /**
     * Moves every reference of [sourceCategoryId] (transactions, rules, templates,
     * debts, budgets, merchant learning) to [targetCategoryId] and deletes the source,
     * in one DB transaction. Returns what changed (for undo), or null if nothing to do.
     */
    suspend operator fun invoke(sourceCategoryId: Long, targetCategoryId: Long): CategoryRemoval? {
        if (sourceCategoryId == targetCategoryId) return null
        return categoryRepository.removeCategory(sourceCategoryId, targetCategoryId, isMerge = true)
    }
}
