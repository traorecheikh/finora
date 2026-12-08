package com.finora.app.features.transactions

import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import com.finora.app.domain.usecase.transaction.DetectDuplicatesUseCase
import java.time.Duration

/**
 * Background check that replaced the "Diagnostic" screen: pairs of recent transactions that are
 * probably the same payment entered twice (Wave notification + manual entry, double tap).
 *
 * Only high-confidence matches count ([SuggestionAction.AUTO_PREFILL]: same amount and merchant,
 * minutes apart) so the "À faire" item stays rare and trustworthy. A transaction marked with
 * [METADATA_NOT_DUPLICATE] ("Garder les deux") is never flagged again.
 */
object PossibleDuplicates {
    const val METADATA_NOT_DUPLICATE = "not_duplicate"
    /** How far back the check looks. */
    val LOOKBACK_MS: Long = Duration.ofDays(30).toMillis()
    private val WINDOW_MS: Long = Duration.ofHours(72).toMillis()

    /** Pairs (earlier, later), newest first. Sliding 72 h window: O(n · window). */
    fun find(transactions: List<Transaction>, detect: DetectDuplicatesUseCase): List<Pair<Transaction, Transaction>> {
        val sorted = transactions
            .filter { it.metadata?.get(METADATA_NOT_DUPLICATE) != "true" }
            .sortedBy { it.occurredAt }
        val pairs = mutableListOf<Pair<Transaction, Transaction>>()
        val flagged = HashSet<Long>()
        var start = 0
        for (i in sorted.indices) {
            val tx = sorted[i]
            while (start < i && tx.occurredAt - sorted[start].occurredAt > WINDOW_MS) start++
            if (start == i) continue
            val window = sorted.subList(start, i).filter { it.id !in flagged }
            val match = detect(tx, window) ?: continue
            if (match.action != SuggestionAction.AUTO_PREFILL) continue
            pairs += match.existing to tx
            flagged += match.existing.id
            flagged += tx.id
        }
        return pairs.asReversed()
    }
}
