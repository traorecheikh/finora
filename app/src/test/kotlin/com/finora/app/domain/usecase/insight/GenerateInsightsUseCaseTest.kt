package com.finora.app.domain.usecase.insight

import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class GenerateInsightsUseCaseTest {

    @Test
    fun `detects ghost subscription when new recurring pattern appears`() {
        val now = Instant.now()
        val txs = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 4_999L, "netflix", TransactionType.EXPENSE),
            tx(now.minusSeconds(40L * 24 * 3600).toEpochMilli(), 4_999L, "netflix", TransactionType.EXPENSE),
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 250_000L, "salary", TransactionType.INCOME)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository())
        val insights = useCase.invokeSync(txs)

        assertTrue(insights.any { it.id == "ghost_subscription" })
    }

    @Test
    fun `detects weekend impulse on large weekend spending`() {
        val now = Instant.now()
        val saturday = LocalDate.of(2026, 2, 21)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val txs = listOf(
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 300_000L, "salary", TransactionType.INCOME),
            tx(saturday, 60_000L, "mall", TransactionType.EXPENSE)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository())
        val insights = useCase.invokeSync(txs)

        assertTrue(insights.any { it.id == "weekend_impulse" })
    }

    @Test
    fun `detects lifestyle inflation when discretionary spend grows faster than income`() {
        val now = Instant.now()
        val recent = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 240_000L, "salary", TransactionType.INCOME, 10L),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 120_000L, "shopping", TransactionType.EXPENSE, 20L)
        )
        val prior = listOf(
            tx(now.minusSeconds(45L * 24 * 3600).toEpochMilli(), 200_000L, "salary", TransactionType.INCOME, 10L),
            tx(now.minusSeconds(42L * 24 * 3600).toEpochMilli(), 70_000L, "shopping", TransactionType.EXPENSE, 20L)
        )
        val txs = recent + prior

        val categories = listOf(
            Category(id = 10L, name = "Salaire"),
            Category(id = 20L, name = "Shopping")
        )
        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(categories))
        val insights = useCase.invokeSync(txs, categories.associateBy { it.id })

        assertTrue(insights.any { it.id == "lifestyle_inflation" })
    }

    @Test
    fun `respects custom discretionary profile`() {
        val now = Instant.now()
        val txs = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 240_000L, "salary", TransactionType.INCOME, 10L),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 120_000L, "shopping", TransactionType.EXPENSE, 20L),
            tx(now.minusSeconds(45L * 24 * 3600).toEpochMilli(), 200_000L, "salary", TransactionType.INCOME, 10L),
            tx(now.minusSeconds(42L * 24 * 3600).toEpochMilli(), 70_000L, "shopping", TransactionType.EXPENSE, 20L)
        )
        val categories = listOf(
            Category(id = 10L, name = "Salaire"),
            Category(id = 20L, name = "Shopping")
        )
        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(categories))

        val noDiscretionary = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(discretionaryCategoryIds = emptySet())
        )
        val withDiscretionary = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(discretionaryCategoryIds = setOf(20L))
        )

        assertTrue(noDiscretionary.none { it.id == "lifestyle_inflation" })
        assertTrue(withDiscretionary.any { it.id == "lifestyle_inflation" })
    }

    @Test
    fun `anomaly sensitivity changes weekend alert threshold`() {
        val now = Instant.now()
        val saturday = LocalDate.of(2026, 2, 21)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val txs = listOf(
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 300_000L, "salary", TransactionType.INCOME),
            tx(saturday, 50_000L, "mall", TransactionType.EXPENSE)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository())
        val strict = useCase.invokeSync(
            transactions = txs,
            config = InsightConfig(anomalySensitivity = AnomalySensitivity.STRICT)
        )
        val relaxed = useCase.invokeSync(
            transactions = txs,
            config = InsightConfig(anomalySensitivity = AnomalySensitivity.RELAXED)
        )

        assertTrue(strict.any { it.id == "weekend_impulse" })
        assertTrue(relaxed.none { it.id == "weekend_impulse" })
    }

    @Test
    fun `feature flags disable targeted insight modules`() {
        val now = Instant.now()
        val saturday = LocalDate.of(2026, 2, 21)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val txs = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 240_000L, "salary", TransactionType.INCOME, 10L),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 120_000L, "shopping", TransactionType.EXPENSE, 20L),
            tx(now.minusSeconds(45L * 24 * 3600).toEpochMilli(), 200_000L, "salary", TransactionType.INCOME, 10L),
            tx(now.minusSeconds(42L * 24 * 3600).toEpochMilli(), 70_000L, "shopping", TransactionType.EXPENSE, 20L),
            tx(saturday, 65_000L, "mall", TransactionType.EXPENSE, 20L),
            tx(now.minusSeconds(35L * 24 * 3600).toEpochMilli(), 4_999L, "netflix", TransactionType.EXPENSE, 20L),
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 4_999L, "netflix", TransactionType.EXPENSE, 20L)
        )
        val categories = listOf(
            Category(id = 10L, name = "Salaire"),
            Category(id = 20L, name = "Shopping")
        )
        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(categories))

        val allEnabled = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(discretionaryCategoryIds = setOf(20L))
        ).map { it.id }.toSet()
        assertTrue("expected weekend anomaly", "weekend_impulse" in allEnabled)
        assertTrue("expected lifestyle inflation", "lifestyle_inflation" in allEnabled)
        assertTrue("expected ghost subscription", "ghost_subscription" in allEnabled)

        val allDisabled = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(
                discretionaryCategoryIds = setOf(20L),
                anomalyRulesEnabled = false,
                lifestyleInflationEnabled = false,
                ghostSubscriptionEnabled = false
            )
        ).map { it.id }.toSet()

        assertFalse("weekend anomaly should be disabled", "weekend_impulse" in allDisabled)
        assertFalse("lifestyle inflation should be disabled", "lifestyle_inflation" in allDisabled)
        assertFalse("ghost subscription should be disabled", "ghost_subscription" in allDisabled)
    }

    private fun tx(
        occurredAt: Long,
        amount: Long,
        merchantKey: String,
        type: TransactionType,
        categoryId: Long = 1L
    ): Transaction = Transaction(
        occurredAt = occurredAt,
        amountPositive = amount,
        type = type,
        categoryId = categoryId,
        merchant = merchantKey.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
        normalizedMerchant = merchantKey
    )

    private fun fakeRepository(): TransactionRepository = object : TransactionRepository {
        override fun getAllTransactions(): Flow<List<Transaction>> = emptyFlow()
        override suspend fun insertTransaction(transaction: Transaction) = Unit
        override suspend fun insertTransactions(transactions: List<Transaction>) = Unit
        override suspend fun updateTransaction(transaction: Transaction) = Unit
        override suspend fun deleteTransaction(transaction: Transaction) = Unit
        override suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long) = Unit
        override suspend fun findSimilarTransaction(startMs: Long, endMs: Long, amount: Long, type: com.finora.app.domain.model.TransactionType): Transaction? = null
        override suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction> = emptyList()
        override suspend fun deleteAll() = Unit
    }

    private fun fakeCategoryRepository(
        categories: List<Category> = emptyList()
    ): CategoryRepository = object : CategoryRepository {
        override fun getAllCategories(): Flow<List<Category>> = kotlinx.coroutines.flow.flowOf(categories)
        override suspend fun getCategoryById(id: Long): Category? = categories.firstOrNull { it.id == id }
        override suspend fun insertCategory(category: Category): Long = 0L
        override suspend fun deleteCategory(category: Category) = Unit
        override suspend fun deleteAll() = Unit
    }
}
