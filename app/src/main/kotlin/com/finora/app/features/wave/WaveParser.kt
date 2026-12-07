package com.finora.app.features.wave

import com.finora.app.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

/** What a Wave notification describes. Cash in/out and moves to the user's own wallet are not spending or income. */
enum class WaveMovementKind {
    PAYMENT,
    TRANSFER_OUT,
    TRANSFER_IN,
    REFUND,
    CASH_IN,
    CASH_OUT,
    OWN_TRANSFER;

    /** True for money that only changes place (cash <-> Wave, own wallet): not an income nor an expense. */
    val isOwnAccountMove: Boolean get() = this == CASH_IN || this == CASH_OUT || this == OWN_TRANSFER
}

data class WaveDraftTransaction(
    /** Direction of the money for the Wave wallet: INCOME = credited, EXPENSE = debited. */
    val type: TransactionType,
    val amount: Long,
    val counterparty: String,
    val fee: Long? = null,
    val waveBalance: Long? = null,
    val rawText: String,
    val kind: WaveMovementKind = if (type == TransactionType.INCOME) WaveMovementKind.TRANSFER_IN else WaveMovementKind.PAYMENT
) {
    val isOwnAccountMove: Boolean get() = kind.isOwnAccountMove
}

/**
 * Parses Wave (Senegal) notifications, French and English.
 *
 * All patterns are linear: an amount may only contain a space when a digit follows, and free-text
 * names are bounded to [NAME_MAX] characters, so no pattern can backtrack quadratically. Inputs
 * longer than [MAX_INPUT_LENGTH] are not Wave notifications and are rejected up front.
 */
object WaveParser {

    /** Real Wave notifications are a few hundred characters. */
    const val MAX_INPUT_LENGTH = 2_000
    private const val NAME_MAX = 80
    private const val NAME = """(.{1,$NAME_MAX}?)"""

    // Amount: starts with a digit; '.', ',' or a single space followed by a digit; then F / FCFA.
    private const val NUM = """(\d(?:[\d.,]|\s(?=\d))*)"""
    private const val CUR = """\s?(?:F\s?CFA|FCFA|XOF|F)(?![a-zà-ÿ])"""
    private const val AMT = NUM + CUR
    private const val PHONE = """(?:\s*\((\+?[\d ]{6,20})\))?"""
    private const val CASH_END = """(?=\.?\s*(?:Frais|Fees?|Nouveau|New\s+balance|${'$'}))"""

    private val IC = setOf(RegexOption.IGNORE_CASE)

    private val FEE_ONLY = Regex("""(?:Frais|Fees?)\s?:\s*$AMT""", IC)
    private val BALANCE_ONLY = Regex("""(?:Nouveau\s+solde|New\s+balance)\s?:\s*$AMT""", IC)

    private val FAILURE = Regex(
        """[ÉE]chec|[ée]chou[ée]|n['’]a\s+pas\s+[ée]t[ée]\s+effectu|non\s+effectu|solde\s+insuffisant|\bfailed\b|\bunsuccessful\b|insufficient\s+(?:funds|balance)|\bdeclined\b""",
        IC
    )

