package com.finora.app.vm

import com.finora.app.domain.model.Goal
import com.finora.app.features.goals.GoalAllocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class GoalAllocationTest {

    private fun goal(id: Long, target: Long, priority: Int = 0, current: Long = 0L, deadline: Long? = null) =
        Goal(id = id, name = "g$id", targetAmount = target, priority = priority, currentAmount = current, deadline = deadline, createdAt = 0L)

    @Test
    fun `leftover balance is never given to two goals`() {
        val goals = listOf(goal(1, 100_000, priority = 0), goal(2, 100_000, priority = 1), goal(3, 100_000, priority = 2))
        val result = GoalAllocation.allocate(goals, balance = 150_000)
        assertEquals(100_000L, result[1]!!.allocated)
        assertEquals(50_000L, result[2]!!.allocated)
        assertEquals(0L, result[3]!!.allocated)
        assertEquals(150_000L, result.values.sumOf { it.allocated })
        assertTrue(result[1]!!.isCompleted)
        assertFalse(result[2]!!.isCompleted)
    }

    @Test
    fun `total allocation never exceeds balance and negative balance allocates nothing`() {
        val goals = listOf(goal(1, 50_000, current = 40_000), goal(2, 50_000, priority = 1, current = 40_000))
        assertEquals(60_000L, GoalAllocation.allocate(goals, 60_000).values.sumOf { it.allocated })
        assertEquals(0L, GoalAllocation.allocate(goals, -10_000).values.sumOf { it.allocated })
    }

    @Test
    fun `explicit contributions are honoured before the waterfall`() {
        val goals = listOf(goal(1, 100_000, priority = 0), goal(2, 100_000, priority = 1, current = 30_000))
        val result = GoalAllocation.allocate(goals, 50_000)
        assertEquals(30_000L, result[2]!!.allocated)
        assertEquals(20_000L, result[1]!!.allocated)
    }

    @Test
    fun `same priority is ordered by nearest deadline`() {
        val goals = listOf(goal(1, 100_000, deadline = 2_000L), goal(2, 100_000, deadline = 1_000L))
        val result = GoalAllocation.allocate(goals, 100_000)
        assertEquals(100_000L, result[2]!!.allocated)
        assertEquals(0L, result[1]!!.allocated)
    }

    @Test
    fun `zero target is neither completed nor NaN`() {
        val result = GoalAllocation.allocate(listOf(goal(1, 0)), 1_000_000)[1]!!
        assertFalse(result.isCompleted)
        assertFalse(result.hasValidTarget)
        assertEquals(0f, result.fraction)
        assertFalse(result.fraction.isNaN())
    }

    @Test
    fun `contribution streak grows month to month and resets after a gap`() {
        val dec = YearMonth.of(2026, 12)
        var g = goal(1, 100_000)
        g = GoalAllocation.contribute(g, 10_000, YearMonth.of(2026, 11))
        assertEquals(1, g.streakCount)
        g = GoalAllocation.contribute(g, 10_000, dec)
        assertEquals(2, g.streakCount)
        g = GoalAllocation.contribute(g, 10_000, dec)
        assertEquals(2, g.streakCount)
        assertEquals(30_000L, g.currentAmount)
        assertEquals(2, GoalAllocation.effectiveStreak(g, YearMonth.of(2027, 1)))
        assertEquals(0, GoalAllocation.effectiveStreak(g, YearMonth.of(2027, 3)))
        g = GoalAllocation.contribute(g, 10_000, YearMonth.of(2027, 3))
        assertEquals(1, g.streakCount)
    }

    @Test
    fun `contribution is capped at target and withdraw never goes negative`() {
        var g = GoalAllocation.contribute(goal(1, 50_000), 80_000, YearMonth.of(2026, 12))
        assertEquals(50_000L, g.currentAmount)
        assertTrue(g.isCompleted)
        g = GoalAllocation.withdraw(g, 70_000)
        assertEquals(0L, g.currentAmount)
        assertFalse(g.isCompleted)
    }
}
