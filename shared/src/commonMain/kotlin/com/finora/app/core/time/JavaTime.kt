@file:Suppress("unused", "MemberVisibilityCanBePrivate")

package com.finora.app.core.time

// A small, multiplatform mirror of the java.time API that Finora uses, built on
// kotlinx-datetime. Names and semantics follow java.time so shared code reads the same
// as the original Android code; only the subset the app needs is implemented.

import com.finora.app.core.compat.Locale
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.Instant as KInstant
import kotlinx.datetime.LocalDate as KLocalDate
import kotlinx.datetime.LocalDateTime as KLocalDateTime

// ---------------------------------------------------------------------------------- zones

open class ZoneId internal constructor(internal val tz: TimeZone) {
    val id: String get() = tz.id
    override fun equals(other: Any?) = other is ZoneId && other.tz == tz
    override fun hashCode() = tz.hashCode()
    override fun toString() = tz.id

    companion object {
        fun systemDefault(): ZoneId = ZoneId(TimeZone.currentSystemDefault())
        fun of(id: String): ZoneId = if (id == "Z" || id == "UTC") ZoneOffset.UTC else ZoneId(TimeZone.of(id))
    }
}

class ZoneOffset private constructor() : ZoneId(TimeZone.UTC) {
    companion object {
        val UTC: ZoneOffset = ZoneOffset()
    }
}

// ---------------------------------------------------------------------------------- enums

enum class TextStyle { FULL, FULL_STANDALONE, SHORT, SHORT_STANDALONE, NARROW, NARROW_STANDALONE }

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    /** ISO value, Monday = 1 … Sunday = 7. */
    val value: Int get() = ordinal + 1

    fun getDisplayName(style: TextStyle, locale: Locale): String = FrenchNames.day(this, style)

    fun plus(days: Long): DayOfWeek = entries[((ordinal + days % 7 + 7) % 7).toInt()]

    companion object {
        fun of(value: Int): DayOfWeek = entries[value - 1]
    }
}

enum class Month {
    JANUARY, FEBRUARY, MARCH, APRIL, MAY, JUNE, JULY, AUGUST, SEPTEMBER, OCTOBER, NOVEMBER, DECEMBER;

    val value: Int get() = ordinal + 1

    fun getDisplayName(style: TextStyle, locale: Locale): String = FrenchNames.month(this, style)

    fun length(leapYear: Boolean): Int = when (this) {
        FEBRUARY -> if (leapYear) 29 else 28
        APRIL, JUNE, SEPTEMBER, NOVEMBER -> 30
        else -> 31
    }

    companion object {
        fun of(value: Int): Month = entries[value - 1]
    }
}

internal object FrenchNames {
    private val months = listOf(
        "janvier", "février", "mars", "avril", "mai", "juin",
        "juillet", "août", "septembre", "octobre", "novembre", "décembre",
    )
    private val monthsShort = listOf(
        "janv.", "févr.", "mars", "avr.", "mai", "juin",
        "juil.", "août", "sept.", "oct.", "nov.", "déc.",
    )
    private val days = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
    private val daysShort = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")

    fun month(m: Month, style: TextStyle) = when (style) {
        TextStyle.FULL, TextStyle.FULL_STANDALONE -> months[m.ordinal]
        TextStyle.SHORT, TextStyle.SHORT_STANDALONE -> monthsShort[m.ordinal]
        else -> months[m.ordinal].take(1).uppercase()
    }

    fun day(d: DayOfWeek, style: TextStyle) = when (style) {
        TextStyle.FULL, TextStyle.FULL_STANDALONE -> days[d.ordinal]
        TextStyle.SHORT, TextStyle.SHORT_STANDALONE -> daysShort[d.ordinal]
        else -> days[d.ordinal].take(1).uppercase()
    }
}

// -------------------------------------------------------------------------------- instant

class Instant private constructor(private val epochMs: Long) : Comparable<Instant> {
    fun toEpochMilli(): Long = epochMs
    val epochSecond: Long get() = Math2.floorDiv(epochMs, 1000L)

    fun atZone(zone: ZoneId): ZonedDateTime =
        ZonedDateTime(KInstant.fromEpochMilliseconds(epochMs).toLocalDateTime(zone.tz).let(::LocalDateTime), zone)

