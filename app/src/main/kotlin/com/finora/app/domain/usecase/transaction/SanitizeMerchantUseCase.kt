package com.finora.app.domain.usecase.transaction

import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject

data class MerchantNormalization(
    val displayName: String?,
    val normalizedKey: String?
)

class SanitizeMerchantUseCase @Inject constructor() {
    private val removableTokens = setOf(
        "cb", "card", "visa", "mastercard", "payment", "paiement", "txn", "transaction",
        "ref", "id", "batch", "pos", "xof", "fcfa", "www", "com", "trip"
    )

    operator fun invoke(rawMerchant: String?): MerchantNormalization {
        if (rawMerchant.isNullOrBlank()) return MerchantNormalization(null, null)

        val ascii = Normalizer.normalize(rawMerchant, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")

        val cleaned = ascii
            .lowercase(Locale.ROOT)
            .replace("[*#_]+".toRegex(), " ")
            .replace("[^a-z0-9\\s-]".toRegex(), " ")
            .replace("\\b\\d{3,}\\b".toRegex(), " ")
            .replace("\\s+".toRegex(), " ")
            .trim()

        if (cleaned.isBlank()) return MerchantNormalization(null, null)

        val filtered = cleaned
            .split(" ")
            .filter { token -> token.isNotBlank() && token !in removableTokens }
            .joinToString(" ")
            .trim()

        if (filtered.isBlank()) return MerchantNormalization(null, null)

        val display = filtered
            .split(" ")
            .joinToString(" ") { token ->
                token.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }

        return MerchantNormalization(displayName = display, normalizedKey = filtered)
    }
}
