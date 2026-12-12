package com.finora.app.domain.usecase.insight

import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.MerchantCategoryObservation
import com.finora.app.domain.repository.TransactionRepository
import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class GenerateInsightsUseCaseTest {

    @Test
    fun `detects ghost subscription when new recurring pattern appears`() {
        val now = Instant.now()
        val txs = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 4_999L, "netflix", TransactionType.EXPENSE),
            tx(now.minusSeconds(40L * 24 * 3600).toEpochMilli(), 4_999L, "netflix", TransactionType.EXPENSE),
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 250_000L, "salary", TransactionType.INCOME)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
        val insights = useCase.invokeSync(txs)

        assertTrue(insights.any { it.id.startsWith("ghost_sub_") })
    }

    @Test
    fun `detects weekend impulse on large weekend spending`() {
        val now = Instant.now()
        val saturday = LocalDate.now()
            .with(com.finora.app.core.time.TemporalAdjusters.previousOrSame(com.finora.app.core.time.DayOfWeek.SATURDAY))
            .minusWeeks(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val txs = listOf(
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 300_000L, "salary", TransactionType.INCOME),
            tx(saturday, 60_000L, "mall", TransactionType.EXPENSE)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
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
        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(categories), fakeDebtRepository())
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
        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(categories), fakeDebtRepository())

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
        val saturday = LocalDate.now()
            .with(com.finora.app.core.time.TemporalAdjusters.previousOrSame(com.finora.app.core.time.DayOfWeek.SATURDAY))
            .minusWeeks(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val txs = listOf(
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 300_000L, "salary", TransactionType.INCOME),
            tx(saturday, 50_000L, "mall", TransactionType.EXPENSE)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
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
        val saturday = LocalDate.now()
            .with(com.finora.app.core.time.TemporalAdjusters.previousOrSame(com.finora.app.core.time.DayOfWeek.SATURDAY))
            .minusWeeks(1)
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
        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(categories), fakeDebtRepository())

        val allEnabled = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(discretionaryCategoryIds = setOf(20L))
        ).map { it.id }.toSet()
        assertTrue("expected weekend anomaly", "weekend_impulse" in allEnabled)
        assertTrue("expected lifestyle inflation", "lifestyle_inflation" in allEnabled)
        assertTrue("expected ghost subscription", allEnabled.any { it.startsWith("ghost_sub_") })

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

    @Test
    fun `negative balance triggers critique insight`() {
        val now = Instant.now()
        val txs = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 50_000L, "shop", TransactionType.EXPENSE),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 30_000L, "market", TransactionType.EXPENSE),
            tx(now.minusSeconds(6L * 24 * 3600).toEpochMilli(), 40_000L, "restaurant", TransactionType.EXPENSE)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
        val insights = useCase.invokeSync(txs)

        assertTrue(insights.any { it.id == "negative_balance" && it.urgency == "critique" })
    }

    @Test
    fun `expenses exceed income over 30 days triggers warning`() {
        val now = Instant.now()
        val txs = listOf(
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 200_000L, "salary", TransactionType.INCOME),
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 150_000L, "shop", TransactionType.EXPENSE),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 100_000L, "market", TransactionType.EXPENSE),
            // Old income to keep currentBalance positive and avoid negative_balance rule
            tx(now.minusSeconds(90L * 24 * 3600).toEpochMilli(), 500_000L, "salary_old", TransactionType.INCOME)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
        val insights = useCase.invokeSync(txs)

        assertTrue(insights.any { it.id == "expenses_exceed_income" })
    }

    @Test
    fun `low savings rate triggers tip`() {
        val now = Instant.now()
        // income30 = 200_000, expense30 = 185_000 => savings rate = 7.5%
        val txs = listOf(
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 200_000L, "salary", TransactionType.INCOME),
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 100_000L, "shop", TransactionType.EXPENSE),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 85_000L, "market", TransactionType.EXPENSE)
        )

        val useCase = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
        val insights = useCase.invokeSync(txs)

        assertTrue(insights.any { it.id == "low_savings_rate" })
    }

    @Test
    fun `isStartingMonthPanic suppression requires recent expenses`() {
        val now = Instant.now()

        // Case 1: large positive balance from old transactions, no recent income or expense
        // isStartingMonthPanic = false (expense30 == 0), but income30 == 0 so rule 2 condition fails anyway
        val txsNoPanic = listOf(
            tx(now.minusSeconds(90L * 24 * 3600).toEpochMilli(), 5_000_000L, "salary_old", TransactionType.INCOME)
        )
        val useCaseNoPanic = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
        val insightsNoPanic = useCaseNoPanic.invokeSync(txsNoPanic)

        assertFalse(insightsNoPanic.any { it.id == "expenses_exceed_income" })
        assertFalse(insightsNoPanic.any { it.id == "low_savings_rate" })

        // Case 2: income30 = 100_000, expense30 = 150_000, balance = 200_000
        // isStartingMonthPanic = expense30 > 0 && balance > expense30 * 10 => 200_000 > 1_500_000 => false
        // So "expenses_exceed_income" SHOULD fire
        val txsWithExceed = listOf(
            tx(now.minusSeconds(90L * 24 * 3600).toEpochMilli(), 1_000_000L, "salary_old", TransactionType.INCOME),
            tx(now.minusSeconds(80L * 24 * 3600).toEpochMilli(), 800_000L, "rent_old", TransactionType.EXPENSE),
            tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 100_000L, "salary", TransactionType.INCOME),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 150_000L, "shop", TransactionType.EXPENSE)
        )
        val useCaseWithExceed = GenerateInsightsUseCase(fakeRepository(), fakeCategoryRepository(), fakeDebtRepository())
        val insightsWithExceed = useCaseWithExceed.invokeSync(txsWithExceed)

        assertTrue(insightsWithExceed.any { it.id == "expenses_exceed_income" })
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
        override fun getPagedTransactions(
            query: String,
            selectedCategoryId: Long?,
            range: Pair<Long, Long>?
        ): Flow<PagingData<Transaction>> = emptyFlow()
        override suspend fun getTransactionById(id: Long): Transaction? = null
        override suspend fun insertTransaction(transaction: Transaction) = Unit
        override suspend fun insertTransactions(transactions: List<Transaction>) = Unit
        override suspend fun updateTransaction(transaction: Transaction) = Unit
        override suspend fun deleteTransaction(transaction: Transaction) = Unit
        override suspend fun reassignTransactions(sourceCategoryId: Long, targetCategoryId: Long) = Unit
        override suspend fun findSimilarTransaction(startMs: Long, endMs: Long, amount: Long, type: com.finora.app.domain.model.TransactionType): Transaction? = null
        override suspend fun getCategoryObservationsForMerchant(normalizedMerchant: String): List<MerchantCategoryObservation> = emptyList()
        override suspend fun getTransactionsSince(fromEpochMs: Long): List<Transaction> = emptyList()
        override suspend fun getCurrentBalance(): Long = 0L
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

    private fun fakeDebtRepository(): DebtRepository = object : DebtRepository {
        override fun getAllDebts(): Flow<List<Debt>> = flowOf(emptyList())
        override fun getActiveDebts(): Flow<List<Debt>> = flowOf(emptyList())
        override suspend fun getDebtById(id: Long): Debt? = null
        override suspend fun insertDebt(debt: Debt): Long = 0L
        override suspend fun deleteDebt(debt: Debt) = Unit
        override suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean) = Unit
        override suspend fun deleteAll() = Unit
    }
}
