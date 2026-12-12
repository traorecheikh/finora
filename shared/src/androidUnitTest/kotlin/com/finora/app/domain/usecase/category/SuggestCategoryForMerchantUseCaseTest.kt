package com.finora.app.domain.usecase.category

import com.finora.app.core.compat.currentTimeMillis

import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.MerchantCategoryObservation
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestCategoryForMerchantUseCaseTest {

    @Test
    fun `returns null with weak evidence`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(),
            learningRepository = fakeRepo(
                "orange money" to listOf(
                    MerchantCategoryLearning("orange money", 7L, usageCount = 1)
                )
            ),
            resolveDefaultCategoryIdUseCase = resolveDefaultCategoryIdUseCase(),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("Orange Money")

        assertNull(result)
    }

    @Test
    fun `returns ask confirmation at medium confidence`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(),
            learningRepository = fakeRepo(
                "orange money" to listOf(
                    MerchantCategoryLearning("orange money", 7L, usageCount = 3),
                    MerchantCategoryLearning("orange money", 2L, usageCount = 1)
                )
            ),
            resolveDefaultCategoryIdUseCase = resolveDefaultCategoryIdUseCase(),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("Orange Money")

        assertNotNull(result)
        assertEquals(SuggestionAction.ASK_CONFIRMATION, result!!.action)
    }

    @Test
    fun `returns auto prefill with strong evidence`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(),
            learningRepository = fakeRepo(
                "carrefour" to listOf(
                    MerchantCategoryLearning("carrefour", 3L, usageCount = 8)
                )
            ),
            resolveDefaultCategoryIdUseCase = resolveDefaultCategoryIdUseCase(),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("CARREFOUR")

        assertNotNull(result)
        assertEquals(SuggestionAction.AUTO_PREFILL, result!!.action)
        assertEquals(3L, result.categoryId)
    }

    @Test
    fun `returns suggestion from similar merchant history`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(),
            learningRepository = fakeRepo(
                "orange internet" to listOf(
                    MerchantCategoryLearning("orange internet", 9L, usageCount = 10)
                ),
                "orange telecom" to listOf(
                    MerchantCategoryLearning("orange telecom", 9L, usageCount = 8)
                )
            ),
            resolveDefaultCategoryIdUseCase = resolveDefaultCategoryIdUseCase(),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("orange internet data")

        assertNotNull(result)
        assertEquals(9L, result!!.categoryId)
        assertTrue(result.confidencePercent >= 60)
    }

    @Test
    fun `prefers corrected transaction history over stale learned category`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(
                "orange money" to listOf(
                    MerchantCategoryObservation(categoryId = 7L, observations = 4, lastOccurredAt = currentTimeMillis())
                )
            ),
            learningRepository = fakeRepo(
                "orange money" to listOf(
                    MerchantCategoryLearning("orange money", 2L, usageCount = 9)
                )
            ),
            resolveDefaultCategoryIdUseCase = resolveDefaultCategoryIdUseCase(),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("Orange Money")

        assertNotNull(result)
        assertEquals(7L, result!!.categoryId)
    }

    @Test
    fun `ignores default category history and returns no suggestion`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(
                "orange money" to listOf(
                    MerchantCategoryObservation(categoryId = 1L, observations = 8, lastOccurredAt = currentTimeMillis())
                )
            ),
            learningRepository = fakeRepo(
                "orange money" to listOf(
                    MerchantCategoryLearning("orange money", 1L, usageCount = 6)
                )
            ),
            resolveDefaultCategoryIdUseCase = resolveDefaultCategoryIdUseCase(),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("Orange Money")

        assertNull(result)
    }

    private fun fakeRepo(
        vararg values: Pair<String, List<MerchantCategoryLearning>>
    ): MerchantCategoryLearningRepository {
        @Suppress("NAME_SHADOWING")
        val values = values.toMap()
        return object : MerchantCategoryLearningRepository {
            override suspend fun getCandidatesForMerchant(normalizedMerchant: String): List<MerchantCategoryLearning> =
                values[normalizedMerchant] ?: emptyList()

            override suspend fun getRecentMerchantUsage(limit: Int): List<Pair<String, Int>> =
                values.entries
                    .map { entry -> entry.key to entry.value.sumOf { it.usageCount } }
                    .sortedByDescending { it.second }
                    .take(limit)

            override suspend fun recordSelection(normalizedMerchant: String, categoryId: Long, usedAt: Long) {
                // no-op for test
            }
        }
    }

    private fun fakeTransactionRepository(
        vararg values: Pair<String, List<MerchantCategoryObservation>>
    ): TransactionRepository {
        @Suppress("NAME_SHADOWING")
        val values = values.toMap()
        return object : TransactionRepository {
            override fun getAllTransactions(): Flow<List<com.finora.app.domain.model.Transaction>> = emptyFlow()
            override fun getPagedTransactions(
                query: String,
                selectedCategoryId: Long?,
                range: Pair<Long, Long>?
            ) = throw UnsupportedOperationException()
            override suspend fun getTransactionById(id: Long) = null
            override suspend fun insertTransaction(transaction: com.finora.app.domain.model.Transaction) = Unit
            override suspend fun insertTransactions(transactions: List<com.finora.app.domain.model.Transaction>) = Unit
            override suspend fun updateTransaction(transaction: com.finora.app.domain.model.Transaction) = Unit
            override suspend fun deleteTransaction(transaction: com.finora.app.domain.model.Transaction) = Unit
            override suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long) = Unit
            override suspend fun findSimilarTransaction(
                startMs: Long,
                endMs: Long,
                amount: Long,
                type: com.finora.app.domain.model.TransactionType
            ) = null
            override suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservation> =
                values[normalizedMerchant] ?: emptyList()
            override suspend fun getTransactionsSince(fromEpochMs: Long): List<com.finora.app.domain.model.Transaction> = emptyList()
            override suspend fun getCurrentBalance(): Long = 0L
            override suspend fun deleteAll() = Unit
        }
    }

    private fun resolveDefaultCategoryIdUseCase(): ResolveDefaultCategoryIdUseCase =
        ResolveDefaultCategoryIdUseCase(
            object : CategoryRepository {
                private val categories = listOf(
                    com.finora.app.domain.model.Category(id = 1L, name = "Sans catégorie"),
                    com.finora.app.domain.model.Category(id = 2L, name = "Autre"),
                    com.finora.app.domain.model.Category(id = 7L, name = "Transfert"),
                    com.finora.app.domain.model.Category(id = 9L, name = "Services")
                )

                override fun getAllCategories(): Flow<List<com.finora.app.domain.model.Category>> = flowOf(categories)
                override suspend fun getCategoryById(id: Long): com.finora.app.domain.model.Category? = categories.firstOrNull { it.id == id }
                override suspend fun insertCategory(category: com.finora.app.domain.model.Category): Long = category.id
                override suspend fun deleteCategory(category: com.finora.app.domain.model.Category) = Unit
                override suspend fun deleteAll() = Unit
            }
        )
}
