package com.finora.app.domain.usecase.transaction

import com.finora.app.domain.model.ConfidencePolicy
import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.model.Transaction
import java.time.Duration
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.abs
import javax.inject.Inject

data class DuplicateMatch(
    val existing: Transaction,
    val confidencePercent: Int,
    val action: SuggestionAction
)

class DetectDuplicatesUseCase @Inject constructor() {
    operator fun invoke(newTransaction: Transaction, existingTransactions: List<Transaction>): DuplicateMatch? {
        val best = existingTransactions
            .asSequence()
            .filter { it.type == newTransaction.type }
            .mapNotNull { existing ->
                val amountScore = amountScore(existing.amountPositive, newTransaction.amountPositive)
                val timeScore = timeScore(existing.occurredAt, newTransaction.occurredAt)
                val merchantScore = merchantScore(existing.normalizedMerchant, newTransaction.normalizedMerchant)
                val categoryScore = if (existing.categoryId == newTransaction.categoryId) 1.0 else 0.0
                
                val finalScore = (amountScore * 0.45) + (merchantScore * 0.25) + (timeScore * 0.20) + (categoryScore * 0.10)
                val confidence = (finalScore * 100.0).roundToInt().coerceIn(0, 100)
                if (confidence < ConfidencePolicy.ASK_CONFIDENCE_THRESHOLD) {
                    null
                } else {
                    DuplicateMatch(
                        existing = existing,
                        confidencePercent = confidence,
                        action = ConfidencePolicy.decide(confidence)
                    )
                }
            }
            .maxByOrNull { it.confidencePercent }

        return best
    }

    private fun amountScore(existing: Long, incoming: Long): Double {
        val delta = abs(existing - incoming)
        val tightTolerance = max(50L, incoming / 200L) // 0.5% or 50 FCFA
        
        // Wave 1% Fee pattern detection (e.g. 5000 vs 5050)
        val isFeePattern = delta == (incoming / 100L) || delta == (existing / 100L)

        return when {
            delta == 0L -> 1.0
            delta <= tightTolerance -> 0.95
            isFeePattern -> 0.90 // Very likely same transaction, one has fee included
            delta <= 1_000L -> 0.50
            else -> 0.0
        }
    }

    private fun timeScore(existingEpochMs: Long, incomingEpochMs: Long): Double {
        val deltaMs = abs(existingEpochMs - incomingEpochMs)
        val hoursDiff = deltaMs.toDouble() / Duration.ofHours(1).toMillis().toDouble()
        
        // Check if it's a daily/multi-daily routine (e.g. coffee every morning)
        // If it's roughly a multiple of 24h (±2 hours), it's likely a routine, not a duplicate.
        val isRoutine = (hoursDiff in 22.0..26.0) || (hoursDiff in 46.0..50.0) || (hoursDiff in 70.0..74.0)

        return when {
            deltaMs <= Duration.ofMinutes(10).toMillis() -> 1.0 // Very tight window, definite duplicate
            deltaMs <= Duration.ofHours(2).toMillis() -> 0.85
            isRoutine -> 0.1 // Treat exactly 24h/48h as a routine, massive penalty to duplicate score
            deltaMs <= Duration.ofHours(24).toMillis() -> 0.60
            deltaMs <= Duration.ofHours(72).toMillis() -> 0.30
            else -> 0.0
        }
    }

    private fun merchantScore(existing: String?, incoming: String?): Double {
        if (existing.isNullOrBlank() && incoming.isNullOrBlank()) return 0.5
        if (existing.isNullOrBlank() || incoming.isNullOrBlank()) return 0.2
        if (existing == incoming) return 1.0
        val similarity = normalizedLevenshteinSimilarity(existing, incoming)
        return similarity.coerceIn(0.0, 1.0)
    }

    private fun normalizedLevenshteinSimilarity(a: String, b: String): Double {
        val distance = levenshtein(a, b)
        val maxLen = max(a.length, b.length).coerceAtLeast(1)
        return 1.0 - (distance.toDouble() / maxLen.toDouble())
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(
                    dp[j] + 1,
                    dp[j - 1] + 1,
                    prev + cost
                )
                prev = temp
            }
        }
        return dp[b.length]
    }
}
