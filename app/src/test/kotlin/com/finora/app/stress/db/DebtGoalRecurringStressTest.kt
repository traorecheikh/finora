package com.finora.app.stress.db

import android.app.Application
import com.finora.app.data.repository.CategoryRepositoryImpl
import com.finora.app.data.repository.DebtRepositoryImpl
import com.finora.app.data.repository.RecurringRuleRepositoryImpl
import com.finora.app.data.repository.TransactionRepositoryImpl
import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.Debt
import com.finora.app.domain.model.DebtDirection
import com.finora.app.domain.model.Goal
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import com.finora.app.features.goals.GoalAllocation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class DebtGoalRecurringStressTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()

    @Before fun zone() = useDakar()

    private fun repos(h: DbHarness) = object {
        val tx = TransactionRepositoryImpl(h.db.transactionDao(), h.db.debtDao(), h.db.recurringRuleDao(), h.db)
        val rules = RecurringRuleRepositoryImpl(h.db.recurringRuleDao())
        val debts = DebtRepositoryImpl(h.db.debtDao(), h.db.transactionDao(), h.db.recurringRuleDao(), h.db)
        val cats = CategoryRepositoryImpl(h.db.categoryDao(), h.db, h.db.transactionDao(), h.db.recurringRuleDao(),
            h.db.debtDao(), h.db.budgetDao(), h.db.merchantCategoryLearningDao())
        val process = ProcessRecurringRulesUseCase(rules, tx, ResolveDefaultCategoryIdUseCase(cats), debts)
    }

    // ------------------------------------------------------------------ debts
    @Test fun debts_100k_payments() = debtScenario(payments = 100_000, background = 0)
    @Test fun debts_100k_payments_with_1M_ledger() = debtScenario(payments = 100_000, background = 1_000_000)

    private fun debtScenario(payments: Int, background: Int) {
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            if (background > 0) h.bulkInsert(DataGen.transactions(background))
            val r = repos(h)
            // 12 debts so ids 1, 10, 11, 12 share prefixes in the LIKE pattern.
            val originals = (1..12).associate { id ->
                id.toLong() to when (id) { 3 -> 1_000_000L; 7 -> 25_000_000L; else -> 900_000_000_000L }
            }
            runBlocking {
                originals.forEach { (id, amount) ->
                    r.debts.insertDebt(Debt(id = id, label = "Dette $id", counterparty = "C$id",
                        direction = if (id % 2 == 0L) DebtDirection.THEY_OWE else DebtDirection.I_OWE,
                        originalAmount = amount, remainingAmount = amount, createdAt = 0))
                }
            }
            val rnd = Random(7)
            val remaining = originals.toMutableMap()
            val paid = HashMap<Long, BigInteger>()
            val count = HashMap<Long, Int>()
            val baseTs = LocalDate.now(DAKAR).minusDays(400).ms()
            Metrics.time("DebtRepository.recordPayment x$payments", payments) {
                runBlocking {
                    repeat(payments) { i ->
                        val id = 1L + rnd.nextInt(12)
                        val req = 1L + rnd.nextLong(50_000L)
                        val res = r.debts.recordPayment(id, req, 1L, baseTs + i * 60_000L)
                        val rem = remaining.getValue(id)
                        if (rem <= 0L) {
                            check(res == null) { "payment accepted on a paid debt" }
                        } else {
                            val applied = minOf(req, rem)
                            check(res != null && res.appliedAmount == applied) { "applied ${res?.appliedAmount} != $applied" }
                            remaining[id] = rem - applied
                            paid[id] = (paid[id] ?: BigInteger.ZERO) + BigInteger.valueOf(applied)
                            count[id] = (count[id] ?: 0) + 1
                        }
                    }
                }
            }
            for (id in 1L..12L) {
                val list = Metrics.time("observeDebtPayments(LIKE metadata).first()", payments + background) {
                    runBlocking { r.tx.observeDebtPayments(id, null).first() }
                }
                assertEquals("debt $id count", count[id] ?: 0, list.size)
                assertEquals("debt $id paid", paid[id] ?: BigInteger.ZERO, BigInteger.valueOf(list.sumOf { it.amountPositive }))
                val d = runBlocking { r.debts.getDebtById(id) }!!
                assertEquals("debt $id remaining", remaining.getValue(id), d.remainingAmount)
                assertEquals("debt $id completed", remaining.getValue(id) == 0L, d.isCompleted)
                assertEquals(BigInteger.valueOf(originals.getValue(id)), BigInteger.valueOf(d.remainingAmount) + (paid[id] ?: BigInteger.ZERO))
            }
        }
    }

    // ------------------------------------------------------------------ goals
    @Test
    fun goals_allocation_10k_goals_against_db_balance() {
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            val rows = DataGen.transactions(200_000)
            h.bulkInsert(rows)
            val rnd = Random(3)
            runBlocking {
                repeat(10_000) { i ->
                    h.db.goalDao().insertGoal(Goal(id = i + 1L, name = "G$i", targetAmount = rnd.nextLong(-10, 50_000_000L),
                        currentAmount = rnd.nextLong(0, 60_000_000L), priority = rnd.nextInt(5), createdAt = 0,
                        deadline = if (rnd.nextBoolean()) null else rnd.nextLong(1_700_000_000_000L, 1_900_000_000_000L)))
                }
            }
            val goals = Metrics.time("GoalDao.getAllGoals().first()", 10_000) { runBlocking { h.db.goalDao().getAllGoals().first() } }
            val balance = runBlocking { h.txDao.observeBalance().first() }
            assertEquals(Oracle.balance(rows), BigInteger.valueOf(balance))
            val alloc = Metrics.time("GoalAllocation.allocate(10k goals)", 10_000) { GoalAllocation.allocate(goals, balance) }
            val total = alloc.values.fold(BigInteger.ZERO) { a, p -> a + BigInteger.valueOf(p.allocated) }
            assertTrue("allocated $total > balance $balance", total <= BigInteger.valueOf(balance.coerceAtLeast(0)))
            goals.forEach { g -> val p = alloc.getValue(g.id); assertTrue(p.allocated in 0..g.targetAmount.coerceAtLeast(0)) }
            // Waterfall must exhaust min(balance, sum(targets)).
            val targets = goals.fold(BigInteger.ZERO) { a, g -> a + BigInteger.valueOf(g.targetAmount.coerceAtLeast(0)) }
            assertEquals(BigInteger.valueOf(balance.coerceAtLeast(0)).min(targets), total)
        }
    }

    // ------------------------------------------------------------------ recurring
    @Test fun recurring_years_bg_10k() = recurringScenario(10_000)
    @Test fun recurring_years_bg_100k() = recurringScenario(100_000)
    @Test fun recurring_years_bg_1M() = recurringScenario(1_000_000)

    private data class Expect(val dates: List<LocalDate>, val amounts: List<Long>)

    private fun recurringScenario(background: Int) {
        val today = LocalDate.now(DAKAR)
        val floor = today.minusDays(ProcessRecurringRulesUseCase.MAX_BACKFILL_DAYS)
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(DataGen.transactions(background, today = today))
            val r = repos(h)
            val monthEnd30 = YearMonth.from(today).minusMonths(30).atEndOfMonth()
            val rules = listOf(
                RecurringRule(id = 101, label = "daily", type = TransactionType.EXPENSE, amountPositive = 1_000, cadence = Cadence.DAILY, nextDate = today.minusDays(1000).ms()),
                RecurringRule(id = 102, label = "daily-too-old", type = TransactionType.EXPENSE, amountPositive = 777, cadence = Cadence.DAILY, nextDate = today.minusDays(1500).ms()),
                RecurringRule(id = 103, label = "weekly", type = TransactionType.INCOME, amountPositive = 50_000, cadence = Cadence.WEEKLY, nextDate = today.minusDays(700).ms()),
                RecurringRule(id = 104, label = "monthly-31", type = TransactionType.EXPENSE, amountPositive = 150_000, cadence = Cadence.MONTHLY, nextDate = monthEnd30.ms(), anchorDay = 31),
                RecurringRule(id = 105, label = "yearly-feb29", type = TransactionType.EXPENSE, amountPositive = 999_999_999_999, cadence = Cadence.YEARLY, nextDate = LocalDate.of(2024, 2, 29).ms()),
                RecurringRule(id = 106, label = "monthly-echeance", type = TransactionType.EXPENSE, amountPositive = 12_345, cadence = Cadence.MONTHLY, nextDate = today.minusDays(400).ms(), echeanceDate = today.minusDays(100).ms()),
                RecurringRule(id = 107, label = "biweekly", type = TransactionType.INCOME, amountPositive = 75_000, cadence = Cadence.BIWEEKLY, nextDate = today.minusDays(365).ms()),
                RecurringRule(id = 108, label = "debt", type = TransactionType.EXPENSE, amountPositive = 3_000, cadence = Cadence.MONTHLY, nextDate = today.minusDays(200).ms(), debtId = 1),
                RecurringRule(id = 109, label = "inactive", type = TransactionType.EXPENSE, amountPositive = 5, cadence = Cadence.DAILY, nextDate = today.minusDays(50).ms(), isActive = false),
                RecurringRule(id = 110, label = "bimonthly", type = TransactionType.INCOME, amountPositive = 400_000, cadence = Cadence.BIMONTHLY, nextDate = today.minusDays(900).ms()),
            )
            runBlocking {
                rules.forEach { r.rules.insertRecurringRule(it) }
                r.debts.insertDebt(Debt(id = 1, label = "Prêt", counterparty = "Banque", direction = DebtDirection.I_OWE,
                    originalAmount = 10_000, remainingAmount = 10_000, createdAt = 0, recurringRuleId = 108))
            }

            fun days(from: LocalDate, step: Long) = generateSequence(from) { it.plusDays(step) }.takeWhile { !it.isAfter(today) }.toList()
            fun months(start: LocalDate, step: Long, anchor: Int, until: LocalDate = today): List<LocalDate> {
                val ym0 = YearMonth.from(start)
                return generateSequence(0L) { it + 1 }.map { k -> ym0.plusMonths(k * step).let { it.atDay(minOf(anchor, it.lengthOfMonth())) } }
                    .takeWhile { !it.isAfter(until) }.toList()
            }
            val expected = mapOf(
                101L to days(today.minusDays(1000), 1).let { Expect(it, it.map { 1_000L }) },
                102L to days(floor, 1).let { Expect(it, it.map { 777L }) },
                103L to days(today.minusDays(700), 7).let { Expect(it, it.map { 50_000L }) },
                104L to months(monthEnd30, 1, 31).let { Expect(it, it.map { 150_000L }) },
                105L to months(LocalDate.of(2024, 2, 29), 12, 29).let { Expect(it, it.map { 999_999_999_999L }) },
                106L to months(today.minusDays(400), 1, today.minusDays(400).dayOfMonth, today.minusDays(100)).let { Expect(it, it.map { 12_345L }) },
                107L to days(today.minusDays(365), 14).let { Expect(it, it.map { 75_000L }) },
                108L to months(today.minusDays(200), 1, today.minusDays(200).dayOfMonth).take(4).let { Expect(it, listOf(3_000L, 3_000L, 3_000L, 1_000L).take(it.size)) },
                109L to Expect(emptyList(), emptyList()),
                110L to months(today.minusDays(900), 2, today.minusDays(900).dayOfMonth).let { Expect(it, it.map { 400_000L }) },
            )

            Metrics.timeWithPeak("ProcessRecurringRules run #1 (bg ledger)", background) { runBlocking { r.process() } }
            val afterFirst = h.tableHashes()
            Metrics.timeWithPeak("ProcessRecurringRules run #2 (no-op)", background) { runBlocking { r.process() } }
            assertEquals("second run changed data", afterFirst, h.tableHashes())

            val booked = runBlocking { h.txDao.getTransactionsSince(0) }.filter { it.recurringRuleId != null }.groupBy { it.recurringRuleId!! }
            val errors = mutableListOf<String>()
            expected.forEach { (id, exp) ->
                val got = booked[id].orEmpty().sortedBy { it.occurredAt }
                val gotDates = got.map { com.finora.app.core.time.Instant.ofEpochMilli(it.occurredAt).atZone(DAKAR).toLocalDate() }
                if (gotDates != exp.dates) errors += "rule $id dates: expected ${exp.dates.size} (${exp.dates.firstOrNull()}..${exp.dates.lastOrNull()}) got ${gotDates.size} (${gotDates.firstOrNull()}..${gotDates.lastOrNull()})"
                if (got.map { it.amountPositive } != exp.amounts) errors += "rule $id amounts differ"
                if (gotDates.toSet().size != gotDates.size) errors += "rule $id has duplicate days"
            }
            val debt = runBlocking { r.debts.getDebtById(1) }!!
            if (debt.remainingAmount != 0L || !debt.isCompleted) errors += "debt remaining=${debt.remainingAmount} completed=${debt.isCompleted}"
            val rule108 = runBlocking { h.db.recurringRuleDao().getRuleById(108) }!!
            if (rule108.isActive) errors += "debt rule still active"
            assertTrue(errors.joinToString("\n"), errors.isEmpty())
            assertFalse(runBlocking { h.db.recurringRuleDao().getRuleById(109) }!!.isActive)
        }
    }
}
