package com.finora.app.domain.model

enum class ScoreTrend { IMPROVING, STABLE, DECLINING }

data class HealthScore(
    val value: Int,
    val delta: Int,
    val components: List<HealthScoreComponent> = emptyList(),
    val deltaReasons: List<String> = emptyList(),
    val trend: ScoreTrend = ScoreTrend.STABLE
)

data class HealthScoreComponent(
    val label: String,
    val score: Double,
    val impact: Double,
    val description: String = ""
)
