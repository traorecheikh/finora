package com.finora.app.domain.model

import java.time.LocalDate

enum class ConfidenceLevel {
    HIGH, MEDIUM, LOW
}

data class ForecastPoint(
    val date: LocalDate,
    val projectedBalance: Double,
    val confidence: ConfidenceLevel,
    val bufferApplied: Boolean
)

data class ForecastResult(
    val points: List<ForecastPoint>,
    val lowestPoint: ForecastPoint?,
    val lowestPointDate: LocalDate?,
    val isNegativeProjected: Boolean,
    val divergenceDetected: Boolean,
    val divergencePercent: Double
)
