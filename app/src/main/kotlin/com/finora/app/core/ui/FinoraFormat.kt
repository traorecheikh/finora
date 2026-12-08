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
