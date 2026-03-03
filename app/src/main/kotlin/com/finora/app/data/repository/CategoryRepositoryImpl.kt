package com.finora.app.data.repository

import com.finora.app.data.local.dao.CategoryDao
import com.finora.app.domain.model.Category
import com.finora.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class CategoryRepositoryImpl @Inject constructor(
    private val dao: CategoryDao
) : CategoryRepository {
    override fun getAllCategories(): Flow<List<Category>> = dao.getAllCategories()
    override suspend fun getCategoryById(id: Long): Category? = dao.getCategoryById(id)
    override suspend fun insertCategory(category: Category): Long = dao.insertCategory(category)
    override suspend fun deleteCategory(category: Category) = dao.deleteCategory(category)
    override suspend fun deleteAll() = dao.deleteAllCategories()
}
