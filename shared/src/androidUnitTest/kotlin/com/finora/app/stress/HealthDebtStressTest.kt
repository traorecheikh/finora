package com.finora.app.stress

import com.finora.app.core.compat.format

import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.BudgetStatus
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.SuggestDebtReimbursementUseCase
import com.finora.app.domain.usecase.health.ComputeHealthScoreUseCase
import com.finora.app.domain.usecase.health.ComputeSpendingCapacityUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlin.random.Random

class HealthDebtStressTest {
    private val health = ComputeHealthScoreUseCase()
    private val capacity = ComputeSpendingCapacityUseCase()
    private val debtMetrics = ComputeDebtMetricsUseCase()
    private val reimb = SuggestDebtReimbursementUseCase()
    private val today = T.today()

    // ---------------- health ----------------
    @Test fun `health - empty inputs give score in range`() {
        val h = health(emptyList(), emptyList(), 0.0, 0L, null, null)
        assertTrue(h.value in 0..100)
    }

    @Test fun `health - property random inputs score within 0-100 and components within 0-1`() {
        val rnd = Random(21)
        repeat(3_000) {
            val txs = (0 until rnd.nextInt(0, 50)).map { T.tx(today.minusDays(rnd.nextLong(0, 60)), rnd.nextLong(1, 10_000_000), if (rnd.nextBoolean()) TransactionType.INCOME else TransactionType.EXPENSE) }
            val budgets = (0 until rnd.nextInt(0, 5)).map {
                BudgetStatus(Budget(period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = rnd.nextLong(-10, 1_000_000), rolloverPolicy = RolloverPolicy.NONE), rnd.nextLong(0, 2_000_000))
            }
            val h = try { health(txs, budgets, rnd.nextDouble(-100.0, 1000.0), rnd.nextLong(-100_000_000, 100_000_000), null, rnd.nextInt(0, 100)) } catch (t: Throwable) { fail("threw $t"); return }
            assertTrue("score ${h.value}", h.value in 0..100)
            h.components.forEach { assertTrue("${it.label}=${it.score}", it.score in 0.0..1.0) }
        }
    }

    @Test fun `health - NaN liquidityRatio does not crash`() {
        val r = runCatching { health(emptyList(), emptyList(), 30.0, 10_000L, Double.NaN, null) }
        assertTrue("liquidityRatio=NaN -> ${r.exceptionOrNull()}", r.isSuccess)
    }

    @Test fun `health - NaN runwayDays does not award full runway points`() {
        val nan = health(emptyList(), emptyList(), Double.NaN, 10_000L, null, null)
        val zero = health(emptyList(), emptyList(), 0.0, 10_000L, null, null)
        assertTrue("NaN runway scored ${nan.value} vs 0-runway ${zero.value}", nan.value <= zero.value)
    }

    @Test fun `health - Long_MIN_VALUE balance is treated as deep debt`() {
        val deep = health(emptyList(), emptyList(), 0.0, -100_000_000L, null, null)
        val min = health(emptyList(), emptyList(), 0.0, Long.MIN_VALUE, null, null)
        assertTrue("MIN_VALUE score ${min.value} > deep-debt score ${deep.value}", min.value <= deep.value)
    }

    // ---------------- spending capacity ----------------
    private fun rule(amount: Long, cadence: Cadence, next: LocalDate, type: TransactionType = TransactionType.EXPENSE) =
        RecurringRule(id = 1, label = "r", type = type, amountPositive = amount, cadence = cadence, nextDate = T.ms(next, 0))

    @Test fun `capacity - stale daily expense rule still reserved until payday`() {
        val now = LocalDate.of(2026, 12, 7)
        val fresh = capacity(500_000L, emptyList(), emptyList(), listOf(rule(1_000, Cadence.DAILY, now.minusDays(30))), payday = 25, now = now)
        val stale = capacity(500_000L, emptyList(), emptyList(), listOf(rule(1_000, Cadence.DAILY, now.minusDays(200))), payday = 25, now = now)
        println("recurringUntilPayday fresh=${fresh.recurringUntilPayday} stale=${stale.recurringUntilPayday}")
        assertEquals("stale DAILY rule ignored", fresh.recurringUntilPayday, stale.recurringUntilPayday)
    }