    fun isBefore(other: Instant) = epochMs < other.epochMs
    fun isAfter(other: Instant) = epochMs > other.epochMs
    fun plusMillis(ms: Long) = Instant(epochMs + ms)
    fun minusMillis(ms: Long) = Instant(epochMs - ms)
    fun plusSeconds(s: Long) = Instant(epochMs + s * 1000)
    fun minusSeconds(s: Long) = Instant(epochMs - s * 1000)
    val nano: Int get() = (Math2.floorMod(epochMs, 1000L) * 1_000_000).toInt()
    fun plus(d: Duration) = Instant(epochMs + d.toMillis())
    fun minus(d: Duration) = Instant(epochMs - d.toMillis())
    fun plus(amount: Long, unit: ChronoUnit) = Instant(epochMs + amount * unit.millis())
    fun minus(amount: Long, unit: ChronoUnit) = Instant(epochMs - amount * unit.millis())

    override fun compareTo(other: Instant) = epochMs.compareTo(other.epochMs)
    override fun equals(other: Any?) = other is Instant && other.epochMs == epochMs
    override fun hashCode() = epochMs.hashCode()
    override fun toString() = KInstant.fromEpochMilliseconds(epochMs).toString()

    companion object {
        val EPOCH: Instant = Instant(0)
        fun ofEpochMilli(ms: Long) = Instant(ms)
        fun ofEpochSecond(s: Long) = Instant(s * 1000)
        fun now(): Instant = Instant(Clock.System.now().toEpochMilliseconds())
        fun parse(text: String): Instant = Instant(KInstant.parse(text).toEpochMilliseconds())
    }
}

// ------------------------------------------------------------------------------ localdate

class LocalDate internal constructor(internal val d: KLocalDate) : Comparable<LocalDate> {
    val year: Int get() = d.year
    val monthValue: Int get() = d.monthNumber
    val month: Month get() = Month.of(d.monthNumber)
    val dayOfMonth: Int get() = d.dayOfMonth
    val dayOfYear: Int get() = d.dayOfYear
    val dayOfWeek: DayOfWeek get() = DayOfWeek.of(d.dayOfWeek.isoDayNumber)
    val isLeapYear: Boolean get() = isLeap(d.year)

    fun lengthOfMonth(): Int = month.length(isLeapYear)
    fun lengthOfYear(): Int = if (isLeapYear) 366 else 365
    fun toEpochDay(): Long = d.toEpochDays().toLong()

    fun plusDays(n: Long) = LocalDate(d.plus(n, DateTimeUnit.DAY))
    fun minusDays(n: Long) = plusDays(-n)
    fun plusWeeks(n: Long) = plusDays(n * 7)
    fun minusWeeks(n: Long) = plusDays(-n * 7)
    fun plusMonths(n: Long) = LocalDate(d.plus(n, DateTimeUnit.MONTH))
    fun minusMonths(n: Long) = plusMonths(-n)
    fun plusYears(n: Long) = plusMonths(n * 12)
    fun minusYears(n: Long) = plusMonths(-n * 12)
    fun plus(n: Long, unit: ChronoUnit): LocalDate = when (unit) {
        ChronoUnit.DAYS -> plusDays(n)
        ChronoUnit.WEEKS -> plusWeeks(n)
        ChronoUnit.MONTHS -> plusMonths(n)
        ChronoUnit.YEARS -> plusYears(n)
        else -> error("Unsupported unit $unit for LocalDate")
    }
    fun minus(n: Long, unit: ChronoUnit) = plus(-n, unit)

    fun withDayOfMonth(day: Int) = of(year, monthValue, day)
    fun withMonth(month: Int) = of(year, month, minOf(dayOfMonth, Month.of(month).length(isLeapYear)))
    fun withYear(year: Int) = of(year, monthValue, minOf(dayOfMonth, month.length(isLeap(year))))
    fun withDayOfYear(day: Int) = of(year, 1, 1).plusDays(day - 1L)

    /** Same ISO week (Monday first), like `with(DayOfWeek)` in java.time. */
    fun with(dow: DayOfWeek) = plusDays((dow.value - dayOfWeek.value).toLong())

