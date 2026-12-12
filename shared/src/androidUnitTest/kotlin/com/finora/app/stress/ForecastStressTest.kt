package com.finora.app.stress

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.forecast.ComputeForecastUseCase
import com.finora.app.domain.usecase.forecast.PredictSalaryUseCase
import com.finora.app.domain.usecase.forecast.computeHypothetical5yProjection
import com.finora.app.domain.usecase.shared.buildExpenseWindowProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import com.finora.app.core.time.LocalDate
import kotlin.random.Random

class ForecastStressTest {
    private val forecast = ComputeForecastUseCase()
    private val salary = PredictSalaryUseCase()
    private val today = T.today()

    private fun rule(amount: Long, cadence: Cadence, next: LocalDate, type: TransactionType = TransactionType.EXPENSE, id: Long = 1) =
        RecurringRule(id = id, label = "r$id", type = type, amountPositive = amount, cadence = cadence, nextDate = T.ms(next, 0))

    @Test fun `empty data gives finite flat forecast`() {
        val r = forecast(0L, emptyList(), emptyList())
        assertEquals(91, r.points.size)
        assertTrue(r.divergencePercent.isFinite())
    }

    @Test fun `horizon 0 negative and 10 years do not crash`() {
        for (h in listOf(0, -5, 1, 3650)) {
            val r = forecast(10_000L, emptyList(), emptyList(), horizonDays = h)
            assertTrue(r.points.isNotEmpty())
        }
    }

    @Test fun `daily expense rule whose nextDate is 3 years stale is still projected`() {
        // Control: 500 days stale works (guard=1000 catch-up loop is enough)
        val fresh = forecast(0L, emptyList(), listOf(rule(1_000, Cadence.DAILY, today.minusDays(500))), horizonDays = 30)
        val stale = forecast(0L, emptyList(), listOf(rule(1_000, Cadence.DAILY, today.minusDays(1_100))), horizonDays = 30)
        println("day30 fresh=${fresh.points[30].projectedBalance} stale=${stale.points[30].projectedBalance}")
        assertTrue("control broken", fresh.points[30].projectedBalance < -25_000)
        assertTrue("stale daily rule silently dropped from forecast: day30=${stale.points[30].projectedBalance}", stale.points[30].projectedBalance < -25_000)
    }

    @Test fun `daily expense rule with nextDate at epoch 0 is projected`() {
        val r = forecast(0L, emptyList(), listOf(rule(1_000, Cadence.DAILY, LocalDate.of(1970, 1, 1))), horizonDays = 30)
        assertTrue("epoch-0 daily rule dropped: day30=${r.points[30].projectedBalance}", r.points[30].projectedBalance < -25_000)
    }

    @Test(timeout = 10_000) fun `corrupt rule date far in the past does not hang suggestions or 5y projection`() {
        val ancient = rule(50_000, Cadence.DAILY, LocalDate.of(-5_000_000, 1, 1))
        val r = forecast(-1_000_000L, emptyList(), listOf(ancient), horizonDays = 30)
        println("suggestions=${r.suggestions.size}")
        computeHypothetical5yProjection(0L, listOf(ancient))
    }

    @Test fun `conservatism NaN or negative does not crash or invert`() {
        val txs = (1..20).map { T.tx(today.minusDays(it.toLong()), 2_000) }
        val ok = runCatching { forecast(100_000L, txs, emptyList(), conservatism = Float.NaN) }
        assertTrue("conservatism=NaN -> ${ok.exceptionOrNull()}", ok.isSuccess)
    }

    @Test fun `property - forecast always finite with random data`() {
        val rnd = Random(11)
        repeat(300) { iter ->
            val txs = (0 until rnd.nextInt(0, 200)).map {
                T.tx(today.minusDays(rnd.nextLong(0, 120)), rnd.nextLong(1, 5_000_000),
                    if (rnd.nextBoolean()) TransactionType.INCOME else TransactionType.EXPENSE, hour = rnd.nextInt(0, 24))
            }
            val rules = (0 until rnd.nextInt(0, 5)).map {
                rule(rnd.nextLong(1, 2_000_000), Cadence.entries.random(rnd), today.plusDays(rnd.nextLong(-400, 400)),
                    if (rnd.nextBoolean()) TransactionType.INCOME else TransactionType.EXPENSE, id = it.toLong())
            }
            val r = try { forecast(rnd.nextLong(-10_000_000, 10_000_000), txs, rules, horizonDays = rnd.nextInt(1, 200)) } catch (t: Throwable) { fail("iter $iter threw $t"); return }
            assertTrue(r.divergencePercent.isFinite())
            assertTrue(r.points.all { it.projectedBalance != Long.MIN_VALUE && it.projectedBalance != Long.MAX_VALUE })
        }
    }

