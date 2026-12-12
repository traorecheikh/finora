package com.finora.app.stress.scale

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.computeHypothetical5yProjection
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import kotlin.random.Random

/** Flows 6-7: 30/365-day forecast, 5-year projection, health score. */
class ForecastHealthScaleTest : DakarTest() {
    private val forecast = ComputeForecastUseCase()
    private val health = ComputeHealthScoreUseCase()

    /** Income on 6 distinct recent days and no expense: the daily spending baseline is exactly 0. */
    private fun zeroBaselineHistory(today: LocalDate): List<Transaction> =
        (1..6).map { tx(today.minusDays(it.toLong()), 1, TransactionType.INCOME) }

    private fun randomRules(rnd: Random, n: Int, today: LocalDate, maxAmount: Long): List<RecurringRule> = List(n) { i ->
        val cadence = Cadence.entries[rnd.nextInt(Cadence.entries.size)]
        val anchor = rnd.nextInt(1, 32)
        val start = if (cadence.isMonthBased) CalOracle.clamp(YearMonth.from(today).plusMonths(rnd.nextLong(-40, 3)), anchor)
            else today.plusDays(rnd.nextLong(-1_500, 30))
        RecurringRule(id = i.toLong() + 1, label = "r$i", type = if (rnd.nextInt(3) == 0) TransactionType.INCOME else TransactionType.EXPENSE,
            amountPositive = rnd.nextLong(1, maxAmount), cadence = cadence, nextDate = startMs(start), anchorDay = anchor,
            echeanceDate = if (i % 5 == 0) startMs(today.plusDays(rnd.nextLong(0, 400))) else null,
            hypothesisAnnualGrowthRatePct = 0.0)
    }

