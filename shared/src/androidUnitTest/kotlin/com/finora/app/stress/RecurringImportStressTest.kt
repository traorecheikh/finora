package com.finora.app.stress

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.imports.ImportJsonUseCase
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import kotlin.random.Random

class RecurringImportStressTest {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now(zone)
    private fun d(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    // ---------------- recurring ----------------
    private fun runRules(vararg rules: RecurringRule): Pair<FakeTxRepo, FakeRuleRepo> = runBlocking {
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(rules.toList())
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo()).invoke()
        tx to rr
    }

    @Test fun `Cadence MONTHLY from the 31st does not drift to the 28th`() {
        var dte = LocalDate.of(2026, 1, 31)
        val seq = (0 until 4).map { dte.also { dte = Cadence.MONTHLY.advance(dte) } }
        assertEquals("monthly-31st sequence: $seq", LocalDate.of(2026, 4, 30), seq[3])
    }

    @Test fun `Cadence YEARLY from Feb 29 returns to Feb 29 in next leap year`() {
        var dte = LocalDate.of(2024, 2, 29)
        repeat(4) { dte = Cadence.YEARLY.advance(dte) }
        assertEquals(LocalDate.of(2028, 2, 29), dte)
    }

    @Test fun `recurring monthly rule on the 31st inserts on month-end dates`() {
        val start = today.minusMonths(5).withDayOfMonth(1).minusDays(1) // last day of a month 5 months ago
        val rule = RecurringRule(id = 1, label = "Loyer", type = TransactionType.EXPENSE, amountPositive = 100_000, cadence = Cadence.MONTHLY, nextDate = start.atStartOfDay(zone).toInstant().toEpochMilli())
        val (tx, _) = runRules(rule)
        val days = tx.rows.map { d(it.occurredAt) }
        println("inserted rent dates: $days")
        assertTrue("rent drifted off month-end: $days", days.all { it.dayOfMonth == it.lengthOfMonth() })
    }

    @Test fun `expense rule stops at its end date (echeance)`() {
        val rule = RecurringRule(id = 2, label = "Remboursement dette", type = TransactionType.EXPENSE, amountPositive = 10_000, cadence = Cadence.WEEKLY,
            nextDate = today.minusDays(60).atStartOfDay(zone).toInstant().toEpochMilli(), echeanceDate = today.minusDays(30).atStartOfDay(zone).toInstant().toEpochMilli())
        val (tx, _) = runRules(rule)
        val after = tx.rows.filter { d(it.occurredAt).isAfter(today.minusDays(30)) }
        assertTrue("${after.size} expense occurrences inserted after echeance (${after.map { d(it.occurredAt) }})", after.isEmpty())
    }