    fun atStartOfDay(): LocalDateTime = LocalDateTime(KLocalDateTime(d.year, d.monthNumber, d.dayOfMonth, 0, 0))
    fun atStartOfDay(zone: ZoneId): ZonedDateTime =
        Instant.ofEpochMilli(d.atStartOfDayIn(zone.tz).toEpochMilliseconds()).atZone(zone)
    fun atTime(time: LocalTime): LocalDateTime =
        LocalDateTime(KLocalDateTime(d.year, d.monthNumber, d.dayOfMonth, time.hour, time.minute, time.second))
    fun atTime(hour: Int, minute: Int): LocalDateTime = atTime(LocalTime.of(hour, minute))
    fun atTime(hour: Int, minute: Int, second: Int): LocalDateTime = atTime(LocalTime.of(hour, minute, second))
    fun with(adjuster: TemporalAdjuster): LocalDate = adjuster.adjustInto(this)

    fun isBefore(o: LocalDate) = d < o.d
    fun isAfter(o: LocalDate) = d > o.d
    fun isEqual(o: LocalDate) = d == o.d
    fun until(end: LocalDate, unit: ChronoUnit): Long = unit.between(this, end)

    fun format(f: DateTimeFormatter) = f.format(this)

    override fun compareTo(other: LocalDate) = d.compareTo(other.d)
    override fun equals(other: Any?) = other is LocalDate && other.d == d
    override fun hashCode() = d.hashCode()
    override fun toString() = d.toString()

    companion object {
        val MIN: LocalDate = LocalDate(KLocalDate(-9999, 1, 1))
        val MAX: LocalDate = LocalDate(KLocalDate(9999, 12, 31))
        val EPOCH: LocalDate = LocalDate(KLocalDate(1970, 1, 1))
        fun now(): LocalDate = now(ZoneId.systemDefault())
        fun now(zone: ZoneId): LocalDate = Instant.now().atZone(zone).toLocalDate()
        fun of(year: Int, month: Int, day: Int) = LocalDate(KLocalDate(year, month, day))
        fun of(year: Int, month: Month, day: Int) = of(year, month.value, day)
        fun ofEpochDay(day: Long) = LocalDate(KLocalDate.fromEpochDays(day.toInt()))
        fun ofInstant(instant: Instant, zone: ZoneId) = instant.atZone(zone).toLocalDate()
        fun parse(text: CharSequence): LocalDate = try {
            LocalDate(KLocalDate.parse(text.toString()))
        } catch (e: IllegalArgumentException) {
            throw DateTimeParseException("Cannot parse date: $text", text, 0)
        }
        fun parse(text: CharSequence, formatter: DateTimeFormatter): LocalDate = formatter.parseDate(text.toString())
    }
}

internal fun isLeap(year: Int) = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

// ------------------------------------------------------------------- localtime & datetime

class LocalTime private constructor(val hour: Int, val minute: Int, val second: Int) : Comparable<LocalTime> {
    val nano: Int get() = 0
    fun format(f: DateTimeFormatter) = f.format(this)
    fun isBefore(o: LocalTime) = this < o
    fun isAfter(o: LocalTime) = this > o
    fun toSecondOfDay() = hour * 3600 + minute * 60 + second
    override fun compareTo(other: LocalTime) = toSecondOfDay().compareTo(other.toSecondOfDay())
    override fun equals(other: Any?) = other is LocalTime && other.toSecondOfDay() == toSecondOfDay()
    override fun hashCode() = toSecondOfDay()
    override fun toString() = "${hour.pad2()}:${minute.pad2()}" + if (second != 0) ":${second.pad2()}" else ""

    companion object {
        val MIDNIGHT = LocalTime(0, 0, 0)
        val NOON = LocalTime(12, 0, 0)
        fun of(hour: Int, minute: Int, second: Int = 0): LocalTime {
            require(hour in 0..23 && minute in 0..59 && second in 0..59) { "Invalid time $hour:$minute:$second" }
            return LocalTime(hour, minute, second)
        }
        fun now(): LocalTime = now(ZoneId.systemDefault())
        fun now(zone: ZoneId): LocalTime = Instant.now().atZone(zone).toLocalTime()
    }
}

