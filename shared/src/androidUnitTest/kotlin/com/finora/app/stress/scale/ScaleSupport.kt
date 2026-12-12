package com.finora.app.stress.scale

import com.finora.app.domain.model.Transaction
import com.finora.app.domain.model.TransactionType
import org.junit.After
import org.junit.Before
import java.math.BigInteger
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.ZoneId
import java.util.TimeZone

/**
 * Base for the scale tests: every test runs with the device zone Africa/Dakar (UTC+0, no DST),
 * the zone of the app's users, and restores the JVM default afterwards.
 */
abstract class DakarTest {
    private val saved: TimeZone = TimeZone.getDefault()
    protected val zone: ZoneId = ZoneId.of("Africa/Dakar")

    @Before fun setDakar() { TimeZone.setDefault(TimeZone.getTimeZone(zone.id)) }
    @After fun restoreZone() { TimeZone.setDefault(saved) }

    protected fun ms(d: LocalDate, hour: Int = 12, minute: Int = 0): Long =
        d.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    protected fun startMs(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()

    protected fun tx(
        d: LocalDate, amount: Long, type: TransactionType = TransactionType.EXPENSE,
        cat: Long = 2, hour: Int = 12, minute: Int = 0, merchant: String? = null, id: Long = 0, source: String = "manual"
    ) = Transaction(
        id = id, occurredAt = ms(d, hour, minute), amountPositive = amount, type = type, categoryId = cat,
        merchant = merchant, normalizedMerchant = merchant, source = source
    )
}

/** Timing / memory harness: run [block] for each N, print one SCALE line per N. */
object Scale {
    data class Sample(val n: Int, val ms: Long, val mb: Long)

    fun usedMb(): Long { val rt = Runtime.getRuntime(); return (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024) }

    /**
     * Measures [run] on inputs built by [build] for each size. Input building is not timed.
     * Stops early once a run exceeds [stopAboveMs] (to measure super-linear curves safely).
     */
    fun <I> curve(
        label: String,
        sizes: List<Int> = listOf(10_000, 100_000, 1_000_000),
        stopAboveMs: Long = 30_000,
        build: (Int) -> I,
        run: (I) -> Unit
    ): List<Sample> {
        val out = mutableListOf<Sample>()
        // JIT warm-up on a small input.
        run(build(sizes.first().coerceAtMost(2_000)))
        for (n in sizes) {
            val input = build(n)
            System.gc()
            val before = usedMb()
            val t0 = System.nanoTime()
            run(input)
            val elapsed = (System.nanoTime() - t0) / 1_000_000
            val mb = (usedMb() - before).coerceAtLeast(0)
            out += Sample(n, elapsed, mb)
            println("SCALE $label n=$n time=${elapsed}ms heapDelta~${mb}MB")
            if (elapsed > stopAboveMs) break
        }
        val under1 = out.filter { it.ms < 1_000 }.maxOfOrNull { it.n }
        val under5 = out.filter { it.ms < 5_000 }.maxOfOrNull { it.n }
        println("SCALE-LIMIT $label maxN<1s=${under1 ?: "<${sizes.first()}"} maxN<5s=${under5 ?: "<${sizes.first()}"}")
        return out
    }
}

/** Independent calendar oracle (java.time only, no app code). */
object CalOracle {
    /** Day [anchor] (1..31) clamped to the month length. */
    fun clamp(ym: YearMonth, anchor: Int): LocalDate = ym.atDay(minOf(anchor, ym.lengthOfMonth()))

    /** Start of the payday cycle containing [d]: latest clamp(payday, m) <= d. */
    fun cycleStart(d: LocalDate, payday: Int): LocalDate {
        var ym = YearMonth.from(d)
        while (true) {
            val p = clamp(ym, payday)
            if (!p.isAfter(d)) return p
            ym = ym.minusMonths(1)
        }
    }

    /** Next payday strictly after [d]. */
    fun nextPaydayAfter(d: LocalDate, payday: Int): LocalDate {
        var ym = YearMonth.from(d)
        while (true) {
            val p = clamp(ym, payday)
            if (p.isAfter(d)) return p
            ym = ym.plusMonths(1)
        }
    }

    fun mondayOf(d: LocalDate): LocalDate {
        var x = d
        while (x.dayOfWeek != com.finora.app.core.time.DayOfWeek.MONDAY) x = x.minusDays(1)
        return x
    }

    /**
     * k-th occurrence (k >= 0) of a schedule that starts on [start], per the documented contract:
     * DAILY +k days, WEEKLY +7k, BIWEEKLY +14k; month-based cadences land on [anchor] clamped to
     * the month, k*step months after the start month (the start itself is occurrence 0).
     */
    fun occurrence(cadence: String, start: LocalDate, anchor: Int, k: Long): LocalDate = when (cadence) {
        "daily" -> start.plusDays(k)
        "weekly" -> start.plusDays(7 * k)
        "biweekly" -> start.plusDays(14 * k)
        else -> {
            if (k == 0L) start else {
                val step = when (cadence) { "monthly" -> 1L; "bimonthly" -> 2L; else -> 12L }
                clamp(YearMonth.from(start).plusMonths(step * k), anchor)
            }
        }
    }

    /** All occurrences in [from, to] (inclusive), in order. */
    fun occurrencesBetween(cadence: String, start: LocalDate, anchor: Int, from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var k = 0L
        while (true) {
            val d = occurrence(cadence, start, anchor, k)
            if (d.isAfter(to)) break
            if (!d.isBefore(from)) out += d
            k++
        }
        return out
    }
}

fun big(x: Long): BigInteger = BigInteger.valueOf(x)
