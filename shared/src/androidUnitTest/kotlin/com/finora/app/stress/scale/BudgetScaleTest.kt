package com.finora.app.stress.scale

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import com.finora.app.features.budgets.BudgetPeriods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import com.finora.app.core.time.LocalDate
import kotlin.random.Random

/** Flow 2: budget periods, spent per period/category, carryover, percentages. */
class BudgetScaleTest : DakarTest() {

    @Test fun `windows - 30 years x payday 1-31, contiguous, contain the date, match oracle`() {
        var d = LocalDate.of(2000, 1, 1)
        val end = LocalDate.of(2030, 1, 1)
        var n = 0
        while (d.isBefore(end)) {
            for (payday in 1..31) {
                val w = BudgetPeriods.window(BudgetPeriod.MONTHLY, payday, d)
                val s = CalOracle.cycleStart(d, payday)
                assertEquals("payday=$payday $d", s, w.start)
                assertEquals("payday=$payday $d", CalOracle.nextPaydayAfter(d, payday), w.endExclusive)
                assertTrue(!d.isBefore(w.start) && d.isBefore(w.endExclusive))
                n++
            }
            val wk = BudgetPeriods.window(BudgetPeriod.WEEKLY, 1, d)
            assertEquals(CalOracle.mondayOf(d), wk.start)
            assertEquals(wk.start.plusDays(7), wk.endExclusive)
            d = d.plusDays(1)
        }
        println("SCALE budget-windows checks=$n")
    }

    @Test fun `1200 periods back - windows tile time with no gap or overlap (incl payday 29-31 in February)`() {
        for (payday in listOf(1, 15, 28, 29, 30, 31)) {
            for (period in BudgetPeriod.entries) {
                val today = LocalDate.of(2026, 2, 28)
                var prev = BudgetPeriods.window(period, payday, today, 0)
                for (back in 1..1200) {
                    val w = BudgetPeriods.window(period, payday, today, back)
                    assertEquals("$period payday=$payday back=$back", prev.start, w.endExclusive)
                    assertTrue(w.start.isBefore(w.endExclusive))
                    if (period == BudgetPeriod.MONTHLY) {
                        assertEquals(CalOracle.clamp(com.finora.app.core.time.YearMonth.from(w.start), payday), w.start)
                    }
                    prev = w
                }
            }
        }
    }

    @Test fun `1M expenses - spent per period and category equals oracle, carryover = limit - previous spent`() {
        val rnd = Random(3)
        val today = LocalDate.of(2026, 3, 1)
        val payday = 31
        val txs = List(1_000_000) { i ->
            val amount = if (i % 1000 == 0) 999_999_999_999L else rnd.nextLong(1, 500_000)
            tx(today.minusDays(rnd.nextLong(-10, 120)), amount, if (i % 7 == 0) TransactionType.INCOME else TransactionType.EXPENSE,
                cat = rnd.nextLong(1, 20), hour = rnd.nextInt(24), minute = rnd.nextInt(60))
        }
        val budgets = (1L..19L).map { c ->
            Budget(id = c, period = if (c % 2 == 0L) BudgetPeriod.WEEKLY else BudgetPeriod.MONTHLY, scope = BudgetScope.CATEGORY,
                categoryId = c, limitAmount = rnd.nextLong(0, 50_000_000), rolloverPolicy = if (c % 3 == 0L) RolloverPolicy.CARRYOVER else RolloverPolicy.NONE, createdAt = 0)
        } + Budget(id = 100, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 0, rolloverPolicy = RolloverPolicy.CARRYOVER, createdAt = 0)

        val t0 = System.nanoTime()
        val statuses = BudgetPeriods.statuses(budgets, txs, payday, today, zone)
        println("SCALE budget-statuses budgets=${budgets.size} n=1000000 time=${(System.nanoTime() - t0) / 1_000_000}ms")

        fun oracleSpent(b: Budget, start: LocalDate, endEx: LocalDate): BigInteger {
            val s = startMs(start); val e = startMs(endEx)
            var sum = BigInteger.ZERO
            for (x in txs) if (x.type == TransactionType.EXPENSE && x.occurredAt >= s && x.occurredAt < e &&
                (b.scope == BudgetScope.GLOBAL || x.categoryId == b.categoryId)) sum += big(x.amountPositive)
            return sum
        }
        for (st in statuses) {
            val b = st.budget
            val (cs, ce) = if (b.period == BudgetPeriod.WEEKLY) CalOracle.mondayOf(today).let { it to it.plusDays(7) }
                else CalOracle.cycleStart(today, payday).let { it to CalOracle.nextPaydayAfter(today, payday) }
            val (ps, pe) = if (b.period == BudgetPeriod.WEEKLY) cs.minusDays(7) to cs
                else CalOracle.cycleStart(cs.minusDays(1), payday) to cs
            val spent = oracleSpent(b, cs, ce)
            assertEquals("budget ${b.id}", spent.toLong(), st.spent)
            val expectedLimit = if (b.rolloverPolicy == RolloverPolicy.CARRYOVER) big(b.limitAmount) * BigInteger.TWO - oracleSpent(b, ps, pe) else big(b.limitAmount)
            assertEquals("effective limit ${b.id}", expectedLimit.toLong(), st.effectiveLimit)
            assertEquals(spent > expectedLimit, st.isOverBudget)
        }
    }

