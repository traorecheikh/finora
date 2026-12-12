package com.finora.app.stress.scale

import com.finora.app.domain.model.Cadence
import com.finora.app.domain.model.RecurringRule
import com.finora.app.domain.model.TransactionType
import com.finora.app.domain.model.calculateNextOccurrence
import com.finora.app.domain.model.firstOnOrAfter
import com.finora.app.domain.usecase.category.ResolveDefaultCategoryIdUseCase
import com.finora.app.domain.usecase.recurring.ProcessRecurringRulesUseCase
import com.finora.app.features.onboarding.OnboardingMath
import com.finora.app.stress.FakeCategoryRepo
import com.finora.app.stress.FakeDebtRepo
import com.finora.app.stress.FakeRuleRepo
import com.finora.app.stress.FakeTxRepo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import kotlin.random.Random

/** Flow 5: recurring schedules over 30 years, every cadence and anchor day, catch-up. */
class RecurringScaleTest : DakarTest() {

    private fun startFor(cadence: Cadence, ym: YearMonth, anchor: Int): LocalDate = CalOracle.clamp(ym, anchor)

    @Test fun `30 years x every cadence x anchor 1-31 x 12 start months - advance() equals oracle`() {
        var occurrences = 0L
        val t0 = System.nanoTime()
        for (cadence in Cadence.entries) for (anchor in 1..31) for (m in 1..12) {
            val start = startFor(cadence, YearMonth.of(2000, m), anchor)
            val end = start.plusYears(30)
            var d = start; var k = 0L
            while (!d.isAfter(end)) {
                assertEquals("$cadence anchor=$anchor start=$start k=$k", CalOracle.occurrence(cadence.key, start, anchor, k), d)
                d = cadence.advance(d, anchor); k++; occurrences++
            }
            // no skipped/duplicated months for month-based cadences
            if (cadence == Cadence.MONTHLY) assertEquals(361L, k)
        }
        println("SCALE recurring-advance occurrences=$occurrences time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }

    @Test fun `1M random jumps - firstOnOrAfter equals the oracle's first occurrence on or after`() {
        val rnd = Random(23)
        val t0 = System.nanoTime()
        repeat(1_000_000) {
            val cadence = Cadence.entries[rnd.nextInt(Cadence.entries.size)]
            val anchor = rnd.nextInt(1, 32)
            val start = if (cadence.isMonthBased) startFor(cadence, YearMonth.of(1990, 1).plusMonths(rnd.nextLong(0, 480)), anchor)
                else LocalDate.of(1990, 1, 1).plusDays(rnd.nextLong(0, 365L * 40))
            val from = start.plusDays(rnd.nextLong(-30, 365L * 30))
            val got = cadence.firstOnOrAfter(start, from, anchor)
            // oracle: closed-form index then a local search (no app code)
            val expected = oracleFirstOnOrAfter(cadence, start, anchor, from)
            if (got != expected) throw AssertionError("$cadence anchor=$anchor start=$start from=$from got=$got expected=$expected")
        }
        println("SCALE recurring-firstOnOrAfter n=1000000 time=${(System.nanoTime() - t0) / 1_000_000}ms")
    }

    private fun oracleFirstOnOrAfter(c: Cadence, start: LocalDate, anchor: Int, from: LocalDate): LocalDate {
        if (!start.isBefore(from)) return start
        val days = com.finora.app.core.time.ChronoUnit.DAYS.between(start, from)
        var k = when (c) {
            Cadence.DAILY -> days
            Cadence.WEEKLY -> days / 7
            Cadence.BIWEEKLY -> days / 14
            Cadence.MONTHLY -> days / 31
            Cadence.BIMONTHLY -> days / 62
            Cadence.YEARLY -> days / 366
        }
        while (CalOracle.occurrence(c.key, start, anchor, k).isBefore(from)) k++
        return CalOracle.occurrence(c.key, start, anchor, k)
    }

    @Test fun `calculateNextOccurrence honours the end date`() {
        val rnd = Random(29)
        repeat(100_000) {
            val cadence = Cadence.entries[rnd.nextInt(Cadence.entries.size)]
            val anchor = rnd.nextInt(1, 32)
            val start = startFor(cadence, YearMonth.of(2000, 1).plusMonths(rnd.nextLong(0, 300)), anchor)
            val from = start.plusDays(rnd.nextLong(0, 4000))
            val ech = start.plusDays(rnd.nextLong(0, 4000))
            val rule = RecurringRule(id = 1, label = "", type = TransactionType.EXPENSE, amountPositive = 1, cadence = cadence,
                nextDate = startMs(start), echeanceDate = startMs(ech), anchorDay = anchor)
            val o = oracleFirstOnOrAfter(cadence, start, anchor, from).takeIf { !it.isAfter(ech) }
            assertEquals("$cadence $anchor $start from=$from ech=$ech", o, rule.calculateNextOccurrence(from))
        }
    }

    @Test fun `onboarding first due after today equals oracle (no charge for today or earlier)`() {
        val rnd = Random(31)
        repeat(100_000) {
            val cadence = Cadence.entries[rnd.nextInt(Cadence.entries.size)]
            val anchor = rnd.nextInt(1, 32)
            val today = LocalDate.of(2026, 1, 1).plusDays(rnd.nextLong(0, 1500))
            val start = if (cadence.isMonthBased) startFor(cadence, YearMonth.from(today).plusMonths(rnd.nextLong(-24, 3)), anchor)
                else today.plusDays(rnd.nextLong(-700, 60))
            val rule = RecurringRule(id = 1, label = "", type = TransactionType.EXPENSE, amountPositive = 1, cadence = cadence, nextDate = startMs(start), anchorDay = anchor)
            val got = Instant.ofEpochMilli(OnboardingMath.firstDueAfterToday(rule, today, zone)).atZone(zone).toLocalDate()
            assertEquals("$cadence $anchor start=$start today=$today", oracleFirstOnOrAfter(cadence, start, anchor, today.plusDays(1)), got)
        }
    }

    private fun process(rules: List<RecurringRule>): Pair<FakeTxRepo, FakeRuleRepo> = runBlocking {
        val tx = FakeTxRepo(); val rr = FakeRuleRepo(rules)
        ProcessRecurringRulesUseCase(rr, tx, ResolveDefaultCategoryIdUseCase(FakeCategoryRepo()), FakeDebtRepo()).invoke()
        tx to rr
    }

    @Test fun `catch-up after up to 30 years offline - bounded, no duplicates, matches oracle`() {
        val today = LocalDate.now(zone)
        val floor = today.minusDays(ProcessRecurringRulesUseCase.MAX_BACKFILL_DAYS)
        val rnd = Random(37)
        val rules = ArrayList<RecurringRule>()
        var id = 0L
        for (cadence in Cadence.entries) for (anchor in listOf(1, 15, 28, 29, 30, 31)) for (yearsBack in listOf(0, 1, 2, 3, 10, 30)) {
            val back = yearsBack * 365L + rnd.nextLong(0, 40)
            val start = if (cadence.isMonthBased) startFor(cadence, YearMonth.from(today.minusDays(back)), anchor) else today.minusDays(back)
            rules += RecurringRule(id = ++id, label = "r$id", type = if (id % 2 == 0L) TransactionType.INCOME else TransactionType.EXPENSE,
                amountPositive = rnd.nextLong(1, 999_999_999_999L), cadence = cadence, nextDate = startMs(start), anchorDay = anchor)
        }
        val t0 = System.nanoTime()
        val (tx, rr) = process(rules)
        println("SCALE recurring-catchup rules=${rules.size} inserted=${tx.rows.size} time=${(System.nanoTime() - t0) / 1_000_000}ms")
        val byRule = tx.rows.groupBy { it.recurringRuleId!! }
        for (r in rules) {
            val start = Instant.ofEpochMilli(r.nextDate).atZone(zone).toLocalDate()
            val all = CalOracle.occurrencesBetween(r.cadence.key, start, r.anchorDay!!, start, today)
            val expected = all.filter { !it.isBefore(floor) }
            val got = byRule[r.id].orEmpty().map { Instant.ofEpochMilli(it.occurredAt).atZone(zone).toLocalDate() }.sorted()
            assertEquals("rule ${r.id} ${r.cadence} anchor=${r.anchorDay} start=$start", expected, got)
            assertEquals(got.size, got.toSet().size)
            val after = Instant.ofEpochMilli(rr.flow.value.first { it.id == r.id }.nextDate).atZone(zone).toLocalDate()
            assertEquals(oracleFirstOnOrAfter(r.cadence, start, r.anchorDay!!, today.plusDays(1)), after)
        }
        val (tx2, _) = process(rr.flow.value)
        assertEquals("second run books nothing", 0, tx2.rows.size)
    }
}