    @Test fun `capacity - payday on the 31st is honoured`() {
        val now = LocalDate.of(2026, 12, 7)
        val m = capacity(100_000L, emptyList(), emptyList(), emptyList(), payday = 31, now = now)
        assertEquals("payday=31 mapped to ${m.nextPaydayDate}", LocalDate.of(2026, 12, 31), m.nextPaydayDate)
    }

    @Test fun `capacity - payday Feb 29 leap year and year boundary`() {
        for (now in listOf(LocalDate.of(2028, 2, 29), LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1))) {
            for (pd in listOf(-5, 0, 1, 28, 29, 30, 31, 1000)) {
                val m = capacity(100_000L, emptyList(), emptyList(), emptyList(), payday = pd, now = now)
                assertTrue(m.daysUntilPayday >= 1)
                assertTrue(m.dailySafeSpend >= 0)
            }
        }
    }

    @Test fun `capacity - property dailySafeSpend non-negative and liquidity finite`() {
        val rnd = Random(4)
        repeat(1_000) {
            val now = LocalDate.of(2026, 1, 1).plusDays(rnd.nextLong(0, 800))
            val txs = (0 until rnd.nextInt(0, 80)).map { T.tx(now.minusDays(rnd.nextLong(0, 45)), rnd.nextLong(1, 3_000_000), if (rnd.nextInt(5) == 0) TransactionType.INCOME else TransactionType.EXPENSE) }
            val m = capacity(rnd.nextLong(-5_000_000, 50_000_000), txs, emptyList(), emptyList(), rnd.nextInt(1, 32), now)
            assertTrue(m.dailySafeSpend >= 0)
            assertTrue(m.liquidityRatio.isFinite())
        }
    }

    @Test fun `capacity - scale 1M tx with 50 budgets under 1s`() {
        val rnd = Random(9)
        val now = today
        val txs = List(1_000_000) { T.tx(now.minusDays(rnd.nextLong(0, 365)), rnd.nextLong(100, 50_000), cat = rnd.nextLong(1, 50)) }
        val budgets = (1..50).map { Budget(period = BudgetPeriod.MONTHLY, scope = BudgetScope.CATEGORY, categoryId = it.toLong(), limitAmount = 100_000, rolloverPolicy = RolloverPolicy.NONE) }
        val (_, ms) = T.timed("capacity 1M x 50 budgets") { capacity(1_000_000L, txs, budgets, emptyList(), 25, now) }
        assertTrue("took ${ms}ms", ms < 1_000)
    }

    // ---------------- debt metrics ----------------
    private fun debt(original: Long, remaining: Long, rate: Double? = null) = Debt(id = 1, label = "d", counterparty = "Banque", direction = DebtDirection.I_OWE,
        originalAmount = original, remainingAmount = remaining, createdAt = 0, interestRatePercent = rate)

    @Test fun `debt - payment below monthly interest is never paid off`() {
        // 1 000 000 at 120%/yr -> 100 000 interest per month; paying 50 000/month never ends
        val m = debtMetrics(debt(1_000_000, 1_000_000, 120.0), rule(50_000, Cadence.MONTHLY, today.plusDays(5)), today)
        println("payments left=${m.totalPaymentsLeft} payoff=${m.estimatedPayoffDate}")
        assertNull("claims payoff on ${m.estimatedPayoffDate} after ${m.totalPaymentsLeft} payments although interest > payment", m.estimatedPayoffDate)
    }

    @Test fun `debt - 1000 percent interest`() {
        val m = debtMetrics(debt(500_000, 500_000, 1000.0), rule(20_000, Cadence.MONTHLY, today.plusDays(5)), today)
        assertNull("1000% interest, 20k/month: payoff ${m.estimatedPayoffDate} in ${m.totalPaymentsLeft} payments", m.estimatedPayoffDate)
    }

    @Test fun `debt - interest 0, negative, NaN, Infinity do not crash and progress within 0-1`() {
        for (rate in listOf(0.0, -50.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, null)) {
            for ((o, r) in listOf(0L to 0L, 100L to 200L, 100L to -50L, 1_000_000L to 1L)) {
                val m = debtMetrics(debt(o, r, rate), rule(10_000, Cadence.MONTHLY, today), today)
                assertTrue(m.progressFraction in 0f..1f)
                assertTrue(m.totalPaymentsLeft >= 0)
            }
        }
    }

    @Test fun `debt - zero amount installment rule`() {
        val m = debtMetrics(debt(100_000, 100_000), rule(0, Cadence.MONTHLY, today), today)
        assertEquals(0, m.totalPaymentsLeft)
    }

    @Test(timeout = 10_000) fun `debt - tiny installment on huge debt does not hang`() {
        // 2 000 000 000 FCFA, 1 FCFA per day -> ~2e9 iterations of LocalDate.plusDays in repeat()
        val m = debtMetrics(debt(2_000_000_000, 2_000_000_000), rule(1, Cadence.DAILY, today), today)
        println("payoff=${m.estimatedPayoffDate}")
    }

    @Test fun `debt - yearly 1 FCFA on 3bn debt does not throw DateTimeException`() {
        val r = runCatching { debtMetrics(debt(3_000_000_000, 3_000_000_000), rule(1, Cadence.YEARLY, today), today) }
        assertTrue("threw ${r.exceptionOrNull()}", r.isSuccess)
    }

    // ---------------- reimbursement suggestions ----------------
    @Test fun `reimbursement plans must cover the whole debt`() {
        val now = LocalDate.of(2026, 12, 7)
        val deadline = now.plusDays(45).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val plans = reimb(100_000L, deadline, 10_000L, now = now)
        val short = plans.filter { it.amountPerPeriod * it.totalPeriods < 100_000L }
            .map { "${it.cadence}: ${it.amountPerPeriod} x ${it.totalPeriods} = ${it.amountPerPeriod * it.totalPeriods}" }
        assertTrue("plans do not repay 100 000: $short", short.isEmpty())
    }

    @Test fun `reimbursement property - plan total covers debt for random deadlines`() {
        val now = LocalDate.of(2026, 12, 7)
        val rnd = Random(17)
        var bad = 0; var worst = 1.0; var example = ""
        repeat(5_000) {
            val amount = rnd.nextLong(1_000, 10_000_000)
            val days = rnd.nextLong(1, 800)
            val dl = now.plusDays(days).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            reimb(amount, dl, 5_000, now = now).forEach { p ->
                val cover = (p.amountPerPeriod * p.totalPeriods).toDouble() / amount
                if (cover < 0.999) { bad++; if (cover < worst) { worst = cover; example = "debt=$amount days=$days ${p.cadence} ${p.amountPerPeriod}x${p.totalPeriods}" } }
            }
        }
        assertTrue("$bad/15000 plans under-repay; worst coverage ${"%.1f".format(worst * 100)}% ($example)", bad == 0)
    }

    @Test fun `reimbursement for zero debt suggests zero payments`() {
        val plans = reimb(0L, null, 10_000L)
        assertTrue("0 debt -> ${plans.map { it.amountPerPeriod }}", plans.all { it.amountPerPeriod == 0L })
    }

    @Test fun `reimbursement with deadline in the past and extreme deadlines`() {
        for (dl in listOf(0L, -1L, Long.MAX_VALUE / 2, T.ms(today.minusYears(3)))) {
            reimb(1_000_000L, dl, 10_000L).forEach { assertTrue(it.amountPerPeriod >= 1) }
        }
    }
}
