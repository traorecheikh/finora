package com.finora.app.domain.usecase.transaction

import com.finora.app.core.compat.lowercase
import com.finora.app.core.compat.uppercase
import com.finora.app.core.compat.titlecase

import com.finora.app.core.compat.Normalizer
import com.finora.app.core.compat.Locale

data class MerchantNormalization(
    val displayName: String?,
    val normalizedKey: String?
)

class SanitizeMerchantUseCase() {
    private val removableTokens = setOf(
        "cb", "card", "visa", "mastercard", "payment", "paiement", "txn", "transaction",
        "ref", "id", "batch", "pos", "xof", "fcfa", "www", "com", "trip"
    )

    operator fun invoke(rawMerchant: String?): MerchantNormalization {
        if (rawMerchant.isNullOrBlank()) return MerchantNormalization(null, null)

        // Merchant names are short; bounding the input keeps every step below linear and cheap.
        val bounded = rawMerchant.take(MAX_INPUT_LENGTH)

        // 1. Wave pattern: "Mamadou Diallo (771234567)" -> "Mamadou Diallo" (phone groups removed).
        val workingName = PHONE_GROUP.replace(bounded, " ")
            // "Canal+" is "Canal Plus": keep the brand distinguishable instead of dropping the '+'.
            .replace(LETTER_PLUS, " plus ")

        val ascii = Normalizer.normalize(workingName, Normalizer.Form.NFD)
            .replace(MARKS, "")

        val cleaned = ascii
            .lowercase(Locale.ROOT)
            .replace(SYMBOLS, " ")
            // Unicode letters/digits are kept so Arabic or CJK names are not erased.
            .replace(NON_WORD, " ")
            // Remove standalone long numbers (but keep short ones, as in 'Cafe 42')
            .replace(LONG_NUMBER, " ")
            .replace(SPACES, " ")
            .trim()

        if (cleaned.isBlank()) return MerchantNormalization(null, null)

        val tokens = cleaned.split(" ").filter { it.isNotBlank() && it !in removableTokens }
        // Short noise tokens are dropped, unless they are the whole name ("BP", "MK", "LG").
        val meaningful = tokens.filter { token -> token.length > 2 || token == "au" || !token.all { it in 'a'..'z' || it in '0'..'9' } }
        val filtered = meaningful.ifEmpty { tokens }.joinToString(" ").trim()

        if (filtered.isBlank()) return MerchantNormalization(null, null)

        val display = filtered
            .split(" ")
            .joinToString(" ") { token ->
                if (token.length <= 2 && token != "au" && token.all { it in 'a'..'z' }) {
                    token.uppercase(Locale.ROOT)
                } else {
                    token.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
                }
            }

        return MerchantNormalization(displayName = display, normalizedKey = filtered)
    }

    private companion object {
        const val MAX_INPUT_LENGTH = 200
        val PHONE_GROUP = Regex("""\(\s*\+?\d[\d\s]{0,24}\)""")
        val LETTER_PLUS = Regex("""(?<=\p{L})\+""")
        val MARKS = Regex("""\p{M}+""")
        val SYMBOLS = Regex("""[*#_]+""")
        val NON_WORD = Regex("""[^\p{L}\p{Nd}\p{Nl}\p{No}\s-]""")
        val LONG_NUMBER = Regex("""\b\d{4,}\b""")
        val SPACES = Regex("""\s+""")
    }
}
