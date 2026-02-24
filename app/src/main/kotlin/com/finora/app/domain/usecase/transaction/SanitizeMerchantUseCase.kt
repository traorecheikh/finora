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

        // 1. SPECIFIC WAVE PATTERN: "Mamadou Diallo (771234567)" -> "Mamadou Diallo"
        val wavePattern = Regex("""(.+?)\s*\((\d+)\)""")
        val waveMatch = wavePattern.find(rawMerchant)
        val workingName = waveMatch?.groupValues?.get(1) ?: rawMerchant

        val ascii = Normalizer.normalize(workingName, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")

        val cleaned = ascii
            .lowercase(Locale.ROOT)
            .replace("[*#_]+".toRegex(), " ")
            .replace("[^a-z0-9\\s-]".toRegex(), " ")
            // Remove standalone numbers (but keep if part of name like 'Cafe 42')
            .replace("\\b\\d{4,}\\b".toRegex(), " ") 
            .replace("\\s+".toRegex(), " ")
            .trim()

        if (cleaned.isBlank()) return MerchantNormalization(null, null)

        val filtered = cleaned
            .split(" ")
            .filter { token -> token.isNotBlank() && (token.length > 2 || token == "au") && token !in removableTokens }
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