    @Test fun `limit 0 and negative carryover - percentages stay finite`() {
        val today = LocalDate.of(2026, 3, 1)
        for (limit in listOf(0L, 1L, 999_999_999_999L)) {
            val b = Budget(id = 1, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = limit, rolloverPolicy = RolloverPolicy.CARRYOVER)
            val st = BudgetPeriods.status(b, listOf(tx(today.minusMonths(1), 999_999_999_999L), tx(today, 1)), 1, today, zone)
            // Same formula as BudgetScreen.BudgetRow: guarded by effectiveLimit > 0.
            val fraction = if (st.effectiveLimit > 0L) (st.spent.toDouble() / st.effectiveLimit).toFloat() else 0f
            assertTrue(fraction.isFinite() && fraction >= 0f)
        }
    }

    /**
     * Home shows budgets via BudgetPeriods; the assistant reads ComputeSpendingCapacityUseCase.budgetStatuses.
     * For data with nothing dated after today they must agree on "spent".
     */
    @Test fun `capacity and BudgetPeriods agree on spent for past data`() {
        val rnd = Random(4)
        val cap = ComputeSpendingCapacityUseCase()
        repeat(2_000) {
            val today = LocalDate.of(2000, 1, 1).plusDays(rnd.nextLong(0, 365L * 30))
            val payday = rnd.nextInt(1, 32)
            val txs = List(50) { tx(today.minusDays(rnd.nextLong(0, 70)), rnd.nextLong(1, 100_000), cat = rnd.nextLong(1, 4), hour = rnd.nextInt(24)) }
            val budgets = listOf(
                Budget(id = 1, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 10, rolloverPolicy = RolloverPolicy.NONE),
                Budget(id = 2, period = BudgetPeriod.WEEKLY, scope = BudgetScope.CATEGORY, categoryId = 2, limitAmount = 10, rolloverPolicy = RolloverPolicy.NONE),
            )
            val a = cap(0, txs, budgets, emptyList(), payday, today).budgetStatuses.map { it.spent }
            val b = BudgetPeriods.statuses(budgets, txs, payday, today, zone).map { it.spent }
            assertEquals("today=$today payday=$payday", b, a)
        }
    }

    /** An expense entered for next month lands in this period's budget on the assistant screen. */
    @Test fun `fixed - capacity budget spent counts expenses dated after the current period`() {
        val today = LocalDate.of(2026, 12, 8)
        val budget = Budget(id = 1, period = BudgetPeriod.WEEKLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 10_000, rolloverPolicy = RolloverPolicy.NONE)
        val nextMonth: Transaction = tx(today.plusMonths(1), 50_000)
        val cap = ComputeSpendingCapacityUseCase()(0, listOf(nextMonth), listOf(budget), emptyList(), 25, today).budgetStatuses.single()
        val ref = BudgetPeriods.status(budget, listOf(nextMonth), 25, today, zone)
        assertEquals("BudgetPeriods (Home) says 0 spent this week", 0L, ref.spent)
        assertEquals("ComputeSpendingCapacity (assistant) spent this week", 0L, cap.spent)
    }
}
