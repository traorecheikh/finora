package com.finora.app.domain.model

data class HealthScore(
    val value: Double,
    val delta: Double,
    val components: List<HealthScoreComponent> = emptyList()
)

data class HealthScoreComponent(
    val label: String,
    val score: Double,
    val impact: Double
)
