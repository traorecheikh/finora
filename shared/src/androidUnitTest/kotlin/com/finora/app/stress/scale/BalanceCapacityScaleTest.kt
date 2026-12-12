package com.finora.app.stress.scale

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ChronoUnit
import kotlin.random.Random

/**
 * Flow 1: balance and "Disponible aujourd'hui" (ComputeSpendingCapacityUseCase, used by Home and the
 * assistant). Oracle: BigInteger sums and java.time calendar arithmetic written independently.
 */
class BalanceCapacityScaleTest : DakarTest() {
    private val capacity = ComputeSpendingCapacityUseCase()
    private val today: LocalDate = LocalDate.of(2026, 12, 8)

    private fun randomTx(rnd: Random, n: Int, now: LocalDate, adversarial: Boolean): List<Transaction> = List(n) { i ->
        val amount = when {
            adversarial && i % 97 == 0 -> 999_999_999_999L
            adversarial && i % 89 == 0 -> 1L
            else -> rnd.nextLong(1, 2_000_000)
        }
        val back = if (adversarial && i % 3 == 0) 0L else rnd.nextLong(0, 400)
        tx(now.minusDays(back), amount, if (rnd.nextInt(5) == 0) TransactionType.INCOME else TransactionType.EXPENSE,
            cat = rnd.nextLong(1, 30), hour = rnd.nextInt(24), minute = rnd.nextInt(60))
    }

    private data class Oracle(val balance: BigInteger, val today: BigInteger, val sincePayday: BigInteger, val sinceWeek: BigInteger)

    private fun oracle(txs: List<Transaction>, now: LocalDate, payday: Int): Oracle {
        val cycle = startMs(CalOracle.cycleStart(now, payday))
        val week = startMs(CalOracle.mondayOf(now))
        val day0 = startMs(now); val day1 = startMs(now.plusDays(1))
        var bal = BigInteger.ZERO; var t = BigInteger.ZERO; var p = BigInteger.ZERO; var w = BigInteger.ZERO
        for (x in txs) {
            val a = big(x.amountPositive)
            if (x.type == TransactionType.INCOME) { bal += a; continue }
            bal -= a
            if (x.occurredAt in day0 until day1) t += a
            if (x.occurredAt >= cycle) p += a
            if (x.occurredAt >= week) w += a
        }
        return Oracle(bal, t, p, w)
    }

    @Test fun `1M tx - expense sums, payday and daily allowance match the oracle exactly`() {
        val rnd = Random(1)
        for (adversarial in listOf(false, true)) {
            val txs = randomTx(rnd, 1_000_000, today, adversarial)
            val payday = 25
            val o = oracle(txs, today, payday)
            assertTrue("balance fits in Long", o.balance.bitLength() < 63)
            val balance = o.balance.toLong()
            val budgets = listOf(
                Budget(id = 1, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 1, rolloverPolicy = RolloverPolicy.NONE),
                Budget(id = 2, period = BudgetPeriod.WEEKLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 1, rolloverPolicy = RolloverPolicy.NONE),
            )
            val (m, ms) = timed { capacity(balance, txs, budgets, emptyList(), payday, today) }
            println("SCALE capacity adversarial=$adversarial n=1000000 time=${ms}ms")
            assertEquals("todayExpense", o.today.toLong(), m.todayExpense)
            assertEquals("monthly global spent", o.sincePayday.toLong(), m.budgetStatuses[0].spent)
            assertEquals("weekly global spent", o.sinceWeek.toLong(), m.budgetStatuses[1].spent)
            val days = ChronoUnit.DAYS.between(today, CalOracle.nextPaydayAfter(today, payday))
            assertEquals(days, m.daysUntilPayday)
            val raw = BigInteger.valueOf(balance).divide(BigInteger.valueOf(days)).max(BigInteger.ZERO)
            assertEquals("dailySafeSpendRaw", raw.toLong(), m.dailySafeSpendRaw)
            assertTrue(m.dailySafeSpend >= 0 && m.dailySafeSpend <= m.dailySafeSpendRaw)
            assertTrue(m.liquidityRatio.isFinite())
        }
    }

