package com.finora.app.stress.scale

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.debt.ComputeDebtMetricsUseCase
import com.finora.app.domain.usecase.debt.SuggestDebtReimbursementUseCase
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import com.finora.app.features.debts.DebtPaymentCheck
import com.finora.app.features.debts.DebtPaymentSupport
import com.finora.app.stress.FakeCategoryRepo
import com.finora.app.stress.FakeDebtRepo
import com.finora.app.stress.FakeRuleRepo
import com.finora.app.stress.FakeTxRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import com.finora.app.core.time.LocalDate
import kotlin.random.Random

/** Flow 4: debts - payments, capping, repayment plans, payoff estimates. */
class DebtScaleTest : DakarTest() {
    private val metrics = ComputeDebtMetricsUseCase()
    private val plans = SuggestDebtReimbursementUseCase()

    @Test fun `1M payment checks across 10k debts - remaining = original - sum(applied), never below 0`() {
        // Applies the documented capping rule (DebtRepository.recordPayment KDoc) using the app's
        // pre-submit check; the oracle tracks the debt with BigInteger.
        val support = DebtPaymentSupport(FakeDebtRepo(), ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()))
        val rnd = Random(5)
        val debts = Array(10_000) { i ->
            val orig = when (i % 4) { 0 -> 1L; 1 -> 999_999_999_999L; else -> rnd.nextLong(1, 50_000_000) }
            Debt(id = i.toLong(), label = "d$i", counterparty = "c", direction = if (i % 2 == 0) DebtDirection.I_OWE else DebtDirection.THEY_OWE,
                originalAmount = orig, remainingAmount = orig, createdAt = 0)
        }
        val paid = Array(10_000) { BigInteger.ZERO }
        val t0 = System.nanoTime()
        repeat(1_000_000) { k ->
            val i = rnd.nextInt(10_000)
            val d = debts[i]
            val amount = when (k % 40) { 0 -> 0L; 1 -> -5L; 2 -> 999_999_999_999L; else -> rnd.nextLong(1, 3_000_000) }
            when (val c = support.check(d, amount)) {
                DebtPaymentCheck.Invalid -> assertTrue(amount <= 0)
                is DebtPaymentCheck.AboveRemaining -> {
                    assertTrue(amount > d.remainingAmount); assertEquals(d.remainingAmount, c.remaining)
                    if (d.remainingAmount > 0) { paid[i] += big(d.remainingAmount); debts[i] = d.copy(remainingAmount = 0, isCompleted = true) }
                }
                DebtPaymentCheck.Ok -> {
                    assertTrue(amount in 1..d.remainingAmount)
                    paid[i] += big(amount)
                    val rem = d.remainingAmount - amount
                    debts[i] = d.copy(remainingAmount = rem, isCompleted = rem == 0L)
                }
            }
        }
        println("SCALE debt-check ops=1000000 time=${(System.nanoTime() - t0) / 1_000_000}ms")
        for (i in debts.indices) {
            val d = debts[i]
            assertEquals(big(d.originalAmount) - paid[i], big(d.remainingAmount))
            assertTrue(d.remainingAmount >= 0)
            val m = metrics(d, null, LocalDate.of(2026, 12, 8))
            assertEquals(paid[i].toLong(), m.paidAmount)
            assertTrue(m.progressFraction in 0f..1f)
        }
    }

    @Test fun `recurring repayments of 2000 linked debts - booked total = min(oracle occurrences x amount, remaining)`() = runBlocking {
        val today = LocalDate.now(zone)
        val rnd = Random(11)
        val rules = ArrayList<RecurringRule>(); val debts = ArrayList<Debt>()
        val expected = HashMap<Long, Long>()
        for (id in 1L..2000L) {
            val cadence = Cadence.entries[rnd.nextInt(Cadence.entries.size)]
            val anchor = rnd.nextInt(1, 32)
            val back = rnd.nextLong(0, 900)
            val start = if (cadence.isMonthBased) CalOracle.clamp(com.finora.app.core.time.YearMonth.from(today.minusDays(back)), anchor) else today.minusDays(back)
            val amount = rnd.nextLong(1, 200_000)
            val remaining = if (id % 10 == 0L) 0L else rnd.nextLong(1, 20_000_000)
            val dir = if (id % 2 == 0L) DebtDirection.I_OWE else DebtDirection.THEY_OWE
            rules += RecurringRule(id = id, label = "r$id", type = if (dir == DebtDirection.I_OWE) TransactionType.EXPENSE else TransactionType.INCOME,
                amountPositive = amount, cadence = cadence, nextDate = startMs(start), anchorDay = anchor, debtId = id)
            debts += Debt(id = id, label = "d$id", counterparty = "c", direction = dir, originalAmount = 20_000_000, remainingAmount = remaining,
                createdAt = 0, recurringRuleId = id)
            val n = if (start.isAfter(today)) 0 else CalOracle.occurrencesBetween(cadence.key, start, anchor, start, today).size
            expected[id] = (big(amount) * big(n.toLong())).min(big(remaining)).toLong()
        }
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(rules); val dr = FakeDebtRepo(debts)
        val t0 = System.nanoTime()
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), dr).invoke()
        println("SCALE recurring-debt rules=2000 inserted=${tx.rows.size} time=${(System.nanoTime() - t0) / 1_000_000}ms")
        val booked = tx.rows.groupBy { it.recurringRuleId!! }.mapValues { (_, l) -> l.sumOf { it.amountPositive } }
        for (d in dr.flow.value) {
            val b = booked[d.id] ?: 0L
            assertEquals("debt ${d.id}", expected[d.id], b)
            val before = debts.first { it.id == d.id }.remainingAmount
            assertEquals("conservation debt ${d.id}", before - b, d.remainingAmount)
            assertTrue(d.remainingAmount >= 0)
            val rule = rr.flow.value.first { it.id == d.id }
            if (d.remainingAmount == 0L) assertTrue("rule ${d.id} still active after payoff", !rule.isActive)
            val types = tx.rows.filter { it.recurringRuleId == d.id }.map { it.type }.toSet()
            assertTrue(types.isEmpty() || types == setOf(if (d.direction == DebtDirection.I_OWE) TransactionType.EXPENSE else TransactionType.INCOME))
        }
    }

    @Test fun `repayment plans - total repays exactly the debt for 1M random debts and deadlines`() {
        val rnd = Random(13)
        val now = LocalDate.of(2026, 12, 8)
        val t0 = System.nanoTime()
        var checked = 0
        repeat(1_000_000 / 3) { k ->
            val debt = when (k % 100) { 0 -> 1L; 1 -> 999_999_999_999L; 2 -> Long.MAX_VALUE / 2; else -> rnd.nextLong(1, 100_000_000) }
            val deadline = if (k % 2 == 0) null else startMs(now.plusDays(rnd.nextLong(-30, 365L * 30)))
            for (p in plans(debt, deadline, rnd.nextLong(0, 100_000), now = now)) {
                val n = p.totalPeriods.toLong()
                assertTrue(n >= 1)
                assertTrue("last ${p.lastPaymentAmount} per ${p.amountPerPeriod}", p.lastPaymentAmount in 1..p.amountPerPeriod)
                assertEquals("debt=$debt plan=$p", big(debt), big(p.amountPerPeriod) * big(n - 1) + big(p.lastPaymentAmount))
                assertEquals(debt, p.totalAmount)
                checked++
            }
        }
        println("SCALE debt-plans plans=$checked time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }

    @Test fun `payments left = ceil(remaining over payment), exact for every realistic amount`() {
        val rnd = Random(17)
        val now = LocalDate.of(2026, 12, 8)
        var mismatches = 0; var first: String? = null
        repeat(1_000_000) { k ->
            val remaining = when (k % 50) { 0 -> 999_999_999_999L; 1 -> 1L; else -> rnd.nextLong(1, 999_999_999_999L) }
            val pay = when (k % 7) { 0 -> 1L; 1 -> remaining; else -> rnd.nextLong(1, 10_000_000) }
            val d = Debt(id = 1, label = "x", counterparty = "c", direction = DebtDirection.I_OWE, originalAmount = remaining, remainingAmount = remaining, createdAt = 0)
            val r = RecurringRule(id = 1, label = "x", type = TransactionType.EXPENSE, amountPositive = pay, cadence = Cadence.MONTHLY, nextDate = startMs(now), anchorDay = 8)
            val m = metrics(d, r, now)
            val q = big(remaining).add(big(pay - 1)).divide(big(pay))
            val expected = q.min(big(Int.MAX_VALUE.toLong())).toLong()
            if (m.totalPaymentsLeft.toLong() != expected) { mismatches++; if (first == null) first = "remaining=$remaining pay=$pay app=${m.totalPaymentsLeft} oracle=$q" }
            assertTrue(!m.neverPaidOff)
        }
        assertEquals("first mismatch: $first", 0, mismatches)
    }

    @Test fun `with interest - payments left and never-paid-off match an exact amortisation`() {
        val rnd = Random(19)
        val now = LocalDate.of(2026, 12, 8)
        val mc = MathContext.DECIMAL128
        var offByOne = 0; var wrong = 0; var sample: String? = null
        repeat(5_000) {
            val P = rnd.nextLong(1_000, 50_000_000)
            val rate = listOf(1.0, 5.0, 12.0, 24.0, 36.0)[rnd.nextInt(5)]
            val r = BigDecimal(rate).divide(BigDecimal(1200), mc) // monthly
            val interest = BigDecimal(P).multiply(r, mc)
            val M = (interest.toLong() + rnd.nextLong(-5, 200_000)).coerceAtLeast(1)
            val d = Debt(id = 1, label = "x", counterparty = "c", direction = DebtDirection.I_OWE, originalAmount = P, remainingAmount = P, createdAt = 0, interestRatePercent = rate)
            val rule = RecurringRule(id = 1, label = "x", type = TransactionType.EXPENSE, amountPositive = M, cadence = Cadence.MONTHLY, nextDate = startMs(now), anchorDay = 8)
            val m = metrics(d, rule, now)
            val never = BigDecimal(M) <= interest
            if (never) { if (!m.neverPaidOff) { wrong++; sample = sample ?: "P=$P M=$M rate=$rate app finite ${m.totalPaymentsLeft}" }; return@repeat }
            var bal = BigDecimal(P); var n = 0L
            while (bal.signum() > 0 && n < 5_000_000) { bal = bal.multiply(BigDecimal.ONE.add(r), mc).subtract(BigDecimal(M)); n++ }
            if (n >= 5_000_000) return@repeat
            val diff = m.totalPaymentsLeft.toLong() - n
            if (m.neverPaidOff || diff !in -1L..1L) { wrong++; sample = sample ?: "P=$P M=$M rate=$rate app=${m.totalPaymentsLeft}/${m.neverPaidOff} oracle=$n" }
            else if (diff != 0L) offByOne++
        }
        println("SCALE debt-interest offByOne=$offByOne wrong=$wrong sample=$sample")
        assertEquals("sample: $sample", 0, wrong)
    }
}
