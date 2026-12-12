package com.finora.app.stress.db

import android.app.Application
import androidx.paging.PagingSource
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opérations list: TransactionDao.getPagedTransactions through Room's LimitOffsetPagingSource,
 * with the exact argument mapping of TransactionRepositoryImpl.getPagedTransactions
 * (query.trim(), amountDigits = query without non-digits).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class PagingSearchStressTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()

    @Before fun zone() = useDakar()

    private fun DbHarness.page(
        query: String = "",
        category: Long? = null,
        range: Pair<Long, Long>? = null,
        key: Int? = null,
        loadSize: Int = 50,
    ): PagingSource.LoadResult.Page<Int, Transaction> {
        // Same mapping as TransactionRepositoryImpl.getPagedTransactions.
        val amountDigits = query.replace(Regex("[^0-9]"), "")
        val source = txDao.getPagedTransactions(query.trim(), amountDigits, category, range?.first, range?.second)
        val params: PagingSource.LoadParams<Int> =
            if (key == null) PagingSource.LoadParams.Refresh(null, loadSize, false)
            else PagingSource.LoadParams.Append(key, loadSize, false)
        return runBlocking { source.load(params) } as PagingSource.LoadResult.Page<Int, Transaction>
    }

    @Test fun paging_10k() = scenario(10_000)
    @Test fun paging_100k() = scenario(100_000)
    @Test fun paging_1M() = scenario(1_000_000)

    private fun scenario(n: Int) {
        val rows = DataGen.transactions(n)
        val expectedOrder = rows.sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id }).map { it.id }
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(rows)

            val first = Metrics.time("Paging refresh (no filter) first 50", n) { h.page() }
            assertEquals(expectedOrder.take(50), first.data.map { it.id })

            // Scroll 20 pages: contiguous, no duplicate, stable tie order on equal timestamps.
            val seen = first.data.map { it.id }.toMutableList()
            var next = first.nextKey
            Metrics.time("Paging append x20 pages", n) {
                repeat(20) { val p = h.page(key = next); seen += p.data.map { it.id }; next = p.nextKey }
            }
            assertEquals(expectedOrder.take(seen.size), seen)

            // Deep page (user scrolled to the oldest rows / jump after restore).
            val deepKey = n - 50
            val deep = Metrics.time("Paging append at offset N-50", n) { h.page(key = deepKey) }
            assertEquals(expectedOrder.takeLast(50), deep.data.map { it.id })

            // Same-ms block (1% of rows share SAME_TS): order by id DESC inside it.
            val sameIds = rows.filter { it.occurredAt == DataGen.SAME_TS }.map { it.id }.sortedDescending()
            val sameRange = DataGen.SAME_TS to DataGen.SAME_TS + 1 // [start, end): exactly that millisecond
            val sameFirst = Metrics.time("Paging refresh (range = 1 ms)", n) { h.page(range = sameRange, loadSize = 200) }
            assertEquals(sameIds.take(200), sameFirst.data.map { it.id })

            // Filters: category + 1-month range, half-open [from, to) like the screen.
            val from = DataGen.SAME_TS - 15L * 86_400_000L; val to = DataGen.SAME_TS + 15L * 86_400_000L
            val catPage = Metrics.time("Paging refresh (category + 30d range)", n) { h.page(category = 3, range = from to to, loadSize = 100) }
            val expCat = rows.filter { it.categoryId == 3L && it.occurredAt in from until to }
                .sortedWith(compareByDescending<Transaction> { it.occurredAt }.thenByDescending { it.id }).map { it.id }
            assertEquals(expCat.take(100), catPage.data.map { it.id })

            // Searches (timings; correctness covered by the BUG tests below).
            for (q in listOf("café", "orange", "123", "électricité", "Santé")) {
                val p = Metrics.time("Paging refresh search '$q'", n) { h.page(query = q) }
                val total = p.data.size + p.itemsAfter
                StressLog.line("[stress-db]   search '$q' -> ${total} matches of $n")
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Regressions for bugs found by this suite (all fixed).
    // ---------------------------------------------------------------------------------------

    private fun tiny(vararg merchants: Pair<String, Long>): DbHarness {
        val h = DbHarness()
        h.insertCategories(DataGen.categories())
        h.bulkInsert(merchants.mapIndexed { i, (m, amount) ->
            Transaction(id = i + 1L, occurredAt = 1_700_000_000_000L + i, amountPositive = amount,
                type = TransactionType.EXPENSE, categoryId = 1L, merchant = m, normalizedMerchant = m.lowercase())
        })
        return h
    }

    /**
     * A search without any digit makes amountDigits "", so `CAST(amountPositive AS TEXT) LIKE '%%'`
     * is true for every row: searching "yango" lists every transaction.
     */
    @Test
    fun `fixed - text search without digits matches every transaction`() {
        tiny("Yango" to 2_500L, "Auchan" to 13_000L, "Café Touba" to 300L).use { h ->
            val hits = h.page(query = "yango").data.map { it.merchant }
            assertEquals(listOf("Yango"), hits)
        }
    }

    /**
     * Stock SQLite LOWER()/LIKE fold ASCII only. Passes under Robolectric's SQLite 3.44 (ICU folding);
     * not verified on a device build. Digits keep the amount clause from matching everything.
     */
    @Test
    fun search_folds_accented_capitals() {
        tiny("ÉCOLE 7" to 1_000L, "école 7" to 2_000L).use { h ->
            val hits = h.page(query = "école 7").data.mapNotNull { it.merchant }.sorted()
            assertEquals(listOf("école 7", "ÉCOLE 7").sorted(), hits)
        }
    }

    /**
     * TransactionsScreen passes the period as [start, tomorrow 00:00) (exclusive end), but
     * getPagedTransactions filters `occurredAt <= :endEpochMs`: a row at exactly the next day's
     * first millisecond (future-dated entries are allowed by the date picker) is listed in
     * "Ce mois" / "7 jours".
     */
    @Test
    fun `fixed - period filter end is inclusive although the screen passes an exclusive end`() {
        val today = com.finora.app.core.time.LocalDate.now(DAKAR)
        val start = today.minusDays(6).ms()
        val endExclusive = today.plusDays(1).ms()
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(listOf(
                Transaction(id = 1, occurredAt = endExclusive - 1, amountPositive = 1_000, type = TransactionType.EXPENSE, categoryId = 1),
                Transaction(id = 2, occurredAt = endExclusive, amountPositive = 2_000, type = TransactionType.EXPENSE, categoryId = 1),
            ))
            assertEquals(listOf(1L), h.page(range = start to endExclusive).data.map { it.id })
        }
    }

    /** Sanity: with digits that do match, the amount clause works as intended. */
    @Test
    fun search_by_amount_digits_finds_amount() {
        tiny("A" to 2_500L, "B" to 13_000L).use { h ->
            assertTrue(h.page(query = "13 000").data.all { it.amountPositive == 13_000L })
        }
    }
}
