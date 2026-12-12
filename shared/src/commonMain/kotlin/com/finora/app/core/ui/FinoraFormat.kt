package com.finora.app.core.ui

import com.finora.app.core.time.Instant
import com.finora.app.core.time.ZoneId
import com.finora.app.core.time.DateTimeFormatter
import com.finora.app.core.compat.Locale

/** One French date style for the whole app: "5 déc. 2026" and "5 déc. 2026, 14:30". */
private val FRENCH = Locale.FRENCH
private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", FRENCH)
private val DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", FRENCH)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", FRENCH)

private fun Long.zoned() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

fun Long.formatDateFr(): String = DATE.format(zoned())
fun Long.formatDateTimeFr(): String = DATE_TIME.format(zoned())
fun Long.formatTimeFr(): String = TIME.format(zoned())

/**
 * Human date and time: "aujourd'hui à 21:55", "hier à 08:10", otherwise "9 déc. 2026, 21:55".
 * People think in days, not in timestamps.
 */
fun Long.formatRelativeDateTimeFr(today: com.finora.app.core.time.LocalDate = com.finora.app.core.time.LocalDate.now()): String {
    val day = zoned().toLocalDate()
    // A date-only entry (recurring, import, picked day) has no real time: never show "à 00:00".
    if (isDateOnly()) return when (day) {
        today -> "aujourd'hui"
        today.minusDays(1) -> "hier"
        else -> formatDateFr()
    }
    return when (day) {
        today -> "aujourd'hui à ${formatTimeFr()}"
        today.minusDays(1) -> "hier à ${formatTimeFr()}"
        else -> formatDateTimeFr()
    }
}

/** Exactly local midnight: a date without a time (recurring occurrence, import, picked day). */
fun Long.isDateOnly(): Boolean = zoned().let { it.hour == 0 && it.minute == 0 && it.second == 0 && it.nano == 0 }

/** "14:30", or null for a date-only entry (so rows don't show a fake "00:00"). */
fun Long.formatTimeOrNullFr(): String? = if (isDateOnly()) null else formatTimeFr()

/** Human date without time: "Aujourd'hui", "Hier", otherwise "9 déc. 2026". */
fun Long.formatRelativeDateFr(today: com.finora.app.core.time.LocalDate = com.finora.app.core.time.LocalDate.now()): String =
    when (zoned().toLocalDate()) {
        today -> "Aujourd'hui"
        today.minusDays(1) -> "Hier"
        else -> formatDateFr()
    }

/** "12 500 FCFA" with a narrow no-break space, independent of device locale. */
fun Long.formatFcfaFr(): String = groupFcfaDigits(toString()) + " FCFA"

/** Masked amount used when the user hides amounts. */
const val HIDDEN_AMOUNT = "•••••"

/** U+2212 minus sign, used for money out (a hyphen reads badly next to digits). */
const val MINUS_SIGN = "−"

/**
 * Money with an explicit sign: "+12 500 FCFA", "−3 000 FCFA", or "12 500 FCFA" when unsigned.
 * [direction] > 0 forces "+", < 0 forces "−", 0 uses the sign of [amount]. Digits are absolute.
 */
fun formatSignedFcfaFr(amount: Long, signed: Boolean, direction: Int = 0): String {
    // Zero never carries a sign: "0 FCFA", not "−0 FCFA" or "+0 FCFA".
    if (amount == 0L) return "0 FCFA"
    val negative = when {
        direction > 0 -> false
        direction < 0 -> true
        else -> amount < 0
    }
    val digits = groupFcfaDigits(kotlin.math.abs(amount).toString().removePrefix("-"))
    val sign = when {
        negative && (signed || amount < 0) -> MINUS_SIGN
        signed -> "+"
        else -> ""
    }
    return "$sign$digits FCFA"
}

/** Spoken form for TalkBack: "plus 12 500 francs CFA". */
fun spokenFcfaFr(amount: Long, signed: Boolean, direction: Int = 0): String =
    formatSignedFcfaFr(amount, signed, direction)
        .replace(MINUS_SIGN, "moins ")
        .replace("+", "plus ")
        .replace("FCFA", "francs CFA")

/** Plain-function form of [formatFcfaFr], for callers outside the UI layer. */
fun formatFcfaFrOf(amount: Long): String = amount.formatFcfaFr()

/**
 * Rounds a positive estimate down to the thousand (amounts under 1 000 are kept): for figures that
 * are guesses (what you could borrow), so they never claim false precision or promise too much.
 */
fun Long.floorThousand(): Long = if (this >= 1_000L) this / 1_000L * 1_000L else this
