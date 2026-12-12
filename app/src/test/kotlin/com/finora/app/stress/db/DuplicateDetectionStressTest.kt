package com.finora.app.stress.db

import com.finora.app.core.compat.currentTimeMillis

import android.app.Application
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase
import com.finora.app.features.transactions.PossibleDuplicates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * The real path of the "doublons" check (TransactionsViewModel / HomeViewModel):
 * observeTransactionsSince(now - 30 d).first() then PossibleDuplicates.find.
 * Planted pairs (same merchant and amount, 1-9 min apart) among noise that can never match
 * (random 12-letter merchants, log-uniform amounts).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class DuplicateDetectionStressTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()

    @Before fun zone() = useDakar()

    @Test fun duplicates_10k_in_window() = scenario(10_000)
    @Test fun duplicates_50k_in_window() = scenario(50_000)
    @Test fun duplicates_100k_in_window() = scenario(100_000)
    @Test fun duplicates_200k_in_window() = scenario(200_000)

    /** Realistic: 1M rows over 5 years, the check only loads the last 30 days. */
    @Test
    fun duplicates_1M_ledger_30d_lookback() {
        val rows = DataGen.transactions(1_000_000)
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(rows)
            val since = currentTimeMillis() - PossibleDuplicates.LOOKBACK_MS
            val recent = Metrics.timeWithPeak("SQL observeTransactionsSince(30d) on 1M ledger", 1_000_000) {
                runBlocking { h.txDao.observeTransactionsSince(since).first() }
            }
            assertEquals(rows.count { it.occurredAt >= since }, recent.size)
            val found = Metrics.time("PossibleDuplicates.find on ${recent.size} recent rows", 1_000_000) {
                PossibleDuplicates.find(recent, DetectDuplicatesUseCase())
            }
            StressLog.line("[stress-db]   1M ledger: ${recent.size} rows in 30 d, ${found.size} pairs flagged")
        }
    }

    private fun scenario(n: Int) {
        val now = currentTimeMillis()
        val windowStart = now - PossibleDuplicates.LOOKBACK_MS + 3_600_000L // keep every row inside the lookback
        val span = now - windowStart - 3_600_000L
        val rnd = Random(11)
        val letters = "abcdefghijklmnopqrstuvwxyz"
        val pairs = n / 1000 // 0.1% planted pairs
        val rows = ArrayList<Transaction>(n + pairs)
        val expected = HashSet<Pair<Long, Long>>()
        var id = 1L
        // Noise: log-uniform amounts (1e3..1e12) and random 12-letter merchants: never a duplicate.
        for (i in 0 until n) {
            val at = windowStart + span * i / n
            val merchant = (1..12).map { letters[rnd.nextInt(26)] }.joinToString("")
            rows += Transaction(id = id++, occurredAt = at, amountPositive = (1_000.0 * Math.pow(10.0, 9.0 * rnd.nextDouble())).toLong(),
                type = if (rnd.nextBoolean()) TransactionType.EXPENSE else TransactionType.INCOME, categoryId = 1L + rnd.nextInt(20),
                merchant = merchant, normalizedMerchant = merchant)
        }
        for (p in 0 until pairs) {
            val at = windowStart + span * p / pairs + 7
            val amount = 3_000_000_000L + p * 100_000_000L
            val a = Transaction(id = id++, occurredAt = at, amountPositive = amount, type = TransactionType.EXPENSE, categoryId = 3,
                merchant = "Dup $p", normalizedMerchant = "dup $p")
            val b = a.copy(id = id++, occurredAt = at + 60_000L * (1 + p % 9))
            rows += a; rows += b
            expected += a.id to b.id
        }
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(rows)
            val detect = DetectDuplicatesUseCase()
            val recent = Metrics.timeWithPeak("SQL observeTransactionsSince(30d).first()", n) {
                runBlocking { h.txDao.observeTransactionsSince(now - PossibleDuplicates.LOOKBACK_MS).first() }
            }
            assertEquals(rows.size, recent.size)
            val found = Metrics.timeWithPeak("PossibleDuplicates.find (30d window)", n) { PossibleDuplicates.find(recent, detect) }
            assertEquals(expected, found.map { it.first.id to it.second.id }.toSet())
        }
    }
}