    private val MERCHANT_PAYMENT = Regex("""Paiement\s+de\s+$AMT\s+[àa]\s+$NAME\s+effectu[ée]""", IC)
    private val MERCHANT_PAYMENT_ALT = Regex(
        """Vous\s+avez\s+pay[ée]\s+$AMT\s+[àa]\s+$NAME(?=\s*(?:\.\s|\.?${'$'}|\s+le\s+\d|\s+Frais|\s+Nouveau))""", IC
    )
    private val MERCHANT_PAYMENT_EN = Regex(
        """You\s+(?:have\s+)?paid\s+$AMT\s+to\s+$NAME(?=\s*(?:\.\s|\.?${'$'}|\s+on\s+\d|\s+Fees?\b|\s+New\s+balance))""", IC
    )
    private val TRANSFER_OUT = Regex(
        """Vous\s+avez\s+envoy[ée]\s+$AMT\s+(?:[AÀ]|vers)\s+$NAME$PHONE(?=\s*(?:\.\s|\.?${'$'}|\s+\d{2}/\d{2}/\d{4}|\s+Frais|\s+Nouveau|\s+Avec))""", IC
    )
    private val TRANSFER_OUT_EN = Regex(
        """You\s+(?:have\s+)?sent\s+$AMT\s+to\s+$NAME$PHONE(?=\s*(?:\.\s|\.?${'$'}|\s+on\s+\d|\s+\d{2}/\d{2}/\d{4}|\s+Fees?\b|\s+New\s+balance))""", IC
    )
    private val TRANSFER_IN = Regex(
        """Vous\s+avez\s+re[çc]u\s+$AMT\s+de\s+$NAME$PHONE(?=\s*(?:\.\s|\.?${'$'}|\s+\d{2}/\d{2}/\d{4}|\s+Nouveau))""", IC
    )
    private val TRANSFER_IN_EN = Regex(
        """You\s+(?:have\s+)?received\s+$AMT\s+from\s+$NAME$PHONE(?=\s*(?:\.\s|\.?${'$'}|\s+on\s+\d|\s+\d{2}/\d{2}/\d{4}|\s+New\s+balance))""", IC
    )
    private val REIMBURSEMENT = Regex("""Votre\s+paiement\s+de\s+$AMT\s+vers\s+$NAME\s+vous\s+a\s+[ée]t[ée]\s+retourn[ée]""", IC)
    private val CASH_IN = Regex("""D[ée]p[ôo]t\s+de\s+$AMT\s+effectu[ée]\s+chez\s+$NAME$CASH_END""", IC)
    private val CASH_OUT = Regex("""Retrait\s+de\s+$AMT\s+effectu[ée]\s+chez\s+$NAME$CASH_END""", IC)

    /** Recipient names Wave uses when money goes to one of the user's own accounts. */
    private val OWN_ACCOUNT_RECIPIENT = Regex(
        """^(?:votre|mon|my|your)\s+(?:propre\s+)?(?:compte|portefeuille|wallet|account|carte)|^vous[- ]m[êe]me$|^yourself$""",
        IC
    )

    fun parse(text: String): WaveDraftTransaction? {
        if (text.length > MAX_INPUT_LENGTH) return null
        val normalized = normalize(text)
        if (normalized.isBlank()) return null
        if (FAILURE.containsMatchIn(normalized)) return null
        val draft = parseMerchantPayment(normalized)
            ?: parseTransfer(normalized, TRANSFER_OUT, TransactionType.EXPENSE)
            ?: parseTransfer(normalized, TRANSFER_OUT_EN, TransactionType.EXPENSE)
            ?: parseTransfer(normalized, TRANSFER_IN, TransactionType.INCOME)
            ?: parseTransfer(normalized, TRANSFER_IN_EN, TransactionType.INCOME)
            ?: parseReimbursement(normalized)
            ?: parseCash(normalized, CASH_IN, WaveMovementKind.CASH_IN)
            ?: parseCash(normalized, CASH_OUT, WaveMovementKind.CASH_OUT)
            ?: return null
        return draft.takeIf { it.amount > 0L && it.counterparty.isNotBlank() }
    }

