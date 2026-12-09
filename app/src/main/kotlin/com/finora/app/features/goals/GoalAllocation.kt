package com.finora.app.features.goals

import com.finora.app.domain.model.Goal
import java.time.YearMonth

/** How much of the user's balance is attributed to one goal. */
data class GoalProgress(
    val goalId: Long,
    /** Amount attributed to the goal, 0..targetAmount. */
    val allocated: Long,
    /** 0f..1f; 0f when the target is not valid (<= 0). */
    val fraction: Float,
    val isCompleted: Boolean,
    /** False when targetAmount <= 0: never shown as completed, never NaN. */
    val hasValidTarget: Boolean
)

/**
 * Single allocation rule shared by Goals, Goal detail, Home and the report.
 *
 * Money is never counted twice: the sum of all allocations is <= max(0, balance).
 * 1. Explicit contributions (Goal.currentAmount, written by contribute/withdraw) are
 *    honoured first, in goal order, capped by target and by what is left.
 * 2. Remaining balance fills goals as a waterfall in the same order.
 * Order: priority asc, then nearest deadline (no deadline last), then id.
 */
object GoalAllocation {

    fun order(goals: List<Goal>): List<Goal> = goals.sortedWith(
        compareBy<Goal> { it.priority }
            .thenBy { it.deadline ?: Long.MAX_VALUE }
            .thenBy { it.id }
    )

    fun allocate(goals: List<Goal>, balance: Long): Map<Long, GoalProgress> {
        val ordered = order(goals)
        var pool = balance.coerceAtLeast(0L)
        val allocated = LinkedHashMap<Long, Long>()

        // Pass 1: earmarked contributions.
        for (goal in ordered) {
            val target = goal.targetAmount.coerceAtLeast(0L)
            val earmark = goal.currentAmount.coerceIn(0L, target).coerceAtMost(pool)
            allocated[goal.id] = earmark
            pool -= earmark
        }
        // Pass 2: waterfall of what is left.
        for (goal in ordered) {
            if (pool <= 0L) break
            val target = goal.targetAmount.coerceAtLeast(0L)
            val current = allocated[goal.id] ?: 0L
            val add = (target - current).coerceAtLeast(0L).coerceAtMost(pool)
            allocated[goal.id] = current + add
            pool -= add
        }

        return ordered.associate { goal ->
            val valid = goal.targetAmount > 0L
            val amount = allocated[goal.id] ?: 0L
            goal.id to GoalProgress(
                goalId = goal.id,
                allocated = amount,
                fraction = if (valid) (amount.toDouble() / goal.targetAmount.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f,
                isCompleted = valid && amount >= goal.targetAmount,
                hasValidTarget = valid
            )
        }
    }

    /** Goals copied with their allocated amount / completion, in allocation order. */
    fun applyTo(goals: List<Goal>, balance: Long): List<Goal> {
        val progress = allocate(goals, balance)
        return order(goals).map { goal ->
            val p = progress[goal.id]
            goal.copy(currentAmount = p?.allocated ?: 0L, isCompleted = p?.isCompleted ?: false)
        }
    }

    // ---- Contributions and streak (stored in existing Goal columns, no schema change) ----

    /** Month key stored in Goal.lastContributionMonth, e.g. 202612 for Dec 2026. */
    fun monthKey(month: YearMonth): Long = month.year * 100L + month.monthValue

    private fun fromMonthKey(key: Long): YearMonth? = runCatching {
        YearMonth.of((key / 100L).toInt(), (key % 100L).toInt())
    }.getOrNull()

    /**
     * Applies a contribution of [amount] (> 0). The earmark is capped at the target.
     * Streak: +1 when the previous contribution was last month, unchanged in the same
     * month, reset to 1 otherwise.
     */
    fun contribute(goal: Goal, amount: Long, now: YearMonth): Goal {
        require(amount > 0L) { "amount must be > 0" }
        val target = goal.targetAmount.coerceAtLeast(0L)
        val current = goal.currentAmount.coerceIn(0L, target)
        // current + amount could overflow Long: compare against what is left instead.
        val newAmount = if (amount >= target - current) target else current + amount
        val last = goal.lastContributionMonth?.let { fromMonthKey(it) }
        val newStreak = when {
            last == now -> goal.streakCount.coerceAtLeast(1)
            last == now.minusMonths(1) -> goal.streakCount + 1
            else -> 1
        }
        return goal.copy(
            currentAmount = newAmount,
            streakCount = newStreak,
            lastContributionMonth = monthKey(now),
            isCompleted = target > 0L && newAmount >= target
        )
    }

    /** Removes up to [amount] (> 0) from the goal's earmark. Streak is kept. */
    fun withdraw(goal: Goal, amount: Long): Goal {
        require(amount > 0L) { "amount must be > 0" }
        val newAmount = (goal.currentAmount - amount).coerceAtLeast(0L)
        return goal.copy(currentAmount = newAmount, isCompleted = false)
    }

    /** Streak is broken when no contribution happened this month or last month. */
    fun effectiveStreak(goal: Goal, now: YearMonth): Int {
        val last = goal.lastContributionMonth?.let { fromMonthKey(it) } ?: return 0
        return if (last == now || last == now.minusMonths(1)) goal.streakCount else 0
    }
}
