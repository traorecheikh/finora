package com.finora.app.domain.usecase.category

import com.finora.app.domain.repository.CategoryRemoval
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import javax.inject.Inject

class DeleteCategoryUseCase @Inject constructor(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase
) {
    /** Number of transactions that will move; show it before confirming. */
    suspend fun affectedTransactionCount(categoryId: Long): Int =
        transactionRepository.countByCategory(categoryId)

    /**
     * Deletes the category in one DB transaction. Every reference (transactions,
     * recurring rules, templates, debts) moves to [moveToCategoryId] or to the
     * fallback category. With an explicit target it behaves like a merge (budgets
     * and merchant learning follow); otherwise its budgets and learning are removed.
     * The fallback category itself cannot be deleted (returns null).
     */
    suspend operator fun invoke(categoryId: Long, moveToCategoryId: Long? = null): CategoryRemoval? {
        val defaultId = resolveDefaultCategoryIdUseCase()
        if (categoryId == defaultId) return null
        val target = moveToCategoryId?.takeIf { it != categoryId } ?: defaultId
        return categoryRepository.removeCategory(
            categoryId = categoryId,
            targetCategoryId = target,
            isMerge = moveToCategoryId != null && target != defaultId
        )
    }

    suspend fun undo(removal: CategoryRemoval) = categoryRepository.restoreCategory(removal)
}