class LocalDateTime internal constructor(internal val dt: KLocalDateTime) : Comparable<LocalDateTime> {
    val year get() = dt.year
    val monthValue get() = dt.monthNumber
    val month: Month get() = Month.of(dt.monthNumber)
    val dayOfMonth get() = dt.dayOfMonth
    val dayOfWeek: DayOfWeek get() = DayOfWeek.of(dt.dayOfWeek.isoDayNumber)
    val hour get() = dt.hour
    val minute get() = dt.minute
    val second get() = dt.second
    val nano get() = dt.nanosecond

    fun toLocalDate() = LocalDate(dt.date)
    fun toLocalTime() = LocalTime.of(dt.hour, dt.minute, dt.second)
    fun atZone(zone: ZoneId): ZonedDateTime = ZonedDateTime(this, zone)
    fun format(f: DateTimeFormatter) = f.format(this)
    fun plusMinutes(n: Long) = shiftMs(n * 60_000)
    fun plusHours(n: Long) = shiftMs(n * 3_600_000)
    fun plusDays(n: Long) = LocalDateTime(KLocalDateTime(toLocalDate().plusDays(n).d, dt.time))
    fun minusDays(n: Long) = plusDays(-n)
    private fun shiftMs(ms: Long) = LocalDateTime(
        KInstant.fromEpochMilliseconds(dt.toInstant(TimeZone.UTC).toEpochMilliseconds() + ms).toLocalDateTime(TimeZone.UTC)
    )
    fun isBefore(o: LocalDateTime) = dt < o.dt
    fun isAfter(o: LocalDateTime) = dt > o.dt
    override fun compareTo(other: LocalDateTime) = dt.compareTo(other.dt)
    override fun equals(other: Any?) = other is LocalDateTime && other.dt == dt
    override fun hashCode() = dt.hashCode()
    override fun toString() = dt.toString()

    companion object {
        fun of(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0) =
            LocalDateTime(KLocalDateTime(year, month, day, hour, minute, second))
        fun of(date: LocalDate, time: LocalTime) = date.atTime(time)
        fun now(zone: ZoneId = ZoneId.systemDefault()) = Instant.now().atZone(zone).toLocalDateTime()
        fun ofInstant(instant: Instant, zone: ZoneId) = instant.atZone(zone).toLocalDateTime()
    }
}

class ZonedDateTime internal constructor(private val local: LocalDateTime, val zone: ZoneId) : Comparable<ZonedDateTime> {
    val year get() = local.year
    val monthValue get() = local.monthValue
    val month get() = local.month
    val dayOfMonth get() = local.dayOfMonth
    val dayOfWeek get() = local.dayOfWeek
    val hour get() = local.hour
    val minute get() = local.minute
    val second get() = local.second
    val nano get() = local.nano

    fun toInstant(): Instant = Instant.ofEpochMilli(local.dt.toInstant(zone.tz).toEpochMilliseconds())
    fun toLocalDate() = local.toLocalDate()
    fun toLocalTime() = local.toLocalTime()
    fun toLocalDateTime() = local
    fun format(f: DateTimeFormatter) = f.format(local)
    fun plusDays(n: Long) = toLocalDate().plusDays(n).atTime(toLocalTime()).atZone(zone)
    fun minusDays(n: Long) = plusDays(-n)
    fun plusMonths(n: Long) = toLocalDate().plusMonths(n).atTime(toLocalTime()).atZone(zone)
    fun withDayOfMonth(day: Int) = toLocalDate().withDayOfMonth(day).atTime(toLocalTime()).atZone(zone)
    fun isBefore(o: ZonedDateTime) = toInstant().isBefore(o.toInstant())
    fun isAfter(o: ZonedDateTime) = toInstant().isAfter(o.toInstant())
    override fun compareTo(other: ZonedDateTime) = toInstant().compareTo(other.toInstant())
    override fun equals(other: Any?) = other is ZonedDateTime && other.local == local && other.zone == zone
    override fun hashCode() = local.hashCode() * 31 + zone.hashCode()
    override fun toString() = "$local[$zone]"

    companion object {
        fun now(zone: ZoneId = ZoneId.systemDefault()) = Instant.now().atZone(zone)
        fun ofInstant(instant: Instant, zone: ZoneId) = instant.atZone(zone)
    }
}