    @Test fun `every day of 30 years x every payday 1-31 - payday window and divisor are right`() {
        // 10 958 days x 31 paydays = 339 698 evaluations; no transactions: pure calendar check.
        var d = LocalDate.of(2000, 1, 1)
        val end = LocalDate.of(2030, 1, 1)
        var checks = 0
        val t0 = System.nanoTime()
        while (d.isBefore(end)) {
            for (payday in 1..31) {
                val m = capacity(1_000_000L, emptyList(), emptyList(), emptyList(), payday, d)
                val next = CalOracle.nextPaydayAfter(d, payday)
                assertEquals("payday=$payday on $d", next, m.nextPaydayDate)
                val days = ChronoUnit.DAYS.between(d, next)
                assertEquals("days payday=$payday on $d", days, m.daysUntilPayday)
                assertTrue(days in 1..31)
                assertEquals(1_000_000L / days, m.dailySafeSpendRaw)
                checks++
            }
            d = d.plusDays(1)
        }
        println("SCALE capacity-calendar checks=$checks time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }

    @Test fun `recurring reserved until payday equals oracle for every cadence and anchor`() {
        val rnd = Random(7)
        repeat(20_000) {
            val now = LocalDate.of(2000, 1, 1).plusDays(rnd.nextLong(0, 365L * 30))
            val payday = rnd.nextInt(1, 32)
            val cadence = Cadence.entries[rnd.nextInt(Cadence.entries.size)]
            val anchor = rnd.nextInt(1, 32)
            // start on an anchor-consistent date, possibly far in the past (stale nextDate)
            val startYm = com.finora.app.core.time.YearMonth.from(now).minusMonths(rnd.nextLong(-2, 60))
            val start = if (cadence.isMonthBased) CalOracle.clamp(startYm, anchor) else now.plusDays(rnd.nextLong(-2_000, 40))
            val amount = rnd.nextLong(1, 1_000_000_000)
            val rule = RecurringRule(id = 1, label = "r", type = TransactionType.EXPENSE, amountPositive = amount, cadence = cadence,
                nextDate = startMs(start), anchorDay = anchor)
            val m = capacity(0L, emptyList(), emptyList(), listOf(rule), payday, now)
            val next = CalOracle.nextPaydayAfter(now, payday)
            val n = CalOracle.occurrencesBetween(cadence.key, start, anchor, now, next).size
            assertEquals("cadence=$cadence anchor=$anchor start=$start now=$now payday=$payday", amount * n, m.recurringUntilPayday)
        }
    }

    @Test fun `extremes - no overflow, no NaN, never negative`() {
        val big = 999_999_999_999L
        for (bal in listOf(Long.MIN_VALUE, -big, -1L, 0L, 1L, big, Long.MAX_VALUE / 2, Long.MAX_VALUE)) {
            for (payday in listOf(1, 28, 29, 30, 31, -5, 99)) {
                for (now in listOf(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28), LocalDate.of(2026, 1, 31), LocalDate.of(2026, 12, 31))) {
                    val txs = listOf(tx(now, big), tx(now.minusDays(1), big, TransactionType.INCOME))
                    val m = capacity(bal, txs, emptyList(), emptyList(), payday, now)
                    assertTrue(m.dailySafeSpend >= 0 && m.dailySafeSpendRaw >= 0)
                    assertTrue(m.daysUntilPayday in 1..31)
                    assertTrue(m.liquidityRatio.isFinite())
                }
            }
        }
    }

    // ------------------------------------------------------------------ bugs

    /**
     * Last day before payday, no fixed expenses: everything left can be spent today. The balance
     * already includes today's 10 000 expense, yet it is subtracted a second time.
     */
    @Test fun `fixed - Disponible aujourd'hui subtracts today's expenses twice`() {
        val now = LocalDate.of(2026, 12, 24) // payday 25 -> 1 day left
        val startOfDayBalance = 100_000L
        val spentToday = 10_000L
        val txs = listOf(tx(now, spentToday))
        val m = capacity(startOfDayBalance - spentToday, txs, emptyList(), emptyList(), payday = 25, now = now)
        assertEquals(1L, m.daysUntilPayday)
        // Oracle: allowance for today = (start-of-day balance) / 1 day, minus what was already spent today.
        assertEquals("available today", 90_000L, m.dailySafeSpend)
    }

    /**
     * An expense dated next week (the date picker allows future dates; the balance SUM already
     * includes it) is counted as spent *today* and removed from today's allowance.
     */
    @Test fun `fixed - future-dated expense is counted as spent today`() {
        val now = LocalDate.of(2026, 12, 8)
        val rentNextWeek = tx(now.plusDays(7), 50_000)
        val m = capacity(100_000L, listOf(rentNextWeek), emptyList(), emptyList(), payday = 25, now = now)
        assertEquals("todayExpense must only count today's expenses", 0L, m.todayExpense)
    }

    private inline fun <R> timed(block: () -> R): Pair<R, Long> {
        val t0 = System.nanoTime(); val r = block(); return r to (System.nanoTime() - t0) / 1_000_000
    }
}
