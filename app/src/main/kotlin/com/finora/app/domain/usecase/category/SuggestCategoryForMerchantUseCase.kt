package com.finora.app.domain.usecase.category

import com.finora.app.domain.model.SuggestionAction
import com.finora.app.domain.repository.MerchantCategoryLearningRepository
import com.finora.app.domain.repository.TransactionRepository
import com.finora.app.domain.usecase.transaction.SanitizeMerchantUseCase
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

data class CategorySuggestion(
    val categoryId: Long,
    val confidencePercent: Int,
    val action: SuggestionAction,
    val observations: Int
)

class SuggestCategoryForMerchantUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val learningRepository: MerchantCategoryLearningRepository,
    private val resolveDefaultCategoryIdUseCase: ResolveDefaultCategoryIdUseCase,
    private val sanitizeMerchantUseCase: SanitizeMerchantUseCase
) {
    suspend operator fun invoke(rawMerchant: String?, threshold: Float = 0.6f): CategorySuggestion? {
        val safeThreshold = if (threshold.isFinite()) threshold.coerceIn(0f, 1f) else 0.6f
        val normalized = sanitizeMerchantUseCase(rawMerchant).normalizedKey ?: return null
        if (normalized.length < 3) return null
        val defaultCategoryId = resolveDefaultCategoryIdUseCase()

        val history = transactionRepository.getCategoryObservationsForMerchant(normalized)
            .filter { it.categoryId != defaultCategoryId }
        if (history.isNotEmpty()) {
            return buildSuggestionFromHistory(history, similarityFactor = 1.0, threshold = safeThreshold)
        }

        val exact = learningRepository.getCandidatesForMerchant(normalized)
            .filter { it.categoryId != defaultCategoryId }
        if (exact.isNotEmpty()) {
            return buildSuggestion(exact, similarityFactor = 1.0, threshold = safeThreshold)
        }

        val recentMerchants = learningRepository.getRecentMerchantUsage(limit = 120)
            .map { (merchantKey, usageCount) ->
                SimilarMerchant(
                    merchantKey = merchantKey,
                    similarity = merchantSimilarity(normalized, merchantKey),
                    usageCount = usageCount
                )
            }
            .filter { it.similarity >= 0.62 }
            .sortedWith(compareByDescending<SimilarMerchant> { it.similarity }.thenByDescending { it.usageCount })
            .take(5)

        if (recentMerchants.isEmpty()) return null

        val weightedByCategory = mutableMapOf<Long, Double>()
        var weightedEvidence = 0.0
        recentMerchants.forEach { similar ->
            val candidates = learningRepository.getCandidatesForMerchant(similar.merchantKey)
                .filter { it.categoryId != defaultCategoryId }
            candidates.forEach { candidate ->
                val recencyFactor = computeRecencyFactor(candidate.lastUsedAt)
                val weight = candidate.usageCount.toDouble() * similar.similarity * recencyFactor
                weightedByCategory[candidate.categoryId] = (weightedByCategory[candidate.categoryId] ?: 0.0) + weight
                weightedEvidence += weight
            }
        }

        if (weightedByCategory.isEmpty() || !(weightedEvidence > 0.0) || !weightedEvidence.isFinite()) return null
        val topCategory = weightedByCategory.maxByOrNull { it.value } ?: return null
        val observations = weightedEvidence.roundToInt().coerceAtLeast(1)
        val topShare = (topCategory.value / weightedEvidence) * 100.0
        val rawConfidence = topShare * evidenceFactor(observations) * averageSimilarity(recentMerchants)
        if (!rawConfidence.isFinite()) return null
        val confidence = rawConfidence.roundToInt().coerceIn(0, 100)
        val action = when {
            confidence >= 85 -> SuggestionAction.AUTO_PREFILL
            confidence >= (safeThreshold * 100).toInt() -> SuggestionAction.ASK_CONFIRMATION
            else -> SuggestionAction.NO_GUESS
        }
        if (action == SuggestionAction.NO_GUESS) return null

        return CategorySuggestion(
            categoryId = topCategory.key,
            confidencePercent = confidence,
            action = action,
            observations = observations
        )
    }

    private fun buildSuggestion(
        candidates: List<com.finora.app.domain.model.MerchantCategoryLearning>,
        similarityFactor: Double,
        threshold: Float
    ): CategorySuggestion? {
        val weightedEvidence = candidates.sumOf { 
            it.usageCount.toDouble() * computeRecencyFactor(it.lastUsedAt) 
        }.coerceAtLeast(1.0)
        
        val top = candidates.first()
        val topWeight = top.usageCount.toDouble() * computeRecencyFactor(top.lastUsedAt)
        
        val topShare = (topWeight / weightedEvidence) * 100.0
        val observations = candidates.sumOf { it.usageCount }
        
        val rawConfidence = topShare * evidenceFactor(observations) * similarityFactor
        if (!rawConfidence.isFinite()) return null
        val confidence = rawConfidence.roundToInt().coerceIn(0, 100)
        val action = when {
            confidence >= 85 -> SuggestionAction.AUTO_PREFILL
            confidence >= (threshold * 100).toInt() -> SuggestionAction.ASK_CONFIRMATION
            else -> SuggestionAction.NO_GUESS
        }
        if (action == SuggestionAction.NO_GUESS) return null
        return CategorySuggestion(
            categoryId = top.categoryId,
            confidencePercent = confidence,
            action = action,
            observations = observations
        )
    }

    private fun buildSuggestionFromHistory(
        observations: List<com.finora.app.domain.repository.MerchantCategoryObservation>,
        similarityFactor: Double,
        threshold: Float
    ): CategorySuggestion? {
        val weightedEvidence = observations.sumOf {
            it.observations.toDouble() * computeRecencyFactor(it.lastOccurredAt)
        }.coerceAtLeast(1.0)

        val top = observations.maxByOrNull {
            it.observations.toDouble() * computeRecencyFactor(it.lastOccurredAt)
        } ?: return null
        val topWeight = top.observations.toDouble() * computeRecencyFactor(top.lastOccurredAt)
        val topShare = (topWeight / weightedEvidence) * 100.0
        val totalObservations = observations.sumOf { it.observations }
        val rawConfidence = topShare * evidenceFactor(totalObservations) * similarityFactor
        if (!rawConfidence.isFinite()) return null
        val confidence = rawConfidence.roundToInt().coerceIn(0, 100)
        val action = when {
            confidence >= 85 -> SuggestionAction.AUTO_PREFILL
            confidence >= (threshold * 100).toInt() -> SuggestionAction.ASK_CONFIRMATION
            else -> SuggestionAction.NO_GUESS
        }
        if (action == SuggestionAction.NO_GUESS) return null
        return CategorySuggestion(
            categoryId = top.categoryId,
            confidencePercent = confidence,
            action = action,
            observations = totalObservations
        )
    }

    /**
     * 1.0 for today, decaying with age. A future date (scheduled/imported row, wrong phone clock)
     * gets no bonus: it counts as today. Without this clamp, +45 days divided by zero (NaN crash)
     * and other future dates got a weight above 1 or negative, inverting the majority vote.
     */
    private fun computeRecencyFactor(lastUsedAt: Long): Double {
        val daysOld = ((System.currentTimeMillis() - lastUsedAt) / (24 * 3600 * 1000.0)).coerceAtLeast(0.0)
        val factor = 1.0 / (1.0 + (daysOld / 45.0))
        return if (factor.isFinite()) factor else 0.0
    }

    private fun evidenceFactor(total: Int): Double = when {
        total <= 1 -> 0.35
        total == 2 -> 0.55
        total == 3 -> 0.70
        total <= 5 -> 0.82
        total <= 7 -> 0.90
        else -> 1.0
    }

    private fun averageSimilarity(items: List<SimilarMerchant>): Double {
        val weightedSum = items.sumOf { it.similarity * it.usageCount.toDouble() }
        val totalWeight = items.sumOf { it.usageCount }.coerceAtLeast(1).toDouble()
        return (weightedSum / totalWeight).coerceIn(0.55, 1.0)
    }

    private fun merchantSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val aTokens = a.split(" ").filter { it.isNotBlank() }.toSet()
        val bTokens = b.split(" ").filter { it.isNotBlank() }.toSet()
        val tokenScore = if (aTokens.isEmpty() || bTokens.isEmpty()) {
            0.0
        } else {
            val inter = aTokens.intersect(bTokens).size.toDouble()
            val union = aTokens.union(bTokens).size.toDouble().coerceAtLeast(1.0)
            // Containment: "pharmacie centrale dakar" fully contains the known "pharmacie centrale".
            val containment = inter / minOf(aTokens.size, bTokens.size).toDouble()
            0.5 * (inter / union) + 0.5 * containment
        }
        val editScore = normalizedLevenshteinSimilarity(a, b)
        return (tokenScore * 0.6 + editScore * 0.4).coerceIn(0.0, 1.0)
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

private data class SimilarMerchant(
    val merchantKey: String,
    val similarity: Double,
    val usageCount: Int
)
