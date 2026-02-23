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

    // Amount pattern: digits with optional dot-thousands, mandatory F suffix
    // e.g. "5000F", "10.000F", "1.500.000F"
    private const val AMT = """([\d.]+)F"""

    private val MERCHANT_PAYMENT = Regex(
        """Paiement réussi!\s*Paiement de ${AMT}\s+à\s+(.+?)\s+effectué\.\s*Nouveau solde:\s*${AMT}\.""",
        RegexOption.IGNORE_CASE
    )

    private val TRANSFER_OUT = Regex(
        """Transfert réussi!\s*Vous avez envoyé ${AMT}\s+A\s+(.+?)\s+\((\d+)\)\s+\d{2}/\d{2}/\d{4}\s+à\s+\d{2}h\d{2}\s+Frais:\s*${AMT}\s+Nouveau solde:\s*${AMT}""",
        RegexOption.IGNORE_CASE
    )

    private val TRANSFER_IN = Regex(
        """Transfert reçu!\s*Vous avez reçu ${AMT}\s+de\s+(.+?)\s+\((\d+)\)\.\s*Nouveau solde:\s*${AMT}\.""",
        RegexOption.IGNORE_CASE
    )

    private val REIMBURSEMENT = Regex(
        """Remboursement réussi!\s*Votre paiement de ${AMT}\s+vers\s+(.+?)\s+vous a été retourné\.\s*Nouveau solde:\s*${AMT}\.""",
        RegexOption.IGNORE_CASE
    )

    private val CASH_IN = Regex(
        """Dépôt réussi!\s*Dépôt de ${AMT}\s+effectué chez\s+(.+?)\.\s*Nouveau solde:\s*${AMT}\.""",
        RegexOption.IGNORE_CASE
    )

    private val CASH_OUT = Regex(
        """Retrait réussi!\s*Retrait de ${AMT}\s+effectué chez\s+(.+?)\.\s*Frais:\s*${AMT}\.\s*Nouveau solde:\s*${AMT}\.""",
        RegexOption.IGNORE_CASE
    )

    fun parse(text: String): WaveDraftTransaction? {
        parseMerchantPayment(text)?.let { return it }
        parseTransferOut(text)?.let { return it }
        parseTransferIn(text)?.let { return it }
        parseReimbursement(text)?.let { return it }
        parseCashIn(text)?.let { return it }
        parseCashOut(text)?.let { return it }
        return null
    }

    private fun parseMerchantPayment(text: String): WaveDraftTransaction? {
        val m = MERCHANT_PAYMENT.find(text) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.EXPENSE,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = m.groupValues[2].trim(),
            waveBalance = cleanAmount(m.groupValues[3]),
            rawText = text
        )
    }

    private fun parseTransferOut(text: String): WaveDraftTransaction? {
        val m = TRANSFER_OUT.find(text) ?: return null
        return WaveDraftTransaction(
            type = TransactionType.EXPENSE,
            amount = cleanAmount(m.groupValues[1]),
            counterparty = "${m.groupValues[2].trim()} (${m.groupValues[3]})",
            fee = cleanAmount(m.groupValues[4]),
            waveBalance = cleanAmount(m.groupValues[5]),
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
            fee = cleanAmount(m.groupValues[3]),
            waveBalance = cleanAmount(m.groupValues[4]),
            rawText = text
        )
    }

    internal fun cleanAmount(raw: String): Long {
        val cleaned = raw.replace(Regex("[^0-9]"), "")
        return cleaned.toLongOrNull() ?: 0L
    }
}
