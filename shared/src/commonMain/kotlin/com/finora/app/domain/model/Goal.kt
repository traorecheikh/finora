package com.finora.app.domain.model

import com.finora.app.core.compat.currentTimeMillis

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class GoalKind {
    SAVINGS,
    WEALTH_PATHWAY,
    DEBT
}

@kotlinx.serialization.Serializable
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long = 0L,
    val deadline: Long? = null,
    val isCompleted: Boolean = false,
    val kind: GoalKind = GoalKind.WEALTH_PATHWAY,
    val streakCount: Int = 0,
    val lastContributionMonth: Long? = null,
    val priority: Int = 0,
    val createdAt: Long = currentTimeMillis()
)
