package com.finora.app.domain.usecase.benchmark

import com.finora.app.domain.model.AnomalySensitivity
import com.finora.app.domain.model.Category
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.repository.CategoryRepository
import com.finora.app.domain.repository.DebtRepository
import com.finora.app.domain.repository.MerchantCategoryObservation
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.category.SuggestCategoryForMerchantUseCase
import com.finora.app.domain.usecase.insight.GenerateInsightsUseCase
import com.finora.app.domain.usecase.insight.InsightConfig
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import androidx.paging.PagingData
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import com.finora.app.core.time.DayOfWeek
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId

class OfflineIntelligenceBenchmarkTest {

    @Test
    fun `categorization benchmark meets baseline precision recall`() = runBlocking {
        val learning = mapOf(
            "orange money" to listOf(MerchantCategoryLearning("orange money", 7L, usageCount = 9)),
            "carrefour market" to listOf(MerchantCategoryLearning("carrefour market", 3L, usageCount = 7)),
            "uber" to listOf(MerchantCategoryLearning("uber", 4L, usageCount = 8)),
            "netflix" to listOf(MerchantCategoryLearning("netflix", 11L, usageCount = 6)),
            "canal plus" to listOf(MerchantCategoryLearning("canal plus", 11L, usageCount = 6)),
            "pharmacie centrale" to listOf(MerchantCategoryLearning("pharmacie centrale", 6L, usageCount = 7))
        )
        val useCase = SuggestCategoryForMerchantUseCase(
            transactionRepository = fakeTransactionRepository(),
            learningRepository = fakeLearningRepository(learning),
            resolveDefaultCategoryIdUseCase = ResolveDefaultCategoryIdUseCase(fakeCategoryRepository(defaultCategories())),
            sanitizeMerchantUseCase = SanitizeMerchantUseCase()
        )

        data class Sample(val merchant: String, val expectedCategoryId: Long?)
        val samples = listOf(
            Sample("Orange Money *1234", 7L),
            Sample("Carrefour City", 3L),
            Sample("UBER *TRIP 8485", 4L),
            Sample("Netflix.com", 11L),
            Sample("Canal+ HD", 11L),
            Sample("Pharmacie Centrale Dakar", 6L),
            Sample("Boulangerie Chez Ali", null),
            Sample("Taxi local", null)
        )

        var predictedCount = 0
        var truePositive = 0
        val expectedPositiveCount = samples.count { it.expectedCategoryId != null }

        samples.forEach { sample ->
            val prediction = useCase(sample.merchant)?.categoryId
            if (prediction != null) {
                predictedCount++
            }
            if (sample.expectedCategoryId != null && prediction == sample.expectedCategoryId) {
                truePositive++
            }
        }

        val precision = if (predictedCount == 0) 0.0 else truePositive.toDouble() / predictedCount.toDouble()
        val recall = if (expectedPositiveCount == 0) 0.0 else truePositive.toDouble() / expectedPositiveCount.toDouble()
        val coverage = predictedCount.toDouble() / samples.size.toDouble()

        assertTrue("precision too low: $precision", precision >= 0.80)
        assertTrue("recall too low: $recall", recall >= 0.65)
        assertTrue("coverage too low: $coverage", coverage >= 0.60)
    }