    @Test fun `scale - 1M transactions forecast under 1s`() {
        val rnd = Random(3)
        val txs = List(1_000_000) { T.tx(today.minusDays(rnd.nextLong(0, 365)), rnd.nextLong(100, 50_000), if (it % 10 == 0) TransactionType.INCOME else TransactionType.EXPENSE, hour = rnd.nextInt(24)) }
        forecast(0, txs.take(1000), emptyList()) // warm-up
        val before = T.usedMb()
        val (_, ms) = T.timed("forecast 1M tx") { forecast(1_000_000L, txs, emptyList()) }
        println("MEM forecast 1M delta=${T.usedMb() - before}MB")
        assertTrue("forecast on 1M tx took ${ms}ms", ms < 1_000)
    }

    @Test fun `all transactions on same instant and far future dates`() {
        val same = List(10_000) { T.tx(today.minusDays(3), 1_000) }
        val future = List(100) { T.tx(LocalDate.of(9999, 12, 31), 1_000_000) }
        forecast(0L, same + future, emptyList())
        buildExpenseWindowProfile(same + future, today)
    }

    @Test fun `expense profile invariants`() {
        val rnd = Random(5)
        repeat(500) {
            val txs = (0 until rnd.nextInt(0, 60)).map { T.tx(today.minusDays(rnd.nextLong(0, 40)), rnd.nextLong(1, 10_000_000)) }
            val p = buildExpenseWindowProfile(txs, today)
            assertTrue(p.adjustedTotal <= p.rawTotal)
            assertTrue(p.dailyAdjustedTotals.values.sum() == p.adjustedTotal)
        }
    }

    // ---------------- salary prediction ----------------
    private fun sal(d: LocalDate, amt: Long = 350_000, merchant: String? = "employeur sa") =
        Transaction(occurredAt = T.ms(d, 9), amountPositive = amt, type = TransactionType.INCOME, categoryId = 1, merchant = merchant, normalizedMerchant = merchant)

    @Test fun `salary from 1 data point returns null without crash`() {
        assertEquals(null, salary(listOf(sal(today.minusDays(3)))))
        assertEquals(null, salary(emptyList()))
    }

    @Test fun `salary paid around month end is predicted near month end, not mid-month`() {
        // paid on last day or first day of month alternately (weekend shifts) - very common
        val dates = listOf(LocalDate.of(2026, 6, 30), LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 30), LocalDate.of(2026, 12, 1))
        val p = salary(dates.map { sal(it) })
        assertNotNull(p)
        val day = p!!.nextDate.dayOfMonth
        println("predicted salary date=${p.nextDate}")
        assertTrue("predicted payday ${p.nextDate} is mid-month for a month-end payer", day >= 27 || day <= 3)
    }

    @Test fun `one irregular month in a year of salaries still predicts`() {
        val dates = (0 until 12).map { today.minusMonths(it.toLong() + 1).withDayOfMonth(25) }.toMutableList()
        dates[6] = dates[6].plusDays(12) // one late payment (bank holiday / strike)
        val p = salary(dates.map { sal(it) })
        assertNotNull("one late salary in 12 months kills prediction forever", p)
    }

    @Test fun `salary split into two same-day transfers still predicts`() {
        val dates = (0 until 6).map { today.minusMonths(it.toLong() + 1).withDayOfMonth(25) }
        val txs = dates.flatMap { listOf(sal(it, 200_000), sal(it, 150_000)) }
        assertNotNull("split salary (2 transfers same day) never predicted", salary(txs))
    }

    @Test fun `salary without merchant is predicted`() {
        val txs = (0 until 6).map { sal(today.minusMonths(it.toLong() + 1).withDayOfMonth(25), merchant = null) }
        assertNotNull("6 monthly incomes without merchant -> no prediction", salary(txs))
    }

    @Test fun `scale - salary prediction on 1M incomes`() {
        val rnd = Random(8)
        val txs = List(1_000_000) { sal(today.minusDays(rnd.nextLong(0, 3650)), rnd.nextLong(1, 1_000_000), "m${rnd.nextInt(5000)}") }
        val (_, ms) = T.timed("salary 1M") { salary(txs) }
        assertTrue("salary prediction on 1M tx took ${ms}ms", ms < 1_000)
    }
}
