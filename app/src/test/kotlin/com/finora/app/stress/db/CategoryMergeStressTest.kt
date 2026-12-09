package com.finora.app.stress.db

import android.app.Application
import com.finora.app.data.repository.CategoryRepositoryImpl
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.MerchantCategoryLearning
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger

/** CategoryRepositoryImpl.removeCategory (merge / delete) and restoreCategory (undo) on large ledgers. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CategoryMergeStressTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()

    @Before fun zone() = useDakar()

    @Test fun merge_and_undo_10k() = scenario(10_000, merge = true)
    @Test fun merge_and_undo_100k() = scenario(100_000, merge = true)
    @Test fun merge_and_undo_1M() = scenario(1_000_000, merge = true)
    @Test fun delete_and_undo_1M() = scenario(1_000_000, merge = false)
    /** Whole ledger in one category: the undo payload holds every transaction id. */
    @Test fun merge_and_undo_1M_all_in_one_category() = scenario(1_000_000, merge = true, allInSource = true)

    private fun scenario(n: Int, merge: Boolean, allInSource: Boolean = false) {
        val source = 5L
        val target = 6L
        val rows = DataGen.transactions(n).let { r -> if (allInSource) r.map { it.copy(categoryId = source) } else r }
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(rows)
            val db = h.db
            runBlocking {
                repeat(1_200) { i ->
                    db.recurringRuleDao().insertRule(RecurringRule(label = "r$i", type = TransactionType.EXPENSE, amountPositive = 1_000L,
                        cadence = Cadence.MONTHLY, nextDate = 1_800_000_000_000L, categoryId = if (i % 2 == 0) source else 7L))
                }
                repeat(1_200) { i ->
                    db.debtDao().insertDebt(Debt(label = "d$i", counterparty = "c", direction = DebtDirection.I_OWE,
                        originalAmount = 10_000, remainingAmount = 10_000, createdAt = 0, categoryId = if (i % 2 == 0) source else 7L))
                }
                db.budgetDao().insertBudget(Budget(period = BudgetPeriod.MONTHLY, scope = BudgetScope.CATEGORY, categoryId = source, limitAmount = 1, rolloverPolicy = RolloverPolicy.NONE, createdAt = 1))
                db.budgetDao().insertBudget(Budget(period = BudgetPeriod.WEEKLY, scope = BudgetScope.CATEGORY, categoryId = source, limitAmount = 2, rolloverPolicy = RolloverPolicy.NONE, createdAt = 1))
                db.budgetDao().insertBudget(Budget(period = BudgetPeriod.MONTHLY, scope = BudgetScope.CATEGORY, categoryId = target, limitAmount = 3, rolloverPolicy = RolloverPolicy.NONE, createdAt = 1))
                db.merchantCategoryLearningDao().upsertLearning(
                    (0 until 800).map { MerchantCategoryLearning("m$it", source, usageCount = 2, lastUsedAt = 10) } +
                        (0 until 400).map { MerchantCategoryLearning("m$it", target, usageCount = 3, lastUsedAt = 20) }
                )
            }
            val repo = CategoryRepositoryImpl(db.categoryDao(), db, db.transactionDao(), db.recurringRuleDao(), db.debtDao(), db.budgetDao(), db.merchantCategoryLearningDao())
            val before = h.tableHashes()
            val budgetsBefore = sorted(h, "budgets")
            val perCatBefore = perCategory(h)
            val oracle = rows.groupBy { it.categoryId }.mapValues { (_, l) -> Oracle.balance(l) to l.size }

            val removal = Metrics.timeWithPeak("removeCategory(${if (merge) "merge" else "delete"}) 1 cat", n) {
                runBlocking { repo.removeCategory(source, target, merge) }
            }
            assertNotNull(removal)
            val after = perCategory(h)
            val srcBal = oracle[source]?.first ?: BigInteger.ZERO
            val srcCnt = oracle[source]?.second ?: 0
            assertEquals(0, after[source]?.second ?: 0)
            assertEquals((oracle[target]?.first ?: BigInteger.ZERO) + srcBal, after[target]?.first ?: BigInteger.ZERO)
            assertEquals((oracle[target]?.second ?: 0) + srcCnt, after[target]?.second ?: 0)
            assertEquals(n, after.values.sumOf { it.second })
            assertEquals(Oracle.balance(rows), BigInteger.valueOf(runBlocking { db.transactionDao().getCurrentBalance() }))

            Metrics.timeWithPeak("restoreCategory (undo)", n) { runBlocking { repo.restoreCategory(removal!!) } }
            assertEquals(perCatBefore, perCategory(h))
            val restored = h.tableHashes()
            // Row-identical for every table that keeps rowid order on reinsert.
            for (t in listOf("transactions", "recurring_rules", "debts", "categories")) assertEquals(t, before[t], restored[t])
            assertEquals(budgetsBefore, sorted(h, "budgets"))
            assertEquals(sortedLearningBefore(merge), sorted(h, "merchant_category_learning"))
        }
    }

    private fun perCategory(h: DbHarness): Map<Long, Pair<BigInteger, Int>> {
        val out = HashMap<Long, Pair<BigInteger, Int>>()
        h.db.openHelper.readableDatabase.query(
            "SELECT categoryId, SUM(CASE WHEN type='INCOME' THEN amountPositive ELSE -amountPositive END), COUNT(*) FROM transactions GROUP BY categoryId"
        ).use { c -> while (c.moveToNext()) out[c.getLong(0)] = BigInteger.valueOf(c.getLong(1)) to c.getInt(2) }
        return out
    }

    private fun sorted(h: DbHarness, table: String): List<String> {
        val out = mutableListOf<String>()
        h.db.openHelper.readableDatabase.query("SELECT * FROM `$table`").use { c ->
            while (c.moveToNext()) out += (0 until c.columnCount).joinToString("|") { c.getString(it) ?: "null" }
        }
        return out.sorted()
    }

    @Suppress("UNUSED_PARAMETER")
    private fun sortedLearningBefore(merge: Boolean): List<String> =
        ((0 until 800).map { "m$it|5|2|10" } + (0 until 400).map { "m$it|6|3|20" }).sorted()
}
