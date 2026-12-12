package com.finora.app.features.recurring

import com.finora.app.domain.model.Cadence
import com.finora.app.core.time.LocalDate
import com.finora.app.core.time.YearMonth
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.compat.Locale

/**
 * Schedule maths for the recurring-payment sheet: "the 14th of each month, starting next month".
 * Pure, so the sheet and the tests agree on every date.
 */
internal object RuleSchedule {
    /** [day] (1..31) in [month], clamped to its length: 31 = last day of the month. */
    fun dayIn(month: YearMonth, day: Int): LocalDate =
        month.atDay(day.coerceIn(1, 31).coerceAtMost(month.lengthOfMonth()))

    /** First date on [day] that is [today] or later. */
    fun nextOn(today: LocalDate, day: Int): LocalDate {
        val month = YearMonth.from(today)
        val thisMonth = dayIn(month, day)
        return if (thisMonth.isBefore(today)) dayIn(month.plusMonths(1), day) else thisMonth
    }

    /**
     * The start dates offered for [day]: the next one, and the one a month later (for "already
     * paid this month, it starts next month"). [current] (an edited rule's date on that day) is
     * kept so the selection is always visible.
     */
    fun startOptions(today: LocalDate, day: Int, current: LocalDate? = null): List<LocalDate> {
        val first = nextOn(today, day)
        val options = listOf(first, dayIn(YearMonth.from(first).plusMonths(1), day))
        val keep = current?.takeIf { !it.isBefore(today) && it == dayIn(YearMonth.from(it), day) }
        return (options + listOfNotNull(keep)).distinct().sorted()
    }

    /** The day a month-based rule falls on, as people say it: "1er", "14", "dernier jour". */
    fun dayWords(day: Int): String = when (day) {
        1 -> "1er"
        31 -> "dernier jour"
        else -> day.toString()
    }

    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
    private val dayMonthYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
    private val weekday = DateTimeFormatter.ofPattern("EEEE", Locale.FRENCH)

    /** "14 janvier" (with the year when it is not this year's), "1er mars". */
    fun dateWords(date: LocalDate, today: LocalDate): String {
        val s = (if (date.year == today.year) dayMonth else dayMonthYear).format(date)
        return if (date.dayOfMonth == 1) "1er" + s.removePrefix("1") else s
    }

    /** Short chip label: "Aujourd'hui", "Demain", "14 janv.". */
    fun chipWords(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Aujourd'hui"
        today.plusDays(1) -> "Demain"
        else -> dateWords(date, today)
    }

    /**
     * The whole schedule in one sentence, so the user sees exactly what will be booked:
     * "Le 14 de chaque mois, à partir du 14 janvier." Null until a start date is known.
     */
    fun summary(cadence: Cadence, anchorDay: Int, first: LocalDate?, today: LocalDate): String? {
        first ?: return null
        val from = if (first == today) "à partir d'aujourd'hui" else "à partir du ${dateWords(first, today)}"
        val day = anchorDay.coerceIn(1, 31)
        val onDay = if (day == 31) "Le dernier jour" else "Le ${dayWords(day)}"
        val rhythm = when (cadence) {
            Cadence.MONTHLY -> "$onDay de chaque mois"
            Cadence.BIMONTHLY -> "$onDay du mois, tous les 2 mois"
            Cadence.WEEKLY -> "Chaque ${weekday.format(first)}"
            Cadence.BIWEEKLY -> "Un ${weekday.format(first)} sur deux"
            Cadence.YEARLY -> "Chaque année le ${dayMonth.format(first).let { if (first.dayOfMonth == 1) "1er" + it.removePrefix("1") else it }}"
            Cadence.DAILY -> "Chaque jour"
        }
        // A start today is booked at once: say so, it changes the balance right away.
        val now = if (first == today) " Le premier paiement est ajouté à vos opérations dès aujourd'hui." else ""
        return "$rhythm, $from.$now"
    }
}
