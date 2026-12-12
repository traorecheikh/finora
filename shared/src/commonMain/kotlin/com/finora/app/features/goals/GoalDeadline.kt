package com.finora.app.features.goals

import com.finora.app.core.time.Instant
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.ZoneOffset
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.time.ChronoUnit
import com.finora.app.core.compat.Locale

/**
 * Deadline math shared by the new-goal flow, the edit sheet and the goal detail, so the
 * "X par mois" shown when choosing a date is the one shown afterwards.
 */
object GoalDeadline {

    /**
     * Months of saving left until [deadline], this month included: whole calendar months,
     * rounded up, never less than 1 (a 7-week deadline is 2 months, not 0; a deadline
     * today or already past is 1, so nothing divides by zero). A deadline picked as
     * "dans 6 mois" gives exactly 6.
     */
    fun monthsLeft(today: LocalDate, deadline: LocalDate): Long {
        if (!deadline.isAfter(today)) return 1L
        val whole = ChronoUnit.MONTHS.between(today, deadline)
        val partial = if (today.plusMonths(whole).isBefore(deadline)) 1L else 0L
        return (whole + partial).coerceAtLeast(1L)
    }

    /**
     * Amount to set aside each month to have [remaining] by [deadline]. Rounded up, so
     * following the advice reaches the target. 0 when nothing is left.
     */
    fun monthlyEffort(remaining: Long, today: LocalDate, deadline: LocalDate): Long {
        if (remaining <= 0L) return 0L
        val months = monthsLeft(today, deadline)
        // remaining + months - 1 could overflow for huge amounts: divide first.
        return remaining / months + if (remaining % months != 0L) 1L else 0L
    }

    /** "15 août 2027", "1er mars 2027": the deadline in words. */
    fun label(date: LocalDate): String =
        if (date.dayOfMonth == 1) "1er " + MONTH_YEAR.format(date) else DAY_MONTH_YEAR.format(date)

    /** Stored deadline (start of the day, device zone) to a date. */
    fun fromMillis(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** Date to the stored deadline: start of the day in the device zone. */
    fun toMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    /** The Material date picker works in UTC midnights: read them in UTC, or the day can shift. */
    fun fromPickerMillis(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

    fun toPickerMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private val DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
    private val MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
}

/**
 * What is left each pay cycle for the goals, the same on the list and on a goal's page: income
 * minus spending since the last payday, without the opening balance (it is not monthly money).
 */
internal object GoalPace {
    /** Transactions to observe: from a month before this one, enough to hold any pay cycle. */
    fun observeFromMs(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        today.withDayOfMonth(1).minusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun monthlySurplus(transactions: List<com.finora.app.domain.model.Transaction>, payday: Int, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long {
        val cycle = com.finora.app.features.budgets.BudgetPeriods.window(com.finora.app.domain.model.BudgetPeriod.MONTHLY, payday, today)
        val (income, expense) = com.finora.app.features.home.HomeViewModel.cycleFlow(transactions, cycle.startMs(zone), cycle.endMs(zone))
        return income - expense
    }

    /** On track: the deadline is ahead and what is left each month covers the monthly effort. */
    fun isOnTrack(remaining: Long, today: LocalDate, deadline: LocalDate, monthlySurplus: Long): Boolean =
        remaining <= 0L || (!deadline.isBefore(today) && monthlySurplus > 0L &&
            GoalDeadline.monthlyEffort(remaining, today, deadline) <= monthlySurplus)

    /** When the goal is reached at this pace: [remaining] spread over [monthlySurplus] a month. */
    fun reachDate(remaining: Long, today: LocalDate, monthlySurplus: Long): LocalDate? = when {
        remaining <= 0L -> today
        monthlySurplus <= 0L -> null
        else -> today.plusMonths(remaining / monthlySurplus + if (remaining % monthlySurplus != 0L) 1L else 0L)
    }
}