    private fun normalize(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                ' ', ' ', ' ', ' ', '\t', '\r', '\n' -> append(' ')
                '\u200B', '\u200E', '\u200F', '\u202A', '\u202B', '\u202C', '\u202D', '\u202E', '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF' -> Unit
                else -> append(c)
            }
        }
    }.replace(MULTI_SPACE, " ").trim()

    private val MULTI_SPACE = Regex(" {2,}")

    private fun cleanName(raw: String): String = raw.trim().trimEnd('.', ',', ';', ':').trim()

    private fun balanceOf(text: String): Long? =
        BALANCE_ONLY.find(text)?.groupValues?.getOrNull(1)?.let(::parseAmount)

    private fun parseMerchantPayment(text: String): WaveDraftTransaction? {
        val m = MERCHANT_PAYMENT.find(text)
            ?: MERCHANT_PAYMENT_ALT.find(text)
            ?: MERCHANT_PAYMENT_EN.find(text)
            ?: return null
        val amount = parseAmount(m.groupValues[1]) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.EXPENSE,
            amount = amount,
            counterparty = cleanName(m.groupValues[2]),
            fee = extractFeeNormalized(text),
            waveBalance = balanceOf(text),
            rawText = text,
            kind = WaveMovementKind.PAYMENT
        )
    }

    private fun parseTransfer(text: String, regex: Regex, type: TransactionType): WaveDraftTransaction? {
        val m = regex.find(text) ?: return null
        val amount = parseAmount(m.groupValues[1]) ?: return null
        val recipient = cleanName(m.groupValues[2])
        val phone = m.groupValues[3].replace(" ", "")
        val counterparty = when {
            recipient.isBlank() -> phone
            phone.isBlank() -> recipient
            else -> "$recipient ($phone)"
        }
        val ownAccount = OWN_ACCOUNT_RECIPIENT.containsMatchIn(recipient)
        return WaveDraftTransaction(
            type = type,
            amount = amount,
            counterparty = counterparty,
            fee = if (type == TransactionType.EXPENSE) extractFeeNormalized(text) else null,
            waveBalance = balanceOf(text),
            rawText = text,
            kind = when {
                ownAccount -> WaveMovementKind.OWN_TRANSFER
                type == TransactionType.INCOME -> WaveMovementKind.TRANSFER_IN
                else -> WaveMovementKind.TRANSFER_OUT
            }
        )
    }

    private fun parseReimbursement(text: String): WaveDraftTransaction? {
        val m = REIMBURSEMENT.find(text) ?: return null
        val amount = parseAmount(m.groupValues[1]) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.INCOME,
            amount = amount,
            counterparty = "Remboursement — ${cleanName(m.groupValues[2])}",
            waveBalance = balanceOf(text),
            rawText = text,
            kind = WaveMovementKind.REFUND
        )
    }

    private fun parseCash(text: String, regex: Regex, kind: WaveMovementKind): WaveDraftTransaction? {
        val m = regex.find(text) ?: return null
        val amount = parseAmount(m.groupValues[1]) ?: return null
        val agent = cleanName(m.groupValues[2])
        val isIn = kind == WaveMovementKind.CASH_IN
        return WaveDraftTransaction(
            type = if (isIn) TransactionType.INCOME else TransactionType.EXPENSE,
            amount = amount,
            counterparty = "${if (isIn) "Dépôt" else "Retrait"} — $agent",
            fee = if (isIn) null else extractFeeNormalized(text),
            waveBalance = balanceOf(text),
            rawText = text,
            kind = kind
        )
    }

    /**
     * Strict amount parsing: "5000", "5.000", "5 000", "1,684" (thousands), "5 000,00" (decimals).
     * Returns null on malformed grouping or a value that does not fit in a Long (never 0 by accident).
     */
    internal fun parseAmount(raw: String): Long? {
        val token = raw.trim().replace(" ", "")
        if (token.isEmpty() || !token[0].isDigit()) return null
        val lastSep = maxOf(token.lastIndexOf('.'), token.lastIndexOf(','))
        val (intPart, fraction) = if (lastSep >= 0 && token.length - lastSep - 1 in 1..2) {
            token.substring(0, lastSep) to token.substring(lastSep + 1)
        } else {
            token to ""
        }
        if (intPart.isEmpty() || intPart.last() == '.' || intPart.last() == ',') return null
        val groups = intPart.split('.', ',')
        if (groups.any { g -> g.isEmpty() || g.any { !it.isDigit() } }) return null
        if (groups.size > 1 && (groups[0].length > 3 || groups.drop(1).any { it.length != 3 })) return null
        if (fraction.any { !it.isDigit() }) return null
        val digits = groups.joinToString("")
        if (digits.length > 18) return null
        return runCatching {
            BigDecimal(if (fraction.isEmpty()) digits else "$digits.$fraction")
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    /** Lenient form kept for existing callers: 0 when the amount cannot be read. */
    internal fun cleanAmount(raw: String): Long {
        val withoutCurrency = raw.trim().replace(Regex("""\s?(?:FCFA|F)$""", RegexOption.IGNORE_CASE), "")
        return parseAmount(withoutCurrency) ?: 0L
    }

    private fun extractFeeNormalized(text: String): Long? =
        FEE_ONLY.find(text)?.groupValues?.getOrNull(1)?.let(::parseAmount)?.takeIf { it > 0L }

    fun extractFee(rawText: String): Long? {
        if (rawText.length > MAX_INPUT_LENGTH) return null
        return extractFeeNormalized(normalize(rawText))
    }
}
