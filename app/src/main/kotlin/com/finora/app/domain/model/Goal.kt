package com.finora.app.domain.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class GoalKind {
    SAVINGS,
    WEALTH_PATHWAY
}

@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long = 0L,
    val deadline: Long? = null,
    val isCompleted: Boolean = false,
    val kind: GoalKind = GoalKind.WEALTH_PATHWAY
)
