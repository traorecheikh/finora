package com.finora.app.stress.db

import com.finora.app.core.compat.format

import android.app.Application
import android.database.sqlite.SQLiteException
import com.finora.app.domain.model.Budget
import com.finora.app.domain.model.BudgetPeriod
import com.finora.app.domain.model.BudgetScope
import com.finora.app.domain.model.RolloverPolicy
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import com.finora.app.features.budgets.BudgetPeriods
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger
import com.finora.app.core.time.DayOfWeek
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.TemporalAdjusters

/**
 * Every SUM/COUNT/GROUP BY the app relies on (SQL aggregates, plus the Kotlin aggregation done on
 * the rows the range queries return) against a BigInteger oracle over the same generated rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AggregateQueryStressTest {

    @get:org.junit.Rule val watcher = StressLog.watcher()

    @Before fun zone() = useDakar()

    @Test fun aggregates_match_oracle_10k() = runScenario(10_000)
    @Test fun aggregates_match_oracle_50k() = runScenario(50_000)
    @Test fun aggregates_match_oracle_100k() = runScenario(100_000)
    @Test fun aggregates_match_oracle_1M() = runScenario(1_000_000)

    /** Informational: SQLite SUM() raises on overflow instead of wrapping or going REAL. */
    @Test
    fun sum_beyond_2_pow_63_raises_integer_overflow() {
        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            h.bulkInsert(List(10) { i ->
                Transaction(id = i + 1L, occurredAt = 1_000L + i, amountPositive = 1_000_000_000_000_000_000L,
                    type = TransactionType.INCOME, categoryId = 1L)
            })
            val e = runCatching { runBlocking { h.txDao.getCurrentBalance() } }.exceptionOrNull()
            StressLog.line("[stress-db] SUM over 1e19 -> ${e?.javaClass?.simpleName}: ${e?.message}")
            assertTrue("expected SQLiteException, got $e", e is SQLiteException)
        }
    }

    private fun runScenario(n: Int) {
        val today = LocalDate.now(DAKAR)
        val rows = DataGen.transactions(n, today = today)
        val errors = mutableListOf<String>()
        fun check(label: String, expected: BigInteger, actual: Long?) {
            if (actual == null || BigInteger.valueOf(actual) != expected) errors += "$label expected=$expected actual=$actual"
        }

        DbHarness().use { h ->
            h.insertCategories(DataGen.categories())
            Metrics.timeWithPeak("insert (bulk, 10k rows/txn)", n) { h.bulkInsert(rows) }
            val dao = h.txDao

            // --- Balance (SQL SUM) ---
            check("getCurrentBalance", Oracle.balance(rows),
                Metrics.time("SQL getCurrentBalance", n) { runBlocking { dao.getCurrentBalance() } })
            check("observeBalance", Oracle.balance(rows),
                Metrics.time("SQL observeBalance().first()", n) { runBlocking { dao.observeBalance().first() } })

            val cutoffs = buildList {
                add(DataGen.SAME_TS); add(DataGen.SAME_TS + 1)
                var m = today.withDayOfMonth(1)
                repeat(24) { add(m.ms()); add(m.ms() + 1); m = m.minusMonths(1) }
                add(LocalDate.of(today.year, 1, 1).ms())
            }
            val before = Metrics.time("SQL getBalanceBefore x${cutoffs.size}", n) {
                cutoffs.map { runBlocking { dao.getBalanceBefore(it) } }
            }
            cutoffs.zip(before).forEach { (c, v) -> check("balanceBefore($c)", Oracle.balance(rows) { it.occurredAt < c }, v) }

            for (type in TransactionType.values()) {
                check("totalByType($type)", Oracle.total(rows, type),
                    Metrics.time("SQL getTotalAmountByType($type)", n) { runBlocking { dao.getTotalAmountByType(type.name).first() } })
            }

            // --- COUNT per category ---
            val counts = Metrics.time("SQL countByCategory x20", n) {
                (1L..20L).associateWith { runBlocking { dao.countByCategory(it) } }
            }
            counts.forEach { (cat, c) -> check("countByCategory($cat)", BigInteger.valueOf(rows.count { it.categoryId == cat }.toLong()), c.toLong()) }

            // --- Merchant GROUP BY ---
            listOf("café touba", "orange money", "commerce n°7").forEach { m ->
                val got = Metrics.time("SQL categoryObservationsForMerchant", n) { runBlocking { dao.getCategoryObservationsForMerchant(m) } }
                val exp = rows.filter { it.normalizedMerchant == m }.groupBy { it.categoryId }
                if (got.size != exp.size) errors += "merchantObs($m) groups ${got.size} != ${exp.size}"
                got.forEach { r ->
                    val e = exp[r.categoryId].orEmpty()
                    if (r.observations != e.size || r.lastOccurredAt != e.maxOf { it.occurredAt }) errors += "merchantObs($m,${r.categoryId})"
                }
            }

            // --- Month windows (half-open) as observed by the screens, 13 months ---
            var month = today.withDayOfMonth(1)
            var monthNs = 0.0
            repeat(13) {
                val from = month.ms(); val to = month.plusMonths(1).ms()
                val t0 = System.nanoTime()
                val got = runBlocking { dao.observeTransactionsBetween(from, to).first() }
                monthNs += (System.nanoTime() - t0)
                val inWin: (Transaction) -> Boolean = { it.occurredAt >= from && it.occurredAt < to }
                check("month $month count", BigInteger.valueOf(rows.count(inWin).toLong()), got.size.toLong())
                check("month $month income", Oracle.total(rows, TransactionType.INCOME, inWin),
                    got.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPositive })
                check("month $month expense", Oracle.total(rows, TransactionType.EXPENSE, inWin),
                    got.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPositive })
                month = month.minusMonths(1)
            }
            Metrics.entries += Metrics.Entry("SQL observeTransactionsBetween(1 month) avg", n, monthNs / 13 / 1e6, true, null)
            StressLog.line("[stress-db] %-48s N=%-8d %10.2f ms".format("SQL observeTransactionsBetween(1 month) avg", n, monthNs / 13 / 1e6))

            // --- Bilan: 400-day history -> monthly series, this month per-category spend ---
            val historyStart = today.minusDays(400).ms()
            val history = Metrics.timeWithPeak("SQL observeTransactionsSince(400d).first()", n) {
                runBlocking { dao.observeTransactionsSince(historyStart).first() }
            }
            val inHistory: (Transaction) -> Boolean = { it.occurredAt >= historyStart }
            check("history count", BigInteger.valueOf(rows.count(inHistory).toLong()), history.size.toLong())
            val ym: (Transaction) -> YearMonth = { YearMonth.from(Instant.ofEpochMilli(it.occurredAt).atZone(DAKAR)) }
            val series = history.groupBy(ym).mapValues { (_, l) -> l.sumOf { if (it.type == TransactionType.INCOME) it.amountPositive else -it.amountPositive } }
            val oracleSeries = rows.filter(inHistory).groupBy(ym).mapValues { (_, l) -> Oracle.balance(l) }
            if (series.keys != oracleSeries.keys) errors += "monthly series keys differ"
            oracleSeries.forEach { (k, v) -> check("series $k", v, series[k]) }
            val monthStart = today.withDayOfMonth(1).ms()
            val catSpend = history.filter { it.occurredAt >= monthStart && it.type == TransactionType.EXPENSE }
                .groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amountPositive } }
            (1L..20L).forEach { c ->
                check("catSpend $c", Oracle.total(rows, TransactionType.EXPENSE) { it.categoryId == c && it.occurredAt >= monthStart }, catSpend[c] ?: 0L)
            }

            // --- Budgets: current statuses (BudgetPeriods + observeExpensesSince) for several paydays ---
            val budgets = listOf(
                Budget(id = 1, period = BudgetPeriod.MONTHLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 5_000_000, rolloverPolicy = RolloverPolicy.CARRYOVER, createdAt = 0),
                Budget(id = 2, period = BudgetPeriod.WEEKLY, scope = BudgetScope.CATEGORY, categoryId = 1, limitAmount = 100_000, rolloverPolicy = RolloverPolicy.NONE, createdAt = 0),
                Budget(id = 3, period = BudgetPeriod.MONTHLY, scope = BudgetScope.CATEGORY, categoryId = 5, limitAmount = 300_000, rolloverPolicy = RolloverPolicy.CARRYOVER, createdAt = 0),
                Budget(id = 4, period = BudgetPeriod.WEEKLY, scope = BudgetScope.GLOBAL, categoryId = null, limitAmount = 1_000_000, rolloverPolicy = RolloverPolicy.CARRYOVER, createdAt = 0),
            )
            for (payday in listOf(1, 15, 25, 31)) {
                val from = BudgetPeriods.earliestNeededStart(emptyList(), payday, today).ms()
                val expenses = Metrics.time("SQL observeExpensesSince(prev period)", n) { runBlocking { dao.observeExpensesSince(from).first() } }
                val statuses = BudgetPeriods.statuses(budgets, expenses, payday, today, DAKAR)
                statuses.forEach { st ->
                    val (cur, prev) = oracleWindows(st.budget.period, payday, today)
                    val spent = oracleSpent(rows, st.budget, cur)
                    check("budget ${st.budget.id} payday $payday spent", spent, st.spent)
                    val effective = BigInteger.valueOf(st.budget.limitAmount) +
                        if (st.budget.rolloverPolicy == RolloverPolicy.CARRYOVER) BigInteger.valueOf(st.budget.limitAmount) - oracleSpent(rows, st.budget, prev) else BigInteger.ZERO
                    check("budget ${st.budget.id} payday $payday effectiveLimit", effective, st.effectiveLimit)
                }
            }

            // --- Budget history: 60 monthly + 260 weekly windows over 5 years ---
            val all5y = Metrics.timeWithPeak("SQL observeExpensesSince(5y).first()", n) {
                runBlocking { dao.observeExpensesSince(today.minusYears(5).ms()).first() }
            }
            Metrics.time("Kotlin spentIn x320 windows", n) {
                for (k in 0 until 60) {
                    val w = BudgetPeriods.window(BudgetPeriod.MONTHLY, 25, today, k)
                    check("history monthly k=$k", oracleSpent(rows, budgets[0], w), BudgetPeriods.spentIn(budgets[0], all5y, w, DAKAR))
                }
                for (k in 0 until 260) {
                    val w = BudgetPeriods.window(BudgetPeriod.WEEKLY, 25, today, k)
                    check("history weekly k=$k", oracleSpent(rows, budgets[1], w), BudgetPeriods.spentIn(budgets[1], all5y, w, DAKAR))
                }
            }

            // --- Duplicate probe used on save: BETWEEN is inclusive on both ends ---
            val same = rows.first { it.occurredAt == DataGen.SAME_TS }
            val hit = Metrics.time("SQL findSimilarTransaction", n) {
                runBlocking { dao.findSimilarTransaction(DataGen.SAME_TS, DataGen.SAME_TS, same.amountPositive, same.type) }
            }
            if (hit == null) errors += "findSimilarTransaction missed exact-ms match"

            // --- Full-table load used by settings/export/workers ---
            val all = Metrics.timeWithPeak("SQL getAllTransactions().first() (full load)", n) { runBlocking { dao.getAllTransactions().first() } }
            check("getAllTransactions size", BigInteger.valueOf(n.toLong()), all.size.toLong())
        }
        assertTrue(errors.take(40).joinToString("\n"), errors.isEmpty())
        assertEquals(0, errors.size)
    }

    /** Independent window definition: weekly = ISO Monday; monthly = payday clamped to month end. */
    private fun oracleWindows(period: BudgetPeriod, payday: Int, today: LocalDate): Pair<BudgetPeriods.Window, BudgetPeriods.Window> =
        when (period) {
            BudgetPeriod.WEEKLY -> {
                val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                BudgetPeriods.Window(mon, mon.plusDays(7)) to BudgetPeriods.Window(mon.minusDays(7), mon)
            }
            BudgetPeriod.MONTHLY -> {
                fun pd(m: YearMonth) = m.atDay(minOf(payday, m.lengthOfMonth()))
                val thisMonth = YearMonth.from(today)
                val startMonth = if (today >= pd(thisMonth)) thisMonth else thisMonth.minusMonths(1)
                BudgetPeriods.Window(pd(startMonth), pd(startMonth.plusMonths(1))) to
                    BudgetPeriods.Window(pd(startMonth.minusMonths(1)), pd(startMonth))
            }
        }

    private fun oracleSpent(rows: List<Transaction>, b: Budget, w: BudgetPeriods.Window): BigInteger {
        val s = w.start.ms(); val e = w.endExclusive.ms()
        return Oracle.total(rows, TransactionType.EXPENSE) {
            it.occurredAt >= s && it.occurredAt < e && (b.scope == BudgetScope.GLOBAL || it.categoryId == b.categoryId)
        }
    }
}
