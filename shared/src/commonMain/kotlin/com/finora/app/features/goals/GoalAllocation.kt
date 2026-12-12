package com.finora.app.features.goals

import com.finora.app.domain.model.Goal
import com.finora.app.core.time.YearMonth

/** How much of the user's balance is attributed to one goal. */
data class GoalProgress(
    val goalId: Long,
    /** Amount attributed to the goal, 0..targetAmount. */
    val allocated: Long,
    /** 0f..1f; 0f when the target is not valid (<= 0). */
    val fraction: Float,
    val isCompleted: Boolean,
    /** False when targetAmount <= 0: never shown as completed, never NaN. */
    val hasValidTarget: Boolean,
    /** Part of the balance this goal actually holds (a closed goal whose money was used: 0). */
    val reserved: Long = allocated,
)

/**
 * Single allocation rule shared by Goals, Goal detail, Home, Plans and the report.
 *
 * There are no separate accounts: goals share the user's balance.
 * - A goal that is reached is closed for good ([Goal.isCompleted]). It stays "Atteint" even if
 *   the balance drops later, and keeps its money aside ([Goal.currentAmount]) until the user says
 *   it was used ([release]); then it reserves nothing but is still shown as reached.
 * - Closed goals are served first, then open goals fill one after the other from what is left,
 *   oldest first, so no money is counted twice and editing one goal never empties another.
 * Order: priority asc, then creation (id).
 */
object GoalAllocation {

    fun order(goals: List<Goal>): List<Goal> = goals.sortedWith(
        compareBy<Goal> { it.priority }
            .thenBy { it.id }
    )

    fun allocate(goals: List<Goal>, balance: Long): Map<Long, GoalProgress> {
        val ordered = order(goals)
        var pool = balance.coerceAtLeast(0L)
        val result = LinkedHashMap<Long, GoalProgress>()

        // Closed goals: reached for good, they take what they keep aside first.
        for (goal in ordered.filter { it.isCompleted && it.targetAmount > 0L }) {
            val reserved = goal.currentAmount.coerceIn(0L, goal.targetAmount).coerceAtMost(pool)
            pool -= reserved
            result[goal.id] = GoalProgress(goal.id, goal.targetAmount, 1f, isCompleted = true, hasValidTarget = true, reserved = reserved)
        }
        // Open goals fill from what is left, one after the other.
        for (goal in ordered.filter { it.id !in result }) {
            val valid = goal.targetAmount > 0L
            val amount = if (valid) goal.targetAmount.coerceAtMost(pool) else 0L
            pool -= amount
            result[goal.id] = GoalProgress(
                goalId = goal.id,
                allocated = amount,
                fraction = if (valid) (amount.toDouble() / goal.targetAmount.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f,
                isCompleted = valid && amount >= goal.targetAmount,
                hasValidTarget = valid,
                reserved = amount,
            )
        }
        return ordered.associate { it.id to result.getValue(it.id) }
    }

    /**
     * Open goals the balance now covers, closed: reached for good with their target kept aside.
     * Saved by whoever observes the goals, so "Atteint" never goes back to 0 after a purchase.
     */
    fun toClose(goals: List<Goal>, balance: Long): List<Goal> {
        val progress = allocate(goals, balance)
        return goals.filter { !it.isCompleted && progress[it.id]?.isCompleted == true }
            .map { it.copy(isCompleted = true, currentAmount = it.targetAmount) }
    }

    /** "J'ai utilisé cet argent": the goal stays reached but no longer keeps money aside. */
    fun release(goal: Goal): Goal = goal.copy(currentAmount = 0L)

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
     * New name, target and deadline. A closed goal whose target is raised opens again (and fills
     * from the balance like the others); lowered, it stays reached and keeps less aside.
     */
    fun edit(goal: Goal, name: String, targetAmount: Long, deadline: Long?): Goal {
        require(targetAmount > 0L) { "targetAmount must be > 0" }
        val reopen = goal.isCompleted && targetAmount > goal.targetAmount
        return goal.copy(
            name = name.trim(),
            targetAmount = targetAmount,
            deadline = deadline,
            isCompleted = goal.isCompleted && !reopen,
            currentAmount = if (goal.isCompleted && !reopen) goal.currentAmount.coerceIn(0L, targetAmount) else 0L,
        )
    }

    /** Streak is broken when no contribution happened this month or last month. */
    fun effectiveStreak(goal: Goal, now: YearMonth): Int {
        val last = goal.lastContributionMonth?.let { fromMonthKey(it) } ?: return 0
        return if (last == now || last == now.minusMonths(1)) goal.streakCount else 0
    }
}
