package com.finora.app.core.util

import java.math.BigDecimal
import java.math.RoundingMode

typealias MoneyAmount = Long

fun Long.formatFcfa(): String = "%,d FCFA".format(this)
fun Long.formatAmount(): String = "%,d".format(this)

fun Double.formatFcfa(): String = "%,.0f FCFA".format(this)
fun Double.formatAmount(): String = "%,.0f".format(this)

fun String.toMoneyAmount(): MoneyAmount =
    toMoneyAmountOrNull()
        ?: error("Invalid money amount: '$this'")

fun String.toMoneyAmountOrNull(): MoneyAmount? {
    val normalized = sanitizeMoneyToken(this)
    if (normalized.isEmpty()) return null

    normalized.toLongOrNull()?.let { return it }

    val decimalCanonical = normalizeDecimalToken(normalized) ?: return null
    return runCatching {
        BigDecimal(decimalCanonical)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }.getOrNull()
}

private fun sanitizeMoneyToken(raw: String): String =
    raw.trim()
        .replace("FCFA", "", ignoreCase = true)
        .replace(" ", "")
        .replace("\u00A0", "")
        .replace("_", "")

private fun normalizeDecimalToken(token: String): String? {
    val hasComma = token.contains(',')
    val hasDot = token.contains('.')
    val canonical = when {
        hasComma && hasDot -> {
            val lastComma = token.lastIndexOf(',')
            val lastDot = token.lastIndexOf('.')
            if (lastComma > lastDot) {
                token.replace(".", "").replace(',', '.')
            } else {
                token.replace(",", "")
            }
        }
        hasComma -> normalizeSingleSeparator(token, ',')
        hasDot -> normalizeSingleSeparator(token, '.')
        else -> token
    }
    return if (MONEY_DECIMAL_REGEX.matches(canonical)) canonical else null
}

private fun normalizeSingleSeparator(token: String, separator: Char): String {
    val count = token.count { it == separator }
    if (count > 1) {
        return token.replace(separator.toString(), "")
    }
    val index = token.lastIndexOf(separator)
    val digitsAfter = token.length - index - 1
    return if (digitsAfter == 3) {
        token.replace(separator.toString(), "")
    } else {
        if (separator == ',') token.replace(',', '.') else token
    }
}

private val MONEY_DECIMAL_REGEX = Regex("^[+-]?\\d+(\\.\\d+)?$")