// ------------------------------------------------------------------------------ yearmonth

class YearMonth private constructor(val year: Int, val monthValue: Int) : Comparable<YearMonth> {
    val month: Month get() = Month.of(monthValue)
    fun lengthOfMonth() = month.length(isLeap(year))
    fun atDay(day: Int) = LocalDate.of(year, monthValue, day)
    fun atEndOfMonth() = atDay(lengthOfMonth())
    fun isValidDay(day: Int) = day in 1..lengthOfMonth()
    fun plusMonths(n: Long): YearMonth {
        val total = year * 12L + (monthValue - 1) + n
        return YearMonth(Math2.floorDiv(total, 12L).toInt(), Math2.floorMod(total, 12L).toInt() + 1)
    }
    fun minusMonths(n: Long) = plusMonths(-n)
    fun plusYears(n: Long) = plusMonths(n * 12)
    fun minusYears(n: Long) = plusMonths(-n * 12)
    fun isBefore(o: YearMonth) = this < o
    fun isAfter(o: YearMonth) = this > o
    fun format(f: DateTimeFormatter) = f.format(atDay(1))
    internal fun index() = year * 12L + (monthValue - 1)
    override fun compareTo(other: YearMonth) = index().compareTo(other.index())
    override fun equals(other: Any?) = other is YearMonth && other.index() == index()
    override fun hashCode() = index().hashCode()
    override fun toString() = "$year-${monthValue.pad2()}"

    companion object {
        fun of(year: Int, month: Int): YearMonth {
            require(month in 1..12) { "Invalid month $month" }
            return YearMonth(year, month)
        }
        fun of(year: Int, month: Month) = of(year, month.value)
        fun now(): YearMonth = now(ZoneId.systemDefault())
        fun now(zone: ZoneId): YearMonth = from(LocalDate.now(zone))
        fun from(date: LocalDate) = YearMonth(date.year, date.monthValue)
        fun from(date: ZonedDateTime) = YearMonth(date.year, date.monthValue)
        fun from(date: LocalDateTime) = YearMonth(date.year, date.monthValue)
        fun parse(text: String): YearMonth {
            val (y, m) = text.split("-").let { it[0].toInt() to it[1].toInt() }
            return of(y, m)
        }
    }
}

// ------------------------------------------------------------------------------ adjusters

fun interface TemporalAdjuster {
    fun adjustInto(date: LocalDate): LocalDate
}

object TemporalAdjusters {
    fun previousOrSame(dow: DayOfWeek) = TemporalAdjuster { d -> d.minusDays(((d.dayOfWeek.value - dow.value + 7) % 7).toLong()) }
    fun previous(dow: DayOfWeek) = TemporalAdjuster { d -> d.minusDays(((d.dayOfWeek.value - dow.value + 6) % 7 + 1).toLong()) }
    fun nextOrSame(dow: DayOfWeek) = TemporalAdjuster { d -> d.plusDays(((dow.value - d.dayOfWeek.value + 7) % 7).toLong()) }
    fun next(dow: DayOfWeek) = TemporalAdjuster { d -> d.plusDays(((dow.value - d.dayOfWeek.value + 6) % 7 + 1).toLong()) }
    fun firstDayOfMonth() = TemporalAdjuster { d -> d.withDayOfMonth(1) }
    fun lastDayOfMonth() = TemporalAdjuster { d -> d.withDayOfMonth(d.lengthOfMonth()) }
}

// --------------------------------------------------------------------- units & durations

enum class ChronoUnit {
    MILLIS, SECONDS, MINUTES, HOURS, DAYS, WEEKS, MONTHS, YEARS;

    internal fun millis(): Long = when (this) {
        MILLIS -> 1L
        SECONDS -> 1_000L
        MINUTES -> 60_000L
        HOURS -> 3_600_000L
        DAYS -> 86_400_000L
        WEEKS -> 7 * 86_400_000L
        else -> error("$this has no fixed length")
    }

    fun between(start: LocalDate, end: LocalDate): Long = when (this) {
        DAYS -> end.toEpochDay() - start.toEpochDay()
        WEEKS -> (end.toEpochDay() - start.toEpochDay()) / 7
        MONTHS -> monthsBetween(start, end)
        YEARS -> monthsBetween(start, end) / 12
        else -> error("Unsupported unit $this for LocalDate")
    }

