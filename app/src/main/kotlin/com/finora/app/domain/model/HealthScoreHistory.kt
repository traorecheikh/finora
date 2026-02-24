package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "health_score_history")
data class HealthScoreHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val score: Int,
    val recordedAt: Long = System.currentTimeMillis()
)
