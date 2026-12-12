package com.finora.app.core.util

import com.finora.app.core.compat.Math

import com.finora.app.core.compat.format

import com.finora.app.core.compat.decimalStringToLongHalfUp

typealias MoneyAmount = Long

/** Same output on every phone ("12 500 FCFA"), whatever the device language. */
fun Long.formatFcfa(): String = with(this) { com.finora.app.core.ui.formatFcfaFrOf(this) }
fun Long.formatAmount(): String = "%,d".format(this)

/** Non-finite values (NaN, infinities from a division by zero) never reach the UI as "NaN FCFA". */
fun Double.formatFcfa(): String =
    if (isFinite()) Math.round(this).formatFcfa() else "$NON_FINITE_PLACEHOLDER FCFA"
fun Double.formatAmount(): String = if (isFinite()) "%,.0f".format(this) else NON_FINITE_PLACEHOLDER

private const val NON_FINITE_PLACEHOLDER = "—"

fun String.toMoneyAmount(): MoneyAmount =
    toMoneyAmountOrNull()
        ?: error("Invalid money amount: '$this'")

/**
 * Parses a user/locale formatted FCFA amount: "1 000", "1.000", "1,000", "1 000 FCFA" (any space
 * kind, including U+00A0 / U+202F produced by fr_FR and fr_SN formatting), "1000,5" (decimal,
 * rounded half-up). Grouping must be well-formed (groups of 3 after the first, no leading-zero
 * group), so "1.2.3" or "12,34,5" are rejected instead of being glued into 123 / 12345.
 */
fun String.toMoneyAmountOrNull(): MoneyAmount? {
    var token = trim()
    for (suffix in CURRENCY_TOKENS) {
        if (token.endsWith(suffix, ignoreCase = true)) {
            token = token.dropLast(suffix.length).trimEnd()
            break
        }
    }
    if (token.isEmpty()) return null

    var negative = false
    when (token[0]) {
        '-', '\u2212' -> { negative = true; token = token.substring(1) }
        '+' -> token = token.substring(1)
    }
    if (token.isEmpty() || !token[0].isAsciiDigit()) return null
    if (token.any { !(it.isAsciiDigit() || it == '.' || it == ',' || it in GROUPING_SPACES) }) return null

    val lastDot = token.lastIndexOf('.')
    val lastComma = token.lastIndexOf(',')
    return when {
        // Both present: the last one is the decimal separator ("1.234,5" / "1,234.5").
        lastDot >= 0 && lastComma >= 0 -> parseMoneyParts(token, maxOf(lastDot, lastComma), negative)
        lastDot >= 0 || lastComma >= 0 -> {
            val idx = maxOf(lastDot, lastComma)
            val count = token.count { it == token[idx] }
            val digitsAfter = token.length - idx - 1
            when {
                count > 1 -> parseMoneyParts(token, -1, negative)
                // "1.000" / "1,000": thousands grouping when well-formed, else a decimal ("1000.000", "0.500").
                digitsAfter == 3 -> parseMoneyParts(token, -1, negative) ?: parseMoneyParts(token, idx, negative)
                else -> parseMoneyParts(token, idx, negative)
            }
        }
        else -> parseMoneyParts(token, -1, negative)
    }
}

private fun parseMoneyParts(token: String, decimalIndex: Int, negative: Boolean): MoneyAmount? {
    val integerPart = if (decimalIndex >= 0) token.substring(0, decimalIndex) else token
    val fractionPart = if (decimalIndex >= 0) token.substring(decimalIndex + 1) else ""
    if (decimalIndex >= 0 && (fractionPart.isEmpty() || fractionPart.any { !it.isAsciiDigit() })) return null

    val groups = integerPart.split(*GROUP_SEPARATORS)
    if (groups.any { it.isEmpty() || it.any { c -> !c.isAsciiDigit() } }) return null
    if (groups.size > 1) {
        if (groups[0].length > 3 || groups[0].startsWith("0")) return null
        if (groups.drop(1).any { it.length != 3 }) return null
    }
    val canonical = buildString {
        if (negative) append('-')
        groups.forEach { append(it) }
        if (fractionPart.isNotEmpty()) append('.').append(fractionPart)
    }
    return runCatching {
        decimalStringToLongHalfUp(canonical)
    }.getOrNull()
}

private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

private val GROUPING_SPACES = charArrayOf(' ', '\u00A0', '\u202F', '\u2007', '\u2009', '_', '\'')
private val GROUP_SEPARATORS = charArrayOf('.', ',', ' ', '\u00A0', '\u202F', '\u2007', '\u2009', '_', '\'')
private val CURRENCY_TOKENS = listOf("FCFA", "F CFA", "XOF", "CFA", "F")