    @Test
    fun `anomaly benchmark meets baseline precision recall`() {
        val categories = listOf(
            Category(id = 10L, name = "Salaire"),
            Category(id = 20L, name = "Shopping"),
            Category(id = 30L, name = "Courses"),
            Category(id = 40L, name = "Transport")
        )
        val useCase = GenerateInsightsUseCase(
            transactionRepository = fakeTransactionRepository(),
            categoryRepository = fakeCategoryRepository(categories),
            debtRepository = fakeDebtRepository()
        )

        data class Scenario(
            val transactions: List<Transaction>,
            val expected: Set<String>,
            val config: InsightConfig = InsightConfig(anomalySensitivity = AnomalySensitivity.BALANCED)
        )

        val now = Instant.now()
        val saturdayEpochMs = recentSaturdayAtStartOfDayEpochMillis()
        val lateNightEpochMs = recentLateNightEpochMillis()
        // Weekday >= 8 days ago: "now - 8 days" used to land on a weekend on Mondays/Sundays, which made the
        // lifestyle-only scenarios also (legitimately) trigger the weekend detector depending on the run date.
        val weekdayRecentMs = recentWeekdayNoonEpochMillis(minDaysAgo = 8)

        val scenarios = listOf(
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 300_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(saturdayEpochMs, 65_000L, TransactionType.EXPENSE, 20L, "mall")
                ),
                expected = setOf("weekend_impulse")
            ),
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 300_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(saturdayEpochMs, 20_000L, TransactionType.EXPENSE, 30L, "grocery")
                ),
                expected = emptySet()
            ),
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(6L * 24 * 3600).toEpochMilli(), 300_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(lateNightEpochMs, 45_000L, TransactionType.EXPENSE, 20L, "shopping")
                ),
                expected = setOf("late_night_spike")
            ),
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 250_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix"),
                    tx(now.minusSeconds(35L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix")
                ),
                expected = setOf("ghost_subscription")
            ),
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(5L * 24 * 3600).toEpochMilli(), 250_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix"),
                    tx(now.minusSeconds(35L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix"),
                    tx(now.minusSeconds(80L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix")
                ),
                expected = emptySet()
            ),
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 240_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(weekdayRecentMs, 120_000L, TransactionType.EXPENSE, 20L, "shopping"),
                    tx(now.minusSeconds(45L * 24 * 3600).toEpochMilli(), 200_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(now.minusSeconds(42L * 24 * 3600).toEpochMilli(), 70_000L, TransactionType.EXPENSE, 20L, "shopping")
                ),
                expected = setOf("lifestyle_inflation"),
                config = InsightConfig(discretionaryCategoryIds = setOf(20L))
            ),
            Scenario(
                transactions = listOf(
                    tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 230_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(weekdayRecentMs, 75_000L, TransactionType.EXPENSE, 20L, "shopping"),
                    tx(now.minusSeconds(45L * 24 * 3600).toEpochMilli(), 220_000L, TransactionType.INCOME, 10L, "salary"),
                    tx(now.minusSeconds(42L * 24 * 3600).toEpochMilli(), 72_000L, TransactionType.EXPENSE, 20L, "shopping")
                ),
                expected = emptySet(),
                config = InsightConfig(discretionaryCategoryIds = setOf(20L))
            )
        )

        val monitoredIds = setOf(
            "weekend_impulse",
            "late_night_spike",
            "ghost_subscription",
            "lifestyle_inflation"
        )

        var tp = 0
        var fp = 0
        var fn = 0

        scenarios.forEach { scenario ->
            val produced = useCase.invokeSync(
                transactions = scenario.transactions,
                categoriesById = categories.associateBy { it.id },
                config = scenario.config
            ).map { canonicalId(it.id) }.toSet()

            monitoredIds.forEach { id ->
                val expectedPositive = id in scenario.expected
                val predictedPositive = id in produced
                when {
                    expectedPositive && predictedPositive -> tp++
                    !expectedPositive && predictedPositive -> fp++
                    expectedPositive && !predictedPositive -> fn++
                }
            }
        }

        val precision = if ((tp + fp) == 0) 0.0 else tp.toDouble() / (tp + fp).toDouble()
        val recall = if ((tp + fn) == 0) 0.0 else tp.toDouble() / (tp + fn).toDouble()

        assertTrue("anomaly precision too low: $precision", precision >= 0.75)
        assertTrue("anomaly recall too low: $recall", recall >= 0.65)
    }

    @Test
    fun `module toggle benchmark disables optional detectors`() {
        val categories = listOf(
            Category(id = 10L, name = "Salaire"),
            Category(id = 20L, name = "Shopping")
        )
        val useCase = GenerateInsightsUseCase(
            transactionRepository = fakeTransactionRepository(),
            categoryRepository = fakeCategoryRepository(categories),
            debtRepository = fakeDebtRepository()
        )
        val now = Instant.now()
        val saturdayEpochMs = recentSaturdayAtStartOfDayEpochMillis()
        val txs = listOf(
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 240_000L, TransactionType.INCOME, 10L, "salary"),
            tx(now.minusSeconds(8L * 24 * 3600).toEpochMilli(), 120_000L, TransactionType.EXPENSE, 20L, "shopping"),
            tx(now.minusSeconds(45L * 24 * 3600).toEpochMilli(), 200_000L, TransactionType.INCOME, 10L, "salary"),
            tx(now.minusSeconds(42L * 24 * 3600).toEpochMilli(), 70_000L, TransactionType.EXPENSE, 20L, "shopping"),
            tx(saturdayEpochMs, 65_000L, TransactionType.EXPENSE, 20L, "mall"),
            tx(now.minusSeconds(35L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix"),
            tx(now.minusSeconds(10L * 24 * 3600).toEpochMilli(), 4_999L, TransactionType.EXPENSE, 20L, "netflix")
        )

        val enabled = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(discretionaryCategoryIds = setOf(20L))
        ).map { canonicalId(it.id) }.toSet()

        val disabled = useCase.invokeSync(
            transactions = txs,
            categoriesById = categories.associateBy { it.id },
            config = InsightConfig(
                discretionaryCategoryIds = setOf(20L),
                anomalyRulesEnabled = false,
                lifestyleInflationEnabled = false,
                ghostSubscriptionEnabled = false
            )
        ).map { canonicalId(it.id) }.toSet()

        assertTrue("expected baseline anomalies with modules enabled", "weekend_impulse" in enabled)
        assertTrue("expected baseline lifestyle signal with modules enabled", "lifestyle_inflation" in enabled)
        assertTrue("expected baseline ghost signal with modules enabled", "ghost_subscription" in enabled)

        assertFalse("weekend anomaly should be off", "weekend_impulse" in disabled)
        assertFalse("lifestyle inflation should be off", "lifestyle_inflation" in disabled)
        assertFalse("ghost subscription should be off", "ghost_subscription" in disabled)
    }

    /** Ghost subscriptions are emitted per pattern as "ghost_sub_<merchant>_<amount>". */
    private fun canonicalId(id: String): String = if (id.startsWith("ghost_sub_")) "ghost_subscription" else id

    private fun fakeLearningRepository(
        values: Map<String, List<MerchantCategoryLearning>>
    ): MerchantCategoryLearningRepository {
        return object : MerchantCategoryLearningRepository {
            override suspend fun getCandidatesForMerchant(normalizedMerchant: String): List<MerchantCategoryLearning> =
                values[normalizedMerchant] ?: emptyList()

            override suspend fun getRecentMerchantUsage(limit: Int): List<Pair<String, Int>> =
                values.entries
                    .map { entry -> entry.key to entry.value.sumOf { it.usageCount } }
                    .sortedByDescending { it.second }
                    .take(limit)

            override suspend fun recordSelection(normalizedMerchant: String, categoryId: Long, usedAt: Long) = Unit
        }
    }

    private fun fakeTransactionRepository(): TransactionRepository = object : TransactionRepository {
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

    private fun fakeCategoryRepository(categories: List<Category>): CategoryRepository =
        object : CategoryRepository {
            override fun getAllCategories(): Flow<List<Category>> = flowOf(categories)
            override suspend fun getCategoryById(id: Long): Category? = categories.firstOrNull { it.id == id }
            override suspend fun insertCategory(category: Category): Long = 0L
            override suspend fun deleteCategory(category: Category) = Unit
            override suspend fun deleteAll() = Unit
        }

    private fun defaultCategories(): List<Category> = listOf(
        Category(id = 1L, name = "Sans catégorie"),
        Category(id = 2L, name = "Autre"),
        Category(id = 3L, name = "Courses"),
        Category(id = 4L, name = "Transport"),
        Category(id = 6L, name = "Santé"),
        Category(id = 7L, name = "Transfert"),
        Category(id = 11L, name = "Abonnements")
    )

    private fun fakeDebtRepository(): DebtRepository = object : DebtRepository {
        override fun getAllDebts(): Flow<List<Debt>> = flowOf(emptyList())
        override fun getActiveDebts(): Flow<List<Debt>> = flowOf(emptyList())
        override suspend fun getDebtById(id: Long): Debt? = null
        override suspend fun insertDebt(debt: Debt): Long = 0L
        override suspend fun deleteDebt(debt: Debt) = Unit
        override suspend fun updateProgress(id: Long, remaining: Long, completed: Boolean) = Unit
        override suspend fun deleteAll() = Unit
    }

    private fun tx(
        occurredAt: Long,
        amountPositive: Long,
        type: TransactionType,
        categoryId: Long,
        merchantKey: String
    ): Transaction = Transaction(
        occurredAt = occurredAt,
        amountPositive = amountPositive,
        type = type,
        categoryId = categoryId,
        merchant = merchantKey.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
        normalizedMerchant = merchantKey
    )

    private fun recentSaturdayAtStartOfDayEpochMillis(): Long {
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val daysSinceSaturday = (today.dayOfWeek.value - DayOfWeek.SATURDAY.value + 7) % 7
        val saturday = today.minusDays(daysSinceSaturday.toLong())
        return saturday.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private fun recentWeekdayNoonEpochMillis(minDaysAgo: Long): Long {
        val zoneId = ZoneId.systemDefault()
        var date = LocalDate.now(zoneId).minusDays(minDaysAgo)
        while (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) date = date.minusDays(1)
        return date.atTime(12, 0).atZone(zoneId).toInstant().toEpochMilli()
    }

    private fun recentLateNightEpochMillis(): Long {
        val zoneId = ZoneId.systemDefault()
        val date = LocalDate.now(zoneId).minusDays(1)
        return date.atTime(2, 30).atZone(zoneId).toInstant().toEpochMilli()
    }
}
