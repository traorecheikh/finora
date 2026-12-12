package com.finora.app.domain.model

import com.finora.app.core.time.LocalDate

enum class ConfidenceLevel {
    HIGH, MEDIUM, LOW
}

data class ForecastPoint(
    val date: LocalDate,
    val projectedBalance: Long,
    val confidence: ConfidenceLevel,
    val bufferApplied: Boolean
)

data class ForecastResult(
    val points: List<ForecastPoint>,
    val lowestPoint: ForecastPoint?,
    val lowestPointDate: LocalDate?,
    val isNegativeProjected: Boolean,
    val divergenceDetected: Boolean,
    val divergencePercent: Double,
    val suggestions: List<ActionableSuggestion> = emptyList()
)

data class ActionableSuggestion(
    val title: String,
    val ruleLabel: String,
    val amount: Long,
    val targetDate: LocalDate,
    val impactDays: Int
)
