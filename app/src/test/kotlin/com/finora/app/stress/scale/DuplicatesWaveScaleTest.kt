package com.finora.app.stress.scale

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase
import com.finora.app.features.transactions.PossibleDuplicates
import com.finora.app.features.wave.WaveAmounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import kotlin.random.Random

/** Flow 8: duplicate detection ("Doublons possibles") and Wave booked amounts at scale. */
class DuplicatesWaveScaleTest : DakarTest() {
    private val detect = DetectDuplicatesUseCase()
    private val base = 1_780_000_000_000L // fixed instant, Dec 2026

    /** Realistic random ledger for timing: random amounts and 5 000 merchants. */
    private fun ledger(n: Int, spreadMs: Long, rnd: Random): List<Transaction> = List(n) { i ->
        val m = "marchand ${rnd.nextInt(5_000)}"
        Transaction(id = i + 1L, occurredAt = base + rnd.nextLong(0, spreadMs), amountPositive = rnd.nextLong(100, 1_000_000),
            type = TransactionType.EXPENSE, categoryId = 2, merchant = m, normalizedMerchant = m)
    }

    @Test fun `no false positive among distinct operations, true duplicates are all found`() {
        val rnd = Random(61)
        // 2 000 ops over 30 days, amounts on a x1.006 grid (pairwise > 0.5% apart, no 1% fee pattern) -> 0 pairs
        val ops = List(2_000) { i ->
            Transaction(id = i + 1L, occurredAt = base + rnd.nextLong(0, 30L * 86_400_000), amountPositive = (10_000.0 * Math.pow(1.006, i.toDouble())).toLong(),
                type = TransactionType.EXPENSE, categoryId = 2, merchant = "boutique", normalizedMerchant = "boutique")
        }
        assertEquals(0, PossibleDuplicates.find(ops, detect).size)
        // same amount, same merchant, but > 10 minutes apart: never AUTO
        val spaced = List(2_000) { i ->
            Transaction(id = i + 1L, occurredAt = base + i * 11 * 60_000L, amountPositive = 5_000, type = TransactionType.EXPENSE, categoryId = 2,
                merchant = "cafe", normalizedMerchant = "cafe")
        }
        assertEquals(0, PossibleDuplicates.find(spaced, detect).size)
        // inject 300 exact re-entries 1-9 minutes after an original: each one found once
        val dupes = ops.take(300).mapIndexed { k, t -> t.copy(id = 10_000L + k, occurredAt = t.occurredAt + 60_000L * (1 + k % 9)) }
        val pairs = PossibleDuplicates.find(ops + dupes, detect)
        val found = pairs.map { setOf(it.first.id, it.second.id) }.toSet()
        val expected = dupes.mapIndexed { k, d -> setOf(ops[k].id, d.id) }.toSet()
        assertEquals(expected, found)
    }

    @Test fun `scale curve - realistic 30-day lookback (spread over 30 days)`() {
        val rnd = Random(67)
        Scale.curve("duplicates-30days", sizes = listOf(1_000, 10_000, 100_000), stopAboveMs = 20_000,
            build = { n -> ledger(n, 30L * 86_400_000, rnd) }) { PossibleDuplicates.find(it, detect) }
    }

    @Test fun `scale curve - adversarial all on one day (window = everything)`() {
        val rnd = Random(71)
        Scale.curve("duplicates-oneday", sizes = listOf(1_000, 2_000, 4_000, 8_000, 16_000, 32_000), stopAboveMs = 10_000,
            build = { n -> ledger(n, 86_400_000, rnd) }) { PossibleDuplicates.find(it, detect) }
    }

    @Test fun `single duplicate check over 1M rows (add-transaction path)`() {
        val rnd = Random(73)
        Scale.curve("detect-one", build = { n -> ledger(n, 72L * 3_600_000, rnd) }) {
            detect(Transaction(occurredAt = base, amountPositive = 12_345, type = TransactionType.EXPENSE, categoryId = 2, normalizedMerchant = "m"), it)
        }
    }

    @Test fun `Wave booked amount conserves money for 1M suggestions`() {
        val rnd = Random(79)
        val t0 = System.nanoTime()
        repeat(1_000_000) { i ->
            val amount = when (i % 100) { 0 -> 1L; 1 -> 999_999_999_999L; else -> rnd.nextLong(1, 5_000_000) }
            val fee = when (i % 13) { 0 -> 0L; 1 -> -7L; 2 -> amount * 2; else -> amount / 100 }
            val exp = WaveAmounts.bookedAmount(TransactionType.EXPENSE, amount, fee)
            val inc = WaveAmounts.bookedAmount(TransactionType.INCOME, amount, fee)
            val f = big(fee).max(BigInteger.ZERO)
            assertEquals(big(amount) + f, big(exp))
            assertEquals((big(amount) - f).max(BigInteger.ZERO), big(inc))
        }
        println("SCALE wave-amounts n=1000000 time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }
}
