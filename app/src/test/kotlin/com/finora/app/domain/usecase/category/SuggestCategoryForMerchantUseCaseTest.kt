package com.finora.app.domain.usecase.category

import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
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
            learningRepository = fakeRepo(
                "orange money" to listOf(
                    MerchantCategoryLearning("orange money", 7L, usageCount = 1)
                )
            ),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("Orange Money")

        assertNull(result)
    }

    @Test
    fun `returns ask confirmation at medium confidence`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            learningRepository = fakeRepo(
                "orange money" to listOf(
                    MerchantCategoryLearning("orange money", 7L, usageCount = 3),
                    MerchantCategoryLearning("orange money", 2L, usageCount = 1)
                )
            ),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("Orange Money")

        assertNotNull(result)
        assertEquals(SuggestionAction.ASK_CONFIRMATION, result!!.action)
    }

    @Test
    fun `returns auto prefill with strong evidence`() = runBlocking {
        val useCase = SuggestCategoryForMerchantUseCase(
            learningRepository = fakeRepo(
                "carrefour" to listOf(
                    MerchantCategoryLearning("carrefour", 3L, usageCount = 8)
                )
            ),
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
            learningRepository = fakeRepo(
                "orange internet" to listOf(
                    MerchantCategoryLearning("orange internet", 9L, usageCount = 5)
                ),
                "orange telecom" to listOf(
                    MerchantCategoryLearning("orange telecom", 9L, usageCount = 3)
                )
            ),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        val result = useCase("orange data")

        assertNotNull(result)
        assertEquals(9L, result!!.categoryId)
        assertTrue(result.confidencePercent >= 60)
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
}