    fun between(start: YearMonth, end: YearMonth): Long = when (this) {
        MONTHS -> end.index() - start.index()
        YEARS -> (end.index() - start.index()) / 12
        else -> error("Unsupported unit $this for YearMonth")
    }

    fun between(start: Instant, end: Instant): Long = (end.toEpochMilli() - start.toEpochMilli()) / millis()

    fun between(start: ZonedDateTime, end: ZonedDateTime): Long = when (this) {
        MONTHS, YEARS -> between(start.toLocalDate(), end.toLocalDate())
        else -> between(start.toInstant(), end.toInstant())
    }

    fun between(start: LocalDateTime, end: LocalDateTime): Long =
        between(start.atZone(ZoneOffset.UTC), end.atZone(ZoneOffset.UTC))

    private fun monthsBetween(start: LocalDate, end: LocalDate): Long {
        var months = (end.year * 12L + end.monthValue) - (start.year * 12L + start.monthValue)
        if (months > 0 && end.dayOfMonth < start.dayOfMonth) months--
        if (months < 0 && end.dayOfMonth > start.dayOfMonth) months++
        return months
    }
}

class Duration private constructor(private val ms: Long) : Comparable<Duration> {
    fun toMillis() = ms
    fun toSeconds() = ms / 1_000
    val seconds: Long get() = ms / 1_000
    fun toMinutes() = ms / 60_000
    fun toHours() = ms / 3_600_000
    fun toDays() = ms / 86_400_000
    fun plus(o: Duration) = Duration(ms + o.ms)
    fun minus(o: Duration) = Duration(ms - o.ms)
    fun multipliedBy(n: Long) = Duration(ms * n)
    val isNegative get() = ms < 0
    override fun compareTo(other: Duration) = ms.compareTo(other.ms)
    override fun equals(other: Any?) = other is Duration && other.ms == ms
    override fun hashCode() = ms.hashCode()

    companion object {
        val ZERO = Duration(0)
        fun ofMillis(n: Long) = Duration(n)
        fun ofSeconds(n: Long) = Duration(n * 1_000)
        fun ofMinutes(n: Long) = Duration(n * 60_000)
        fun ofHours(n: Long) = Duration(n * 3_600_000)
        fun ofDays(n: Long) = Duration(n * 86_400_000)
        fun between(a: Instant, b: Instant) = Duration(b.toEpochMilli() - a.toEpochMilli())
    }
}

// ----------------------------------------------------------------------------- formatting

enum class ResolverStyle { STRICT, SMART, LENIENT }

class DateTimeParseException(message: String, val parsedString: CharSequence = "", val errorIndex: Int = 0) :
    IllegalArgumentException(message)

/**
 * Pattern formatter covering the letters Finora uses: d dd M MM MMM MMMM y yy yyyy u uuuu
 * E EEE EEEE H HH m mm s ss and 'quoted' literals. Month and day names are French.
 */
class DateTimeFormatter private constructor(private val pattern: String) {
    private val tokens: List<Token> = tokenize(pattern)

    fun withResolverStyle(style: ResolverStyle) = this
    fun withLocale(locale: Locale) = this
    fun withZone(zone: ZoneId) = this

    fun format(date: LocalDate): String = render(date.year, date.monthValue, date.dayOfMonth, date.dayOfWeek, 0, 0, 0)
    fun format(dt: LocalDateTime): String =
        render(dt.year, dt.monthValue, dt.dayOfMonth, dt.dayOfWeek, dt.hour, dt.minute, dt.second)
    fun format(dt: ZonedDateTime): String = format(dt.toLocalDateTime())
    fun format(t: LocalTime): String = render(1970, 1, 1, DayOfWeek.THURSDAY, t.hour, t.minute, t.second)
    fun format(ym: YearMonth): String = format(ym.atDay(1))

