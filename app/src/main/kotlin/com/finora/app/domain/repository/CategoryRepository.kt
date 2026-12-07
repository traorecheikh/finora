package com.finora.app.domain.repository

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.MerchantCategoryLearning
import kotlinx.coroutines.flow.Flow

/** Everything changed by a category delete/merge, kept to undo it. */
data class CategoryRemoval(
    val category: Category,
    val targetCategoryId: Long,
    val isMerge: Boolean,
    val transactionIds: List<Long>,
    val ruleIds: List<Long>,
    val templateIds: List<Long>,
    val debtIds: List<Long>,
    val movedBudgetIds: List<Long>,
    val deletedBudgets: List<Budget>,
    /** Learning rows of the removed category, as they were. */
    val sourceLearning: List<MerchantCategoryLearning>,
    /** Target learning rows that were merged into, as they were. */
    val targetLearningBefore: List<MerchantCategoryLearning>
) {
    val affectedTransactions: Int get() = transactionIds.size
}

interface CategoryRepository {
    fun getAllCategories(): Flow<List<Category>>
    suspend fun getCategoryById(id: Long): Category?
    suspend fun insertCategory(category: Category): Long
    suspend fun deleteCategory(category: Category)
    suspend fun deleteAll()

    /** Updates an existing category (insertCategory ignores conflicts). */
    suspend fun updateCategory(category: Category) {
        insertCategory(category)
    }

    /**
     * In one DB transaction, moves every reference of [categoryId] to [targetCategoryId]
     * (transactions, recurring rules, templates, debts, budgets, merchant learning)
     * and deletes the category.
     *  - [isMerge] = true: budgets are moved (dropped if the target already has one for
     *    the same period) and learning is merged into the target.
     *  - [isMerge] = false (plain delete to the fallback category): category budgets and
     *    learning are removed, so the suggester stops proposing the deleted category.
     * Returns null when the category does not exist or source == target.
     */
    suspend fun removeCategory(categoryId: Long, targetCategoryId: Long, isMerge: Boolean): CategoryRemoval? =
        throw UnsupportedOperationException("removeCategory")

    /** Undo of [removeCategory]: restores the category (same id) and every reference. */
    suspend fun restoreCategory(removal: CategoryRemoval): Unit =
        throw UnsupportedOperationException("restoreCategory")
}
