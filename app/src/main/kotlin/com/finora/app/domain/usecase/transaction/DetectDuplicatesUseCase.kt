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

/**
 * Flags a new transaction that probably repeats an existing one (double entry, Wave notification
 * plus manual entry...). Normal repeats are not duplicates: the same coffee a few hours later is at
 * most a question, monthly rent or two different shops at the same price are never flagged, and
 * entries without a merchant are only compared within a short window.
 *
 * Cost: one cheap pass (type, time window, amount) over the list; string similarity is computed
 * only for the few candidates that survive, so 100k existing rows are checked in milliseconds.
 */
class DetectDuplicatesUseCase @Inject constructor() {
    operator fun invoke(newTransaction: Transaction, existingTransactions: List<Transaction>): DuplicateMatch? {
        var best: DuplicateMatch? = null
        for (existing in existingTransactions) {
            if (existing === newTransaction) continue
            if (existing.type != newTransaction.type) continue
            val deltaMs = timeDelta(existing.occurredAt, newTransaction.occurredAt) ?: continue
            if (deltaMs > MAX_WINDOW_MS) continue
            val amountScore = amountScore(existing.amountPositive, newTransaction.amountPositive)
            if (amountScore <= 0.0) continue

            val match = score(existing, newTransaction, deltaMs, amountScore) ?: continue
            if (best == null || match.confidencePercent > best.confidencePercent) best = match
        }
        return best
    }

    private fun score(existing: Transaction, incoming: Transaction, deltaMs: Long, amountScore: Double): DuplicateMatch? {
        val a = existing.normalizedMerchant?.trim()?.lowercase()
        val b = incoming.normalizedMerchant?.trim()?.lowercase()
        val merchantScore: Double = when {
            a.isNullOrEmpty() || b.isNullOrEmpty() -> {
                // Without a merchant on both sides, same amount hours apart is just two similar purchases.
                if (deltaMs > NO_MERCHANT_WINDOW_MS) return null
                0.5
            }
            a == b -> 1.0
            else -> {
                val similarity = merchantSimilarity(a, b)
                if (similarity < MIN_MERCHANT_SIMILARITY) return null // different shops
                similarity
            }
        }
        val timeScore = timeScore(deltaMs)
        val categoryScore = if (existing.categoryId == incoming.categoryId) 1.0 else 0.0
        val finalScore = (amountScore * 0.45) + (merchantScore * 0.25) + (timeScore * 0.20) + (categoryScore * 0.10)
        var confidence = (finalScore * 100.0).roundToInt().coerceIn(0, 100)
        // Only near-simultaneous entries may be pre-filled automatically; later repeats are a question.
        if (deltaMs > AUTO_WINDOW_MS) confidence = confidence.coerceAtMost(ConfidencePolicy.HIGH_CONFIDENCE_THRESHOLD - 1)
        if (confidence < ConfidencePolicy.ASK_CONFIDENCE_THRESHOLD) return null
        return DuplicateMatch(existing = existing, confidencePercent = confidence, action = ConfidencePolicy.decide(confidence))
    }

    private fun timeDelta(a: Long, b: Long): Long? {
        val d = a - b
        // Overflow (extreme timestamps) means "very far apart".
        if ((a xor b) < 0 && (a xor d) < 0) return null
        return if (d == Long.MIN_VALUE) null else abs(d)
    }

    private fun amountScore(existing: Long, incoming: Long): Double {
        if (existing <= 0L || incoming <= 0L) return 0.0
        val delta = abs(existing - incoming)
        val tightTolerance = max(50L, incoming / 200L) // 0.5% or 50 FCFA

        // Wave 1% fee pattern (e.g. 5000 vs 5050)
        val isFeePattern = delta == (incoming / 100L) || delta == (existing / 100L)

        return when {
            delta == 0L -> 1.0
            delta <= tightTolerance -> 0.95
            isFeePattern -> 0.90
            else -> 0.0
        }
    }

    private fun timeScore(deltaMs: Long): Double {
        val hoursDiff = deltaMs.toDouble() / Duration.ofHours(1).toMillis().toDouble()
        // Roughly a multiple of 24h: a daily routine (coffee every morning), not a duplicate.
        val isRoutine = (hoursDiff in 22.0..26.0) || (hoursDiff in 46.0..50.0) || (hoursDiff in 70.0..74.0)
        return when {
            deltaMs <= AUTO_WINDOW_MS -> 1.0
            deltaMs <= Duration.ofHours(2).toMillis() -> 0.85
            isRoutine -> 0.1
            deltaMs <= Duration.ofHours(24).toMillis() -> 0.60
            else -> 0.30
        }
    }

    private fun merchantSimilarity(a: String, b: String): Double {
        // Bounded inputs keep Levenshtein cheap even for pathological merchant strings.
        val x = a.take(MAX_COMPARE_LENGTH)
        val y = b.take(MAX_COMPARE_LENGTH)
        if (x == y) return 1.0
        return normalizedLevenshteinSimilarity(x, y).coerceIn(0.0, 1.0)
    }

    companion object {
        /** Only entries this close can be pre-filled automatically. */
        val AUTO_WINDOW_MS: Long = Duration.ofMinutes(10).toMillis()
        private val NO_MERCHANT_WINDOW_MS = Duration.ofHours(2).toMillis()
        private val MAX_WINDOW_MS = Duration.ofHours(72).toMillis()
        private const val MIN_MERCHANT_SIMILARITY = 0.8
        private const val MAX_COMPARE_LENGTH = 64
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