    private fun render(y: Int, mo: Int, d: Int, dow: DayOfWeek, h: Int, mi: Int, s: Int) = buildString {
        for (t in tokens) when (t) {
            is Token.Lit -> append(t.text)
            is Token.Field -> when (t.letter) {
                'd' -> append(if (t.count >= 2) d.pad2() else d.toString())
                'M', 'L' -> append(
                    when {
                        t.count >= 4 -> FrenchNames.month(Month.of(mo), TextStyle.FULL)
                        t.count == 3 -> FrenchNames.month(Month.of(mo), TextStyle.SHORT)
                        t.count == 2 -> mo.pad2()
                        else -> mo.toString()
                    }
                )
                'y', 'u' -> append(if (t.count == 2) (y % 100).pad2() else y.toString().padStart(t.count, '0'))
                'E' -> append(FrenchNames.day(dow, if (t.count >= 4) TextStyle.FULL else TextStyle.SHORT))
                'H' -> append(if (t.count >= 2) h.pad2() else h.toString())
                'm' -> append(if (t.count >= 2) mi.pad2() else mi.toString())
                's' -> append(if (t.count >= 2) s.pad2() else s.toString())
                else -> error("Unsupported pattern letter '${t.letter}' in \"$pattern\"")
            }
        }
    }

    /** Strict numeric parse, enough for ISO-like patterns such as uuuu-MM-dd. */
    internal fun parseDate(text: String): LocalDate {
        var pos = 0
        var y: Int? = null
        var m: Int? = null
        var d: Int? = null
        fun fail(): Nothing = throw DateTimeParseException("Text '$text' could not be parsed with \"$pattern\"", text, pos)
        for (t in tokens) when (t) {
            is Token.Lit -> {
                if (!text.startsWith(t.text, pos)) fail()
                pos += t.text.length
            }
            is Token.Field -> {
                val maxLen = if (t.letter == 'y' || t.letter == 'u') maxOf(t.count, 4) else maxOf(t.count, 2)
                val start = pos
                while (pos < text.length && pos - start < maxLen && text[pos].isDigit()) pos++
                if (pos == start || (t.count >= 2 && pos - start < t.count)) fail()
                val v = text.substring(start, pos).toInt()
                when (t.letter) {
                    'y', 'u' -> y = v
                    'M' -> m = v
                    'd' -> d = v
                    else -> fail()
                }
            }
        }
        if (pos != text.length || y == null || m == null || d == null) fail()
        return try { LocalDate.of(y!!, m!!, d!!) } catch (e: IllegalArgumentException) { fail() }
    }

    private sealed interface Token {
        data class Lit(val text: String) : Token
        data class Field(val letter: Char, val count: Int) : Token
    }

    companion object {
        val ISO_LOCAL_DATE: DateTimeFormatter = DateTimeFormatter("uuuu-MM-dd")
        val ISO_DATE: DateTimeFormatter = ISO_LOCAL_DATE
        fun ofPattern(pattern: String): DateTimeFormatter = DateTimeFormatter(pattern)
        fun ofPattern(pattern: String, locale: Locale): DateTimeFormatter = DateTimeFormatter(pattern)

        private fun tokenize(p: String): List<Token> {
            val out = mutableListOf<Token>()
            var i = 0
            val lit = StringBuilder()
            fun flush() { if (lit.isNotEmpty()) { out += Token.Lit(lit.toString()); lit.clear() } }
            while (i < p.length) {
                val c = p[i]
                when {
                    c == '\'' -> {
                        val end = p.indexOf('\'', i + 1).let { if (it < 0) p.length else it }
                        if (end == i + 1) lit.append('\'') else lit.append(p, i + 1, end)
                        i = end + 1
                    }
                    c.isLetter() -> {
                        flush()
                        var j = i
                        while (j < p.length && p[j] == c) j++
                        out += Token.Field(c, j - i)
                        i = j
                    }
                    else -> { lit.append(c); i++ }
                }
            }
            flush()
            return out
        }
    }
}

// ----------------------------------------------------------------------------- utilities

internal fun Int.pad2() = toString().padStart(2, '0')

internal object Math2 {
    fun floorDiv(a: Long, b: Long): Long { val q = a / b; return if ((a % b != 0L) && ((a xor b) < 0)) q - 1 else q }
    fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b
}

/** Converts between the java.time mirror and kotlinx-datetime at module edges. */
fun LocalDate.toKotlinLocalDate(): KLocalDate = d
fun KLocalDate.toFinoraLocalDate(): LocalDate = LocalDate(this)