    @Test fun `processing twice is idempotent`() = runBlocking {
        val rule = RecurringRule(id = 3, label = "Netflix", type = TransactionType.EXPENSE, amountPositive = 5_000, cadence = Cadence.WEEKLY, nextDate = today.minusDays(40).atStartOfDay(zone).toInstant().toEpochMilli())
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(listOf(rule))
        val uc = ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo())
        uc(); val n1 = tx.rows.size; uc(); uc()
        assertEquals(n1, tx.rows.size)
    }

    @Test fun `stale daily rule catches up fully in one run`() {
        val rule = RecurringRule(id = 4, label = "Transport", type = TransactionType.EXPENSE, amountPositive = 1_000, cadence = Cadence.DAILY, nextDate = today.minusDays(150).atStartOfDay(zone).toInstant().toEpochMilli())
        val (tx, rr) = runRules(rule)
        val next = d(rr.flow.value.single().nextDate)
        println("inserted=${tx.rows.size}, nextDate after run=$next")
        assertTrue("only ${tx.rows.size}/151 occurrences caught up; rule nextDate left in the past ($next)", next.isAfter(today))
    }

    @Test fun `rule with zero amount does not create zero transactions`() {
        val rule = RecurringRule(id = 5, label = "zero", type = TransactionType.EXPENSE, amountPositive = 0, cadence = Cadence.WEEKLY, nextDate = today.minusDays(14).atStartOfDay(zone).toInstant().toEpochMilli())
        val (tx, _) = runRules(rule)
        assertTrue("${tx.rows.size} zero-amount tx inserted", tx.rows.none { it.amountPositive <= 0 })
    }

    // ---------------- import ----------------
    private class Ctx(val tx: FakeTxRepo = FakeTxRepo(), val prefs: FakeImportSummaryStore = FakeImportSummaryStore()) {
        val uc = ImportJsonUseCase(tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), prefs.record, SanitizeMerchantUseCase())
    }
    private fun row(date: String, amount: String, type: String = "EXPENSE", merchant: String? = "Auchan") =
        """{"date":"$date","amount":$amount,"type":"$type"${merchant?.let { ",\"merchant\":\"$it\"" } ?: ""}}"""

    @Test fun `import - malformed json, wrong types, missing fields fail cleanly with nothing inserted`() = runBlocking {
        val bad = listOf("", "{", "null", "{}", "[{]", "[1,2]", """[{"date":"2026-01-01"}]""", """[{"date":1,"amount":1,"type":"EXPENSE"}]""",
            """[{"date":"2026-01-01","amount":true,"type":"EXPENSE"}]""", """[{"date":"2026-01-01","amount":"x","type":"EXPENSE"}]""",
            "[" + row("2026-01-01", "100") + "," + row("2026-01-02", "\"abc\"") + "]")
        for (j in bad) {
            val c = Ctx(); val r = c.uc(j)
            assertTrue("'$j' -> $r", r.isFailure || r.getOrNull()?.importedCount == 0)
            assertEquals("partial insert for '$j'", 0, c.tx.rows.size)
        }
    }

    @Test fun `import - negative and zero amounts are rejected`() = runBlocking {
        val c = Ctx()
        c.uc("[" + listOf(row("2026-01-01", "-5000"), row("2026-01-02", "0"), row("2026-01-03", "\"-1 000\"")).joinToString(",") + "]")
        val bad = c.tx.rows.filter { it.amountPositive <= 0 }.map { it.amountPositive }
        assertTrue("non-positive amountPositive stored: $bad", bad.isEmpty())
    }

    @Test fun `import - impossible calendar date is rejected not clamped`() = runBlocking {
        val c = Ctx()
        val r = c.uc("[" + row("2026-02-31", "1000") + "," + row("2026-02-29", "2000") + "]").getOrThrow()
        println("imported=${r.importedCount} invalidDates=${r.skippedInvalidDateCount} dates=${c.tx.rows.map { d(it.occurredAt) }}")
        assertEquals("invalid dates silently clamped to ${c.tx.rows.map { d(it.occurredAt) }}", 2, r.skippedInvalidDateCount)
    }

    @Test fun `import - French type with accent DÉPENSE is accepted`() = runBlocking {
        val c = Ctx()
        val r = c.uc("[" + row("2026-01-01", "1000", "dépense") + "," + row("2026-01-01", "2000", "Dépense") + "]").getOrThrow()
        assertEquals("accented 'dépense' rows rejected as invalid type", 2, r.importedCount)
    }

    @Test fun `import - unrelated existing tx with same amount same day does not swallow imported row`() = runBlocking {
        val c = Ctx()
        c.tx.insertTransaction(T.tx(LocalDate.of(2026, 11, 1), 5_000, merchant = "taxi"))
        val r = c.uc("[" + row("2026-11-01", "5000", merchant = "Pharmacie") + "]").getOrThrow()
        assertEquals("row dropped as 'duplicate' of unrelated taxi ride", 1, r.importedCount)
    }

    @Test fun `import - same file twice imports nothing the second time`() = runBlocking {
        val c = Ctx()
        val json = "[" + (1..200).joinToString(",") { row("2026-0${1 + it % 9}-1${it % 9}", "${it * 100}") } + "]"
        val a = c.uc(json).getOrThrow(); val b = c.uc(json).getOrThrow()
        assertEquals(0, b.importedCount)
        assertEquals(a.importedCount, c.tx.rows.size)
    }

    @Test fun `import - identical legit rows inside one file are both kept, and kept consistently`() = runBlocking {
        val c = Ctx()
        val r = c.uc("[" + row("2026-01-01", "500", merchant = "Cafe") + "," + row("2026-01-01", "500", merchant = "Cafe") + "]").getOrThrow()
        println("in-file duplicates imported=${r.importedCount}")
        // re-importing the very same 2-row file into an empty-ish DB that already holds ONE of them should add the other
        val c2 = Ctx(); c2.tx.insertTransaction(T.tx(LocalDate.of(2026, 1, 1), 500, merchant = "cafe").copy(occurredAt = LocalDate.of(2026, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()))
        val r2 = c2.uc("[" + row("2026-01-01", "500", merchant = "Cafe") + "," + row("2026-01-01", "500", merchant = "Cafe") + "]").getOrThrow()
        assertEquals("first import kept ${r.importedCount}/2; second (1 pre-existing) kept ${r2.importedCount}/1 -> inconsistent dedup", 1, r2.importedCount)
    }

    @Test fun `import - failure after DB insert reports failure but data is committed (non-atomic)`() = runBlocking {
        val prefs = FakeImportSummaryStore().apply { throwOnSummary = IllegalStateException("DataStore IO") }
        val c = Ctx(prefs = prefs)
        val r = c.uc("[" + row("2026-01-01", "1000") + "]")
        assertTrue("Result=${r.isFailure} but ${c.tx.rows.size} rows committed", !(r.isFailure && c.tx.rows.isNotEmpty()))
    }

    @Test fun `import - deeply nested unknown field does not blow the stack`() = runBlocking {
        val depth = 200_000
        val json = """[{"date":"2026-01-01","amount":1,"type":"EXPENSE","x":""" + "[".repeat(depth) + "]".repeat(depth) + "}]"
        val r = runCatching { Ctx().uc(json) }
        println("nested result: outer=${r.exceptionOrNull()} inner=${r.getOrNull()?.exceptionOrNull()?.let { it::class.simpleName }}")
        assertTrue("StackOverflow escaped", r.isSuccess)
        assertTrue("deep nesting -> ${r.getOrNull()?.exceptionOrNull()}", r.getOrNull()!!.exceptionOrNull() !is StackOverflowError)
    }

    private fun bigJson(targetChars: Int): Pair<String, Int> {
        val rnd = Random(50)
        val sb = StringBuilder(targetChars + 1000).append('[')
        var n = 0
        while (sb.length < targetChars) {
            if (n > 0) sb.append(',')
            val dte = LocalDate.of(2020, 1, 1).plusDays(rnd.nextLong(0, 2000))
            sb.append(row(dte.toString(), rnd.nextLong(1, 1_000_000).toString(), if (rnd.nextBoolean()) "EXPENSE" else "INCOME", "Marchand ${rnd.nextInt(5000)} Dakar Plateau"))
            n++
        }
        return sb.append(']').toString() to n
    }

    // Expectation changed: the original asserted that a 50MB file imports successfully, but the import must
    // enforce a maximum size (16MB). A 50MB file is now refused quickly and cleanly with nothing inserted;
    // the time budget is checked on a large file under the limit instead.
    @Test fun `import - 50MB file is refused cleanly before parsing`() = runBlocking {
        val (json, _) = bigJson(50_000_000)
        val c = Ctx()
        val (r, ms) = T.timed("import 50MB refused") { c.uc(json) }
        assertTrue("50MB accepted: ${r.getOrNull()}", r.isFailure)
        assertTrue(r.exceptionOrNull() is com.finora.app.domain.usecase.imports.ImportTooLargeException)
        assertEquals(0, c.tx.rows.size)
        assertTrue("refusal took ${ms}ms", ms < 1_000)
    }

    @Test fun `import - 12MB file time and memory`() = runBlocking {
        val (json, n) = bigJson(12_000_000)
        System.gc(); val before = T.usedMb()
        val c = Ctx()
        val (r, ms) = T.timed("import 12MB ($n rows)") { c.uc(json) }
        println("MEM import 12MB delta=${T.usedMb() - before}MB result=${r.getOrNull()} err=${r.exceptionOrNull()}")
        assertTrue("${r.exceptionOrNull()}", r.isSuccess)
        assertEquals(n, r.getOrThrow().importedCount + r.getOrThrow().skippedDuplicateCount)
        assertTrue("12MB import took ${ms}ms", ms < 10_000)
    }

    @Test fun `import - overlong merchant and note are truncated`() = runBlocking {
        val c = Ctx()
        val json = """[{"date":"2026-01-01","amount":100,"type":"EXPENSE","merchant":"${"A".repeat(5000)}","note":"${"n".repeat(5000)}"}]"""
        val r = c.uc(json).getOrThrow()
        assertEquals(1, r.importedCount)
        val t = c.tx.rows.single()
        assertTrue((t.merchant?.length ?: 0) <= ImportJsonUseCase.MAX_MERCHANT_LENGTH)
        assertTrue((t.note?.length ?: 0) <= ImportJsonUseCase.MAX_NOTE_LENGTH)
    }

    @Test fun `import - prefs failure does not fail a committed import`() = runBlocking {
        val prefs = FakeImportSummaryStore().apply { throwOnSummary = IllegalStateException("DataStore IO") }
        val c = Ctx(prefs = prefs)
        val r = c.uc("[" + row("2026-01-01", "1000") + "]")
        assertTrue(r.isSuccess)
        assertEquals(1, c.tx.rows.size)
    }

    // ---------------- recurring: debts, concurrency, clock ----------------
    @Test fun `debt-linked rule reduces the debt, caps the last payment and stops when paid`() = runBlocking {
        val rule = RecurringRule(id = 7, label = "Remb. Ali", type = TransactionType.EXPENSE, amountPositive = 40_000, cadence = Cadence.WEEKLY,
            nextDate = today.minusDays(35).atStartOfDay(zone).toInstant().toEpochMilli(), debtId = 70)
        val debt = com.finora.app.domain.model.Debt(id = 70, label = "Ali", counterparty = "Ali", direction = com.finora.app.domain.model.DebtDirection.I_OWE,
            originalAmount = 100_000, remainingAmount = 100_000, createdAt = 0, recurringRuleId = 7)
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(listOf(rule)); val debts = FakeDebtRepo(listOf(debt))
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), debts).invoke()
        assertEquals(listOf(40_000L, 40_000L, 20_000L), tx.rows.sortedBy { it.occurredAt }.map { it.amountPositive })
        val d = debts.flow.value.single()
        assertEquals(0L, d.remainingAmount); assertTrue(d.isCompleted)
        assertTrue("rule still active after payoff", !rr.flow.value.single().isActive)
    }

    @Test fun `completed debt rule books nothing`() = runBlocking {
        val rule = RecurringRule(id = 8, label = "x", type = TransactionType.EXPENSE, amountPositive = 1_000, cadence = Cadence.WEEKLY,
            nextDate = today.minusDays(20).atStartOfDay(zone).toInstant().toEpochMilli())
        val debt = com.finora.app.domain.model.Debt(id = 80, label = "x", counterparty = "x", direction = com.finora.app.domain.model.DebtDirection.I_OWE,
            originalAmount = 5_000, remainingAmount = 0, createdAt = 0, isCompleted = true, recurringRuleId = 8)
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(listOf(rule))
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo(listOf(debt))).invoke()
        assertEquals(0, tx.rows.size)
    }

    @Test fun `rule edited while the worker runs is not overwritten`() = runBlocking {
        val rule = RecurringRule(id = 9, label = "Loyer", type = TransactionType.EXPENSE, amountPositive = 100_000, cadence = Cadence.MONTHLY,
            nextDate = today.minusDays(3).atStartOfDay(zone).toInstant().toEpochMilli())
        val rr = object : com.finora.app.domain.repository.RecurringRuleRepository by FakeRuleRepo(listOf(rule)) {
            val inner = FakeRuleRepo(listOf(rule)); var reads = 0
            override fun getAllRecurringRules(): kotlinx.coroutines.flow.Flow<List<RecurringRule>> {
                reads++
                // the user renames/changes the amount right after the worker's first read
                if (reads == 2) inner.flow.value = listOf(rule.copy(label = "Loyer modifié", amountPositive = 120_000))
                return inner.flow
            }
            override suspend fun insertRecurringRule(rule: RecurringRule) = inner.insertRecurringRule(rule)
        }
        val tx = FakeTxRepo()
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo()).invoke()
        val stored = rr.inner.flow.value.single()
        assertEquals("Loyer modifié", stored.label); assertEquals(120_000L, stored.amountPositive)
    }

    @Test fun `occurrences are never booked after today`() {
        val rule = RecurringRule(id = 10, label = "Daily", type = TransactionType.INCOME, amountPositive = 500, cadence = Cadence.DAILY,
            nextDate = today.minusDays(10).atStartOfDay(zone).toInstant().toEpochMilli())
        val (tx, rr) = runRules(rule)
        assertTrue(tx.rows.none { d(it.occurredAt).isAfter(today) })
        assertEquals(11, tx.rows.size)
        assertEquals(today.plusDays(1), d(rr.flow.value.single().nextDate))
    }

    @Test fun `corrupt ancient nextDate does not flood the ledger`() {
        val rule = RecurringRule(id = 11, label = "Corrupt", type = TransactionType.EXPENSE, amountPositive = 500, cadence = Cadence.DAILY, nextDate = 0L)
        val (tx, rr) = runRules(rule)
        assertTrue("${tx.rows.size} rows", tx.rows.size <= ProcessRecurringRulesUseCase.MAX_BACKFILL_DAYS + 1)
        assertTrue(d(rr.flow.value.single().nextDate).isAfter(today))
    }

    @Test fun `monthly rule keeps its 31st anchor across separate runs`() = runBlocking {
        val start = LocalDate.of(2026, 1, 31)
        val rule = RecurringRule(id = 12, label = "Loyer", type = TransactionType.EXPENSE, amountPositive = 1_000, cadence = Cadence.MONTHLY,
            nextDate = start.atStartOfDay(zone).toInstant().toEpochMilli())
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(listOf(rule))
        val uc = ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo())
        uc(); uc()
        val days = tx.rows.map { d(it.occurredAt) }.filter { it.year == 2026 && it.monthValue <= 6 }.sorted()
        assertEquals(listOf(31, 28, 31, 30, 31, 30), days.map { it.dayOfMonth })
        // The anchor is persisted in its own column, and nextDate is a plain start of day.
        val stored = rr.flow.value.single()
        assertEquals(31, stored.anchorDay)
        assertEquals(d(stored.nextDate).atStartOfDay(zone).toInstant().toEpochMilli(), stored.nextDate)
    }

    @Test fun `31st anchor survives nextDate normalized to start of day`() = runBlocking {
        // e.g. a date picker or restore rewrites nextDate to Feb 28 00:00: the column keeps the 31st.
        val rule = RecurringRule(id = 13, label = "Loyer", type = TransactionType.EXPENSE, amountPositive = 1_000, cadence = Cadence.MONTHLY,
            nextDate = LocalDate.of(2026, 2, 28).atStartOfDay(zone).toInstant().toEpochMilli(), anchorDay = 31)
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(listOf(rule))
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo()).invoke()
        val days = tx.rows.map { d(it.occurredAt) }.filter { it.year == 2026 && it.monthValue <= 5 }.sorted()
        assertEquals(listOf(28, 31, 30, 31), days.map { it.dayOfMonth })
    }
}