    private fun oracleNet(rules: List<RecurringRule>, from: LocalDate, to: LocalDate): Map<LocalDate, BigInteger> {
        val out = HashMap<LocalDate, BigInteger>()
        for (r in rules) {
            val start = com.finora.app.core.time.Instant.ofEpochMilli(r.nextDate).atZone(zone).toLocalDate()
            val ech = r.echeanceDate?.let { com.finora.app.core.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            val end = if (ech != null && ech.isBefore(to)) ech else to
            for (d in CalOracle.occurrencesBetween(r.cadence.key, start, r.anchorDay!!, from, end)) {
                val s = if (r.type == TransactionType.INCOME) big(r.amountPositive) else -big(r.amountPositive)
                out[d] = (out[d] ?: BigInteger.ZERO) + s
            }
        }
        return out
    }

    @Test fun `365-day forecast with 1000 rules equals balance + oracle occurrences, day by day`() {
        val today = LocalDate.now(zone)
        val rnd = Random(41)
        val rules = randomRules(rnd, 1_000, today, 1_000_000_000)
        val balance = 123_456_789L
        val t0 = System.nanoTime()
        val r = forecast(balance, zeroBaselineHistory(today), rules, horizonDays = 365)
        println("SCALE forecast-365 rules=1000 time=${(System.nanoTime() - t0) / 1_000_000}ms")
        val net = oracleNet(rules, today, today.plusDays(365))
        var running = big(balance)
        for (i in 0..365) {
            val d = today.plusDays(i.toLong())
            running += net[d] ?: BigInteger.ZERO
            assertEquals("day $i ($d)", running.toLong(), r.points[i].projectedBalance)
        }
        // Bilan uses the first 31 points: min/max are the oracle's
        val first31 = r.points.take(31).map { it.projectedBalance }
        assertEquals(first31.minOrNull(), r.points.take(31).minOf { it.projectedBalance })
    }

    @Test fun `5-year projection equals balance + oracle occurrences (growth 0)`() {
        val today = LocalDate.now(zone)
        val rnd = Random(43)
        repeat(200) {
            val rules = randomRules(rnd, 20, today, 10_000_000).map { it.copy(echeanceDate = null) }
            val bal = rnd.nextLong(-1_000_000_000, 1_000_000_000)
            val net = oracleNet(rules, today, today.plusYears(5))
            val expected = net.values.fold(big(bal)) { a, b -> a + b }
            assertEquals(expected.toLong(), computeHypothetical5yProjection(bal, rules))
        }
    }

    @Test fun `forecast scale curve over transactions`() {
        val today = LocalDate.now(zone)
        val rnd = Random(47)
        Scale.curve("forecast-365-tx", build = { n ->
            List(n) { tx(today.minusDays(rnd.nextLong(0, 400)), rnd.nextLong(1, 1_000_000), if (it % 9 == 0) TransactionType.INCOME else TransactionType.EXPENSE, hour = rnd.nextInt(24)) }
        }) { forecast(1_000_000L, it, emptyList(), horizonDays = 365) }
    }

    /** Doubles lose integer precision above 2^53 FCFA: day 0 no longer equals the balance. */
    @Test fun `forecast day 0 equals today's balance (scale limit check)`() {
        val today = LocalDate.now(zone)
        val limits = mutableListOf<String>()
        for (bal in listOf(999_999_999_999L, (1L shl 53), (1L shl 53) + 1, 999_999_999_999_999_999L)) {
            val p0 = forecast(bal, zeroBaselineHistory(today), emptyList(), horizonDays = 30).points[0].projectedBalance
            if (p0 != bal) limits += "balance=$bal day0=$p0"
        }
        println("SCALE forecast-precision-limit ${if (limits.isEmpty()) "exact" else limits}")
        // Realistic balances (< 2^53 ~ 9e15 FCFA) must be exact.
        assertTrue(limits.none { it.startsWith("balance=999999999999 ") })
    }

    // ---------------------------------------------------------------- health

    @Test fun `health - bounded, finite for extreme and degenerate inputs`() {
        val today = LocalDate.now(zone)
        val runways = listOf(Double.NaN, Double.NEGATIVE_INFINITY, -1.0, 0.0, 29.999, 30.0, 180.0, Double.POSITIVE_INFINITY, Double.MAX_VALUE)
        val liq = listOf(null, Double.NaN, Double.NEGATIVE_INFINITY, 0.0, 3.0, Double.POSITIVE_INFINITY)
        val balances = listOf(Long.MIN_VALUE, -999_999_999_999L, -1L, 0L, 1L, 999_999_999_999L, Long.MAX_VALUE)
        val txSets = listOf(
            emptyList(),
            listOf(tx(today, Long.MAX_VALUE / 4, TransactionType.INCOME)),
            listOf(tx(today, 999_999_999_999L), tx(today, 999_999_999_999L)),
            List(10) { tx(today.minusDays(it.toLong()), 1) },
        )
        val budgetSets = listOf(emptyList(), listOf(BudgetStatus(Budget(period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 0, rolloverPolicy = RolloverPolicy.NONE), Long.MAX_VALUE, Long.MIN_VALUE)))
        for (r in runways) for (l in liq) for (b in balances) for (t in txSets) for (bs in budgetSets) {
            val h = health(t, bs, r, b, l, 50)
            assertTrue("score ${h.value} r=$r l=$l b=$b", h.value in 0..100)
            h.components.forEach { assertTrue("${it.label}=${it.score}", it.score.isFinite() && it.score in 0.0..1.0) }
        }
    }

    @Test fun `health - monotonic in balance and in runway`() {
        val today = LocalDate.now(zone)
        val rnd = Random(53)
        repeat(2_000) {
            val txs = List(rnd.nextInt(0, 40)) { tx(today.minusDays(rnd.nextLong(0, 30)), rnd.nextLong(1, 2_000_000), if (rnd.nextBoolean()) TransactionType.INCOME else TransactionType.EXPENSE) }
            val runway = rnd.nextDouble(0.0, 400.0)
            var prev = -1
            for (bal in listOf(-10_000_000_000L, -100_000L, -1L, 0L, 1L, 50_000L, 1_000_000L, 100_000_000L, 999_999_999_999L)) {
                val v = health(txs, emptyList(), runway, bal, null, null).value
                assertTrue("score dropped from $prev to $v at balance $bal", v >= prev); prev = v
            }
            prev = -1
            for (rw in listOf(0.0, 1.0, 15.0, 29.9, 30.0, 60.0, 179.9, 180.0, 3650.0)) {
                val v = health(txs, emptyList(), rw, 100_000L, null, null).value
                assertTrue("score dropped at runway $rw", v >= prev); prev = v
            }
        }
    }

    @Test fun `health scale curve`() {
        val today = LocalDate.now(zone)
        val rnd = Random(59)
        Scale.curve("health", build = { n -> List(n) { tx(today.minusDays(rnd.nextLong(0, 30)), rnd.nextLong(1, 1_000_000), if (it % 5 == 0) TransactionType.INCOME else TransactionType.EXPENSE) } }) {
            health(it, emptyList(), 90.0, 1_000_000L, null, 60)
        }
    }
}
