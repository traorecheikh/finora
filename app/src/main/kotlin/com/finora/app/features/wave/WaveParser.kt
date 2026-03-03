package com.finora.app.features.wave

import com.finora.app.domain.model.TransactionType

data class WaveDraftTransaction(
    val type: TransactionType,
    val amount: Long,
    val counterparty: String,
    val fee: Long? = null,
    val waveBalance: Long? = null,
    val rawText: String
)

object WaveParser {

    // Amount pattern: digits with optional thousand separators and mandatory F suffix
    // e.g. "5000F", "10.000F", "1,684F", "1 684F"
    private const val AMT = """([\d., ]+)F"""
    private val FEE_ONLY = Regex(
        """Frais:\s*${AMT}""",
        RegexOption.IGNORE_CASE
    )

    private val MERCHANT_PAYMENT = Regex(
        """(?:Paiement réussi!\s*)?Paiement de ${AMT}\s+à\s+(.+?)\s+effectué\.(?:\s*Nouveau solde:\s*${AMT})?(?:\.)?""",
        RegexOption.IGNORE_CASE
    )

    private val MERCHANT_PAYMENT_ALT = Regex(
        """Vous\s+avez\s+pay[ée]\s+${AMT}\s+[aà]\s+(.+?)(?=\s+(?:le\s+\d{1,2}(?:/|\s+(?:janvier|février|mars|avril|mai|juin|juillet|août|septembre|octobre|novembre|décembre))|Frais:|Nouveau\s+solde:|$))(?:\s+le\s+\d{1,2}(?:/|\s+(?:janvier|février|mars|avril|mai|juin|juillet|août|septembre|octobre|novembre|décembre)).*?(?=\s+(?:Frais:|Nouveau\s+solde:|$)))?\s*(?:Frais:\s*${AMT}\s*)?(?:Nouveau\s+solde:\s*${AMT})?(?:\.)?""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val TRANSFER_OUT = Regex(
        """(?:Transfert réussi!\s*)?Vous avez envoyé ${AMT}\s+(?:[AÀ]|vers)\s+(.+?)(?:\s+\((\d+)\))?(?:\s+\d{2}/\d{2}/\d{4}\s+à\s+\d{2}h\d{2})?\s+Frais:\s*${AMT}\s+Nouveau solde:\s*${AMT}(?:\s+Avec\s+\S+.*)?(?:\.)?""",
        RegexOption.IGNORE_CASE
    )

    private val TRANSFER_IN = Regex(
        """(?:Transfert reçu!\s*)?Vous avez reçu ${AMT}\s+de\s+(.+?)\s+\((\d+)\)\.\s*Nouveau solde:\s*${AMT}(?:\.)?""",
        RegexOption.IGNORE_CASE
    )

    private val REIMBURSEMENT = Regex(
        """(?:Remboursement réussi!\s*)?Votre paiement de ${AMT}\s+vers\s+(.+?)\s+vous a été retourné\.\s*Nouveau solde:\s*${AMT}(?:\.)?""",
        RegexOption.IGNORE_CASE
    )

    private val CASH_IN = Regex(
        """(?:Dépôt réussi!\s*)?Dépôt de ${AMT}\s+effectué chez\s+(.+?)\.\s*Nouveau solde:\s*${AMT}(?:\.)?""",
        RegexOption.IGNORE_CASE
    )

    private val CASH_OUT = Regex(
        """(?:Retrait réussi!\s*)?Retrait de ${AMT}\s+effectué chez\s+(.+?)\.\s*Frais:\s*${AMT}\.\s*Nouveau solde:\s*${AMT}(?:\.)?""",
        RegexOption.IGNORE_CASE
    )

    fun parse(text: String): WaveDraftTransaction? {
        val normalized = normalize(text)
        parseMerchantPayment(normalized)?.let { return it }
        parseTransferOut(normalized)?.let { return it }
        parseTransferIn(normalized)?.let { return it }
        parseReimbursement(normalized)?.let { return it }
        parseCashIn(normalized)?.let { return it }
        parseCashOut(normalized)?.let { return it }
        return null
    }

    private fun normalize(text: String): String {
        return text
            .replace('\u00A0', ' ')
            .replace('\u202F', ' ')
            .replace('\u2007', ' ')
    }

    private fun parseMerchantPayment(text: String): WaveDraftTransaction? {
        val canonical = MERCHANT_PAYMENT.find(text)
        if (canonical != null) {
            val balance = canonical.groupValues.getOrNull(3).orEmpty()
            return WaveDraftTransaction(
                type = TransactionType.EXPENSE,
                amount = cleanAmount(canonical.groupValues[1]),
                counterparty = canonical.groupValues[2].trim().trimEnd('.', ','),
                waveBalance = balance.takeIf { it.isNotBlank() }?.let(::cleanAmount),
                rawText = text
            )
        }

        val alt = MERCHANT_PAYMENT_ALT.find(text) ?: return null
        val fee = alt.groupValues.getOrNull(3).orEmpty()
        val balance = alt.groupValues.getOrNull(4).orEmpty()
        return WaveDraftTransaction(
            type = TransactionType.EXPENSE,
            amount = cleanAmount(alt.groupValues[1]),
            counterparty = alt.groupValues[2].trim().trimEnd('.', ','),
            fee = fee.takeIf { it.isNotBlank() }?.let(::cleanAmount),
            waveBalance = balance.takeIf { it.isNotBlank() }?.let(::cleanAmount),
            rawText = text
        )
    }

    private fun parseTransferOut(text: String): WaveDraftTransaction? {
        val m = TRANSFER_OUT.find(text) ?: return null
        val recipient = m.groupValues[2].trim()
        val phone = m.groupValues[3].trim()
        if (recipient.isBlank() && phone.isBlank()) return null
        val counterparty = when {
            recipient.isBlank() -> phone
            phone.isBlank() -> recipient
            else -> "$recipient ($phone)"
        }
        return WaveDraftTransaction(
            type = TransactionType.EXPENSE,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = counterparty,
            fee = cleanAmount(m.groupValues[4]).takeIf { it > 0L },
            waveBalance = cleanAmount(m.groupValues[5]).takeIf { it > 0L },
            rawText = text
        )
    }

    private fun parseTransferIn(text: String): WaveDraftTransaction? {
        val m = TRANSFER_IN.find(text) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.INCOME,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = "${m.groupValues[2].trim()} (${m.groupValues[3]})",
            waveBalance = cleanAmount(m.groupValues[4]),
            rawText = text
        )
    }

    private fun parseReimbursement(text: String): WaveDraftTransaction? {
        val m = REIMBURSEMENT.find(text) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.INCOME,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = "Remboursement — ${m.groupValues[2].trim()}",
            waveBalance = cleanAmount(m.groupValues[3]),
            rawText = text
        )
    }

    private fun parseCashIn(text: String): WaveDraftTransaction? {
        val m = CASH_IN.find(text) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.INCOME,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = "Dépôt — ${m.groupValues[2].trim()}",
            waveBalance = cleanAmount(m.groupValues[3]),
            rawText = text
        )
    }

    private fun parseCashOut(text: String): WaveDraftTransaction? {
        val m = CASH_OUT.find(text) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.EXPENSE,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = "Retrait — ${m.groupValues[2].trim()}",
            fee = cleanAmount(m.groupValues[3]).takeIf { it > 0L },
            waveBalance = cleanAmount(m.groupValues[4]).takeIf { it > 0L },
            rawText = text
        )
    }

    internal fun cleanAmount(raw: String): Long {
        val cleaned = raw.replace(Regex("[^0-9]"), "")
        return cleaned.toLongOrNull() ?: 0L
    }

    fun extractFee(rawText: String): Long? {
        val normalized = normalize(rawText)
        val m = FEE_ONLY.find(normalized) ?: return null
        return cleanAmount(m.groupValues[1]).takeIf { it > 0L }
    }
}
