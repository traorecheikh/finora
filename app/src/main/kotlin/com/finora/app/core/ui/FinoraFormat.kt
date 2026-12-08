package com.finora.app.core.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One French date style for the whole app: "5 déc. 2026" and "5 déc. 2026, 14:30". */
private val FRENCH = Locale.FRENCH
private val DATE = DateTimeFormatter.ofPattern("d MMM yyyy", FRENCH)
private val DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", FRENCH)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", FRENCH)

private fun Long.zoned() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

fun Long.formatDateFr(): String = DATE.format(zoned())
fun Long.formatDateTimeFr(): String = DATE_TIME.format(zoned())
fun Long.formatTimeFr(): String = TIME.format(zoned())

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
